package com.example.hisaab.data.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

/** What the capture engine is doing. Always shown as an icon, a word and a colour together (IR1). */
enum class CaptureStatus { ACTIVE, NOT_SET_UP, PAUSED, DISCONNECTED }

/** What Android currently lets Hisaab read. Re-checked every time the app comes to the front. */
data class PermissionState(
    val smsGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
)

data class SourceStatus(val source: SourceEntity, val status: CaptureStatus)

data class CaptureStatusInfo(
    val overall: CaptureStatus = CaptureStatus.NOT_SET_UP,
    val sources: List<SourceStatus> = emptyList(),
    /** When capture first stopped working; null while it is working. */
    val issueSince: Long? = null,
)

class CaptureMonitor(
    private val context: Context,
    db: HisaabDatabase,
    private val settings: AppSettings,
) {
    private val _permissions = MutableStateFlow(read())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    fun refresh() {
        _permissions.value = read()
    }

    val status: Flow<CaptureStatusInfo> = combine(
        db.sourceDao().observeAll(),
        permissions,
        settings.capturePaused,
    ) { sources, permissionState, paused ->
        val digital = sources.filter { it.enabled && it.type != SourceType.CASH }
        val perSource = digital.map { SourceStatus(it, statusOf(it, permissionState, paused)) }
        val overall = when {
            digital.isEmpty() -> CaptureStatus.NOT_SET_UP
            paused -> CaptureStatus.PAUSED
            perSource.any { it.status == CaptureStatus.DISCONNECTED } -> CaptureStatus.DISCONNECTED
            else -> CaptureStatus.ACTIVE
        }
        if (overall != CaptureStatus.DISCONNECTED) settings.captureIssueSince = 0L
        else if (settings.captureIssueSince == 0L) settings.captureIssueSince = System.currentTimeMillis()
        CaptureStatusInfo(overall, perSource, settings.captureIssueSince.takeIf { it > 0 })
    }

    private fun statusOf(source: SourceEntity, permissions: PermissionState, capturePaused: Boolean): CaptureStatus = when {
        capturePaused || source.paused -> CaptureStatus.PAUSED
        source.type == SourceType.BANK && !permissions.smsGranted -> CaptureStatus.DISCONNECTED
        source.type == SourceType.WALLET && !permissions.notificationAccessGranted -> CaptureStatus.DISCONNECTED
        else -> CaptureStatus.ACTIVE
    }

    private fun read() = PermissionState(
        smsGranted = smsGranted(context),
        notificationAccessGranted = notificationAccessGranted(context),
        batteryUnrestricted = batteryUnrestricted(context),
    )

    companion object {
        val SMS_PERMISSIONS = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

        fun smsGranted(context: Context) = SMS_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

        fun notificationAccessGranted(context: Context) =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun batteryUnrestricted(context: Context): Boolean =
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }
}
