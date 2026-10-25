package com.example.hisaab.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.seed.DevTools
import kotlinx.coroutines.launch

/**
 * Debug builds only. Drives capture from adb without a SIM:
 *   am broadcast -n com.example.hisaab/.debug.DebugCaptureReceiver -a com.example.hisaab.DEBUG_SMS --es sender HBL --es body "..."
 *   ... -a com.example.hisaab.DEBUG_NOTIFY --es body "You paid Rs. 320 to Bykea"   (needs DEBUG_TEST_SOURCES first)
 *   am broadcast -n com.example.hisaab/.debug.DebugCaptureReceiver -a com.example.hisaab.DEBUG_TEST_SOURCES [--es sender +92300...]
 */
class DebugCaptureReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HisaabApplication
        val pending = goAsync()
        app.applicationScope.launch {
            try {
                when (intent.action) {
                    ACTION_SMS -> {
                        val result = app.captureEngine.onSms(intent.getStringExtra("sender"), intent.getStringExtra("body").orEmpty(), System.currentTimeMillis())
                        android.util.Log.i(TAG, "sms -> $result")
                    }
                    ACTION_DEMO -> com.example.hisaab.data.seed.DemoData.seedIfEmpty(app.database)
                    ACTION_NOTIFY -> postWalletAlert(context, intent.getStringExtra("body").orEmpty())
                    ACTION_TEST_SOURCES -> DevTools.addTestSources(app, intent.getStringExtra("sender"))
                }
            } catch (e: Throwable) {
                android.util.Log.e(TAG, "debug action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    /** Posts a real notification from this app; the notification listener sees it like any wallet alert. */
    private fun postWalletAlert(context: Context, body: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Test wallet alerts", NotificationManager.IMPORTANCE_DEFAULT))
        val builder = if (android.os.Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL) else Notification.Builder(context)
        android.util.Log.i(TAG, "posting wallet alert")
        manager.notify(System.currentTimeMillis().toInt(), builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Test wallet").setContentText(body).build())
    }

    private companion object {
        const val ACTION_DEMO = "com.example.hisaab.DEBUG_DEMO"
        const val CHANNEL = "debug_wallet"
        const val ACTION_NOTIFY = "com.example.hisaab.DEBUG_NOTIFY"
        const val TAG = "HisaabDebug"
        const val ACTION_SMS = "com.example.hisaab.DEBUG_SMS"
        const val ACTION_TEST_SOURCES = "com.example.hisaab.DEBUG_TEST_SOURCES"
    }
}
