package app.tinolabs.tino.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * The live listener: Android calls this the moment any SMS arrives.
 *
 * It does NOT store the message itself. It waits three seconds for the
 * system SMS app to file the message into the inbox, then runs the normal
 * inbox sync. One source of truth (the inbox), zero duplicate risk.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        // Ignore anything not from the bank.
        val senders = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            .mapNotNull { it.displayOriginatingAddress }

        // goAsync() tells Android "I need a few more seconds in the background".
        val pending = goAsync()
        Thread {
            try {
                // The bank check reads the DB, so it happens off the main thread.
                if (senders.none { SmsSync.isBankSender(context.applicationContext, it) }) return@Thread
                Thread.sleep(3_000) // let the system finish writing the inbox
                SmsSync.sync(context.applicationContext)
            } catch (_: Exception) {
                // Never crash here: the next app open re-syncs anyway.
            } finally {
                pending.finish()
            }
        }.start()
    }
}
