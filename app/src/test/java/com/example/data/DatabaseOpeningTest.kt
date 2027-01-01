package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.DatabaseKeyManager
import com.example.data.local.DatabaseRecovery
import com.example.data.local.DatabaseState
import com.example.data.local.LazyOpenHelperFactory
import com.example.data.local.OpenFinanceDatabase
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class DatabaseOpeningTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `an unreadable key is reported at first use and tried again at the next`() {
        var tries = 0
        val db = Room.databaseBuilder(context, OpenFinanceDatabase::class.java, "lazy.db").allowMainThreadQueries()
            .openHelperFactory(LazyOpenHelperFactory { c: SupportSQLiteOpenHelper.Configuration -> if (++tries == 1) throw DatabaseKeyManager.KeyUnavailable("x") else FrameworkSQLiteOpenHelperFactory().create(c) })
            .build()
        assertEquals("building the database asks for nothing", 0, tries)
        val e = runCatching { db.openHelper.writableDatabase }.exceptionOrNull()!!
        assertEquals(e.stackTraceToString(), DatabaseState.Reason.KEY, DatabaseState.of(e).reason)
        assertTrue(db.openHelper.writableDatabase.isOpen)
        db.openHelper.writableDatabase
        assertEquals("the helper is made once", 2, tries)
        db.close()
    }

    @Test
    fun `the reason is named without quoting the database`() {
        assertEquals(DatabaseState.Reason.SPACE, DatabaseState.of(RuntimeException(android.database.sqlite.SQLiteFullException())).reason)
        val broken = DatabaseState.of(android.database.sqlite.SQLiteException("row 'Asha 5000' is odd"))
        assertEquals(DatabaseState.Reason.FILE, broken.reason)
        assertFalse(broken.technical.contains("Asha"))
    }

    @Test
    fun `setting aside keeps the file, its log and its key`() {
        val main = context.getDatabasePath(OpenFinanceDatabase.FILE_NAME).apply { parentFile!!.mkdirs() }
        val bytes = byteArrayOf(1, 2, 3)
        main.writeBytes(bytes); java.io.File(main.path + "-wal").writeBytes(bytes)
        val prefs = context.getSharedPreferences("openfinance_db_security", Context.MODE_PRIVATE)
        prefs.edit().putString("db_passphrase_v1", "wrapped").putBoolean("db_encrypted_v1", true).commit()
        DatabaseRecovery.setAside(context, now = 0L)
        assertFalse(main.exists())
        val kept = main.parentFile!!.listFiles()!!.filter { "aside_" in it.name }
        assertEquals(2, kept.size); kept.forEach { assertArrayEquals(bytes, it.readBytes()) }
        assertEquals(listOf("wrapped"), prefs.all.filterKeys { it.startsWith("db_passphrase_v1_aside_") }.values.toList())
        assertFalse(prefs.contains("db_passphrase_v1")); assertFalse(DatabaseKeyManager.isEncrypted(context))
    }
}
