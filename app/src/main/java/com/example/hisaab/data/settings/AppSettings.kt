package com.example.hisaab.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small user preferences. Display only: nothing here changes how data is stored. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("hisaab_settings", Context.MODE_PRIVATE)

    private val _showPaisa = MutableStateFlow(prefs.getBoolean(KEY_SHOW_PAISA, true))

    /** On by default, so "Rs 1,250.00" and "Rs 1,250.50" always look alike. */
    val showPaisa: StateFlow<Boolean> = _showPaisa.asStateFlow()

    fun setShowPaisa(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PAISA, show).apply()
        _showPaisa.value = show
    }

    private companion object {
        const val KEY_SHOW_PAISA = "show_paisa"
    }
}
