package ru.bezkupyur.app.data

import android.content.Context

class AuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("bezkupyur_auth", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString("oauth_token", null)
        set(value) = prefs.edit().putString("oauth_token", value).apply()

    var uid: String?
        get() = prefs.getString("uid", null)
        set(value) = prefs.edit().putString("uid", value).apply()

    var displayName: String?
        get() = prefs.getString("display_name", null)
        set(value) = prefs.edit().putString("display_name", value).apply()

    var hasPlus: Boolean
        get() = prefs.getBoolean("has_plus", false)
        set(value) = prefs.edit().putBoolean("has_plus", value).apply()

    fun saveAccount(token: String, info: AccountInfo) {
        prefs.edit()
            .putString("oauth_token", token)
            .putString("uid", info.uid)
            .putString("display_name", info.displayName)
            .putBoolean("has_plus", info.hasPlus)
            .apply()
    }

    fun clear() {
        // clear() does not notify listeners on Android 10 and earlier.
        val editor = prefs.edit()
        prefs.all.keys.forEach { editor.remove(it) }
        editor.apply()
    }
}
