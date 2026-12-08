package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.util.Log
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import java.io.IOException
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * One-time plaintext-to-SQLCipher migration.
 *
 * The original database is never deleted until the encrypted copy has been written and row counts
 * match. A `.plaintext` sidecar is used during the final file swap so a crash at any point can be
 * recovered on the next launch without losing user data.
 */
internal object DatabaseEncryptionMigrator {

    private const val TAG = "DbEncryption"
    private const val DB_NAME = "openfinance_finance.db"
    private const val CONFLICT_REPLACE = 5
    private const val PLAINTEXT_HEADER = "SQLite format 3\u0000"
    private val DATABASE_SUFFIXES = listOf("", "-wal", "-shm", "-journal")

    fun migrateIfNeeded(
        context: Context,
        passphrase: ByteArray,
        targetFactory: SupportSQLiteOpenHelper.Factory? = null,
        allowMainThreadForTests: Boolean = false
    ) {
        val main = context.getDatabasePath(DB_NAME)
        val backup = File(main.path + ".plaintext")
        val temp = File(main.path + ".encrypted_tmp")

        // Recover from a crash during the file swap: the original copy is the source of truth.
        if (backup.exists()) {
            deleteDatabaseFiles(main.path)
            moveDatabaseFiles(backup.path, main.path)
            deleteDatabaseFiles(backup.path)
        }
        deleteDatabaseFiles(temp.path)

        if (!main.exists() || !hasPlaintextHeader(main)) {
            // Fresh install, or an encrypted database whose marker write was interrupted.
            Log.i(TAG, "No plaintext database to migrate (exists=${main.exists()}).")
            return
        }

        val plaintext = Room.databaseBuilder(context, OpenFinanceDatabase::class.java, main.absolutePath)
            .addMigrations(*OpenFinanceDatabase.ALL_MIGRATIONS)
            .apply { if (allowMainThreadForTests) allowMainThreadQueries() }
            .build()
        var encrypted: OpenFinanceDatabase? = null
        try {
            val source = plaintext.openHelper.writableDatabase
            encrypted = Room.databaseBuilder(context, OpenFinanceDatabase::class.java, temp.absolutePath)
                .openHelperFactory(targetFactory ?: SupportOpenHelperFactory(passphrase))
                .addMigrations(*OpenFinanceDatabase.ALL_MIGRATIONS)
                .apply { if (allowMainThreadForTests) allowMainThreadQueries() }
                .build()
            val target = encrypted.openHelper.writableDatabase

            val tables = userTables(source)
            Log.i(TAG, "Migrating ${tables.size} tables: ${tables.joinToString()}.")
            copyTables(source, target, tables)
            verifyTables(source, target, tables)
            target.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }

            encrypted.close()
            encrypted = null
            plaintext.close()
            swap(main, backup, temp)
            Log.i(TAG, "Database encryption migration completed and swapped.")
        } catch (t: Throwable) {
            runCatching { encrypted?.close() }
            runCatching { plaintext.close() }
            deleteDatabaseFiles(temp.path)
            throw t
        }
    }

    fun cleanupAfterSuccess(context: Context) {
        val main = context.getDatabasePath(DB_NAME)
        runCatching { deleteDatabaseFiles(main.path + ".plaintext") }
        runCatching { deleteDatabaseFiles(main.path + ".encrypted_tmp") }
    }

    private fun userTables(db: SupportSQLiteDatabase): List<String> {
        val tables = mutableListOf<String>()
        db.query(
            "SELECT name FROM sqlite_master WHERE type='table' " +
                "AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' AND name != 'android_metadata'"
        ).use { cursor ->
            while (cursor.moveToNext()) tables += cursor.getString(0)
        }
        return tables
    }

    private fun copyTables(source: SupportSQLiteDatabase, target: SupportSQLiteDatabase, tables: List<String>) {
        target.beginTransaction()
        try {
            for (table in tables) {
                val quoted = table.replace("\"", "\"\"")
                source.query("SELECT * FROM \"$quoted\"").use { cursor ->
                    val columns = cursor.columnNames
                    while (cursor.moveToNext()) {
                        val values = ContentValues(columns.size)
                        for (i in columns.indices) {
                            when (cursor.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> values.putNull(columns[i])
                                Cursor.FIELD_TYPE_INTEGER -> values.put(columns[i], cursor.getLong(i))
                                Cursor.FIELD_TYPE_FLOAT -> values.put(columns[i], cursor.getDouble(i))
                                Cursor.FIELD_TYPE_STRING -> values.put(columns[i], cursor.getString(i))
                                Cursor.FIELD_TYPE_BLOB -> values.put(columns[i], cursor.getBlob(i))
                            }
                        }
                        if (target.insert(table, CONFLICT_REPLACE, values) == -1L) {
                            throw IllegalStateException("Could not copy a row into $table.")
                        }
                    }
                }
            }
            target.setTransactionSuccessful()
        } finally {
            target.endTransaction()
        }
    }

    private fun verifyTables(source: SupportSQLiteDatabase, target: SupportSQLiteDatabase, tables: List<String>) {
        for (table in tables) {
            val before = rowCount(source, table)
            val after = rowCount(target, table)
            if (before != after) {
                throw IllegalStateException(
                    "Database encryption check failed for $table: $before rows before, $after after."
                )
            }
        }
    }

    private fun rowCount(db: SupportSQLiteDatabase, table: String): Long {
        val quoted = table.replace("\"", "\"\"")
        return db.query("SELECT COUNT(*) FROM \"$quoted\"").use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else -1L
        }
    }

    private fun swap(main: File, backup: File, temp: File) {
        deleteDatabaseFiles(backup.path)
        try {
            moveDatabaseFiles(main.path, backup.path)
            moveDatabaseFiles(temp.path, main.path)
        } catch (t: Throwable) {
            deleteDatabaseFiles(main.path)
            runCatching { moveDatabaseFiles(backup.path, main.path) }
            throw t
        }
        deleteDatabaseFiles(backup.path)
    }

    private fun hasPlaintextHeader(file: File): Boolean {
        if (!file.isFile) return false
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(16)
                stream.read(header) == header.size &&
                    String(header, Charsets.ISO_8859_1) == PLAINTEXT_HEADER
            }
        }.getOrDefault(false)
    }

    private fun moveDatabaseFiles(fromPath: String, toPath: String) {
        for (suffix in DATABASE_SUFFIXES) {
            val from = File(fromPath + suffix)
            if (!from.exists()) continue
            val to = File(toPath + suffix)
            if (to.exists() && !to.delete()) throw IOException("Could not replace ${to.path}")
            if (!from.renameTo(to)) {
                runCatching { from.copyTo(to, overwrite = true) }.getOrElse { throw IOException("Could not move ${from.path}") }
                if (!from.delete()) throw IOException("Could not remove ${from.path}")
            }
        }
    }

    private fun deleteDatabaseFiles(path: String) {
        for (suffix in DATABASE_SUFFIXES) {
            val file = File(path + suffix)
            if (file.exists() && !file.delete()) {
                throw IOException("Could not delete ${file.path}")
            }
        }
    }
}
