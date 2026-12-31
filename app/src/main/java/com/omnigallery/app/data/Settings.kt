package com.omnigallery.app.data

import android.content.Context
import java.security.MessageDigest

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("omnigallery_settings", Context.MODE_PRIVATE)

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark", true)
        set(v) = prefs.edit().putBoolean("dark", v).apply()

    var gridColumns: Int
        get() = prefs.getInt("grid", 3)
        set(v) = prefs.edit().putInt("grid", v.coerceIn(2, 6)).apply()

    var indexingEnabled: Boolean
        get() = prefs.getBoolean("indexing", true)
        set(v) = prefs.edit().putBoolean("indexing", v).apply()

    var appLockEnabled: Boolean
        get() = prefs.getBoolean("app_lock", false)
        set(v) = prefs.edit().putBoolean("app_lock", v).apply()

    val hasPin: Boolean get() = prefs.contains("pin_hash")

    fun setPin(pin: String) {
        prefs.edit().putString("pin_hash", hash(pin)).apply()
    }

    fun checkPin(pin: String): Boolean = prefs.getString("pin_hash", null) == hash(pin)

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("omnigallery:$pin").toByteArray())
            .joinToString("") { "%02x".format(it) }
}
