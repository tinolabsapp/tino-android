package app.tinolabs.tino.data

import app.tinolabs.tino.parser.ParsedSms
import kotlin.math.roundToLong

/**
 * Computes the true SAR cost of foreign-currency purchases, fully offline.
 *
 * Primary method — the bank's own numbers: a credit-card purchase message ends
 * with "Remaining limit X SAR". The SAR the purchase really cost equals the
 * PREVIOUS remaining limit (same card) minus this one. Exact: it already
 * includes the bank's real exchange rate and the FX fee.
 *
 * Fallback — the printed "Conv. rate": amount x rate + FX fee. Less precise
 * (the bank prints only 2 decimals) but honest.
 *
 * If neither works the row keeps costSarCents = null and the app shows it in
 * the "Foreign, unconverted" line instead of silently counting anything.
 */
object FxResolver {

    /** Fallback available at parse time: printed conversion rate x amount + fee. */
    fun rateBasedCost(p: ParsedSms): Long? {
        if (p.currency == "SAR") return null
        val rate = p.convRate ?: return null
        val amount = p.amountCents ?: return null
        return (amount * rate).roundToLong() + (p.feeCents ?: 0L)
    }

    /** Upgrade foreign rows to exact limit-delta costs whenever possible
     *  (overwrites the rate-based estimate — the delta is the real number). */
    fun resolveAll(dao: TransactionDao) {
        for (row in dao.foreignOutRows()) {
            val cost = limitDelta(dao, row) ?: continue
            if (cost != row.costSarCents) dao.setCostSar(row.smsId, cost)
        }
    }

    private fun limitDelta(dao: TransactionDao, row: TransactionEntity): Long? {
        val thisBalance = row.balanceAfterCents ?: return null
        val card = row.accountOrCard ?: return null
        val prev = dao.previousBalanceRow(row.account, card, row.txDateMillis, row.smsId) ?: return null
        val delta = (prev.balanceAfterCents ?: return null) - thisBalance
        // delta <= 0 means a missing message or a refund in between — refuse
        // to guess rather than store a wrong number.
        return delta.takeIf { it > 0 }
    }
}
