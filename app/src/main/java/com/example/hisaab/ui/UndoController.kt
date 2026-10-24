package com.example.hisaab.ui

import com.example.hisaab.data.repo.TransactionRepository
import com.example.hisaab.data.repo.UndoToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ToastState(val message: String, val undoable: Boolean = false, val secondsLeft: Int = 0)

/**
 * The confirmation toast shared by every screen. Every state-changing action (confirm, merge, reject,
 * delete, rule creation) can be taken back for ten seconds (IR4).
 */
class UndoController(
    private val scope: CoroutineScope,
    private val repository: TransactionRepository,
) {
    private val _toast = MutableStateFlow<ToastState?>(null)
    val toast: StateFlow<ToastState?> = _toast.asStateFlow()

    private var job: Job? = null
    private var token: UndoToken? = null

    /** Shows [message]. With a [token] the toast offers Undo for [UNDO_SECONDS] seconds. */
    fun show(message: String, token: UndoToken? = null) {
        job?.cancel()
        this.token = token
        job = scope.launch {
            if (token == null) {
                _toast.value = ToastState(message)
                delay(SIMPLE_MILLIS)
            } else {
                for (left in UNDO_SECONDS downTo 1) {
                    _toast.value = ToastState(message, undoable = true, secondsLeft = left)
                    delay(1_000)
                }
            }
            _toast.value = null
            this@UndoController.token = null
        }
    }

    fun undo() {
        val pending = token ?: return
        job?.cancel()
        token = null
        scope.launch {
            repository.undo(pending)
            show("Action undone")
        }
    }

    fun dismiss() {
        job?.cancel()
        token = null
        _toast.value = null
    }

    private companion object {
        const val UNDO_SECONDS = 10
        const val SIMPLE_MILLIS = 3_000L
    }
}
