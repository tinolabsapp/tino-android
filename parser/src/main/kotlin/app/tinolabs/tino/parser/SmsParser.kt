package app.tinolabs.tino.parser

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Turns one bank SMS body into a structured [ParsedSms].
 *
 * Every rule here was written against real (anonymized) samples in
 * Desktop\Tino\SMS_SAMPLES.md and SMS_SAMPLES_V2.md — never from
 * imagination. A message that matches no rule becomes UNRECOGNIZED and stays
 * visible in the app, so a format change by the bank is noticed instead of
 * silently miscounted.
 */
object SmsParser {

    // ---------- shared patterns ----------
    // English amounts, currency-aware: "Amount 28.75 SAR", "Amount SAR 50",
    // "Amount 2980 JPY", "Amount:60 SAR", "Paid Amount : 2818.06" (no currency).
    // [ \t]* before the trailing currency: it must sit on the SAME line as the
    // number, or the first word of the next line could be mistaken for one.
    private val AMOUNT = Regex(
        """Amount\s*:?\s*(?:([A-Za-z]{3})\s+)?([\d,]+(?:\.\d+)?)[ \t]*([A-Za-z]{3})?""",
        RegexOption.IGNORE_CASE,
    )
    // Arabic amounts: "مبلغ 269.99 SAR", "بـ48.00 SAR", "مبلغ SAR5782.26"
    // (currency may sit before OR after the number, sometimes attached).
    // [ \t]* (not \s*): the number must be on the SAME line as the label —
    // in RTL-scrambled copies a line-final مبلغ must not grab the next line.
    private val AMOUNT_AR =
        Regex("""(?:مبلغ|بمبلغ|بـ)[ \t]*(?:([A-Za-z]{3})[ \t]?)?([\d,]+(?:\.\d+)?)[ \t]*([A-Za-z]{3})?""")
    // Arabic fee: "رسوم 50.00", "رسوم 0 SAR"
    private val FEE_AR = Regex("""رسوم[ \t]*(?:[A-Za-z]{3}[ \t]?)?([\d,]+(?:\.\d+)?)""")
    // "Credited with 34.28 SAR" (Auto-Payment)
    private val CREDITED = Regex("""Credited with\s+([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    // English installment conversions: "transaction amount 1176.52 from BKG*BOOKI"
    private val CONVERTED = Regex("""transaction amount\s+([\d,]+(?:\.\d+)?)\s+from\s+(\S+)""", RegexOption.IGNORE_CASE)
    // Arabic international transfers write dates as yy/MM/dd ("في 24/05/23 10:36"
    // on a 23 May 2024 message) — the OPPOSITE of every other format.
    private val DATE_YMD = Regex("""في\s*(\d{2})/(\d{2})/(\d{2})\s+(\d{2}):(\d{2})""")

    /** Informational bank notices: wallet/login/beneficiary/marketing/declines.
     *  Stored as IGNORED — hidden from every screen and total. */
    private val INFO_MARKERS = listOf(
        "Samsung Wallet", "madapay Wallet", "Mada Pay. Please activate", "Biometric",
        "logged in", "trusted device", "Beneficiary has been", "has been renewed",
        "dispatched", "AWB", "annual fee", "terms and conditions", "Terms",
        "Privacy Policy", "LAK points", "Lak Rewards", "lakrewards", "utilized 90%",
        "user ID is", "card application", "request No", "request number",
        "temporarily unavailable", "Insufficient funds", "successfully activated",
        "successfully added", "has been issued", "Has been Open", "will stop sending SMS",
        "activated this mobile", "Authorizer", "expiry date of your ID", "ID ending",
        "fees and charges", "Fast login", "الرقم السري", "رمز التفعيل", "تم إصدار بطاقة",
        "تم تفعيل", "تم ايقاف", "مرفوضة", "الغاء حجز", "غير متاح",
    )

    fun isInformational(body: String): Boolean =
        INFO_MARKERS.any { body.contains(it, ignoreCase = true) }
    // Payroll uses "of 155 SAR"
    private val AMOUNT_OF = Regex("""\bof\s+([\d,]+(?:\.\d+)?)\s*([A-Za-z]{3})?""", RegexOption.IGNORE_CASE)
    // Any labeled fee: "Fee 50.00", "FX Fee 1.62 SAR", "Fee 0 SAR" — always SAR.
    private val FEE = Regex("""\bFee\s+([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    // "Conv. rate 0.02" on foreign-currency purchases.
    private val CONV_RATE = Regex("""Conv\.?\s*rate\s*:?\s*([\d.]+)""", RegexOption.IGNORE_CASE)
    // "الصرف المتبقي 12092.84 SAR" / "الرصيد المتبقي SAR 14040.21" / "Remaining limit 9291.37 SAR"
    private val BALANCE = Regex(
        """(?:الصرف المتبقي|الرصيد المتبقي|Remaining limit)\s*:?\s*(?:SAR\s*)?([\d,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
    )
    // NBD loan: "Total Outstanding Amount : 237887.86"
    private val OUTSTANDING = Regex("""Total Outstanding Amount\s*:\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val PAID = Regex("""Paid Amount\s*:\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    // Dates: 03/08/26 08:50, ANCHORED to the label the bank writes before them
    // so a random reference number can never be mistaken for a date.
    private val DATE = Regex("""(?:التاريخ|في|[Oo]n|Date)\s*:?\s*(\d{2}/\d{2}/\d{2})\D{1,6}?(\d{2}:\d{2})""")
    private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yy HH:mm")
    // NBD writes "Date : 30-07-2026" + "Time : 02:09:56" on separate lines.
    private val DATE_NBD = Regex("""Date\s*:\s*(\d{2})-(\d{2})-(\d{4})""")
    private val TIME_NBD = Regex("""Time\s*:\s*(\d{2}):(\d{2})""")
    // Masked card/account digits: *1000, **6518, ***4515, "* 1000".
    // [ \t]? not \s?: a line-final "**" must not capture the next line's number.
    private val CARD = Regex("""\*+[ \t]?(\d{3,4})""")
    // Fallback money number for scrambled RTL / taught messages: "4872.53 SAR",
    // "55.5 SAR" (one or two decimals).
    private val ANY_SAR = Regex("""([\d,]+\.\d{1,2})\s*SAR""")

    /** OTP / verification messages: the app must not even store these. */
    fun isOtp(body: String): Boolean =
        Regex("""\bOTP\b""", RegexOption.IGNORE_CASE).containsMatchIn(body) ||
            body.contains("one time password", ignoreCase = true) ||
            body.contains("رمز التحقق")

    /**
     * Teach mode: the user told us WHAT this message is (type + direction);
     * extract the numbers generically. Used for messages the built-in rules
     * don't know, after the user labels one example.
     */
    fun parseWithHint(
        body: String,
        type: TxType,
        direction: Direction,
        smsTimestamp: LocalDateTime? = null,
    ): ParsedSms {
        val b = body.trim()
        val en = amountEn(b)
        val (amt, cur) = if (en.first != null) en else amountAr(b)
        return ParsedSms(
            type = type,
            direction = direction,
            amountCents = amt ?: ANY_SAR.cents(b) ?: Regex("""([\d,]+\.\d{2})""").cents(b),
            currency = cur,
            feeCents = FEE.cents(b),
            accountOrCard = CARD.digits(b),
            dateTime = dateOf(b) ?: dateNbd(b) ?: smsTimestamp,
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    fun parse(body: String, smsTimestamp: LocalDateTime? = null): ParsedSms {
        val b = body.trim()
        val parsed = when {
            // Pure notices (wallet/login/marketing/declines): hidden, never counted.
            isInformational(b) -> ParsedSms(TxType.IGNORED, Direction.UNKNOWN, null, raw = b)

            // Arabic bill payment BEFORE card payment (both contain سداد).
            b.contains("سداد فاتورة") -> generic(b, TxType.BILL_PAYMENT, Direction.MONEY_OUT)
            // Card-bill payments, both languages + "Credit Card Credited"/"Auto-Payment".
            b.contains("سداد بطاقة") || b.contains("تسديد") -> cardPaymentArabic(b)
            b.startsWith("Credit Card Credited", true) || b.startsWith("Auto-Payment", true) ->
                generic(b, TxType.CREDIT_CARD_PAYMENT, Direction.INTERNAL,
                    amountOverride = CREDITED.cents(b))

            // Installments BEFORE شراء (a conversion notice may mention the purchase;
            // counting it again would double the expense).
            b.contains("أقساط") || b.contains("converted to monthly installments", true) ->
                installmentPlan(b)
            // Refunds / reversals: money back in.
            b.contains("حوالة عكسية") || b.contains("إسترداد") ||
                b.startsWith("Reverse Transaction", true) ||
                b.startsWith("Internet Purchase Intl Rev", true) ||
                b.startsWith("Refund", true) -> generic(b, TxType.REFUND, Direction.MONEY_IN)

            b.contains("شراء") -> creditPurchaseArabic(b)

            b.startsWith("Credit Card payment", true) -> cardPayment(b)
            b.startsWith("Cash Advance", true) || b.startsWith("Credit Card Cash Release", true) ->
                cashAdvance(b)
            // Arabic cash from a CREDIT card (ATM or into the account): internal.
            b.contains("سحب نقدي بالريال") -> generic(b, TxType.ATM_WITHDRAWAL, Direction.MONEY_OUT)
            b.contains("سحب صراف") || b.contains("سحب النقدي") || b.contains("سحب من بطاقة") ->
                generic(b, TxType.CASH_ADVANCE, Direction.INTERNAL)

            (b.startsWith("Online Purchase", true) || b.startsWith("POS Purchase", true)) &&
                b.contains("Credit Card", true) -> creditPurchaseEnglish(b)
            b.startsWith("PoS International Purchase", true) -> creditPurchaseEnglish(b)
            b.startsWith("POS Purchase", true) && b.contains("Mada", true) -> debitPurchase(b)
            b.startsWith("Online Purchase", true) || b.startsWith("POS Purchase", true) ->
                debitPurchase(b)
            b.startsWith("Internet Purchase Intl", true) -> debitPurchase(b)

            b.startsWith("International ATM Withdrawal", true) ->
                generic(b, TxType.ATM_WITHDRAWAL, Direction.MONEY_OUT)
            b.startsWith("ATM Withdrawal", true) -> atmWithdrawal(b)
            b.startsWith("Payroll deposit", true) -> payroll(b)
            b.startsWith("Deposit from credit card", true) || b.contains("ايداع من بطاقة") ->
                generic(b, TxType.CARD_TO_ACCOUNT_DEPOSIT, Direction.INTERNAL)
            b.startsWith("Deposit ATM", true) || b.startsWith("Deposit Branch", true) ||
                b.contains("ايداع صراف") -> depositAtm(b)
            b.startsWith("Bill Payment", true) || b.startsWith("MOI Payments", true) ||
                b.contains("مدفوعات وزارة") -> billPayment(b)
            b.contains("خصم رسوم") ->
                generic(b, TxType.BILL_PAYMENT, Direction.MONEY_OUT, amountOverride = AMOUNT_AR.let { amountAr(b).first })
            b.startsWith("Transfer between Your Accounts", true) ->
                generic(b, TxType.SELF_TRANSFER, Direction.INTERNAL)

            b.startsWith("Incoming IPS", true) -> ipsIncoming(b)
            b.startsWith("Outgoing IPS", true) -> generic(b, TxType.TRANSFER_OUT, Direction.MONEY_OUT)
            // Arabic international transfer: its dates are yy/MM/dd — handled inside.
            b.contains("حوالة صادرة دولية") -> transferInternationalArabic(b)
            b.contains("حوالة واردة") -> generic(b, TxType.TRANSFER_IN, Direction.MONEY_IN,
                counterparty = Regex("""مرسل[: ]*([^\n:*]+)""").find(b)?.groupValues?.get(1)?.trim())
            b.contains("حوالة صادرة") -> generic(b, TxType.TRANSFER_OUT, Direction.MONEY_OUT,
                counterparty = Regex("""(?:مستفيد|إلى)[: ]*([^\n:*]+)""").find(b)?.groupValues?.get(1)?.trim())

            b.startsWith("Debit transfer loan installment", true) -> loanInstallment(b)
            b.startsWith("Debit Transfer International", true) -> transferInternational(b)
            b.startsWith("Debit Transfer Internal", true) -> transferOutInternal(b)
            b.startsWith("Credit Transfer Internal", true) -> transferInInternal(b)

            // Headerless account fees: "Amount 1.15 SAR / Account *1000 / on ..."
            b.lineSequence().firstOrNull()?.trim()?.startsWith("Amount ") == true ->
                generic(b, TxType.BILL_PAYMENT, Direction.MONEY_OUT)

            else -> ParsedSms(TxType.UNRECOGNIZED, Direction.UNKNOWN, amountCents = null, raw = b)
        }
        // If the message itself carried no date, fall back to the SMS arrival time.
        return if (parsed.dateTime == null) parsed.copy(dateTime = smsTimestamp) else parsed
    }

    /** Shared builder: extracts amount/currency (EN then AR), fees, card,
     *  balance and labeled date from any bank message. */
    private fun generic(
        b: String,
        type: TxType,
        direction: Direction,
        counterparty: String? = null,
        amountOverride: Long? = null,
    ): ParsedSms {
        val en = amountEn(b)
        val (amt, cur) = if (en.first != null) en else amountAr(b)
        return ParsedSms(
            type = type,
            direction = direction,
            amountCents = amountOverride ?: amt ?: ANY_SAR.cents(b),
            currency = if (amountOverride != null) "SAR" else cur,
            feeCents = FEE.cents(b) ?: FEE_AR.cents(b),
            accountOrCard = CARD.digits(b),
            counterparty = counterparty ?: lineAfter(b, "At") ?: lineAfter(b, "Depositor")
                ?: lineAfter(b, "Provider") ?: lineAfter(b, "الجهة"),
            dateTime = dateOf(b),
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    /** Arabic international transfer: amount + رسوم fee; date is yy/MM/dd. */
    private fun transferInternationalArabic(b: String): ParsedSms {
        val (amt, cur) = amountAr(b)
        return ParsedSms(
            type = TxType.TRANSFER_OUT,
            direction = Direction.MONEY_OUT,
            amountCents = amt,
            currency = cur,
            feeCents = FEE_AR.cents(b),
            counterparty = lineAfter(b, "Beneficiary") ?: "International transfer",
            dateTime = DATE_YMD.find(b)?.let {
                runCatching {
                    LocalDateTime.of(
                        2000 + it.groupValues[1].toInt(), it.groupValues[2].toInt(),
                        it.groupValues[3].toInt(), it.groupValues[4].toInt(), it.groupValues[5].toInt(),
                    )
                }.getOrNull()
            },
            raw = b,
        )
    }

    // ---------- one builder per message format ----------

    private fun creditPurchaseArabic(b: String): ParsedSms {
        val (amt, cur) = amountAr(b)
        return ParsedSms(
            type = TxType.CREDIT_CARD_PURCHASE,
            direction = Direction.MONEY_OUT,
            amountCents = amt,
            currency = cur,
            accountOrCard = CARD.digits(b),
            counterparty = lineAfter(b, "من"),
            dateTime = dateOf(b),
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    private fun creditPurchaseEnglish(b: String): ParsedSms {
        val (amt, cur) = amountEn(b)
        return ParsedSms(
            type = TxType.CREDIT_CARD_PURCHASE,
            direction = Direction.MONEY_OUT,
            amountCents = amt,
            currency = cur,
            feeCents = FEE.cents(b),                       // FX fee (SAR) if present
            convRate = CONV_RATE.find(b)?.groupValues?.get(1)?.toDoubleOrNull(),
            accountOrCard = CARD.digits(b),
            counterparty = lineAfter(b, "At") ?: lineAfter(b, "Authorized by"),
            dateTime = dateOf(b),
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    /** Debit-style purchases: mada, LAK, and any other non-credit card. */
    private fun debitPurchase(b: String): ParsedSms {
        val (amt, cur) = amountEn(b)
        return ParsedSms(
            type = TxType.DEBIT_CARD_PURCHASE,
            direction = Direction.MONEY_OUT,
            amountCents = amt,
            currency = cur,
            accountOrCard = CARD.digits(b),
            counterparty = lineAfter(b, "At"),
            dateTime = dateOf(b),
            raw = b,
        )
    }

    private fun atmWithdrawal(b: String): ParsedSms {
        val (amt, cur) = amountEn(b)
        return ParsedSms(
            type = TxType.ATM_WITHDRAWAL,
            direction = Direction.MONEY_OUT,
            amountCents = amt,
            currency = cur,
            accountOrCard = CARD.digits(b),
            counterparty = lineAfter(b, "In"),
            dateTime = dateOf(b),
            raw = b,
        )
    }

    private fun payroll(b: String) = ParsedSms(
        type = TxType.PAYROLL,
        direction = Direction.MONEY_IN,
        amountCents = AMOUNT_OF.cents(b),
        accountOrCard = CARD.digits(b),
        dateTime = dateOf(b),
        raw = b,
    )

    private fun cardPayment(b: String) = ParsedSms(
        type = TxType.CREDIT_CARD_PAYMENT,
        direction = Direction.INTERNAL,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        accountOrCard = Regex("""To card \*+(\d{3,4})""").digits(b),
        dateTime = dateOf(b),
        balanceAfterCents = BALANCE.cents(b),
        raw = b,
    )

    /** Arabic card-bill payment. RTL copy can scramble line order, so amounts
     *  fall back to the first "NNN.NN SAR" anywhere in the text. */
    private fun cardPaymentArabic(b: String): ParsedSms {
        val (amt, _) = amountAr(b)
        return ParsedSms(
            type = TxType.CREDIT_CARD_PAYMENT,
            direction = Direction.INTERNAL,
            amountCents = amt ?: ANY_SAR.cents(b),
            accountOrCard = CARD.digits(b),
            dateTime = dateOf(b),
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    private fun installmentPlan(b: String) = ParsedSms(
        type = TxType.INSTALLMENT_PLAN,
        direction = Direction.INTERNAL, // the purchase itself was already counted
        amountCents = amountAr(b).first ?: ANY_SAR.cents(b)
            ?: Regex("""([\d,]+\.\d{2})""").cents(b),
        dateTime = dateOf(b),
        raw = b,
    )

    private fun cashAdvance(b: String): ParsedSms {
        val (amt, cur) = amountEn(b)
        return ParsedSms(
            type = TxType.CASH_ADVANCE,
            direction = Direction.INTERNAL, // debt up + cash up: not income
            amountCents = amt,
            currency = cur,
            feeCents = FEE.cents(b),
            accountOrCard = CARD.digits(b),
            dateTime = dateOf(b),
            balanceAfterCents = BALANCE.cents(b),
            raw = b,
        )
    }

    private fun cardToAccountDeposit(b: String) = ParsedSms(
        type = TxType.CARD_TO_ACCOUNT_DEPOSIT,
        direction = Direction.INTERNAL,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        accountOrCard = CARD.digits(b),
        dateTime = dateOf(b),
        raw = b,
    )

    private fun depositAtm(b: String) = generic(b, TxType.DEPOSIT, Direction.MONEY_IN)

    private fun billPayment(b: String) = generic(
        b, TxType.BILL_PAYMENT, Direction.MONEY_OUT,
        counterparty = lineAfter(b, "Biller")?.let { "Biller $it" },
    )

    private fun ipsIncoming(b: String) = ParsedSms(
        type = TxType.TRANSFER_IN,
        direction = Direction.MONEY_IN,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        accountOrCard = CARD.digits(b),
        counterparty = lineAfter(b, "From:"),
        dateTime = dateOf(b),
        raw = b,
    )

    /** NBD loan installment: internal (the SNB Bill Payment side is the expense);
     *  the loan's remaining debt goes into balanceAfterCents. */
    private fun loanInstallment(b: String) = ParsedSms(
        type = TxType.LOAN_PAYMENT,
        direction = Direction.INTERNAL,
        amountCents = PAID.cents(b),
        counterparty = lineAfter(b, "Finance Type"),
        accountOrCard = lineAfter(b, "Account number"),
        dateTime = dateNbd(b),
        balanceAfterCents = OUTSTANDING.cents(b),
        raw = b,
    )

    private fun transferInInternal(b: String) = ParsedSms(
        type = TxType.TRANSFER_IN,
        direction = Direction.MONEY_IN,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        accountOrCard = CARD.digits(b),
        counterparty = Regex("""Remitter\s+(.+?)\s+From\b""").find(b)?.groupValues?.get(1)?.trim(),
        dateTime = dateOf(b),
        raw = b,
    )

    private fun transferOutInternal(b: String) = ParsedSms(
        type = TxType.TRANSFER_OUT,
        direction = Direction.MONEY_OUT,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        accountOrCard = CARD.digits(b),
        counterparty = Regex("""Beneficiary\s+(.+?)\s+To\b""").find(b)?.groupValues?.get(1)?.trim(),
        dateTime = dateOf(b),
        raw = b,
    )

    private fun transferInternational(b: String) = ParsedSms(
        type = TxType.TRANSFER_OUT,
        direction = Direction.MONEY_OUT,
        amountCents = AMOUNT.find(b)?.groupValues?.get(2)?.toCentsOrNull(),
        feeCents = FEE.cents(b),
        counterparty = lineAfter(b, "Beneficiary"),
        dateTime = dateOf(b),
        raw = b,
    )

    // ---------- small helpers ----------

    /** "28.75" -> 2875 cents, using BigDecimal so no floating-point rounding. */
    private fun toCents(s: String): Long =
        BigDecimal(s.replace(",", "")).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()

    private fun String.toCentsOrNull(): Long? = runCatching { toCents(this) }.getOrNull()

    private fun Regex.cents(b: String): Long? = find(b)?.groupValues?.get(1)?.toCentsOrNull()

    private fun Regex.digits(b: String): String? = find(b)?.groupValues?.get(1)

    /** A captured token counts as a currency only if it is 3 UPPERCASE letters
     *  ("SAR", "JPY") — this rejects ordinary words like "Tot" or "for". */
    private fun cur(s: String?): String? =
        s?.takeIf { it.length == 3 && it.all { c -> c.isUpperCase() } }

    /** English amount + its currency (defaults to SAR when the bank omits it). */
    private fun amountEn(b: String): Pair<Long?, String> {
        val m = AMOUNT.find(b) ?: return null to "SAR"
        val currency = cur(m.groupValues[1]) ?: cur(m.groupValues[3]) ?: "SAR"
        return m.groupValues[2].toCentsOrNull() to currency
    }

    private fun amountAr(b: String): Pair<Long?, String> {
        val m = AMOUNT_AR.find(b) ?: return null to "SAR"
        return m.groupValues[2].toCentsOrNull() to
            (cur(m.groupValues[1]) ?: cur(m.groupValues[3]) ?: "SAR")
    }

    // runCatching: a garbled date (month 99 etc.) must never crash the sync —
    // the message keeps its SMS arrival time instead.
    private fun dateOf(b: String): LocalDateTime? = DATE.find(b)?.let {
        runCatching {
            LocalDateTime.parse("${it.groupValues[1]} ${it.groupValues[2]}", DATE_FMT)
        }.getOrNull()
    }

    /** NBD's "Date : 30-07-2026" (+ optional "Time : 02:09:56"). */
    private fun dateNbd(b: String): LocalDateTime? = DATE_NBD.find(b)?.let { d ->
        runCatching {
            val t = TIME_NBD.find(b)
            LocalDateTime.of(
                d.groupValues[3].toInt(), d.groupValues[2].toInt(), d.groupValues[1].toInt(),
                t?.groupValues?.get(1)?.toInt() ?: 0, t?.groupValues?.get(2)?.toInt() ?: 0,
            )
        }.getOrNull()
    }

    /**
     * Finds a line like "At COASTLIN" and returns "COASTLIN".
     * The check on the character after the prefix makes "At" match "At X" but
     * not "Authorized by X"; prefixes ending in ':' (like "From:") skip that
     * check because the bank writes "From:NAME" with no space.
     */
    private fun lineAfter(b: String, prefix: String): String? =
        b.lines().map { it.trim() }
            .firstOrNull {
                it.startsWith(prefix) &&
                    (!prefix.last().isLetterOrDigit() ||
                        it.length == prefix.length ||
                        !it[prefix.length].isLetterOrDigit())
            }
            ?.removePrefix(prefix)?.trim(' ', ':')?.ifEmpty { null }
}
