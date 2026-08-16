package app.tinolabs.tino.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.tinolabs.tino.parser.Obfuscator
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Builds the obfuscated format report and hands it to the user's own email
 * app via ACTION_SEND. The app itself has no INTERNET permission — the user
 * reviews the draft and decides whether to send it. Every digit in bodies and
 * sender names is destroyed by [Obfuscator] before it leaves the database.
 */
object ReportExporter {

    /** Where format reports go. Documented in the privacy policy. */
    private const val REPORT_EMAIL = "tinolabs.app@gmail.com"

    fun buildAndShare(context: Context, messages: List<TransactionEntity>, appVersion: String): Intent {
        val items = JSONArray()
        messages.forEach { m ->
            items.put(
                JSONObject()
                    .put("sender", Obfuscator.obfuscate(m.sender))
                    .put("first_line", Obfuscator.obfuscate(RuleEngine.firstLineOf(m.body)))
                    .put("body", Obfuscator.obfuscate(m.body))
            )
        }
        val payload = JSONObject()
            .put("app", "Tino")
            .put("app_version", appVersion)
            .put("count", messages.size)
            .put("messages", items)
        // Plain SHA-256 checksum: detects transport corruption. (A local secret
        // cannot prove authorship — reports are human-reviewed before any rule
        // ships, which is the real integrity gate.)
        val body = payload.toString(2)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(body.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val wrapped = JSONObject().put("sha256", digest).put("report", payload).toString(2)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "tino_report.json")
        file.writeText(wrapped, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(REPORT_EMAIL))
                putExtra(Intent.EXTRA_SUBJECT, "Tino format report ($appVersion)")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            null,
        )
    }
}
