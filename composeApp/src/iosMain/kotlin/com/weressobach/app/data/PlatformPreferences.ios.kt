package com.weressobach.app.data

import platform.Foundation.NSUserDefaults

class IosPreferences : PlatformPreferences {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getString(key: String): String? =
        defaults.stringForKey(key)

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = key)
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(key)
    }
}

actual fun createPlatformPreferences(): PlatformPreferences = IosPreferences()
