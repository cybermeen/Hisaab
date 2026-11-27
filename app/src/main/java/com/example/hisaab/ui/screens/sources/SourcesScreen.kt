package com.example.hisaab.ui.screens.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.Teal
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

/** Settings > Banks and wallets. */
@Composable
fun SourcesScreen(onBack: () -> Unit, vm: SourcesViewModel = appViewModel { _, app -> SourcesViewModel(app) }) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readNew by vm.readNewSenders.collectAsStateWithLifecycle()
    ScreenColumn(topBar = { HisaabTopBar("Banks and wallets", onBack) }) {
        Text(
            "Hisaab finds bank SMS on its own. Switch off anything you do not want read. Records already added stay.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        SourceSwitches(sources, readNew, vm::setEnabled, vm::setReadNewSenders)
        Spacer(Modifier.height(24.dp))
    }
}

/** Every bank and wallet with its own switch, new bank senders, and cash. Shared by set-up and Settings. */
@Composable
fun SourceSwitches(
    sources: List<SourceEntity>,
    readNewSenders: Boolean,
    onEnabled: (SourceEntity, Boolean) -> Unit,
    onReadNewSenders: (Boolean) -> Unit,
) {
    val digital = sources.filter { it.type != SourceType.CASH }.sortedWith(compareBy<SourceEntity> { it.type }.thenBy { it.displayName.lowercase() })
    Card {
        digital.forEach { source ->
            val bank = source.type == SourceType.BANK
            val found = source.id.startsWith(SourceCatalog.SMS_PREFIX)
            SourceSwitchRow(
                icon = if (bank) Icons.Outlined.Sms else Icons.Outlined.Notifications,
                title = source.displayName,
                description = when {
                    found -> "Bank SMS · found on your phone"
                    bank -> "Bank SMS"
                    else -> "Wallet notifications"
                },
            ) { HisaabSwitch(source.enabled, { onEnabled(source, it) }, "Read ${source.displayName}") }
            HorizontalDivider(color = PanelBlue)
        }
        SourceSwitchRow(Icons.Outlined.Search, "Read new bank senders", "A bank not listed here is added when it first sends an alert.") {
            HisaabSwitch(readNewSenders, onReadNewSenders, "Read new bank senders")
        }
        HorizontalDivider(color = PanelBlue)
        SourceSwitchRow(Icons.Outlined.Lock, "Cash", "Always on. You add it yourself.") {
            Icon(Icons.Outlined.Lock, "Cash is always on", tint = Teal, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SourceSwitchRow(icon: ImageVector, title: String, description: String, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = InkNavy, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        trailing()
    }
}
