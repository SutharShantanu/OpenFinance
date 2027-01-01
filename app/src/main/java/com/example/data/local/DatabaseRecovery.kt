package com.example.data.local

import android.content.Context
import com.example.core.security.DatabaseKeyManager
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Whether the records can be read. [Broken] never means that anything was deleted. */
sealed interface DatabaseState {
    data object Opening : DatabaseState
    data object Ready : DatabaseState
    data class Broken(val reason: Reason, val technical: String) : DatabaseState

    enum class Reason(val text: String) {
        KEY("The key that opens your records can't be read from this phone's secure storage."),
        FILE("The file with your records is damaged or doesn't fit its key."),
        SPACE("There is no space left on this phone to open your records.")
    }

    companion object {
        /** The class name only: messages of the database can quote its content. */
        fun of(e: Throwable): Broken = Broken(
            when {
                e is DatabaseKeyManager.KeyUnavailable -> Reason.KEY
                generateSequence(e) { it.cause }.any { it is android.database.sqlite.SQLiteFullException || it.message.orEmpty().contains("ENOSPC") } -> Reason.SPACE
                else -> Reason.FILE
            },
            e.javaClass.simpleName
        )
    }
}

object DatabaseRecovery {
    /**
     * Moves the unreadable file and its wrapped key out of the way, so the next start begins with an empty ledger into
     * which a backup can be restored. Both are kept, in case the key can be read again.
     */
    fun setAside(context: Context, now: Long = System.currentTimeMillis()) {
        val stamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date(now))
        val main = context.getDatabasePath(OpenFinanceDatabase.FILE_NAME)
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            val from = File(main.path + suffix)
            if (from.exists() && !from.renameTo(File("${main.path}.aside_$stamp$suffix"))) throw IOException("Could not move ${from.name}")
        }
        DatabaseKeyManager.setAside(context, stamp)
    }
}
