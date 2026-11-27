package com.example.hisaab.data.capture

import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType

/** A bank or wallet Hisaab knows how to read (S2). */
data class SourceDefinition(
    val id: String,
    val name: String,
    val type: SourceType,
    /** Bank SMS sender ids (matched ignoring case) or the wallet app's package names. */
    val identifiers: List<String>,
) {
    /** The label shown next to the name in the source list. */
    val channelLabel: String
        get() = when (type) {
            SourceType.BANK -> "Bank SMS"
            SourceType.WALLET -> "Wallet alerts"
            SourceType.CASH -> "Manual"
        }

    fun toEntity() = SourceEntity(id, name, type, identifiers.firstOrNull())
}

object SourceCatalog {
    const val CASH_ID = "cash"

    /**
     * The institutions this build supports, each with a parser in [MessageParser] tuned to its real message format.
     *
     * The first identifier is the one shown in the Privacy Centre. For a bank it is the SMS sender the alerts come
     * from, taken from real messages; more names are listed as fall-backs in case a network delivers under another
     * sender. For a wallet it is the Android package name of the app whose notifications are read — VERIFY each
     * package on a device with that app installed (see the notes handed over with this change), because a wrong
     * package means the wallet's alerts are silently never captured.
     */
    val all: List<SourceDefinition> = listOf(
        SourceDefinition("faysal", "Faysal Bank", SourceType.BANK, listOf("8757", "Faysal", "FaysalBank", "FBL")),
        SourceDefinition("meezan", "Meezan Bank", SourceType.BANK, listOf("8079", "Meezan", "MeezanBank")),
        SourceDefinition("dib", "Dubai Islamic", SourceType.BANK, listOf("2828", "DIB", "DIBPak", "DubaiIslamic")),
        SourceDefinition("easypaisa", "Easypaisa", SourceType.WALLET, listOf("pk.com.telenor.phoenix")),
        SourceDefinition("nayapay", "NayaPay", SourceType.WALLET, listOf("com.nayapay.app")),
        SourceDefinition("jazzcash", "JazzCash", SourceType.WALLET, listOf("com.techlogix.mobilinkcustomer")),
    )

    val cash = SourceDefinition(CASH_ID, "Cash", SourceType.CASH, emptyList())

    fun byId(id: String): SourceDefinition? = if (id == CASH_ID) cash else all.firstOrNull { it.id == id }

    /** Every built-in source plus cash. There is no picker any more: all of these are always read. */
    fun defaults(): List<SourceEntity> = all.map { it.toEntity() } + cash.toEntity()

    /** Prefix of the ids given to bank SMS senders found automatically (not in [all]). */
    const val SMS_PREFIX = "sms:"

    /** A built-in bank whose sender id is [sender], whether or not it has been saved yet. */
    fun bankForSender(sender: String): SourceDefinition? =
        all.firstOrNull { it.type == SourceType.BANK && it.identifiers.any { id -> id.equals(sender.trim(), ignoreCase = true) } }

    /** A built-in wallet app with this package name, whether or not it has been saved yet. */
    fun walletForPackage(packageName: String): SourceDefinition? =
        all.firstOrNull { it.type == SourceType.WALLET && packageName in it.identifiers }

    /**
     * A full phone number ("+923001234567", "03001234567") is a person, never a bank: banks and wallets send
     * from short codes ("8757") or names ("HBL"). Messages from people are never read.
     */
    fun isPersonalNumber(sender: String): Boolean {
        val digits = sender.replace(Regex("[\\s()-]"), "")
        return Regex("""^\+?\d{10,}$""").matches(digits)
    }

    /** A source for a bank SMS sender that is not built in. Its name starts as the sender id. */
    fun autoSmsSource(sender: String, paused: Boolean = false): SourceEntity {
        val id = sender.trim()
        return SourceEntity("$SMS_PREFIX${id.uppercase()}", id, SourceType.BANK, id, paused = paused)
    }

    /** The enabled bank whose sender id matches an incoming SMS address, or null (message is then ignored). */
    fun matchSms(address: String?, enabled: List<SourceEntity>): SourceEntity? {
        if (address.isNullOrBlank()) return null
        val sender = address.trim()
        return enabled.firstOrNull { source ->
            source.type == SourceType.BANK &&
                    (byId(source.id)?.identifiers ?: listOfNotNull(source.identifier)).any { it.equals(sender, ignoreCase = true) }
        }
    }

    /** The enabled wallet that owns a notification's app package, or null (notification is then discarded). */
    fun matchPackage(packageName: String?, enabled: List<SourceEntity>): SourceEntity? {
        if (packageName.isNullOrBlank()) return null
        return enabled.firstOrNull { source ->
            source.type == SourceType.WALLET &&
                    (byId(source.id)?.identifiers ?: listOfNotNull(source.identifier)).any { it == packageName }
        }
    }
}
