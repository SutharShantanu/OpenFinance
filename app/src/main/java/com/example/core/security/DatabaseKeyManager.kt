package com.example.core.security

import android.content.Context
import android.util.Base64
import java.security.SecureRandom

/**
 * Generates the SQLCipher passphrase once and stores it wrapped by the Android Keystore.
 * The Keystore key never leaves secure hardware/software storage, so the passphrase is only
 * recoverable on this device and this app install.
 */
object DatabaseKeyManager {

    private const val PREFS = "openfinance_db_security"
    private const val WRAPPED_PASSPHRASE = "db_passphrase_v1"
    private const val ENCRYPTED_MARKER = "db_encrypted_v1"
    private const val PASSPHRASE_BYTES = 32
    private const val DATABASE_NAME = "openfinance_finance.db"

    @Synchronized
    fun getPassphrase(context: Context): ByteArray {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(WRAPPED_PASSPHRASE, null)
        if (wrapped != null) {
            val encoded = KeystoreCryptoManager.decrypt(wrapped)
            if (encoded.isEmpty()) {
                throw IllegalStateException("The database key could not be unlocked on this device.")
            }
            return Base64.decode(encoded, Base64.NO_WRAP)
        }

        if (isEncrypted(context) && context.getDatabasePath(DATABASE_NAME).exists()) {
            throw IllegalStateException("The encrypted database key is missing on this device.")
        }
        val passphrase = ByteArray(PASSPHRASE_BYTES).also(SecureRandom()::nextBytes)
        val encoded = Base64.encodeToString(passphrase, Base64.NO_WRAP)
        val encrypted = KeystoreCryptoManager.encrypt(encoded)
        if (encrypted.isEmpty()) {
            throw IllegalStateException("Android Keystore is unavailable; refusing to store an unencrypted database.")
        }
        prefs.edit().putString(WRAPPED_PASSPHRASE, encrypted).commit()
        return passphrase
    }

    fun isEncrypted(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(ENCRYPTED_MARKER, false)

    fun markEncrypted(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ENCRYPTED_MARKER, true).commit()
    }
}
