package com.weressobach.app.data

interface PlatformPreferences {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

expect fun createPlatformPreferences(): PlatformPreferences
