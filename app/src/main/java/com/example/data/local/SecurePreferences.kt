package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AppSettings(
    val hospitalName: String = "",
    val providerCode: String = "",
    val hospitalAddress: String = "",
    val lastSignOffName: String = "",
    val lastSignOffDesignation: String = "",
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val remindersEnabled: Boolean = true,
    val enableOnlineGrounding: Boolean = true,
    val geminiModel: String = "gemini-2.5-flash",
    val darkMode: Boolean = false,
    val hasApiKey: Boolean = false,
    val isPinSet: Boolean = false
)

/**
 * Hardware-backed Android Keystore AES-256-GCM storage for the user's Gemini API key,
 * plus salted SHA-256 PIN hashing and hospital/reminder profile settings.
 * No API key is ever hardcoded in code or resources.
 */
class SecurePreferences(context: Context) {

    private val securePrefs = context.getSharedPreferences("hmo_scribe_secure_prefs", Context.MODE_PRIVATE)
    private val pinPrefs = context.getSharedPreferences("hmo_scribe_pin_prefs", Context.MODE_PRIVATE)
    private val generalPrefs = context.getSharedPreferences("hmo_scribe_settings", Context.MODE_PRIVATE)

    private val _settingsFlow = MutableStateFlow(loadSettings())
    val settingsFlow: StateFlow<AppSettings> = _settingsFlow.asStateFlow()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            securePrefs.edit()
                .putString(KEY_API_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_API_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
        } catch (_: Exception) {
            // Fallback never stores raw key unencrypted if Keystore fails on emulators
            securePrefs.edit().remove(KEY_API_CIPHER).remove(KEY_API_IV).apply()
        }
        _settingsFlow.value = loadSettings()
    }

    fun getApiKey(): String {
        val cipherB64 = securePrefs.getString(KEY_API_CIPHER, null) ?: return ""
        val ivB64 = securePrefs.getString(KEY_API_IV, null) ?: return ""
        return try {
            val cipherBytes = Base64.decode(cipherB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun clearApiKey() {
        securePrefs.edit().remove(KEY_API_CIPHER).remove(KEY_API_IV).apply()
        _settingsFlow.value = loadSettings()
    }

    fun isPinSet(): Boolean = !pinPrefs.getString(KEY_PIN_HASH, null).isNullOrEmpty()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        pinPrefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        _settingsFlow.value = loadSettings()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = pinPrefs.getString(KEY_PIN_SALT, null) ?: return false
        val hashB64 = pinPrefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = hashPin(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun clearPin() {
        pinPrefs.edit().remove(KEY_PIN_SALT).remove(KEY_PIN_HASH).apply()
        _settingsFlow.value = loadSettings()
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        return digest.digest(pin.toByteArray(Charsets.UTF_8))
    }

    fun updateHospitalProfile(name: String, providerCode: String, address: String) {
        generalPrefs.edit()
            .putString(KEY_HOSPITAL_NAME, name.trim())
            .putString(KEY_PROVIDER_CODE, providerCode.trim())
            .putString(KEY_HOSPITAL_ADDRESS, address.trim())
            .apply()
        _settingsFlow.value = loadSettings()
    }

    fun updateLastSignOff(name: String, designation: String) {
        generalPrefs.edit()
            .putString(KEY_SIGNOFF_NAME, name.trim())
            .putString(KEY_SIGNOFF_DESIGNATION, designation.trim())
            .apply()
        _settingsFlow.value = loadSettings()
    }

    fun updateReminderSettings(enabled: Boolean, hour: Int, minute: Int) {
        generalPrefs.edit()
            .putBoolean(KEY_REMINDERS_ENABLED, enabled)
            .putInt(KEY_REMINDER_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_REMINDER_MINUTE, minute.coerceIn(0, 59))
            .apply()
        _settingsFlow.value = loadSettings()
    }

    fun updateGroundingEnabled(enabled: Boolean) {
        generalPrefs.edit().putBoolean(KEY_ONLINE_GROUNDING, enabled).apply()
        _settingsFlow.value = loadSettings()
    }

    fun updateGeminiModel(model: String) {
        generalPrefs.edit().putString(KEY_GEMINI_MODEL, model.trim().ifEmpty { "gemini-2.5-flash" }).apply()
        _settingsFlow.value = loadSettings()
    }

    fun updateDarkMode(enabled: Boolean) {
        generalPrefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        _settingsFlow.value = loadSettings()
    }

    private fun loadSettings(): AppSettings = AppSettings(
        hospitalName = generalPrefs.getString(KEY_HOSPITAL_NAME, "") ?: "",
        providerCode = generalPrefs.getString(KEY_PROVIDER_CODE, "") ?: "",
        hospitalAddress = generalPrefs.getString(KEY_HOSPITAL_ADDRESS, "") ?: "",
        lastSignOffName = generalPrefs.getString(KEY_SIGNOFF_NAME, "") ?: "",
        lastSignOffDesignation = generalPrefs.getString(KEY_SIGNOFF_DESIGNATION, "") ?: "",
        reminderHour = generalPrefs.getInt(KEY_REMINDER_HOUR, 9),
        reminderMinute = generalPrefs.getInt(KEY_REMINDER_MINUTE, 0),
        remindersEnabled = generalPrefs.getBoolean(KEY_REMINDERS_ENABLED, true),
        enableOnlineGrounding = generalPrefs.getBoolean(KEY_ONLINE_GROUNDING, true),
        geminiModel = generalPrefs.getString(KEY_GEMINI_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash",
        darkMode = generalPrefs.getBoolean(KEY_DARK_MODE, false),
        hasApiKey = getApiKey().isNotBlank(),
        isPinSet = isPinSet()
    )

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "hmo_scribe_api_key_master"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_API_CIPHER = "api_cipher"
        private const val KEY_API_IV = "api_iv"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_HOSPITAL_NAME = "hospital_name"
        private const val KEY_PROVIDER_CODE = "provider_code"
        private const val KEY_HOSPITAL_ADDRESS = "hospital_address"
        private const val KEY_SIGNOFF_NAME = "signoff_name"
        private const val KEY_SIGNOFF_DESIGNATION = "signoff_designation"
        private const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
        private const val KEY_ONLINE_GROUNDING = "online_grounding"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_DARK_MODE = "dark_mode"
    }
}
