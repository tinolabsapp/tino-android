package app.tinolabs.tino.parser

/**
 * Privacy obfuscation for voluntary format reports: every digit (Western
 * 0-9 AND Arabic-Indic ٠-٩) becomes '#'. Shapes survive ("1,234.56 SAR" ->
 * "#,###.## SAR") so parsing rules can still be written, but amounts,
 * account numbers, dates and phone numbers are destroyed.
 */
object Obfuscator {
    fun obfuscate(text: String): String =
        buildString(text.length) {
            for (ch in text) append(if (ch.isDigit()) '#' else ch)
        }
}
