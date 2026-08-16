package app.tinolabs.tino.parser

import java.time.LocalDateTime

/** What kind of bank message this is (one per SMS format SNB-AlAhli sends). */
enum class TxType {
    CREDIT_CARD_PURCHASE,     // Arabic or English, cards **6518 / **4515
    DEBIT_CARD_PURCHASE,      // mada card, money taken straight from the account
    ATM_WITHDRAWAL,
    PAYROLL,
    TRANSFER_IN,              // IPS incoming, Credit Transfer Internal
    TRANSFER_OUT,             // Debit Transfer Internal / International
    CREDIT_CARD_PAYMENT,      // paying the card bill from the account
    CARD_TO_ACCOUNT_DEPOSIT,  // money moved from the card back into the account
    DEPOSIT,                  // cash deposited (ATM) — money in
    BILL_PAYMENT,             // SADAD/biller payment — money out
    LOAN_PAYMENT,             // NBD loan installment paid — internal (the SNB
                              // "Bill Payment" side already counts the expense)
    INSTALLMENT_PLAN,         // purchase converted to monthly installments — info only
    CASH_ADVANCE,             // credit line drawn into the account — internal
    REFUND,                   // refund / reversal back to a card — money in
    SELF_TRANSFER,            // between the user's own accounts — internal
    IGNORED,                  // informational bank notices — hidden everywhere
    UNRECOGNIZED,             // anything else: kept visible, never guessed
}

/**
 * How money moved, from the user's point of view.
 * INTERNAL = moved between the user's own account and card. These stay out of
 * the monthly income/expense totals — the expense was already counted when the
 * card purchase happened, so counting the card-bill payment too would double it.
 */
enum class Direction { MONEY_IN, MONEY_OUT, INTERNAL, UNKNOWN }

/**
 * One parsed SMS. Amounts are integer cents (28.75 SAR -> 2875) because
 * floating-point numbers cannot represent most decimals exactly and slowly
 * accumulate rounding errors — never use Double for money.
 */
data class ParsedSms(
    val type: TxType,
    val direction: Direction,
    val amountCents: Long?,
    val feeCents: Long? = null,          // FX fee / transfer fee, always in SAR
    val currency: String = "SAR",        // ISO code captured from the message ("JPY"...)
    val convRate: Double? = null,        // "Conv. rate 0.02" when the bank includes it
    val accountOrCard: String? = null,   // last digits, e.g. "4515"
    val counterparty: String? = null,    // merchant or person on the other side
    val dateTime: LocalDateTime? = null,
    val balanceAfterCents: Long? = null, // "remaining limit" / loan outstanding
    val raw: String,
)
