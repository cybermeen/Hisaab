package com.example.hisaab.ui.screens.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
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
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SectionTitle
import com.example.hisaab.ui.theme.InkMuted
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class PrivacyViewModel(private val app: HisaabApplication) : ViewModel() {
    val aiReader = app.settings.aiReader
    val aiAvailable get() = app.aiReaderAvailable
    val appLock = app.settings.appLockEnabled
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setAiReader(on: Boolean) = app.settings.setAiReader(on && app.aiReaderAvailable)
    fun setAppLock(on: Boolean) = app.settings.setAppLockEnabled(on)
}

/** Privacy and security: the two switches, then what happens to the data, one line each. */
@Composable
fun PrivacyScreen(
    onBack: () -> Unit,
    vm: PrivacyViewModel = appViewModel { _, app -> PrivacyViewModel(app) },
) {
    val aiReader by vm.aiReader.collectAsStateWithLifecycle()
    val appLock by vm.appLock.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val sending = aiReader && vm.aiAvailable
    var details by rememberSaveable { mutableStateOf(false) }

    ScreenColumn(topBar = { HisaabTopBar("Privacy and security", onBack) }) {
        Card {
            ListRow(
                Icons.Outlined.AutoAwesome, "AI help",
                subtitle = if (!vm.aiAvailable) "Not available in this build" else "Better at reading messages and voice",
                trailing = { HisaabSwitch(sending, vm::setAiReader, "AI help") },
            )
            RowDivider()
            ListRow(Icons.Outlined.Lock, "App lock", subtitle = "Fingerprint, face or screen lock", trailing = { HisaabSwitch(appLock, vm::setAppLock, "App lock") })
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Your data")
        Spacer(Modifier.height(8.dp))
        Card {
            Fact(Icons.Outlined.PhoneAndroid, "Kept on this phone", "Encrypted. No account.")
            RowDivider()
            Fact(Icons.Outlined.Block, "Never read", "Personal chats, SMS from people, other apps")
            RowDivider()
            Fact(Icons.Outlined.Password, "Codes and passwords", "Never saved or sent")
            RowDivider()
            if (sending) Fact(Icons.Outlined.CloudUpload, "Sent to Groq", "Alert text and spoken words, private numbers hidden")
            else Fact(Icons.Outlined.CloudOff, "Nothing is sent online", "AI help is off")
            RowDivider()
            Fact(Icons.Outlined.Mic, "Voice", "Your phone's speech service turns sound into text")
        }

        Spacer(Modifier.height(14.dp))
        Card {
            ListRow(
                Icons.Outlined.Visibility, "Exact details",
                onClick = { details = !details },
                trailing = { Icon(if (details) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (details) "Shown" else "Hidden", tint = InkMuted) },
            )
            if (details) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("With AI help on", style = MaterialTheme.typography.titleSmall)
                    Text("Hidden first: account, card, phone and ID numbers, balances, emails, links, your name.", style = MaterialTheme.typography.bodySmall)
                    Text("Still sent: amounts, wording, shop names, other people's names.", style = MaterialTheme.typography.bodySmall)
                    Text("Sent: new bank and wallet alerts that mention money, and the words you speak when adding expenses.", style = MaterialTheme.typography.bodySmall)
                    Text("Never sent: codes, passwords, personal messages, past messages, your saved records.", style = MaterialTheme.typography.bodySmall)
                    Text("Senders and apps that are read", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                }
                // The exact identifiers matched, so the user can check precisely what is read (S20, FR17).
                val read = sources.filter { it.type != SourceType.CASH && it.enabled }
                read.forEach { SourceReadRow(it) }
                if (read.isEmpty()) Text("None switched on.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Fact(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) =
    ListRow(icon, title, modifier = Modifier.semantics(mergeDescendants = true) {}, subtitle = text, trailing = {})

@Composable
private fun SourceReadRow(source: SourceEntity) {
    val bank = source.type == SourceType.BANK
    val ids = (SourceCatalog.byId(source.id)?.identifiers ?: listOfNotNull(source.identifier)).joinToString(", ")
    ListRow(
        if (bank) Icons.Outlined.Sms else Icons.Outlined.Notifications,
        source.displayName,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        subtitle = if (bank) "SMS from: $ids" else "Notifications from: $ids",
        trailing = {},
    )
}
