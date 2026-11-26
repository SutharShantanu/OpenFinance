package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.security.KeystoreCryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "openfinance_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPalette(val label: String) {
    EMERALD_TEAL("Emerald Teal"),
    INDIGO_MINT("Indigo Mint"),
    TERRACOTTA_GOLD("Terracotta Gold"),
    COBALT_SLATE("Cobalt Slate")
}

enum class AiProviderType(val label: String, val defaultModel: String, val defaultBaseUrl: String) {
    GEMINI("Google Gemini", "gemini-2.5-flash", "https://generativelanguage.googleapis.com/"),
    OPENAI_COMPATIBLE("OpenAI-Compatible", "gpt-4o-mini", "https://api.openai.com/")
}

data class SupportedNotificationApp(
    val packageName: String,
    val appName: String
)

val DEFAULT_SUPPORTED_APPS = listOf(
    SupportedNotificationApp("com.google.android.apps.nbu.paisa.user", "Google Pay (GPay)"),
    SupportedNotificationApp("com.phonepe.app", "PhonePe"),
    SupportedNotificationApp("net.one97.paytm", "Paytm"),
    SupportedNotificationApp("in.org.npci.upiapp", "BHIM UPI"),
    SupportedNotificationApp("com.amazon.mShop.android.shopping", "Amazon Pay"),
    SupportedNotificationApp("com.dreamplug.androidapp", "CRED"),
    SupportedNotificationApp("com.snapwork.hdfc", "HDFC Bank"),
    SupportedNotificationApp("com.csam.icici.bank.imobile", "ICICI iMobile"),
    SupportedNotificationApp("com.sbi.lotusintouch", "SBI YONO"),
    SupportedNotificationApp("com.axis.mobile", "Axis Mobile"),
    SupportedNotificationApp("com.msf.kbank.mobile", "Kotak 811")
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.EMERALD_TEAL,
    val hideBalances: Boolean = false,
    val autoPostHighConfidence: Boolean = false,
    val enabledNotificationPackages: Set<String> = DEFAULT_SUPPORTED_APPS.map { it.packageName }.toSet(),
    val notifyBudgetAlerts: Boolean = true,
    val notifyEmiReminders: Boolean = true,
    val notifyCardReminders: Boolean = true,
    val notifyRecurringReminders: Boolean = true,
    val notifyGoalMilestones: Boolean = true,
    val notifySalaryReminders: Boolean = true,
    val appLockEnabled: Boolean = false,
    val hasAppPin: Boolean = false,
    val aiEnabled: Boolean = false,
    val aiProvider: AiProviderType = AiProviderType.GEMINI,
    val aiModelName: String = AiProviderType.GEMINI.defaultModel,
    val aiBaseUrl: String = AiProviderType.GEMINI.defaultBaseUrl,
    val hasAiKey: Boolean = false,
    val aiConsentGranted: Boolean = false,
    val aiShareCategories: Boolean = true,
    val aiShareBudgets: Boolean = true,
    val aiShareDebt: Boolean = false,
    val demoDataLoaded: Boolean = false,
    val syncOutboxEnabled: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val AUTO_POST_HIGH_CONF = booleanPreferencesKey("auto_post_high_conf")
        val ENABLED_NOTIF_APPS = stringSetPreferencesKey("enabled_notif_apps")
        val NOTIFY_BUDGET = booleanPreferencesKey("notify_budget")
        val NOTIFY_EMI = booleanPreferencesKey("notify_emi")
        val NOTIFY_CARD = booleanPreferencesKey("notify_card")
        val NOTIFY_RECURRING = booleanPreferencesKey("notify_recurring")
        val NOTIFY_GOAL = booleanPreferencesKey("notify_goal")
        val NOTIFY_SALARY = booleanPreferencesKey("notify_salary")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_PIN_HASH = stringPreferencesKey("app_pin_hash")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_ENCRYPTED_KEY = stringPreferencesKey("ai_encrypted_key")
        val AI_CONSENT = booleanPreferencesKey("ai_consent")
        val AI_SHARE_CATEGORIES = booleanPreferencesKey("ai_share_categories")
        val AI_SHARE_BUDGETS = booleanPreferencesKey("ai_share_budgets")
        val AI_SHARE_DEBT = booleanPreferencesKey("ai_share_debt")
        val DEMO_DATA_LOADED = booleanPreferencesKey("demo_data_loaded")
        val SYNC_OUTBOX_ENABLED = booleanPreferencesKey("sync_outbox_enabled")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val provider = prefs[Keys.AI_PROVIDER]?.let {
            runCatching { AiProviderType.valueOf(it) }.getOrNull()
        } ?: AiProviderType.GEMINI

        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let {
                runCatching { AccentPalette.valueOf(it) }.getOrNull()
            } ?: AccentPalette.EMERALD_TEAL,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            autoPostHighConfidence = prefs[Keys.AUTO_POST_HIGH_CONF] ?: false,
            enabledNotificationPackages = prefs[Keys.ENABLED_NOTIF_APPS]
                ?: DEFAULT_SUPPORTED_APPS.map { it.packageName }.toSet(),
            notifyBudgetAlerts = prefs[Keys.NOTIFY_BUDGET] ?: true,
            notifyEmiReminders = prefs[Keys.NOTIFY_EMI] ?: true,
            notifyCardReminders = prefs[Keys.NOTIFY_CARD] ?: true,
            notifyRecurringReminders = prefs[Keys.NOTIFY_RECURRING] ?: true,
            notifyGoalMilestones = prefs[Keys.NOTIFY_GOAL] ?: true,
            notifySalaryReminders = prefs[Keys.NOTIFY_SALARY] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            hasAppPin = !prefs[Keys.APP_PIN_HASH].isNullOrEmpty(),
            aiEnabled = prefs[Keys.AI_ENABLED] ?: false,
            aiProvider = provider,
            aiModelName = prefs[Keys.AI_MODEL]?.takeIf { it.isNotBlank() } ?: provider.defaultModel,
            aiBaseUrl = prefs[Keys.AI_BASE_URL]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl,
            hasAiKey = !prefs[Keys.AI_ENCRYPTED_KEY].isNullOrEmpty(),
            aiConsentGranted = prefs[Keys.AI_CONSENT] ?: false,
            aiShareCategories = prefs[Keys.AI_SHARE_CATEGORIES] ?: true,
            aiShareBudgets = prefs[Keys.AI_SHARE_BUDGETS] ?: true,
            aiShareDebt = prefs[Keys.AI_SHARE_DEBT] ?: false,
            demoDataLoaded = prefs[Keys.DEMO_DATA_LOADED] ?: false,
            syncOutboxEnabled = prefs[Keys.SYNC_OUTBOX_ENABLED] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setHideBalances(hide: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_BALANCES] = hide }
    }

    suspend fun setAutoPostHighConfidence(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_POST_HIGH_CONF] = enabled }
    }

    suspend fun toggleNotificationPackage(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_NOTIF_APPS]
                ?: DEFAULT_SUPPORTED_APPS.map { it.packageName }.toSet()).toMutableSet()
            if (enabled) current.add(packageName) else current.remove(packageName)
            prefs[Keys.ENABLED_NOTIF_APPS] = current
        }
    }

    suspend fun updateNotificationSetting(
        budget: Boolean? = null,
        emi: Boolean? = null,
        card: Boolean? = null,
        recurring: Boolean? = null,
        goal: Boolean? = null,
        salary: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            budget?.let { prefs[Keys.NOTIFY_BUDGET] = it }
            emi?.let { prefs[Keys.NOTIFY_EMI] = it }
            card?.let { prefs[Keys.NOTIFY_CARD] = it }
            recurring?.let { prefs[Keys.NOTIFY_RECURRING] = it }
            goal?.let { prefs[Keys.NOTIFY_GOAL] = it }
            salary?.let { prefs[Keys.NOTIFY_SALARY] = it }
        }
    }

    suspend fun setAppLockPin(pin: String?) {
        context.dataStore.edit { prefs ->
            if (pin.isNullOrBlank()) {
                prefs[Keys.APP_LOCK_ENABLED] = false
                prefs.remove(Keys.APP_PIN_HASH)
            } else {
                prefs[Keys.APP_PIN_HASH] = KeystoreCryptoManager.hashPin(pin)
                prefs[Keys.APP_LOCK_ENABLED] = true
            }
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun verifyPin(pin: String): Boolean {
        var matched = false
        context.dataStore.edit { prefs ->
            val saved = prefs[Keys.APP_PIN_HASH]
            matched = saved != null && saved == KeystoreCryptoManager.hashPin(pin)
        }
        return matched
    }

    suspend fun saveAiConfig(
        enabled: Boolean,
        provider: AiProviderType,
        modelName: String,
        baseUrl: String,
        rawApiKey: String?,
        consentGranted: Boolean,
        shareCategories: Boolean,
        shareBudgets: Boolean,
        shareDebt: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = enabled
            prefs[Keys.AI_PROVIDER] = provider.name
            prefs[Keys.AI_MODEL] = modelName.ifBlank { provider.defaultModel }
            prefs[Keys.AI_BASE_URL] = baseUrl.ifBlank { provider.defaultBaseUrl }
            if (rawApiKey != null && rawApiKey.isNotBlank()) {
                prefs[Keys.AI_ENCRYPTED_KEY] = KeystoreCryptoManager.encrypt(rawApiKey.trim())
            }
            prefs[Keys.AI_CONSENT] = consentGranted
            prefs[Keys.AI_SHARE_CATEGORIES] = shareCategories
            prefs[Keys.AI_SHARE_BUDGETS] = shareBudgets
            prefs[Keys.AI_SHARE_DEBT] = shareDebt
        }
    }

    suspend fun disconnectAi() {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = false
            prefs[Keys.AI_CONSENT] = false
            prefs.remove(Keys.AI_ENCRYPTED_KEY)
        }
    }

    suspend fun getDecryptedAiKey(): String {
        var key = ""
        context.dataStore.edit { prefs ->
            val encrypted = prefs[Keys.AI_ENCRYPTED_KEY].orEmpty()
            key = KeystoreCryptoManager.decrypt(encrypted)
        }
        return key
    }

    suspend fun setDemoDataLoaded(loaded: Boolean) {
        context.dataStore.edit { it[Keys.DEMO_DATA_LOADED] = loaded }
    }

    suspend fun setSyncOutboxEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SYNC_OUTBOX_ENABLED] = enabled }
    }
}
