package com.example.hisaab.ui.screens.sources

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SourcesViewModel(private val app: HisaabApplication) : ViewModel() {
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val readNewSenders = app.settings.readNewSenders

    init {
        // Every built-in bank and wallet is listed, even one that has not sent anything yet.
        viewModelScope.launch(Dispatchers.IO) { app.database.sourceDao().insertMissing(SourceCatalog.defaults()) }
    }

    fun setEnabled(source: SourceEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { app.database.sourceDao().setEnabled(source.id, enabled) }
    }

    fun setReadNewSenders(on: Boolean) = app.settings.setReadNewSenders(on)
}

/** Choosing banks and wallets during set-up. Later the same switches are under Settings, "What Hisaab reads". */
@Composable
fun SourcesScreen(onBack: () -> Unit, vm: SourcesViewModel = appViewModel { _, app -> SourcesViewModel(app) }) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readNew by vm.readNewSenders.collectAsStateWithLifecycle()
    ScreenColumn(topBar = { HisaabTopBar("Banks and wallets", onBack) }) {
        SourceSwitches(sources, readNew, vm::setEnabled, vm::setReadNewSenders)
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Done", onBack)
    }
}

/** Every bank and wallet with its own switch, new bank senders, and cash. */
@Composable
fun SourceSwitches(
    sources: List<SourceEntity>,
    readNewSenders: Boolean,
    onEnabled: (SourceEntity, Boolean) -> Unit,
    onReadNewSenders: (Boolean) -> Unit,
    detail: (SourceEntity) -> String? = { null },
) {
    val digital = sources.filter { it.type != SourceType.CASH }.sortedWith(compareBy<SourceEntity> { it.type }.thenBy { it.displayName.lowercase() })
    Card {
        digital.forEach { source ->
            val bank = source.type == SourceType.BANK
            val found = source.id.startsWith(SourceCatalog.SMS_PREFIX)
            ListRow(
                if (bank) Icons.Outlined.Sms else Icons.Outlined.Notifications,
                source.displayName,
                subtitle = detail(source) ?: when {
                    found -> "SMS · found on your phone"
                    bank -> "SMS"
                    else -> "App alerts"
                },
                trailing = { HisaabSwitch(source.enabled && !source.paused, { onEnabled(source, it) }, "Read ${source.displayName}") },
            )
            RowDivider()
        }
        ListRow(Icons.Outlined.Search, "New banks", subtitle = "Add them when they first message", trailing = {
            HisaabSwitch(readNewSenders, onReadNewSenders, "Read new bank senders")
        })
        RowDivider()
        ListRow(Icons.Outlined.Payments, "Cash", subtitle = "You add it yourself", trailing = {})
    }
}
