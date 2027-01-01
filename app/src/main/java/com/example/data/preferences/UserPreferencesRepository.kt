package com.example.data.preferences

import com.example.data.network.McpServer
import com.example.domain.engine.SplitupTotals
import com.example.platform.schedule.ScheduledTask
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.security.KeystoreCryptoManager
import com.example.core.security.PinHasher
import com.example.core.security.PinVerification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "openfinance_prefs")
private val Context.decoyDataStore: DataStore<Preferences> by preferencesDataStore(name = "openfinance_prefs_decoy")
private val pendingBalanceJson = Json { ignoreUnknownKeys = true }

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
    // Default models are only a fallback: the setup sheet loads the provider's live model list and picks the newest.
    GEMINI("Google Gemini", "gemini-2.5-flash", "https://generativelanguage.googleapis.com/"),
    OPENAI("OpenAI", "gpt-4o-mini", "https://api.openai.com/"),
    ANTHROPIC("Anthropic Claude", "claude-sonnet-5-5", "https://api.anthropic.com/"),
    OPENROUTER("OpenRouter", "openrouter/auto", "https://openrouter.ai/api/"),
    GROQ("Groq", "llama-3.3-70b-versatile", "https://api.groq.com/openai/"),
    OPENAI_COMPATIBLE("Custom (OpenAI-compatible)", "gpt-4o-mini", "https://api.openai.com/")
}

data class SupportedNotificationApp(
    val packageName: String,
    val appName: String
)

/** A bank WhatsApp balance waiting for the user to confirm before it changes an account. */
@Serializable
data class PendingWhatsAppBalance(
    val accountId: String,
    val accountName: String,
    val bankName: String,
    val digits: String = "",
    val balancePaise: Long,
    val receivedAtMillis: Long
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
    /** Defaults to false so OpenFinance displays the Stitch warm-ivory / forest-green palette on first run. */
    val dynamicColorEnabled: Boolean = false,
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
    val hasDecoyPin: Boolean = false,
    val screenshotBlockingEnabled: Boolean = false,
    val aiEnabled: Boolean = false,
    val aiProvider: AiProviderType = AiProviderType.GEMINI,
    val aiModelName: String = AiProviderType.GEMINI.defaultModel,
    val aiBaseUrl: String = AiProviderType.GEMINI.defaultBaseUrl,
    val hasAiKey: Boolean = false,
    /** Providers with a saved API key; the AI falls back through them in order after [aiProvider]. */
    val aiKeyProviders: Set<AiProviderType> = emptySet(),
    val aiConsentGranted: Boolean = false,
    val aiShareCategories: Boolean = true,
    val aiShareBudgets: Boolean = true,
    val aiShareDebt: Boolean = false,
    val demoDataLoaded: Boolean = false,
    val syncOutboxEnabled: Boolean = false,
    val gmailConnected: Boolean = false,
    val gmailStatus: String = "",
    val hasStatementIdentity: Boolean = false,
    /** Bank SMS-header codes whose statement PDFs are still locked, and those with a saved password. */
    val lockedStatementBanks: Set<String> = emptySet(),
    /** Bank codes that sent statements to Gmail. */
    val statementBanksSeen: Set<String> = emptySet(),
    /** Keys "CODE_CARD" / "CODE_ACCOUNT" that have a custom password recipe. */
    val statementTemplateKeys: Set<String> = emptySet(),
    val googleName: String = "",
    val googleEmail: String = "",
    val googlePhotoUrl: String = "",
    val biometricEnabled: Boolean = false,
    val driveBackupEnabled: Boolean = false,
    /** Days between automatic backups to this phone, 0 when off. */
    val localBackupDays: Int = 0,
    /** Bank messages up to this moment are not read again, because the user deleted what came from them. 0 = read all. */
    val ignoreMessagesUntilMillis: Long = 0L,
    val hasDriveBackupPassphrase: Boolean = false,
    val hasSplitupToken: Boolean = false,
    val splitup: SplitupTotals = SplitupTotals(),
    /** Last time Gmail was checked, whether or not it worked. */
    val gmailCheckedMillis: Long = 0L,
    /** [ScheduledTask] names the user turned off, their chosen minute of the day, and "millis|result" of the last run. */
    val tasksOff: Set<String> = emptySet(),
    val taskMinutes: Map<String, Int> = emptyMap(),
    val taskRuns: Map<String, String> = emptyMap(),
    val lastDriveBackup: String = "",
    val amoledBlackEnabled: Boolean = false,
    val appFontChoice: String = "default",
    val reduceMotionOverride: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val taxProfileJson: String = "",
    val dismissedRecurringKeys: Set<String> = emptySet(),
    val dismissedPriceAlertKeys: Set<String> = emptySet(),
    val notifyWarrantyReminders: Boolean = true,
    val notifyPriceAlerts: Boolean = true,
    val whatsappBalanceImportEnabled: Boolean = true,
    val pendingWhatsAppBalances: List<PendingWhatsAppBalance> = emptyList(),
    val whatsappBalanceTimestamps: Map<String, Long> = emptyMap(),
    val notifyLowBalanceAlerts: Boolean = true,
    val lowBalanceThresholdPaise: Long = 500_000L, // ₹5,000 default floor
    val lowBalanceAccountOverrides: Map<String, Long> = emptyMap(),
    val gmailCardAlertsEnabled: Boolean = false,
    val cardBillUpiIds: Map<String, String> = emptyMap(),
    val creditScoreJson: String = "",
    val insurancePoliciesJson: String = "",
    val notifyInsuranceReminders: Boolean = true,
    val notifyBankFeeAlerts: Boolean = true,
    val localMcpPort: Int = 8765,
    val localMcpAllowBalances: Boolean = true,
    val localMcpAllowTransactions: Boolean = true,
    val localMcpAllowBills: Boolean = true,
    val hasLocalMcpToken: Boolean = false,
    val smsConsentGranted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    /** Where a first run was interrupted, to continue there. */
    val setupPage: String = "",
    /** The user left optional setup steps open and hasn't dismissed the reminder. */
    val setupReminder: Boolean = false,
    /** Notifications say what is due without the rupee figures. */
    val hideNotificationAmounts: Boolean = false,
    /** Seconds the app may be in the background before the PIN is asked again. */
    val autoLockSeconds: Int = com.example.core.security.AppLockSession.DEFAULT_SECONDS,
    val payeeRulesJson: String = ""
) {
    fun minutesFor(task: ScheduledTask): Int = taskMinutes[task.name] ?: task.defaultMinutes
    fun lowBalanceFloorFor(accountId: String): Long = lowBalanceAccountOverrides[accountId] ?: lowBalanceThresholdPaise
}

