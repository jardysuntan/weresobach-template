package com.weressobach.app.data

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences

@SuppressLint("StaticFieldLeak")
object AndroidContext {
    lateinit var appContext: Context
    var activity: Activity? = null
}

class AndroidPreferences(context: Context) : PlatformPreferences {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("yangzihesobach", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

actual fun createPlatformPreferences(): PlatformPreferences =
    AndroidPreferences(AndroidContext.appContext)
