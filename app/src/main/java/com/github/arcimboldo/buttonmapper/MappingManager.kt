package com.github.arcimboldo.buttonmapper

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import android.view.KeyEvent

val PROTECTED_KEYS = setOf(
    KeyEvent.KEYCODE_BACK,
    KeyEvent.KEYCODE_HOME,
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER,
)

val ENTER_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER,
)

fun isProtectedKey(keyCode: Int): Boolean = keyCode in PROTECTED_KEYS
fun isEnterKey(keyCode: Int): Boolean = keyCode in ENTER_KEYS

class MappingManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "ButtonMappings"
        private const val KEY_MIGRATED = "__migrated_from_ce_storage"
    }

    // Device-protected storage is available from the start of boot, before the
    // user unlocks. Credential-encrypted storage (the default) is not, which made
    // the accessibility service crash in onCreate when it started too early.
    private val prefs: SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateLegacyMappingsIfPossible()
    }

    /**
     * One-time copy of mappings saved by older versions (credential-encrypted
     * storage) into device-protected storage. Only possible once the user is
     * unlocked, so it is retried on every access until it succeeds.
     */
    private fun migrateLegacyMappingsIfPossible() {
        if (prefs.getBoolean(KEY_MIGRATED, false)) return
        val userManager = context.getSystemService(UserManager::class.java)
        if (userManager == null || !userManager.isUserUnlocked) return

        val legacy = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for ((key, value) in legacy.all) {
            val pkg = value as? String ?: continue
            if (!prefs.contains(key)) {
                editor.putString(key, pkg)
            }
        }
        editor.putBoolean(KEY_MIGRATED, true).apply()
    }

    fun saveMapping(keyCode: Int, scanCode: Int, packageName: String) {
        if (isProtectedKey(keyCode)) {
            return
        }
        migrateLegacyMappingsIfPossible()
        prefs.edit().putString("$keyCode:$scanCode", packageName).apply()
    }

    fun getMapping(keyCode: Int, scanCode: Int): String? {
        if (isProtectedKey(keyCode)) {
            return null
        }
        migrateLegacyMappingsIfPossible()
        return prefs.getString("$keyCode:$scanCode", null)
    }

    fun removeMapping(keyCode: Int, scanCode: Int) {
        prefs.edit().remove("$keyCode:$scanCode").apply()
    }

    fun removeMapping(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun getAllMappings(): Map<String, String> {
        migrateLegacyMappingsIfPossible()
        val mappings = mutableMapOf<String, String>()
        for ((key, value) in prefs.all) {
            val pkg = value as? String ?: continue  // skips the migration flag
            val keyCode = key.substringBefore(':').toIntOrNull()
            if (keyCode == null || !isProtectedKey(keyCode)) {
                mappings[key] = pkg
            }
        }
        return mappings
    }
}
