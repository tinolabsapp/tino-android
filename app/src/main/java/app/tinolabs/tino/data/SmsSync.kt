package app.tinolabs.tino.data

import android.content.Context
import android.provider.Telephony
import app.tinolabs.tino.parser.SmsParser
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Reads the phone's SMS inbox (known bank senders only), parses each message,
 * stores the result, then resolves foreign-currency costs. The inbox is the
 * single source of truth; re-running this is always safe (PK = inbox sms id).
 */
object SmsSync {

    /**
     * Legacy fallback used ONLY while the senders table is empty (installs
     * from before onboarding existed). Substring match; most specific first:
     * "EmiratesNBD" contains the letters "sNB", so NBD must be checked first.
     */
    private val LEGACY_SENDER_ACCOUNTS = listOf(
        "NBD" to "NBD loan",
        "SNB" to "SNB-AlAhli",
    )

    /** Used by the live listener to decide whether an incoming SMS is ours. */
    fun isBankSender(context: Context, sender: String): Boolean {
        val chosen = AppDatabase.get(context).dao().sendersNow()
        return if (chosen.isNotEmpty()) chosen.any { it.sender.equals(sender, ignoreCase = true) }
        else LEGACY_SENDER_ACCOUNTS.any { sender.contains(it.first, ignoreCase = true) }
    }

    /** Distinct inbox senders with a sample body — for the onboarding picker. */
    data class SenderSample(val sender: String, val sample: String, val count: Int)

    fun listInboxSenders(context: Context): List<SenderSample> {
        val bySender = LinkedHashMap<String, Pair<String, Int>>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
            null, null, "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val sender = c.getString(0)?.trim().takeUnless { it.isNullOrEmpty() } ?: continue
                val body = c.getString(1) ?: ""
                val prev = bySender[sender]
                bySender[sender] = (prev?.first ?: body) to ((prev?.second ?: 0) + 1)
            }
        }
        return bySender.map { (s, v) -> SenderSample(s, v.first, v.second) }
            .sortedByDescending { it.count }
    }

    private const val ONE_DAY_MS = 86_400_000L

    /** Bank messages carry Saudi wall-clock times; a fixed zone keeps ordering
     *  stable even when the phone travels. (Saudi Arabia has no DST.) */
    private val BANK_ZONE: ZoneId = ZoneId.of("Asia/Riyadh")

    fun sync(context: Context, fullRescan: Boolean = false): String {
        // Manual mode: without the permission the sync is simply a no-op.
        if (android.content.pm.PackageManager.PERMISSION_GRANTED !=
            context.checkSelfPermission(android.Manifest.permission.READ_SMS)
        ) return ""
        val dao = AppDatabase.get(context).dao()
        val chosenSenders = dao.sendersNow().associateBy { it.sender.lowercase() }

        // Watermark capped at "now" so one corrupted future date can never
        // make the sync skip real messages. Empty DB / fullRescan = full scan.
        val newest = dao.newestSmsDate() ?: 0L
        val since = if (fullRescan) 0L
        else (minOf(newest, System.currentTimeMillis()) - ONE_DAY_MS).coerceAtLeast(0L)

        val rows = mutableListOf<TransactionEntity>()
        var otpSkipped = 0
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val sender = c.getString(1) ?: continue
                val account = if (chosenSenders.isNotEmpty())
                    chosenSenders[sender.trim().lowercase()]?.account ?: continue
                else LEGACY_SENDER_ACCOUNTS
                    .firstOrNull { sender.contains(it.first, ignoreCase = true) }?.second
                    ?: continue // unknown sender: not ours
                val body = c.getString(2) ?: continue
                // OTP / verification codes are never stored at all.
                if (SmsParser.isOtp(body)) { otpSkipped++; continue }
                val smsId = c.getLong(0)
                val smsDate = c.getLong(3)
                // One malformed message must never abort the whole sync.
                rows += runCatching { toEntity(smsId, account, sender, body, smsDate) }
                    .getOrElse { fallbackEntity(smsId, account, sender, body, smsDate) }
            }
        }

        // Messages the built-in parser didn't know: try the user's taught rules.
        val userRules = dao.userRulesNow()
        val finalRows = if (userRules.isEmpty()) rows else rows.map { row ->
            if (row.type != "UNRECOGNIZED") row
            else RuleEngine.apply(userRules, row.body, null)?.let { hinted ->
                val rule = userRules.first {
                    it.firstLine.equals(RuleEngine.firstLineOf(row.body), ignoreCase = true)
                }
                row.copy(
                    type = rule.type, direction = rule.direction,
                    amountCents = hinted.amountCents, currency = hinted.currency,
                    feeCents = hinted.feeCents, accountOrCard = hinted.accountOrCard,
                    balanceAfterCents = hinted.balanceAfterCents,
                )
            } ?: row
        }

        val added = dao.insertAll(finalRows).count { it != -1L }
        // Compute the true SAR cost of foreign purchases from the bank's own
        // remaining-limit numbers (or the printed conversion rate as fallback).
        FxResolver.resolveAll(dao)
        return "Scanned ${rows.size} bank SMS, added $added new" +
            if (otpSkipped > 0) " ($otpSkipped OTP ignored)" else ""
    }

    private fun toEntity(
        smsId: Long, account: String, sender: String, body: String, smsDateMillis: Long,
    ): TransactionEntity {
        val smsTime = Instant.ofEpochMilli(smsDateMillis).atZone(BANK_ZONE).toLocalDateTime()
        val p = SmsParser.parse(body, smsTimestamp = smsTime)
        val txDate = p.dateTime ?: smsTime
        return TransactionEntity(
            smsId = smsId,
            account = account,
            sender = sender,
            body = body,
            smsDateMillis = smsDateMillis,
            type = p.type.name,
            direction = p.direction.name,
            amountCents = p.amountCents,
            currency = p.currency,
            feeCents = p.feeCents,
            // Rate fallback now; FxResolver upgrades it to the exact
            // limit-delta value when the balance timeline allows.
            costSarCents = FxResolver.rateBasedCost(p),
            accountOrCard = p.accountOrCard,
            counterparty = p.counterparty,
            txDateMillis = txDate.atZone(BANK_ZONE).toInstant().toEpochMilli(),
            // Locale.ROOT: month keys must be identical on every phone language.
            yearMonth = String.format(Locale.ROOT, "%04d-%02d", txDate.year, txDate.monthValue),
            balanceAfterCents = p.balanceAfterCents,
        )
    }

    /** Last-resort row for a message that crashed the parser: visible, never counted. */
    private fun fallbackEntity(
        smsId: Long, account: String, sender: String, body: String, smsDateMillis: Long,
    ): TransactionEntity {
        val smsTime = Instant.ofEpochMilli(smsDateMillis).atZone(BANK_ZONE).toLocalDateTime()
        return TransactionEntity(
            smsId = smsId, account = account, sender = sender, body = body,
            smsDateMillis = smsDateMillis,
            type = "UNRECOGNIZED", direction = "UNKNOWN",
            amountCents = null, currency = "SAR", feeCents = null, costSarCents = null,
            accountOrCard = null, counterparty = null,
            txDateMillis = smsDateMillis,
            yearMonth = String.format(Locale.ROOT, "%04d-%02d", smsTime.year, smsTime.monthValue),
            balanceAfterCents = null,
        )
    }
}
