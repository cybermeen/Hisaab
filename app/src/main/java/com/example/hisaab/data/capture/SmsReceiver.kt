package com.example.hisaab.data.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.hisaab.HisaabApplication
import kotlinx.coroutines.launch

/**
 * Woken by Android for every incoming SMS, even when the app is not running, so capture recovers on its
 * own after the system stops the app (NFR5). Messages from senders the user did not pick are dropped unread.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val app = context.applicationContext as HisaabApplication
        val pending = goAsync()

        // A long message arrives as several parts from the same sender: join them before parsing.
        // The network timestamp identifies the message; the inbox stores the same value as DATE_SENT, so a later
        // catch-up recognises it instead of saving it a second time (NFR4).
        val receivedAt = System.currentTimeMillis()
        val messages = parts.groupBy { it.originatingAddress }
            .map { (address, pieces) -> Triple(address, pieces.joinToString("") { it.messageBody ?: "" }, pieces.first().timestampMillis) }

        app.applicationScope.launch {
            try {
                messages.forEach { (address, body, sentAt) -> app.captureEngine.onSms(address, body, receivedAt, sentAt = sentAt) }
            } finally {
                pending.finish()
            }
        }
    }
}
