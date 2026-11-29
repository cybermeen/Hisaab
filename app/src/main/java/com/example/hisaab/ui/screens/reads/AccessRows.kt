package com.example.hisaab.ui.screens.reads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.SmallButton
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.Ink

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun Context.openAppInfo() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

private fun Context.openNotificationAccess() = startActivity(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** Bank SMS permission: one row with an Allow button. If Android blocks it, the few steps to unblock it appear. */
@Composable
fun SmsAccessRow(granted: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        onChanged()
        val activity = context.findActivity()
        // Denied without Android offering a retry: either "don't ask again" or the sideload "restricted setting".
        blocked = !result.values.all { it } && activity != null &&
            CaptureMonitor.SMS_PERMISSIONS.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
    }
    ListRow(
        Icons.Outlined.Sms,
        "Bank SMS",
        subtitle = if (granted) "Allowed" else "Only bank alerts are read",
        trailing = { AccessButton(granted, "bank SMS") { if (granted) context.openAppInfo() else launcher.launch(CaptureMonitor.SMS_PERMISSIONS) } },
    )
    if (blocked && !granted) BlockedHelp("Tap ⋮, Allow restricted settings, then Permissions, SMS, Allow.")
}

/** Notification access, which Android only grants from its own settings. */
@Composable
fun NotificationAccessRow(granted: Boolean) {
    val context = LocalContext.current
    var tried by rememberSaveable { mutableStateOf(false) }
    ListRow(
        Icons.Outlined.Notifications,
        "Wallet alerts",
        subtitle = if (granted) "Allowed" else "Turn on Hisaab in the list",
        trailing = { AccessButton(granted, "wallet alerts") { tried = true; context.openNotificationAccess() } },
    )
    if (tried && !granted) BlockedHelp("Switch greyed out? Tap ⋮, Allow restricted settings, then try again.")
}

@Composable
private fun AccessButton(granted: Boolean, what: String, onClick: () -> Unit) {
    if (granted) {
        com.example.hisaab.ui.components.RoundButton(Icons.Outlined.CheckCircle, "$what allowed. Change in Android settings", onClick, tint = GreenText)
    } else {
        SmallButton("Allow", onClick, Modifier.semantics { contentDescription = "Allow $what" })
    }
}

/** Apps installed from outside the Play Store need one more step in the app's own settings page. */
@Composable
private fun BlockedHelp(steps: String) {
    val context = LocalContext.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(steps, style = MaterialTheme.typography.bodyMedium, color = Ink)
        SecondaryButton("Open app info", onClick = { context.openAppInfo() })
    }
}
