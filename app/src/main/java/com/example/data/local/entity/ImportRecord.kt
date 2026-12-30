package com.example.data.local.entity

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One finished file import. [batch] starts the ids of what it added, so it can be taken back. */
@Serializable
data class ImportRecord(
    val batch: String,
    val fileName: String,
    val atMillis: Long,
    val target: String,
    val added: Int,
    val duplicatesSkipped: Int,
    /** Rows that couldn't be read, with the reason. */
    val problems: List<String> = emptyList(),
    val problemCount: Int = problems.size,
    val undone: Boolean = false
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun encode(all: List<ImportRecord>): String = json.encodeToString(all)
        fun decode(raw: String?): List<ImportRecord> = raw?.let { runCatching { json.decodeFromString<List<ImportRecord>>(it) }.getOrNull() }.orEmpty()
    }
}