class UserPreferencesRepository(
    private val context: Context,
    val isDecoy: Boolean = false
) {
    private val dataStore: DataStore<Preferences>
        get() = if (isDecoy) context.decoyDataStore else context.dataStore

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
        val APP_DECOY_PIN_HASH = stringPreferencesKey("app_decoy_pin_hash")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val APP_PIN_FAILED_ATTEMPTS = intPreferencesKey("app_pin_failed_attempts")
        val APP_PIN_LOCKED_UNTIL = longPreferencesKey("app_pin_locked_until")
        val APP_PIN_LOCKED_AT_ELAPSED = longPreferencesKey("app_pin_locked_at_elapsed")
        val APP_PIN_LOCKED_ELAPSED_UNTIL = longPreferencesKey("app_pin_locked_elapsed_until")
        val APP_PIN_LOCK_BOOT_COUNT = intPreferencesKey("app_pin_lock_boot_count")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_ENCRYPTED_KEY = stringPreferencesKey("ai_encrypted_key") // legacy single key, read as the primary provider's
        val AI_KEYS_ENC = stringPreferencesKey("ai_keys_enc") // Keystore-encrypted JSON {provider: key}
        val AI_KEY_PROVIDERS = stringSetPreferencesKey("ai_key_providers") // which providers have a key (no secrets)
        val LAST_SEEN_VERSION = stringPreferencesKey("last_seen_version") // for the "What's new" sheet after an update
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        val AI_CHAT_ENC = stringPreferencesKey("ai_chat_enc") // Keystore-encrypted JSON of recent AI chat turns
        val AI_CONSENT = booleanPreferencesKey("ai_consent")
        val AI_SHARE_CATEGORIES = booleanPreferencesKey("ai_share_categories")
        val AI_SHARE_BUDGETS = booleanPreferencesKey("ai_share_budgets")
        val AI_SHARE_DEBT = booleanPreferencesKey("ai_share_debt")
        val DEMO_DATA_LOADED = booleanPreferencesKey("demo_data_loaded")
        val SYNC_OUTBOX_ENABLED = booleanPreferencesKey("sync_outbox_enabled")
        val GMAIL_CONNECTED = booleanPreferencesKey("gmail_connected")
        val GMAIL_STATUS = stringPreferencesKey("gmail_status")
        val STATEMENT_IDENTITY_ENC = stringPreferencesKey("statement_identity_enc")
        val LOCKED_STATEMENT_BANKS = stringSetPreferencesKey("locked_statement_banks")
        val STATEMENT_BANKS_SEEN = stringSetPreferencesKey("statement_banks_seen")
        val MERCHANT_RULES = stringPreferencesKey("merchant_category_rules")
        val GOOGLE_NAME = stringPreferencesKey("google_name")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val GOOGLE_PHOTO = stringPreferencesKey("google_photo")
        val BIOMETRIC = booleanPreferencesKey("biometric_unlock")
        val IGNORE_MESSAGES_UNTIL = longPreferencesKey("ignore_messages_until")
        val IMPORT_HISTORY = stringPreferencesKey("import_history")
        val SYNC_FIXED_AT = longPreferencesKey("sync_fixed_at")
        val REMOVED_SEEN = booleanPreferencesKey("removed_entries_seen")
        val REMOVED_RESTORED = stringPreferencesKey("removed_entries_restored")
        val BACKUP_CONFIG = stringPreferencesKey("local_backup_config")
        val DRIVE_BACKUP = booleanPreferencesKey("drive_backup_enabled")
        val DRIVE_BACKUP_PASSPHRASE_ENC = stringPreferencesKey("drive_backup_passphrase_enc")
        val SPLITUP_TOKEN_ENC = stringPreferencesKey("splitup_token_enc")
        val MCP_SERVERS_ENC = stringPreferencesKey("mcp_servers_enc") // Keystore-encrypted JSON list, tokens included
        val GMAIL_CHECKED = longPreferencesKey("gmail_checked_millis")
        val TASKS_OFF = stringSetPreferencesKey("scheduled_tasks_off")
        fun taskMinutes(task: ScheduledTask) = intPreferencesKey("scheduled_minutes_${task.name}")
        fun taskRun(task: ScheduledTask) = stringPreferencesKey("scheduled_last_run_${task.name}")
        val SPLITUP_OWED = longPreferencesKey("splitup_owed_paise")
        val SPLITUP_OWE = longPreferencesKey("splitup_owe_paise")
        val SPLITUP_UPDATED = longPreferencesKey("splitup_updated_millis")
        val LAST_DRIVE_BACKUP = stringPreferencesKey("last_drive_backup")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val APP_FONT_CHOICE = stringPreferencesKey("app_font_choice")
        val REDUCE_MOTION_OVERRIDE = booleanPreferencesKey("reduce_motion_override")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TAX_PROFILE_JSON = stringPreferencesKey("tax_profile_json")
        val DISMISSED_RECURRING_KEYS = stringSetPreferencesKey("dismissed_recurring_keys")
        val DISMISSED_PRICE_ALERT_KEYS = stringSetPreferencesKey("dismissed_price_alert_keys")
        val NOTIFY_WARRANTY = booleanPreferencesKey("notify_warranty")
        val BACKUP_REMINDED_AT = longPreferencesKey("backup_reminded_at")
        val SHOWN_ALERT_KEYS = stringSetPreferencesKey("shown_alert_keys")
        val NOTIFY_PRICE_ALERTS = booleanPreferencesKey("notify_price_alerts")
        val WHATSAPP_BALANCE_IMPORT = booleanPreferencesKey("whatsapp_balance_import")
        val WHATSAPP_PENDING_BALANCES = stringPreferencesKey("whatsapp_pending_balances")
        val WHATSAPP_BALANCE_TIMESTAMPS = stringPreferencesKey("whatsapp_balance_timestamps")
        val NOTIFY_LOW_BALANCE = booleanPreferencesKey("notify_low_balance")
        val LOW_BALANCE_THRESHOLD = longPreferencesKey("low_balance_threshold_paise")
        val LOW_BALANCE_OVERRIDES = stringPreferencesKey("low_balance_account_overrides")
        val GMAIL_CARD_ALERTS = booleanPreferencesKey("gmail_card_alerts_enabled")
        val CARD_BILL_UPI_IDS = stringPreferencesKey("card_bill_upi_ids")
        val CREDIT_SCORES_ENC = stringPreferencesKey("credit_scores_json")
        val INSURANCE_POLICIES_JSON = stringPreferencesKey("insurance_policies_json")
        val NOTIFY_INSURANCE = booleanPreferencesKey("notify_insurance")
        val NOTIFY_BANK_FEES = booleanPreferencesKey("notify_bank_fees")
        val LOCAL_MCP_PORT = intPreferencesKey("local_mcp_port")
        val LOCAL_MCP_ALLOW_BALANCES = booleanPreferencesKey("local_mcp_allow_balances")
        val LOCAL_MCP_ALLOW_TX = booleanPreferencesKey("local_mcp_allow_transactions")
        val LOCAL_MCP_ALLOW_BILLS = booleanPreferencesKey("local_mcp_allow_bills")
        val LOCAL_MCP_TOKEN_ENC = stringPreferencesKey("local_mcp_token_enc")
        val SMS_CONSENT_GRANTED = booleanPreferencesKey("sms_consent_granted")
        val AUTO_LOCK_SECONDS = androidx.datastore.preferences.core.intPreferencesKey("auto_lock_seconds")
        val SETUP_PAGE = stringPreferencesKey("setup_page")
        val SETUP_REMINDER = booleanPreferencesKey("setup_reminder")
        val HIDE_NOTIFICATION_AMOUNTS = booleanPreferencesKey("hide_notification_amounts")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PAYEE_RULES_JSON = stringPreferencesKey("payee_rules_json")
        const val STATEMENT_TPL_PREFIX = "statement_tpl_"
    }

    val preferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val provider = prefs[Keys.AI_PROVIDER]?.let {
            runCatching { AiProviderType.valueOf(it) }.getOrNull()
        } ?: AiProviderType.GEMINI

        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let {
                runCatching { AccentPalette.valueOf(it) }.getOrNull()
            } ?: AccentPalette.EMERALD_TEAL,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            autoPostHighConfidence = true, // confident bank alerts always post; unclear ones wait in Review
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
            hasDecoyPin = !prefs[Keys.APP_DECOY_PIN_HASH].isNullOrEmpty(),
            // Until the user makes an explicit choice, follow App lock: it defaults to on with the lock.
            screenshotBlockingEnabled = prefs[Keys.BLOCK_SCREENSHOTS] ?: (prefs[Keys.APP_LOCK_ENABLED] ?: false),
            aiEnabled = prefs[Keys.AI_ENABLED] ?: false,
            aiProvider = provider,
            aiModelName = prefs[Keys.AI_MODEL]?.takeIf { it.isNotBlank() } ?: provider.defaultModel,
            aiBaseUrl = prefs[Keys.AI_BASE_URL]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl,
            hasAiKey = !prefs[Keys.AI_ENCRYPTED_KEY].isNullOrEmpty() || !prefs[Keys.AI_KEY_PROVIDERS].isNullOrEmpty(),
            aiKeyProviders = (prefs[Keys.AI_KEY_PROVIDERS].orEmpty().mapNotNull { n -> AiProviderType.entries.firstOrNull { it.name == n } } +
                listOfNotNull(provider.takeIf { !prefs[Keys.AI_ENCRYPTED_KEY].isNullOrEmpty() })).toSet(),
            aiConsentGranted = prefs[Keys.AI_CONSENT] ?: false,
            aiShareCategories = prefs[Keys.AI_SHARE_CATEGORIES] ?: true,
            aiShareBudgets = prefs[Keys.AI_SHARE_BUDGETS] ?: true,
            aiShareDebt = prefs[Keys.AI_SHARE_DEBT] ?: false,
            demoDataLoaded = prefs[Keys.DEMO_DATA_LOADED] ?: false,
            syncOutboxEnabled = prefs[Keys.SYNC_OUTBOX_ENABLED] ?: false,
            gmailConnected = prefs[Keys.GMAIL_CONNECTED] ?: false,
            gmailStatus = prefs[Keys.GMAIL_STATUS].orEmpty(),
            hasStatementIdentity = !prefs[Keys.STATEMENT_IDENTITY_ENC].isNullOrEmpty(),
            lockedStatementBanks = prefs[Keys.LOCKED_STATEMENT_BANKS] ?: emptySet(),
            statementBanksSeen = prefs[Keys.STATEMENT_BANKS_SEEN] ?: emptySet(),
            statementTemplateKeys = prefs.asMap().keys.map { it.name }
                .filter { it.startsWith(Keys.STATEMENT_TPL_PREFIX) }.map { it.removePrefix(Keys.STATEMENT_TPL_PREFIX) }.toSet(),
            googleName = prefs[Keys.GOOGLE_NAME].orEmpty(),
            googleEmail = prefs[Keys.GOOGLE_EMAIL].orEmpty(),
            googlePhotoUrl = prefs[Keys.GOOGLE_PHOTO].orEmpty(),
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            driveBackupEnabled = prefs[Keys.DRIVE_BACKUP] ?: false,
            ignoreMessagesUntilMillis = prefs[Keys.IGNORE_MESSAGES_UNTIL] ?: 0L,
            localBackupDays = com.example.platform.backup.BackupConfig.decode(prefs[Keys.BACKUP_CONFIG]).everyDays,
            gmailCheckedMillis = prefs[Keys.GMAIL_CHECKED] ?: 0L,
            tasksOff = prefs[Keys.TASKS_OFF] ?: emptySet(),
            taskMinutes = ScheduledTask.entries.mapNotNull { t -> prefs[Keys.taskMinutes(t)]?.let { t.name to it } }.toMap(),
            taskRuns = ScheduledTask.entries.mapNotNull { t -> prefs[Keys.taskRun(t)]?.let { t.name to it } }.toMap(),
            hasSplitupToken = !prefs[Keys.SPLITUP_TOKEN_ENC].isNullOrEmpty(),
            splitup = SplitupTotals(prefs[Keys.SPLITUP_OWED] ?: 0L, prefs[Keys.SPLITUP_OWE] ?: 0L, prefs[Keys.SPLITUP_UPDATED] ?: 0L),
            hasDriveBackupPassphrase = !prefs[Keys.DRIVE_BACKUP_PASSPHRASE_ENC].isNullOrEmpty(),
            lastDriveBackup = prefs[Keys.LAST_DRIVE_BACKUP].orEmpty(),
            amoledBlackEnabled = false, // removed from UI; always standard dark
            appFontChoice = prefs[Keys.APP_FONT_CHOICE]?.takeIf { it.isNotBlank() } ?: "default",
            reduceMotionOverride = false, // removed from UI; system animator scale still respected
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            taxProfileJson = prefs[Keys.TAX_PROFILE_JSON].orEmpty(),
            dismissedRecurringKeys = prefs[Keys.DISMISSED_RECURRING_KEYS] ?: emptySet(),
            dismissedPriceAlertKeys = prefs[Keys.DISMISSED_PRICE_ALERT_KEYS] ?: emptySet(),
            notifyWarrantyReminders = prefs[Keys.NOTIFY_WARRANTY] ?: true,
            notifyPriceAlerts = prefs[Keys.NOTIFY_PRICE_ALERTS] ?: true,
            whatsappBalanceImportEnabled = prefs[Keys.WHATSAPP_BALANCE_IMPORT] ?: true,
            pendingWhatsAppBalances = prefs[Keys.WHATSAPP_PENDING_BALANCES]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<List<PendingWhatsAppBalance>>(raw) }.getOrNull() }
                .orEmpty(),
            whatsappBalanceTimestamps = prefs[Keys.WHATSAPP_BALANCE_TIMESTAMPS]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
                .orEmpty(),
            notifyLowBalanceAlerts = prefs[Keys.NOTIFY_LOW_BALANCE] ?: true,
            lowBalanceThresholdPaise = (prefs[Keys.LOW_BALANCE_THRESHOLD] ?: 500_000L).coerceAtLeast(0L),
            lowBalanceAccountOverrides = prefs[Keys.LOW_BALANCE_OVERRIDES]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
                .orEmpty(),
            gmailCardAlertsEnabled = prefs[Keys.GMAIL_CARD_ALERTS] ?: false,
            cardBillUpiIds = prefs[Keys.CARD_BILL_UPI_IDS]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
                .orEmpty(),
            creditScoreJson = prefs[Keys.CREDIT_SCORES_ENC].orEmpty(),
            insurancePoliciesJson = prefs[Keys.INSURANCE_POLICIES_JSON].orEmpty(),
            notifyInsuranceReminders = prefs[Keys.NOTIFY_INSURANCE] ?: true,
            notifyBankFeeAlerts = prefs[Keys.NOTIFY_BANK_FEES] ?: true,
            localMcpPort = (prefs[Keys.LOCAL_MCP_PORT] ?: 8765).coerceIn(1024, 65535),
            localMcpAllowBalances = prefs[Keys.LOCAL_MCP_ALLOW_BALANCES] ?: true,
            localMcpAllowTransactions = prefs[Keys.LOCAL_MCP_ALLOW_TX] ?: true,
            localMcpAllowBills = prefs[Keys.LOCAL_MCP_ALLOW_BILLS] ?: true,
            hasLocalMcpToken = !prefs[Keys.LOCAL_MCP_TOKEN_ENC].isNullOrEmpty(),
            smsConsentGranted = prefs[Keys.SMS_CONSENT_GRANTED] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            setupPage = prefs[Keys.SETUP_PAGE].orEmpty(),
            setupReminder = prefs[Keys.SETUP_REMINDER] ?: false,
            autoLockSeconds = prefs[Keys.AUTO_LOCK_SECONDS]?.takeIf { it in com.example.core.security.AppLockSession.CHOICES } ?: com.example.core.security.AppLockSession.DEFAULT_SECONDS,
            hideNotificationAmounts = prefs[Keys.HIDE_NOTIFICATION_AMOUNTS] ?: false,
            // Before the first new-style rule is saved, show the ones learned by older versions.
            payeeRulesJson = prefs[Keys.PAYEE_RULES_JSON].orEmpty().ifEmpty {
                payeeRules(prefs).takeIf { it.isNotEmpty() }?.let(com.example.domain.engine.PayeeRuleEngine::encodeRules).orEmpty()
            }
        )
    }

    suspend fun setTaxProfileJson(json: String) {
        dataStore.edit { it[Keys.TAX_PROFILE_JSON] = json }
    }

    suspend fun dismissRecurringSuggestion(key: String) {
        dataStore.edit { prefs ->
            prefs[Keys.DISMISSED_RECURRING_KEYS] = (prefs[Keys.DISMISSED_RECURRING_KEYS] ?: emptySet()) + key
        }
    }

    /** Returns the [active] alerts not shown before and remembers them. Alerts no longer active are forgotten. */
    suspend fun recordShownAlerts(active: Set<String>): Set<String> {
        var fresh = emptySet<String>()
        dataStore.edit { prefs ->
            fresh = active - prefs[Keys.SHOWN_ALERT_KEYS].orEmpty()
            prefs[Keys.SHOWN_ALERT_KEYS] = active
        }
        return fresh
    }

    /** Remembers [now] as the time of the backup reminder if [due] says so for the last one. In one step, so two checks can't both remind. */
    suspend fun claimBackupReminder(now: Long, due: (lastRemindedAt: Long) -> Boolean): Boolean {
        var claimed = false
        dataStore.edit { prefs ->
            claimed = due(prefs[Keys.BACKUP_REMINDED_AT] ?: 0L)
            if (claimed) prefs[Keys.BACKUP_REMINDED_AT] = now
        }
        return claimed
    }

    suspend fun dismissPriceAlert(key: String) {
        dataStore.edit { prefs ->
            prefs[Keys.DISMISSED_PRICE_ALERT_KEYS] = (prefs[Keys.DISMISSED_PRICE_ALERT_KEYS] ?: emptySet()) + key
        }
    }

    suspend fun setNotifyWarrantyReminders(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFY_WARRANTY] = enabled }
    }

    suspend fun setNotifyPriceAlerts(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFY_PRICE_ALERTS] = enabled }
    }

    suspend fun setNotifyLowBalanceAlerts(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFY_LOW_BALANCE] = enabled }
    }

    suspend fun setLowBalanceThresholdPaise(paise: Long) {
        dataStore.edit { it[Keys.LOW_BALANCE_THRESHOLD] = paise.coerceAtLeast(0L) }
    }

    suspend fun setLowBalanceAccountOverride(accountId: String, thresholdPaise: Long?) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.LOW_BALANCE_OVERRIDES]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
                .orEmpty()
                .toMutableMap()
            if (thresholdPaise == null) current.remove(accountId) else current[accountId] = thresholdPaise.coerceAtLeast(0L)
            prefs[Keys.LOW_BALANCE_OVERRIDES] = pendingBalanceJson.encodeToString(current)
        }
    }

    suspend fun setGmailCardAlertsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GMAIL_CARD_ALERTS] = enabled }
    }

    suspend fun setCardBillUpiId(cardId: String, upiId: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.CARD_BILL_UPI_IDS]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
                .orEmpty()
                .toMutableMap()
            val cleaned = upiId.trim()
            if (cleaned.isBlank()) current.remove(cardId) else current[cardId] = cleaned
            prefs[Keys.CARD_BILL_UPI_IDS] = pendingBalanceJson.encodeToString(current)
        }
    }

    suspend fun setCreditScoreJson(json: String) {
        dataStore.edit { it[Keys.CREDIT_SCORES_ENC] = json }
    }

    suspend fun setInsurancePoliciesJson(json: String) {
        dataStore.edit { it[Keys.INSURANCE_POLICIES_JSON] = json }
    }

    suspend fun setNotifyInsuranceReminders(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFY_INSURANCE] = enabled }
    }

    suspend fun setNotifyBankFeeAlerts(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFY_BANK_FEES] = enabled }
    }

    suspend fun setLocalMcpScopes(allowBalances: Boolean, allowTransactions: Boolean, allowBills: Boolean) {
        dataStore.edit {
            it[Keys.LOCAL_MCP_ALLOW_BALANCES] = allowBalances
            it[Keys.LOCAL_MCP_ALLOW_TX] = allowTransactions
            it[Keys.LOCAL_MCP_ALLOW_BILLS] = allowBills
        }
    }

    suspend fun setLocalMcpPort(port: Int) {
        dataStore.edit { it[Keys.LOCAL_MCP_PORT] = port.coerceIn(1024, 65535) }
    }

    suspend fun getLocalMcpToken(): String? = dataStore.data.first()[Keys.LOCAL_MCP_TOKEN_ENC]
        ?.let { runCatching { KeystoreCryptoManager.decrypt(it) }.getOrNull() }?.takeIf { it.length >= 16 }

    suspend fun getOrCreateLocalMcpToken(): String = getLocalMcpToken() ?: rotateLocalMcpToken()

    suspend fun rotateLocalMcpToken(): String {
        val bytes = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
        val token = "ofm_" + android.util.Base64.encodeToString(
            bytes,
            android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
        )
        val encrypted = KeystoreCryptoManager.encrypt(token)
        check(encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store MCP server token." }
        dataStore.edit { it[Keys.LOCAL_MCP_TOKEN_ENC] = encrypted }
        return token
    }

    suspend fun setWhatsAppBalanceImportEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.WHATSAPP_BALANCE_IMPORT] = enabled
            if (!enabled) prefs.remove(Keys.WHATSAPP_PENDING_BALANCES)
        }
    }

    /** Queues a WhatsApp balance for confirmation, keeping only the latest candidate per account. */
    suspend fun addPendingWhatsAppBalance(candidate: PendingWhatsAppBalance) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.WHATSAPP_PENDING_BALANCES]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<List<PendingWhatsAppBalance>>(raw) }.getOrNull() }
                .orEmpty()
            val updated = (current.filterNot { it.accountId == candidate.accountId } + candidate).takeLast(8)
            prefs[Keys.WHATSAPP_PENDING_BALANCES] = pendingBalanceJson.encodeToString(updated)
        }
    }

    suspend fun removePendingWhatsAppBalance(accountId: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.WHATSAPP_PENDING_BALANCES]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<List<PendingWhatsAppBalance>>(raw) }.getOrNull() }
                .orEmpty()
            val updated = current.filterNot { it.accountId == accountId }
            if (updated.isEmpty()) prefs.remove(Keys.WHATSAPP_PENDING_BALANCES)
            else prefs[Keys.WHATSAPP_PENDING_BALANCES] = pendingBalanceJson.encodeToString(updated)
        }
    }

    /** Records the latest confirmed balance snapshot timestamp so older SMS cannot overwrite it. */
    suspend fun recordConfirmedBalanceTimestamp(accountId: String, timestampMillis: Long) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.WHATSAPP_BALANCE_TIMESTAMPS]
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { pendingBalanceJson.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
                .orEmpty()
            val prev = current[accountId]
            if (prev == null || timestampMillis > prev) {
                prefs[Keys.WHATSAPP_BALANCE_TIMESTAMPS] = pendingBalanceJson.encodeToString(current + (accountId to timestampMillis))
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setHideBalances(hide: Boolean) {
        dataStore.edit { it[Keys.HIDE_BALANCES] = hide }
    }

    suspend fun setAutoPostHighConfidence(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_POST_HIGH_CONF] = enabled }
    }

    suspend fun toggleNotificationPackage(packageName: String, enabled: Boolean) {
        dataStore.edit { prefs ->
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
        dataStore.edit { prefs ->
            budget?.let { prefs[Keys.NOTIFY_BUDGET] = it }
            emi?.let { prefs[Keys.NOTIFY_EMI] = it }
            card?.let { prefs[Keys.NOTIFY_CARD] = it }
            recurring?.let { prefs[Keys.NOTIFY_RECURRING] = it }
            goal?.let { prefs[Keys.NOTIFY_GOAL] = it }
            salary?.let { prefs[Keys.NOTIFY_SALARY] = it }
        }
    }

    suspend fun setAppLockPin(pin: String?) {
        dataStore.edit { prefs ->
            if (pin.isNullOrBlank()) {
                prefs[Keys.APP_LOCK_ENABLED] = false
                prefs.remove(Keys.APP_PIN_HASH)
                prefs.remove(Keys.APP_DECOY_PIN_HASH)
                // A later PIN starts without fingerprint unlock; it has to be turned on again with a fingerprint check.
                prefs.remove(Keys.BIOMETRIC)
            } else {
                prefs[Keys.APP_PIN_HASH] = PinHasher.hash(pin)
                prefs[Keys.APP_LOCK_ENABLED] = true
                val existingDecoy = prefs[Keys.APP_DECOY_PIN_HASH]
                if (existingDecoy != null && PinHasher.verify(pin, existingDecoy) is PinHasher.VerifyResult.Success) {
                    prefs.remove(Keys.APP_DECOY_PIN_HASH)
                }
            }
            prefs.remove(Keys.APP_PIN_FAILED_ATTEMPTS)
            prefs.remove(Keys.APP_PIN_LOCKED_UNTIL)
            prefs.remove(Keys.APP_PIN_LOCKED_AT_ELAPSED)
            prefs.remove(Keys.APP_PIN_LOCKED_ELAPSED_UNTIL)
            prefs.remove(Keys.APP_PIN_LOCK_BOOT_COUNT)
        }
    }

    /** Stores a separate decoy PIN; returns false if it matches the primary PIN. */
    suspend fun setDecoyPin(pin: String?): Boolean {
        if (pin.isNullOrBlank()) {
            dataStore.edit { it.remove(Keys.APP_DECOY_PIN_HASH) }
            return true
        }
        var rejected = false
        dataStore.edit { prefs ->
            val primaryHash = prefs[Keys.APP_PIN_HASH]
            if (primaryHash != null && PinHasher.verify(pin, primaryHash) is PinHasher.VerifyResult.Success) {
                rejected = true
                return@edit
            }
            prefs[Keys.APP_DECOY_PIN_HASH] = PinHasher.hash(pin)
        }
        return !rejected
    }

    suspend fun setScreenshotBlockingEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BLOCK_SCREENSHOTS] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun verifyPin(pin: String): Boolean =
        verifyPinDetailed(pin) is PinVerification.Success

    /**
     * Verifies a primary or decoy PIN and applies failed-attempt lockout. Legacy hashes are upgraded
     * to PBKDF2 in place so existing users keep their PIN without a reset.
     */
    suspend fun verifyPinDetailed(
        pin: String,
        wallClockMillis: () -> Long = System::currentTimeMillis,
        elapsedClockMillis: () -> Long = android.os.SystemClock::elapsedRealtime
    ): PinVerification {
        var result: PinVerification = PinVerification.Failure(0, 0L)
        val bootCount = runCatching {
            android.provider.Settings.Global.getInt(
                context.contentResolver,
                android.provider.Settings.Global.BOOT_COUNT,
                -1
            )
        }.getOrDefault(-1)
        dataStore.edit { prefs ->
            val now = wallClockMillis()
            val elapsedNow = elapsedClockMillis()
            val wallRemaining = ((prefs[Keys.APP_PIN_LOCKED_UNTIL] ?: 0L) - now).coerceAtLeast(0L)
            val lockedAtElapsed = prefs[Keys.APP_PIN_LOCKED_AT_ELAPSED] ?: 0L
            val lockedUntilElapsed = prefs[Keys.APP_PIN_LOCKED_ELAPSED_UNTIL] ?: 0L
            val savedBoot = prefs[Keys.APP_PIN_LOCK_BOOT_COUNT] ?: -1
            val sameBoot = savedBoot == bootCount && lockedUntilElapsed > 0L && elapsedNow >= lockedAtElapsed
            val monotonicRemaining = if (sameBoot) (lockedUntilElapsed - elapsedNow).coerceAtLeast(0L) else 0L
            // Within the same boot, elapsedRealtime() is authoritative (immune to wall-clock changes);
            // fall back to wall-clock only across reboots when elapsedRealtime() resets.
            val lockRemaining = if (sameBoot) monotonicRemaining else wallRemaining
            if (lockRemaining > 0L) {
                result = PinVerification.Failure(0, lockRemaining)
                return@edit
            }
            val primarySaved = prefs[Keys.APP_PIN_HASH]
            val decoySaved = prefs[Keys.APP_DECOY_PIN_HASH]
            if (primarySaved == null && decoySaved == null) {
                result = PinVerification.Failure(0, 0L)
                return@edit
            }
            val primaryCheck = primarySaved?.let { PinHasher.verify(pin, it) }
            if (primaryCheck is PinHasher.VerifyResult.Success) {
                if (primaryCheck.needsUpgrade) prefs[Keys.APP_PIN_HASH] = PinHasher.hash(pin)
                prefs.remove(Keys.APP_PIN_FAILED_ATTEMPTS)
                prefs.remove(Keys.APP_PIN_LOCKED_UNTIL)
                prefs.remove(Keys.APP_PIN_LOCKED_AT_ELAPSED)
                prefs.remove(Keys.APP_PIN_LOCKED_ELAPSED_UNTIL)
                prefs.remove(Keys.APP_PIN_LOCK_BOOT_COUNT)
                result = PinVerification.Success(primaryCheck.needsUpgrade, isDecoy = false)
                return@edit
            }
            val decoyCheck = decoySaved?.let { PinHasher.verify(pin, it) }
            if (decoyCheck is PinHasher.VerifyResult.Success) {
                if (decoyCheck.needsUpgrade) prefs[Keys.APP_DECOY_PIN_HASH] = PinHasher.hash(pin)
                prefs.remove(Keys.APP_PIN_FAILED_ATTEMPTS)
                prefs.remove(Keys.APP_PIN_LOCKED_UNTIL)
                prefs.remove(Keys.APP_PIN_LOCKED_AT_ELAPSED)
                prefs.remove(Keys.APP_PIN_LOCKED_ELAPSED_UNTIL)
                prefs.remove(Keys.APP_PIN_LOCK_BOOT_COUNT)
                result = PinVerification.Success(decoyCheck.needsUpgrade, isDecoy = true)
                return@edit
            }
            val attempts = (prefs[Keys.APP_PIN_FAILED_ATTEMPTS] ?: 0) + 1
            prefs[Keys.APP_PIN_FAILED_ATTEMPTS] = attempts
            val delay = PinHasher.lockDelayMillis(attempts)
            if (delay > 0) {
                prefs[Keys.APP_PIN_LOCKED_UNTIL] = now + delay
                prefs[Keys.APP_PIN_LOCKED_AT_ELAPSED] = elapsedNow
                prefs[Keys.APP_PIN_LOCKED_ELAPSED_UNTIL] = elapsedNow + delay
                prefs[Keys.APP_PIN_LOCK_BOOT_COUNT] = bootCount
            }
            result = PinVerification.Failure(
                remainingAttempts = (PinHasher.MAX_ATTEMPTS - attempts).coerceAtLeast(0),
                lockRemainingMillis = delay
            )
        }
        return result
    }

    /**
     * Saves AI settings. [newKeys] adds or replaces keys per provider, [removedKeys] deletes them;
     * all keys live in one Keystore-encrypted JSON blob. The model is no longer stored: the newest
     * one is picked at call time.
     */
    suspend fun saveAiConfig(
        enabled: Boolean,
        primary: AiProviderType,
        baseUrl: String,
        newKeys: Map<AiProviderType, String>,
        removedKeys: Set<AiProviderType>,
        consentGranted: Boolean,
        shareCategories: Boolean,
        shareBudgets: Boolean,
        shareDebt: Boolean
    ) {
        val keys = (getAiKeys() - removedKeys + newKeys.mapValues { it.value.trim() }).filterValues { it.isNotBlank() }
        val encryptedKeys = if (keys.isEmpty()) {
            ""
        } else {
            val payload = org.json.JSONObject().apply { keys.forEach { (p, k) -> put(p.name, k) } }.toString()
            KeystoreCryptoManager.encrypt(payload).also {
                check(it.isNotEmpty()) { "Android Keystore unavailable; cannot store API keys." }
            }
        }
        dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = enabled
            prefs[Keys.AI_PROVIDER] = primary.name
            prefs[Keys.AI_BASE_URL] = baseUrl.ifBlank { primary.defaultBaseUrl }
            if (encryptedKeys.isEmpty()) prefs.remove(Keys.AI_KEYS_ENC) else prefs[Keys.AI_KEYS_ENC] = encryptedKeys
            prefs[Keys.AI_KEY_PROVIDERS] = keys.keys.map { it.name }.toSet()
            prefs.remove(Keys.AI_ENCRYPTED_KEY) // migrated into AI_KEYS_ENC
            prefs[Keys.AI_CONSENT] = consentGranted
            prefs[Keys.AI_SHARE_CATEGORIES] = shareCategories
            prefs[Keys.AI_SHARE_BUDGETS] = shareBudgets
            prefs[Keys.AI_SHARE_DEBT] = shareDebt
        }
    }

    suspend fun disconnectAi() {
        dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = false
            prefs[Keys.AI_CONSENT] = false
            prefs.remove(Keys.AI_ENCRYPTED_KEY)
            prefs.remove(Keys.AI_KEYS_ENC)
            prefs.remove(Keys.AI_KEY_PROVIDERS)
            prefs.remove(Keys.AI_CHAT_ENC)
        }
    }

    suspend fun lastSeenVersion(): String = dataStore.data.first()[Keys.LAST_SEEN_VERSION].orEmpty()
    suspend fun setLastSeenVersion(v: String) { dataStore.edit { it[Keys.LAST_SEEN_VERSION] = v } }
    suspend fun dismissedUpdateTag(): String = dataStore.data.first()[Keys.DISMISSED_UPDATE_TAG].orEmpty()
    suspend fun setDismissedUpdateTag(tag: String) { dataStore.edit { it[Keys.DISMISSED_UPDATE_TAG] = tag } }

    /** The AI chat (recent turns) as JSON, decrypted; empty when none. */
    suspend fun loadAiChat(): String =
        dataStore.data.first()[Keys.AI_CHAT_ENC]?.takeIf { it.isNotBlank() }
            ?.let { runCatching { KeystoreCryptoManager.decrypt(it) }.getOrNull() }.orEmpty()

    suspend fun saveAiChat(json: String) {
        if (json.isBlank()) {
            dataStore.edit { it.remove(Keys.AI_CHAT_ENC) }
            return
        }
        val encrypted = KeystoreCryptoManager.encrypt(json)
        check(encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store encrypted AI chat." }
        dataStore.edit { it[Keys.AI_CHAT_ENC] = encrypted }
    }

    /** Every saved API key by provider (decrypted, on-device only). A legacy single key counts as the primary's. */
    suspend fun getAiKeys(): Map<AiProviderType, String> {
        val prefs = dataStore.data.first()
        val map = mutableMapOf<AiProviderType, String>()
        prefs[Keys.AI_KEYS_ENC]?.takeIf { it.isNotBlank() }?.let { enc ->
            runCatching {
                val decrypted = KeystoreCryptoManager.decrypt(enc).takeIf { it.isNotEmpty() } ?: return@let
                val o = org.json.JSONObject(decrypted)
                o.keys().forEach { n -> AiProviderType.entries.firstOrNull { it.name == n }?.let { map[it] = o.getString(n) } }
            }
        }
        prefs[Keys.AI_ENCRYPTED_KEY]?.takeIf { it.isNotBlank() }?.let { legacy ->
            KeystoreCryptoManager.decrypt(legacy).takeIf { it.isNotBlank() }?.let {
                val primary = AiProviderType.entries.firstOrNull { p -> p.name == prefs[Keys.AI_PROVIDER] } ?: AiProviderType.GEMINI
                map.putIfAbsent(primary, it)
            }
        }
        return map.filterValues { it.isNotBlank() }
    }

    suspend fun setDemoDataLoaded(loaded: Boolean) {
        dataStore.edit { it[Keys.DEMO_DATA_LOADED] = loaded }
    }

    suspend fun setSmsConsentGranted(granted: Boolean) {
        dataStore.edit { it[Keys.SMS_CONSENT_GRANTED] = granted }
    }

    suspend fun setGmailConnected(connected: Boolean) {
        dataStore.edit { it[Keys.GMAIL_CONNECTED] = connected }
    }

    suspend fun setGmailStatus(status: String) {
        dataStore.edit { it[Keys.GMAIL_STATUS] = status }
    }

    suspend fun setGmailChecked(millis: Long) {
        dataStore.edit { it[Keys.GMAIL_CHECKED] = millis }
    }

    suspend fun setTaskEnabled(task: ScheduledTask, enabled: Boolean) {
        dataStore.edit { it[Keys.TASKS_OFF] = it[Keys.TASKS_OFF].orEmpty().let { off -> if (enabled) off - task.name else off + task.name } }
    }

    suspend fun setTaskMinutes(task: ScheduledTask, minutes: Int) {
        dataStore.edit { it[Keys.taskMinutes(task)] = minutes.coerceIn(0, 1439) }
    }

    suspend fun recordTaskRun(task: ScheduledTask, result: String) {
        dataStore.edit { it[Keys.taskRun(task)] = "${System.currentTimeMillis()}|$result" }
    }

    /** Name and DOB (DDMMYYYY) used only on-device to unlock statement PDFs; stored Keystore-encrypted. */
    suspend fun saveStatementIdentity(name: String, dobDdMmYyyy: String) {
        val plain = "${name.trim()}|${dobDdMmYyyy.filter(Char::isDigit)}"
        val encrypted = KeystoreCryptoManager.encrypt(plain)
        check(encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store statement identity." }
        dataStore.edit {
            it[Keys.STATEMENT_IDENTITY_ENC] = encrypted
        }
    }

    suspend fun getStatementIdentity(): Pair<String, String>? {
        val enc = dataStore.data.first()[Keys.STATEMENT_IDENTITY_ENC].orEmpty()
        if (enc.isEmpty()) return null
        val plain = runCatching { KeystoreCryptoManager.decrypt(enc) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        return plain.substringBefore('|') to plain.substringAfter('|', "")
    }

    suspend fun setLockedStatementBanks(codes: Set<String>) {
        dataStore.edit { it[Keys.LOCKED_STATEMENT_BANKS] = codes }
    }

    suspend fun setStatementBanksSeen(codes: Set<String>) {
        dataStore.edit { it[Keys.STATEMENT_BANKS_SEEN] = codes }
    }

    /** Password recipe (e.g. "{NAME4}{last4}") for one bank + kind ("CARD"/"ACCOUNT"), Keystore-encrypted. Blank clears it. */
    suspend fun setStatementTemplate(bankCode: String, kind: String, template: String) {
        val key = stringPreferencesKey(Keys.STATEMENT_TPL_PREFIX + bankCode + "_" + kind)
        dataStore.edit {
            if (template.isBlank()) it.remove(key) else it[key] = KeystoreCryptoManager.encrypt(template)
        }
    }

    /** "CODE_KIND" to recipe. */
    suspend fun getStatementTemplates(): Map<String, String> =
        dataStore.data.first().asMap().mapNotNull { (k, v) ->
            if (!k.name.startsWith(Keys.STATEMENT_TPL_PREFIX)) return@mapNotNull null
            val enc = v as? String ?: return@mapNotNull null
            val tpl = runCatching { KeystoreCryptoManager.decrypt(enc) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            k.name.removePrefix(Keys.STATEMENT_TPL_PREFIX) to tpl
        }.toMap()

    /** Merchant key to category id, learned from the user's own categorisations. */
    suspend fun getMerchantRules(): Map<String, String> {
        val raw = dataStore.data.first()[Keys.MERCHANT_RULES].orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val o = org.json.JSONObject(raw)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    suspend fun putMerchantRule(merchantKey: String, categoryId: String) {
        val rules = getMerchantRules() + (merchantKey to categoryId)
        dataStore.edit { it[Keys.MERCHANT_RULES] = org.json.JSONObject(rules).toString() }
    }

    /** Full smart payee/UPI rules (category, tags, clean alias, source, hit count), merged with legacy rules. */
    suspend fun getPayeeRules(): Map<String, com.example.domain.engine.PayeeRule> = payeeRules(dataStore.data.first())

    private fun payeeRules(prefs: Preferences): Map<String, com.example.domain.engine.PayeeRule> {
        val legacyRaw = prefs[Keys.MERCHANT_RULES].orEmpty()
        val legacy = if (legacyRaw.isBlank()) emptyMap() else runCatching {
            val o = org.json.JSONObject(legacyRaw)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        return com.example.domain.engine.PayeeRuleEngine.decodeRules(prefs[Keys.PAYEE_RULES_JSON].orEmpty(), legacy)
    }

    /** [replace] keeps exactly what the user edited, so cleared tags or names stay cleared. */
    suspend fun putPayeeRule(rule: com.example.domain.engine.PayeeRule, replace: Boolean = false) {
        dataStore.edit {
            val current = payeeRules(it).toMutableMap()
            val merged = if (replace) rule else com.example.domain.engine.PayeeRuleEngine.mergeRule(current[rule.key], rule)
            current[rule.key] = merged
            it[Keys.PAYEE_RULES_JSON] = com.example.domain.engine.PayeeRuleEngine.encodeRules(current)
            if (!merged.categoryId.isNullOrBlank()) {
                val legacyRaw = it[Keys.MERCHANT_RULES].orEmpty()
                val legacyObj = if (legacyRaw.isBlank()) org.json.JSONObject() else runCatching { org.json.JSONObject(legacyRaw) }.getOrDefault(org.json.JSONObject())
                legacyObj.put(merged.key, merged.categoryId)
                it[Keys.MERCHANT_RULES] = legacyObj.toString()
            }
        }
    }

    suspend fun deletePayeeRule(key: String) {
        dataStore.edit {
            val current = payeeRules(it).toMutableMap()
            current.remove(key)
            it[Keys.PAYEE_RULES_JSON] = com.example.domain.engine.PayeeRuleEngine.encodeRules(current)
            val legacyRaw = it[Keys.MERCHANT_RULES].orEmpty()
            if (legacyRaw.isNotBlank()) {
                val legacyObj = runCatching { org.json.JSONObject(legacyRaw) }.getOrNull()
                legacyObj?.remove(key)
                if (legacyObj != null) it[Keys.MERCHANT_RULES] = legacyObj.toString()
            }
        }
    }

    suspend fun setGoogleProfile(name: String, email: String, photoUrl: String?) {
        dataStore.edit {
            it[Keys.GOOGLE_NAME] = name
            it[Keys.GOOGLE_EMAIL] = email
            if (photoUrl.isNullOrBlank()) it.remove(Keys.GOOGLE_PHOTO) else it[Keys.GOOGLE_PHOTO] = photoUrl
        }
    }

    suspend fun clearGoogleProfile() {
        dataStore.edit {
            it.remove(Keys.GOOGLE_NAME); it.remove(Keys.GOOGLE_EMAIL); it.remove(Keys.GOOGLE_PHOTO)
        }
    }

    suspend fun setBiometricEnabled(on: Boolean) { dataStore.edit { it[Keys.BIOMETRIC] = on } }
    /** Settings that hold the user's own data and belong in a backup. Nothing secret is on this list. */
    private val backedUp = mapOf(
        "payeeRules" to Keys.PAYEE_RULES_JSON,
        "insurancePolicies" to Keys.INSURANCE_POLICIES_JSON,
        "taxProfile" to Keys.TAX_PROFILE_JSON,
        "balanceTimes" to Keys.WHATSAPP_BALANCE_TIMESTAMPS
    )

    suspend fun backupSettings(): Map<String, String> = dataStore.data.first().let { prefs ->
        backedUp.mapNotNull { (name, key) -> prefs[key]?.takeIf { it.isNotBlank() }?.let { name to it } }.toMap()
    }

    /** With [replace] the backup's values win; otherwise they only fill what is empty here. */
    suspend fun restoreSettings(values: Map<String, String>, replace: Boolean, clearMissing: Boolean = false) {
        dataStore.edit { prefs ->
            backedUp.forEach { (name, key) ->
                val value = values[name]
                if (value != null) { if (replace || prefs[key].isNullOrBlank()) prefs[key] = value }
                else if (clearMissing) prefs.remove(key)
            }
        }
    }

    val backupConfig: Flow<com.example.platform.backup.BackupConfig> = dataStore.data.map { com.example.platform.backup.BackupConfig.decode(it[Keys.BACKUP_CONFIG]) }
    suspend fun updateBackupConfig(change: (com.example.platform.backup.BackupConfig) -> com.example.platform.backup.BackupConfig) {
        dataStore.edit { it[Keys.BACKUP_CONFIG] = change(com.example.platform.backup.BackupConfig.decode(it[Keys.BACKUP_CONFIG])).encode() }
    }

    suspend fun setIgnoreMessagesUntil(millis: Long) { dataStore.edit { it[Keys.IGNORE_MESSAGES_UNTIL] = millis } }

    /** When this phone first ran a version whose sync no longer deletes typed entries. Later deletions are the user's own. */
    suspend fun markSyncFixed(now: Long = System.currentTimeMillis()) { dataStore.edit { if (it[Keys.SYNC_FIXED_AT] == null) it[Keys.SYNC_FIXED_AT] = now } }
    suspend fun syncFixedAt(): Long = dataStore.data.first()[Keys.SYNC_FIXED_AT] ?: 0L

    /** The user has opened the list of removed entries, so Home doesn't point to it any more. */
    val removedEntriesSeen: Flow<Boolean> = dataStore.data.map { it[Keys.REMOVED_SEEN] ?: false }
    suspend fun setRemovedEntriesSeen() { dataStore.edit { it[Keys.REMOVED_SEEN] = true } }

    /** What the last recovery brought back: id, revision after it, and the time it had been deleted. */
    val restoredEntries: Flow<List<Triple<String, Int, Long>>> = dataStore.data.map { p ->
        p[Keys.REMOVED_RESTORED].orEmpty().lines().mapNotNull { l -> l.split(' ').takeIf { it.size == 3 }?.let { Triple(it[0], it[1].toInt(), it[2].toLong()) } }
    }
    suspend fun setRestoredEntries(list: List<Triple<String, Int, Long>>) { dataStore.edit { it[Keys.REMOVED_RESTORED] = list.joinToString("\n") { (id, rev, at) -> "$id $rev $at" } } }

    val importHistory: Flow<List<com.example.data.local.entity.ImportRecord>> = dataStore.data.map { com.example.data.local.entity.ImportRecord.decode(it[Keys.IMPORT_HISTORY]) }
    suspend fun updateImportHistory(change: (List<com.example.data.local.entity.ImportRecord>) -> List<com.example.data.local.entity.ImportRecord>) {
        dataStore.edit { it[Keys.IMPORT_HISTORY] = com.example.data.local.entity.ImportRecord.encode(change(com.example.data.local.entity.ImportRecord.decode(it[Keys.IMPORT_HISTORY])).take(50)) }
    }

    suspend fun setDriveBackupEnabled(on: Boolean) { dataStore.edit { it[Keys.DRIVE_BACKUP] = on } }
    suspend fun setLastDriveBackup(stamp: String) { dataStore.edit { it[Keys.LAST_DRIVE_BACKUP] = stamp } }

    suspend fun saveDriveBackupPassphrase(passphrase: String) {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val encrypted = KeystoreCryptoManager.encrypt(passphrase)
        check(encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store Drive backup passphrase." }
        dataStore.edit { it[Keys.DRIVE_BACKUP_PASSPHRASE_ENC] = encrypted }
    }

    suspend fun getDriveBackupPassphrase(): String? {
        val enc = dataStore.data.first()[Keys.DRIVE_BACKUP_PASSPHRASE_ENC].orEmpty()
        if (enc.isEmpty()) return null
        return runCatching { KeystoreCryptoManager.decrypt(enc) }.getOrNull()?.takeIf { it.length >= 6 }
    }

    /** Stores the Splitup access token Keystore-encrypted; null forgets it and the balances read with it. */
    suspend fun saveSplitupToken(token: String?) {
        val encrypted = token?.let(KeystoreCryptoManager::encrypt)
        check(encrypted == null || encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store the token." }
        dataStore.edit {
            if (encrypted == null) {
                it.remove(Keys.SPLITUP_TOKEN_ENC)
                it.remove(Keys.SPLITUP_OWED)
                it.remove(Keys.SPLITUP_OWE)
                it.remove(Keys.SPLITUP_UPDATED)
            } else {
                it[Keys.SPLITUP_TOKEN_ENC] = encrypted
            }
        }
    }

    /** MCP servers the user added, in the order they were added. */
    suspend fun getMcpServers(): List<McpServer> {
        val enc = dataStore.data.first()[Keys.MCP_SERVERS_ENC] ?: return emptyList()
        return runCatching {
            val list = org.json.JSONArray(KeystoreCryptoManager.decrypt(enc))
            (0 until list.length()).map { list.getJSONObject(it) }
                .map { McpServer(it.getString("id"), it.getString("name"), it.getString("url"), it.getString("token")) }
        }.getOrDefault(emptyList())
    }

    suspend fun saveMcpServers(servers: List<McpServer>) {
        val json = org.json.JSONArray(servers.map { org.json.JSONObject(mapOf("id" to it.id, "name" to it.name, "url" to it.url, "token" to it.token)) })
        val encrypted = if (servers.isEmpty()) null else KeystoreCryptoManager.encrypt(json.toString())
        check(encrypted == null || encrypted.isNotEmpty()) { "Android Keystore unavailable; cannot store this app." }
        dataStore.edit { if (encrypted == null) it.remove(Keys.MCP_SERVERS_ENC) else it[Keys.MCP_SERVERS_ENC] = encrypted }
    }

    /** Ignored once disconnected, so a late reply can't bring old balances back. */
    suspend fun saveSplitupTotals(totals: SplitupTotals) {
        dataStore.edit {
            if (it[Keys.SPLITUP_TOKEN_ENC].isNullOrEmpty()) return@edit
            it[Keys.SPLITUP_OWED] = totals.owedPaise
            it[Keys.SPLITUP_OWE] = totals.owePaise
            it[Keys.SPLITUP_UPDATED] = totals.updatedMillis
        }
    }

    suspend fun getSplitupToken(): String? = dataStore.data.first()[Keys.SPLITUP_TOKEN_ENC]
        ?.let { runCatching { KeystoreCryptoManager.decrypt(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }

    suspend fun setSyncOutboxEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SYNC_OUTBOX_ENABLED] = enabled }
    }

    suspend fun setAmoledBlackEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setAppFontChoice(choice: String) {
        dataStore.edit { it[Keys.APP_FONT_CHOICE] = choice }
    }

    suspend fun setReduceMotionOverride(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCE_MOTION_OVERRIDE] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setAutoLockSeconds(seconds: Int) { dataStore.edit { it[Keys.AUTO_LOCK_SECONDS] = seconds } }
    suspend fun setSetupPage(page: String) { dataStore.edit { it[Keys.SETUP_PAGE] = page } }
    suspend fun setSetupReminder(on: Boolean) { dataStore.edit { it[Keys.SETUP_REMINDER] = on } }
    suspend fun setHideNotificationAmounts(on: Boolean) { dataStore.edit { it[Keys.HIDE_NOTIFICATION_AMOUNTS] = on } }

    /** Ends the first run. [reminder] offers the steps left open on Home. */
    suspend fun finishFirstRun(reminder: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true; it[Keys.SETUP_PAGE] = ""; it[Keys.SETUP_REMINDER] = reminder }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
