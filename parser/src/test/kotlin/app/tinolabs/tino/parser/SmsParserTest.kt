package app.tinolabs.tino.parser

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * One test per real (anonymized) SNB-AlAhli sample from SMS_SAMPLES.md.
 * If the bank ever changes a format, the fix is: add the new message here as a
 * failing test, adjust the rule in SmsParser until everything passes again.
 */
class SmsParserTest {

    // ---------- Arabic credit-card purchases ----------

    private val arInternet = """
        شراء إنترنت
        مبلغ 269.99 SAR
        بطاقة ائتمانية ***6518
        من Amazon SA
        التاريخ 03/08/26 08:50
        الصرف المتبقي 12092.84 SAR
    """.trimIndent()

    @Test fun `arabic internet purchase`() {
        val p = SmsParser.parse(arInternet)
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(26999L, p.amountCents)
        assertEquals("6518", p.accountOrCard)
        assertEquals("Amazon SA", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 3, 8, 50), p.dateTime)
        assertEquals(1209284L, p.balanceAfterCents)
    }

    private val arPos = """
        شراء-POS
        بـ48.00 SAR
        من TAMIMI GL
        إئتمانية **6518 (Samsung Pay)
        في 10/08/26 12:05
        الصرف المتبقي 11986.07 SAR
    """.trimIndent()

    @Test fun `arabic POS purchase (Samsung Pay)`() {
        val p = SmsParser.parse(arPos)
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals(4800L, p.amountCents)
        assertEquals("6518", p.accountOrCard)
        assertEquals("TAMIMI GL", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 10, 12, 5), p.dateTime)
        assertEquals(1198607L, p.balanceAfterCents)
    }

    // ---------- English credit-card purchases ----------

    private val enOnline = """
        Online Purchase
        Amount 28.75 SAR
        Credit Card ***4515
        Authorized by Mobily
        on 03/08/26 at 18:22
        Remaining limit 9291.37 SAR
    """.trimIndent()

    @Test fun `english online purchase`() {
        val p = SmsParser.parse(enOnline)
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(2875L, p.amountCents)
        assertEquals("4515", p.accountOrCard)
        assertEquals("Mobily", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 3, 18, 22), p.dateTime)
        assertEquals(929137L, p.balanceAfterCents)
    }

    private val enPos = """
        POS Purchase
        Amount 12.00 SAR
        At COASTLIN
        By Credit Card **4515 (Samsung Pay)
        On 12/08/26 19:10
        Remaining limit 8324.28 SAR
    """.trimIndent()

    @Test fun `english POS purchase (Samsung Pay)`() {
        val p = SmsParser.parse(enPos)
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals(1200L, p.amountCents)
        assertEquals("4515", p.accountOrCard)
        assertEquals("COASTLIN", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 12, 19, 10), p.dateTime)
        assertEquals(832428L, p.balanceAfterCents)
    }

    // ---------- card payment = INTERNAL (not an expense: avoids double counting) ----------

    private val cardPayment = """
        Credit Card payment
        From account *1000
        To card **4515
        Amount 314.75 SAR
        On 11/08/26 18:29
        Remaining limit 8409.06 SAR
    """.trimIndent()

    @Test fun `credit card payment is internal`() {
        val p = SmsParser.parse(cardPayment)
        assertEquals(TxType.CREDIT_CARD_PAYMENT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(31475L, p.amountCents)
        assertEquals("4515", p.accountOrCard)
        assertEquals(LocalDateTime.of(2026, 8, 11, 18, 29), p.dateTime)
        assertEquals(840906L, p.balanceAfterCents)
    }

    // ---------- mada debit purchase (no balance in the message) ----------

    private val madaPos = """
        POS Purchase
        Amount 196.37 SAR
        At S146 Tami
        Mada-Atheer *2325
        on 08/08/26 at 19:49
    """.trimIndent()

    @Test fun `mada debit purchase without balance`() {
        val p = SmsParser.parse(madaPos)
        assertEquals(TxType.DEBIT_CARD_PURCHASE, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(19637L, p.amountCents)
        assertEquals("2325", p.accountOrCard)
        assertEquals("S146 Tami", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 8, 19, 49), p.dateTime)
        assertEquals(null, p.balanceAfterCents)
    }

    // ---------- payroll ----------

    private val payroll = """
        Payroll deposit
        of 155 SAR
        Account *1000
        on 23/07/26 - 09:33
    """.trimIndent()

    @Test fun `payroll deposit`() {
        val p = SmsParser.parse(payroll)
        assertEquals(TxType.PAYROLL, p.type)
        assertEquals(Direction.MONEY_IN, p.direction)
        assertEquals(15500L, p.amountCents)
        assertEquals("1000", p.accountOrCard)
        assertEquals(LocalDateTime.of(2026, 7, 23, 9, 33), p.dateTime)
    }

    // ---------- ATM ----------

    private val atm = """
        ATM Withdrawal
        Amount SAR 50
        Mada card *2325
        In NCRWRG3002106758 JEDDAH SA
        On 01/08/26 17:17
    """.trimIndent()

    @Test fun `atm withdrawal`() {
        val p = SmsParser.parse(atm)
        assertEquals(TxType.ATM_WITHDRAWAL, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(5000L, p.amountCents)
        assertEquals("2325", p.accountOrCard)
        assertEquals("NCRWRG3002106758 JEDDAH SA", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 1, 17, 17), p.dateTime)
    }

    // ---------- transfers ----------

    private val depositFromCard = """
        Deposit from credit card
        Amount 270 SAR
        Account *1000
        on 29/07/26 at 12:17
    """.trimIndent()

    @Test fun `deposit from credit card is internal`() {
        val p = SmsParser.parse(depositFromCard)
        assertEquals(TxType.CARD_TO_ACCOUNT_DEPOSIT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(27000L, p.amountCents)
        assertEquals(LocalDateTime.of(2026, 7, 29, 12, 17), p.dateTime)
    }

    private val ipsIn = """
        Incoming IPS local transfer
        To:*1000
        Amount:60 SAR
        From:FRANCISCO JESUS PLATERO MORENO
        By:SAUDI AWWAL BANK
        On:23/07/26 08:09
    """.trimIndent()

    @Test fun `incoming IPS transfer`() {
        val p = SmsParser.parse(ipsIn)
        assertEquals(TxType.TRANSFER_IN, p.type)
        assertEquals(Direction.MONEY_IN, p.direction)
        assertEquals(6000L, p.amountCents)
        assertEquals("FRANCISCO JESUS PLATERO MORENO", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 7, 23, 8, 9), p.dateTime)
    }

    @Test fun `outgoing internal transfer (single line)`() {
        val p = SmsParser.parse(
            "Debit Transfer Internal Amount 8.9 SAR Beneficiary GLEN GARCIA To *3409 On 30/07/26 11:12"
        )
        assertEquals(TxType.TRANSFER_OUT, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(890L, p.amountCents)
        assertEquals("GLEN GARCIA", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 7, 30, 11, 12), p.dateTime)
    }

    @Test fun `incoming internal transfer (single line)`() {
        val p = SmsParser.parse(
            "Credit Transfer Internal Amount 80 SAR Remitter CHRISTIAN VASCO From *0203 on 06/08/26 03:17"
        )
        assertEquals(TxType.TRANSFER_IN, p.type)
        assertEquals(Direction.MONEY_IN, p.direction)
        assertEquals(8000L, p.amountCents)
        assertEquals("CHRISTIAN VASCO", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 8, 6, 3, 17), p.dateTime)
    }

    private val international = """
        Debit Transfer International
        Country Mexico
        Remitter JOSE MANUEL TABOADA VASQUEZ
        From 953*000
        Beneficiary Jose Manuel Taboada Vasquez
        To *2060
        Amount 30 SAR
        Fee 50.00
        Bank BANCO NACIONAL DE MEXICO S.A.
        Date 23/07/26 09:39
        Due 23/07/26
    """.trimIndent()

    @Test fun `international transfer carries separate fee`() {
        val p = SmsParser.parse(international)
        assertEquals(TxType.TRANSFER_OUT, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(3000L, p.amountCents)
        assertEquals(5000L, p.feeCents)
        assertEquals("Jose Manuel Taboada Vasquez", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 7, 23, 9, 39), p.dateTime)
    }

    // ---------- balance variants from Sample 3 (small remaining limits) ----------

    @Test fun `remaining limit parses for small values too`() {
        val cases = mapOf(
            "122.00" to 12200L, "11.07" to 1107L,
            "91.37" to 9137L, "24.28" to 2428L, "84.06" to 8406L,
        )
        for ((text, cents) in cases) {
            val body = enOnline.replace("9291.37", text)
            assertEquals(cents, SmsParser.parse(body).balanceAfterCents, "balance $text")
        }
    }

    // ---------- poison-message protection (found by external review) ----------

    @Test fun `date-like reference numbers are not mistaken for dates`() {
        // "12/34/56 78:90" looks like a date to a naive pattern but has no
        // label word (on/Date/التاريخ) before it — must be ignored, not crash.
        val p = SmsParser.parse(
            "Payroll deposit\nof 155 SAR\nRef 12/34/56 78:90\nAccount *1000",
            smsTimestamp = LocalDateTime.of(2026, 8, 13, 10, 0),
        )
        assertEquals(TxType.PAYROLL, p.type)
        assertEquals(15500L, p.amountCents)
        assertEquals(LocalDateTime.of(2026, 8, 13, 10, 0), p.dateTime) // fallback used
    }

    @Test fun `garbled labeled date must not crash - falls back to sms time`() {
        val p = SmsParser.parse(
            "Payroll deposit\nof 155 SAR\nAccount *1000\non 99/99/26 - 99:99",
            smsTimestamp = LocalDateTime.of(2026, 8, 13, 10, 0),
        )
        assertEquals(TxType.PAYROLL, p.type)
        assertEquals(LocalDateTime.of(2026, 8, 13, 10, 0), p.dateTime)
    }

    // ---------- v2 samples (SMS_SAMPLES_V2.md) ----------

    @Test fun `foreign currency purchase keeps its real currency`() {
        val p = SmsParser.parse(
            "Online Purchase\nAmount 2980 JPY\nFX Fee 1.62 SAR\nConv. rate 0.02\n" +
                "Credit Card ***4515\nAuthorized by SUEOKA SHIHOMI\non 01/08/26 01:23\n" +
                "Remaining limit 9329.32 SAR"
        )
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals("JPY", p.currency)          // the v1 bug: this was silently SAR
        assertEquals(298000L, p.amountCents)     // 2980 JPY
        assertEquals(162L, p.feeCents)           // FX fee, in SAR
        assertEquals(0.02, p.convRate)
        assertEquals("4515", p.accountOrCard)
        assertEquals("SUEOKA SHIHOMI", p.counterparty)
        assertEquals(932932L, p.balanceAfterCents)
    }

    @Test fun `sar purchases still default to SAR`() {
        assertEquals("SAR", SmsParser.parse(madaPos).currency)
        assertEquals("SAR", SmsParser.parse(enOnline).currency)
    }

    @Test fun `atm cash deposit is income`() {
        val p = SmsParser.parse("Deposit ATM\nAmount 500 SAR\nAccount 953*000\nOn 10/08/26 at 19:45")
        assertEquals(TxType.DEPOSIT, p.type)
        assertEquals(Direction.MONEY_IN, p.direction)
        assertEquals(50000L, p.amountCents)
        assertEquals(LocalDateTime.of(2026, 8, 10, 19, 45), p.dateTime)
    }

    @Test fun `nbd loan installment is internal with outstanding balance`() {
        val p = SmsParser.parse(
            "Debit transfer loan installment \nFinance Type : Vehicle Ijarah\n" +
                "Paid Amount : 2818.06\nTotal Outstanding Amount : 237887.86\n" +
                "Account number: XX0001\nDate : 30-07-2026\nTime : 02:09:56"
        )
        assertEquals(TxType.LOAN_PAYMENT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)   // SNB Bill Payment side counts the expense
        assertEquals(281806L, p.amountCents)
        assertEquals(23788786L, p.balanceAfterCents)    // remaining debt
        assertEquals("Vehicle Ijarah", p.counterparty)
        assertEquals("XX0001", p.accountOrCard)
        assertEquals(LocalDateTime.of(2026, 7, 30, 2, 9), p.dateTime)
    }

    @Test fun `otp messages are detected for exclusion`() {
        assertEquals(true, SmsParser.isOtp(
            "OTP 5915 for Own Credit Card Payment with Amount 314.75SAR Dont share OTP with others"))
        assertEquals(false, SmsParser.isOtp(enOnline))
        assertEquals(false, SmsParser.isOtp(payroll))
    }

    @Test fun `bill payment is an expense`() {
        val p = SmsParser.parse(
            "Bill Payment\nAmount 2818.06 SAR\nFrom 953*000\nBiller 125\n" +
                "Bill 0196076471301\nDate 23/07/26 09:37"
        )
        assertEquals(TxType.BILL_PAYMENT, p.type)
        assertEquals(Direction.MONEY_OUT, p.direction)
        assertEquals(281806L, p.amountCents)
        assertEquals("Biller 125", p.counterparty)
        assertEquals(LocalDateTime.of(2026, 7, 23, 9, 37), p.dateTime)
    }

    @Test fun `lak card purchase parses as debit purchase`() {
        val p = SmsParser.parse(
            "POS Purchase Samsung Pay\nAmount 43 SAR\nAt COSTA COF\nLAK *7124\non 24/07/26 at 18:54")
        assertEquals(TxType.DEBIT_CARD_PURCHASE, p.type)
        assertEquals(4300L, p.amountCents)
        assertEquals("COSTA COF", p.counterparty)
        assertEquals("7124", p.accountOrCard)
    }

    @Test fun `cash advance is internal`() {
        val p = SmsParser.parse(
            "Cash Advance\nFrom card **4515\nTo account * 1000\nFee 0 SAR\n" +
                "Amount 2700.00 SAR\nOn 29/07/26 12:16\nRemaining limit 9401.27 SAR"
        )
        assertEquals(TxType.CASH_ADVANCE, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(270000L, p.amountCents)
        assertEquals(0L, p.feeCents)
        assertEquals(940127L, p.balanceAfterCents)
    }

    @Test fun `arabic card bill payment is internal (rtl-scrambled copy tolerated)`() {
        val p = SmsParser.parse(
            "سداد بطاقة ائتمانية\nمن حساب 1000\n6518**\n4872.53 SAR مبلغ\n" +
                "09:40 23/07/26 14912.00 SAR الصرف المتبقي"
        )
        assertEquals(TxType.CREDIT_CARD_PAYMENT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(487253L, p.amountCents)  // via the any-SAR fallback
    }

    @Test fun `installment conversion is informational`() {
        val p = SmsParser.parse(
            "الشرائية\n2485.00\nMAGRABI J بمبلغ\nإلى أقساط شهرية بـ قسط 124.25\nلمدة 6 أشهر")
        assertEquals(TxType.INSTALLMENT_PLAN, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(248500L, p.amountCents)
    }

    // ---------- v3 samples (from the real 339-message PDF export) ----------

    @Test fun `kaust salary incoming local transfer is income`() {
        val p = SmsParser.parse(
            "حوالة واردة محلية\nمبلغ 9375 SAR\nKING ABDULLAH UNIVERSITY OF SC من مرسل\n*9002\n" +
                "إلى 000*953\nعبر البنك السعودي البريطاني ساب\nفي 25/09/23 09:40")
        assertEquals(TxType.TRANSFER_IN, p.type)
        assertEquals(Direction.MONEY_IN, p.direction)
        assertEquals(937500L, p.amountCents)
    }

    @Test fun `credit card credited is internal`() {
        val p = SmsParser.parse(
            "Credit Card Credited\nCard *4515\nAmount 5723 SAR\non 01/25.\nremaining limit 6608.21 SAR")
        assertEquals(TxType.CREDIT_CARD_PAYMENT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(572300L, p.amountCents)
        assertEquals(660821L, p.balanceAfterCents)
    }

    @Test fun `arabic card settle tasdid is internal`() {
        val p = SmsParser.parse("بطاقة ائتمانية تسديد\nمبلغ SAR5782.26\nحساب000*953\nفي16/06/24 21:31")
        assertEquals(TxType.CREDIT_CARD_PAYMENT, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
        assertEquals(578226L, p.amountCents)
    }

    @Test fun `arabic international transfer uses yy-mm-dd date`() {
        val p = SmsParser.parse(
            "حوالة صادرة دولية\nدولة المكسيك\nJOSE MANUEL TABOADA VASQUEZ مرسل\nمن 000*953\n" +
                "Jose Manuel Taboada Vasquez مستفيد\n2060*إلى\nمبلغ 2050 SAR\nرسوم 50.00\n" +
                ".BANCO NACIONAL DE MEXICO S.A بنك\nفي 24/05/23 10:36\nاستحقاق 24/05/23")
        assertEquals(TxType.TRANSFER_OUT, p.type)
        assertEquals(205000L, p.amountCents)
        assertEquals(5000L, p.feeCents)
        assertEquals(LocalDateTime.of(2024, 5, 23, 10, 36), p.dateTime) // NOT 2023-05-24
    }

    @Test fun `refund and reversal are money in`() {
        val r = SmsParser.parse(
            "Refund\nAmount 293.18 SAR\nFrom Credit Card **4515\non 31/01/24 at 04:49\nRemaining limit 4199.95 SAR")
        assertEquals(TxType.REFUND, r.type)
        assertEquals(Direction.MONEY_IN, r.direction)
        assertEquals(29318L, r.amountCents)
        val rev = SmsParser.parse(
            "حوالة عكسية\nبطاقة ائتمانية **6518\nمبلغ SAR 43.00\nEDS TACOS لدى\nفي 20:44 10/11/25\nالرصيد المتبقي SAR 14040.21")
        assertEquals(TxType.REFUND, rev.type)
        assertEquals(4300L, rev.amountCents)
        assertEquals(1404021L, rev.balanceAfterCents)
    }

    @Test fun `moi payment and fee deduction are expenses`() {
        val moi = SmsParser.parse(
            "MOI Payments\nFrom 953*000\nAmount 113 SAR\nProvider Traffic Violations\n" +
                "Service Query Traffic Violations by the violator ID\nBill number 2492193152\nDate 23/06/26 07:40")
        assertEquals(TxType.BILL_PAYMENT, moi.type)
        assertEquals(11300L, moi.amountCents)
        assertEquals("Traffic Violations", moi.counterparty)
        val fee = SmsParser.parse("خصم رسوم\nرسوم حوالة محلية صادرة\nمن 000*953\nمبلغ 93.49 SAR\nفي 07/07/24 13:13")
        assertEquals(TxType.BILL_PAYMENT, fee.type)
        assertEquals(Direction.MONEY_OUT, fee.direction)
        assertEquals(9349L, fee.amountCents)
    }

    @Test fun `arabic atm deposit is income and cash from card is internal`() {
        val dep = SmsParser.parse("ايداع صراف آلي\nمبلغ 1000 SAR\nحساب 000*953\nفي 06/07/24 20:29")
        assertEquals(TxType.DEPOSIT, dep.type)
        assertEquals(Direction.MONEY_IN, dep.direction)
        assertEquals(100000L, dep.amountCents)
        val adv = SmsParser.parse(
            "سحب من بطاقة ائتمانية\nمن بطاقة 5826**\nالى حساب 1000*\nرسوم SAR 0\nمبلغ SAR 43.53\n" +
                "في 22:50 27/01/26\nالصرف المتبقي SAR 0.00")
        assertEquals(TxType.CASH_ADVANCE, adv.type)
        assertEquals(Direction.INTERNAL, adv.direction)
    }

    @Test fun `pos international purchase keeps foreign currency`() {
        val p = SmsParser.parse(
            "PoS International Purchase (Mada Pay)\nAmount 104.00 AED\nCredit Card ***4515\n" +
                "Authorized by EMIRATES\nIn ARE\non 12/04/24 18:23\nRemaining limit 4042.47 SAR")
        assertEquals(TxType.CREDIT_CARD_PURCHASE, p.type)
        assertEquals("AED", p.currency)
        assertEquals(10400L, p.amountCents)
        assertEquals(404247L, p.balanceAfterCents)
        assertEquals("EMIRATES", p.counterparty)
    }

    @Test fun `informational notices are ignored`() {
        val infos = listOf(
            "Your SNB card ending 6518 has been successfully added to Samsung Wallet.",
            "You have logged in to SNB Mobile using a new device",
            "SNB Beneficiary has been added   B. Name GLEN ISAAC MACIEL GARCIA",
            "You have utilized 90% of your Credit Card **4515 limit",
            "Insufficient funds\nTransaction POS Purchase\nAmount 549.00 SAR\nAccount 1000*\nDate 08/22 21:29",
            "عملية مرفوضة\nمبلغ 43.65\nبطاقة ائتمانية **5826\nبسبب الرصيد غير كافي\nالصرف المتبقي 5.36",
        )
        infos.forEach { assertEquals(TxType.IGNORED, SmsParser.parse(it).type, it.take(30)) }
    }

    @Test fun `english installment conversion is informational`() {
        val p = SmsParser.parse(
            "Your transaction amount 1176.52 from BKG*BOOKI has been converted to monthly " +
                "installments and your monthly installment amount is 58.83 over 3 months")
        assertEquals(TxType.INSTALLMENT_PLAN, p.type)
        assertEquals(Direction.INTERNAL, p.direction)
    }

    @Test fun `headerless account fee is an expense`() {
        val p = SmsParser.parse("Amount 1.15 SAR\nAccount *1000\non 01/06/26 at 06:20")
        assertEquals(TxType.BILL_PAYMENT, p.type)
        assertEquals(115L, p.amountCents)
    }

    // ---------- report obfuscation: no digit may ever survive ----------

    @Test fun `obfuscator destroys every digit including arabic-indic`() {
        val samples = listOf(
            enOnline, arInternet, payroll, international,
            "رمز التفعيل ٣١٩٠ للحساب ١٢٣٤",
            "Card *4515 IBAN SA0380000000608010167519 on 03/08/26 at 18:22",
        )
        samples.forEach { s ->
            val o = Obfuscator.obfuscate(s)
            assertEquals(false, o.any { it.isDigit() }, "digit survived in: $o")
        }
        assertEquals("#,###.## SAR", Obfuscator.obfuscate("1,234.56 SAR"))
    }

    // ---------- everything else must land in the visible 'unrecognized' bucket ----------

    @Test fun `unknown messages are never guessed`() {
        val otp = "Your OTP code is 123456. Do not share it with anyone."
        val p = SmsParser.parse(otp, smsTimestamp = LocalDateTime.of(2026, 8, 13, 10, 0))
        assertEquals(TxType.UNRECOGNIZED, p.type)
        assertEquals(Direction.UNKNOWN, p.direction)
        assertEquals(null, p.amountCents)
        // date falls back to the SMS arrival time so it still sorts correctly
        assertEquals(LocalDateTime.of(2026, 8, 13, 10, 0), p.dateTime)
    }
}
