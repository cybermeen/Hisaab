package com.example.hisaab.ui.components

import com.example.hisaab.data.capture.CaptureStatus

/** The wording of the reading status, so Home, Settings and "What Hisaab reads" always agree (IR1). */
fun captureStatusText(status: CaptureStatus, lastCaptureAt: Long?, now: Long = System.currentTimeMillis()): String = when (status) {
    CaptureStatus.ACTIVE -> if (lastCaptureAt != null) "Reading messages · ${relativeTime(lastCaptureAt, now)}" else "Reading messages"
    CaptureStatus.NOT_SET_UP -> "Not reading messages"
    CaptureStatus.PAUSED -> "Reading paused"
    CaptureStatus.DISCONNECTED -> "Reading stopped"
}
