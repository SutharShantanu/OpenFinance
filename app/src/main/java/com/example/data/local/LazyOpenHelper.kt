package com.example.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper

/**
 * Asks for the key and creates the real helper on first use, off the main thread. If that fails, the caller gets the
 * reason and the next use tries again; a key that can't be read must not stop the app from starting and saying so.
 */
internal class LazyOpenHelperFactory(
    private val makeHelper: (SupportSQLiteOpenHelper.Configuration) -> SupportSQLiteOpenHelper
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper = object : SupportSQLiteOpenHelper {
        private var real: SupportSQLiteOpenHelper? = null
        private var wal: Boolean? = null

        @Synchronized
        private fun helper(): SupportSQLiteOpenHelper = real ?: makeHelper(configuration).also { h ->
            wal?.let(h::setWriteAheadLoggingEnabled)
            real = h
        }

        override val databaseName: String? get() = configuration.name
        override val writableDatabase: SupportSQLiteDatabase get() = helper().writableDatabase
        override val readableDatabase: SupportSQLiteDatabase get() = helper().readableDatabase

        @Synchronized
        override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
            wal = enabled
            real?.setWriteAheadLoggingEnabled(enabled)
        }

        @Synchronized
        override fun close() { real?.close() }
    }
}
