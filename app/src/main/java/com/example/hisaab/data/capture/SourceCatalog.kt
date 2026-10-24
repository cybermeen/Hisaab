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

    // The wallet package names are the apps' public Play Store ids as far as known; verify them on a real
    // device before relying on them. Bank sender ids are the alphanumeric names banks send SMS from.
    val all: List<SourceDefinition> = listOf(
        SourceDefinition("hbl", "HBL", SourceType.BANK, listOf("HBL")),
        SourceDefinition("meezan", "Meezan", SourceType.BANK, listOf("MEEZAN", "MeezanBank")),
        SourceDefinition("ubl", "UBL", SourceType.BANK, listOf("UBL", "UBLDIGITAL")),
        SourceDefinition("sadapay", "SadaPay", SourceType.WALLET, listOf("com.sadapay.app")),
        SourceDefinition("nayapay", "NayaPay", SourceType.WALLET, listOf("com.nayapay.app")),
        SourceDefinition("jazzcash", "JazzCash", SourceType.WALLET, listOf("com.techlogix.mobilinkcustomer")),
        SourceDefinition("easypaisa", "Easypaisa", SourceType.WALLET, listOf("pk.com.telenor.phoenix")),
    )

    val cash = SourceDefinition(CASH_ID, "Cash", SourceType.CASH, emptyList())

    fun byId(id: String): SourceDefinition? = if (id == CASH_ID) cash else all.firstOrNull { it.id == id }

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
