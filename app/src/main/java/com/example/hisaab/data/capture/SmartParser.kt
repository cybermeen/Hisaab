package com.example.hisaab.data.capture

import com.example.hisaab.data.model.SourceEntity

/**
 * A reader that understands a message without per-bank rules. Returns null when it cannot answer
 * (no network, no key, an error), and the on-phone [MessageParser] reads the message instead.
 */
fun interface SmartParser {
    suspend fun parse(text: String, source: SourceEntity): ParsedMessage?
}
