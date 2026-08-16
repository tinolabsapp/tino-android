package app.tinolabs.tino.data

import app.tinolabs.tino.parser.Direction
import app.tinolabs.tino.parser.ParsedSms
import app.tinolabs.tino.parser.SmsParser
import app.tinolabs.tino.parser.TxType
import java.time.LocalDateTime

/**
 * Applies the user's taught rules to messages the built-in parser does not
 * recognize. The classifier "interface" of the app is: built-in rules ->
 * user rules -> UNRECOGNIZED. An on-device LLM, if ever needed, would be one
 * more step in this chain — nothing else has to change.
 */
object RuleEngine {

    fun firstLineOf(body: String): String = body.trim().lineSequence().first().trim()

    /** Try the user's rules on an unrecognized message body. */
    fun apply(rules: List<UserRule>, body: String, smsTime: LocalDateTime?): ParsedSms? {
        val line = firstLineOf(body)
        val rule = rules.firstOrNull { it.firstLine.equals(line, ignoreCase = true) } ?: return null
        // The generic extractor fills amount/currency/date; the user's label
        // decides type and direction. IGNORED rows disappear from every screen.
        return SmsParser.parseWithHint(
            body,
            type = TxType.UNRECOGNIZED, // type name is overridden by the rule string below
            direction = runCatching { Direction.valueOf(rule.direction) }.getOrDefault(Direction.UNKNOWN),
            smsTimestamp = smsTime,
        )
    }

    /**
     * After a new rule is saved: re-classify every stored UNRECOGNIZED row.
     * Returns how many rows the new rules matched.
     */
    fun reclassifyUnrecognized(dao: TransactionDao): Int {
        val rules = dao.userRulesNow()
        if (rules.isEmpty()) return 0
        var changed = 0
        for (row in dao.allUnrecognizedNow()) {
            val line = firstLineOf(row.body)
            val rule = rules.firstOrNull { it.firstLine.equals(line, ignoreCase = true) } ?: continue
            val hinted = SmsParser.parseWithHint(
                row.body,
                type = TxType.UNRECOGNIZED,
                direction = runCatching { Direction.valueOf(rule.direction) }.getOrDefault(Direction.UNKNOWN),
            )
            dao.update(
                row.copy(
                    type = rule.type,
                    direction = rule.direction,
                    amountCents = hinted.amountCents,
                    currency = hinted.currency,
                    feeCents = hinted.feeCents,
                    accountOrCard = hinted.accountOrCard,
                    balanceAfterCents = hinted.balanceAfterCents,
                )
            )
            changed++
        }
        return changed
    }
}
