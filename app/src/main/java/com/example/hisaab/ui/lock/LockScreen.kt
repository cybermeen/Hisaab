package com.example.hisaab.ui.lock

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy

/** Whether the phone has any screen lock Hisaab can ask for. Without one, the lock is skipped rather than trapping the user. */
fun canLock(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS || (Build.VERSION.SDK_INT < 30 && deviceHasCredential(activity))

@Suppress("DEPRECATION")
private fun deviceHasCredential(activity: FragmentActivity): Boolean =
    (activity.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure

private fun prompt(activity: FragmentActivity, onUnlocked: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Hisaab")
        .setSubtitle("Use your fingerprint, face or screen lock")
        .apply {
            if (Build.VERSION.SDK_INT >= 30) setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") setDeviceCredentialAllowed(true)
        }
        .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}

/** Shown over everything while the app lock is on and the app has been away. Nothing behind it is composed. */
@Composable
fun LockScreen(activity: FragmentActivity, onUnlocked: () -> Unit) {
    LaunchedEffect(Unit) { prompt(activity, onUnlocked) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.example.hisaab.R.drawable.ic_logo_wallet), contentDescription = null, modifier = Modifier.size(width = 64.dp, height = 54.dp))
        Spacer(Modifier.height(12.dp))
        Text("Hisaab is locked", style = MaterialTheme.typography.titleLarge)
        Text("Your spending stays private.", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Unlock", { prompt(activity, onUnlocked) })
    }
}
