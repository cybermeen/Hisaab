package com.example.hisaab.ui.components

import com.example.hisaab.data.capture.CaptureStatus

/** The wording of the capture status chip, so Home, Settings and Capture health always agree (IR1). */
fun captureStatusText(status: CaptureStatus, lastCaptureAt: Long?, now: Long = System.currentTimeMillis()): String = when (status) {
    CaptureStatus.ACTIVE ->
        if (lastCaptureAt != null) "Capturing · synced ${relativeTime(lastCaptureAt, now)}" else "Capturing · waiting for your first alert"
    CaptureStatus.NOT_SET_UP -> "Capture not set up · cash entries only"
    CaptureStatus.PAUSED -> "Capture paused"
    CaptureStatus.DISCONNECTED -> "Capture disconnected · tap to fix"
}
