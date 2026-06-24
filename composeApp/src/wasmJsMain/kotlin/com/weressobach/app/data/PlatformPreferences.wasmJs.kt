package com.weressobach.app.data

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.toJsString

@JsFun("(key) => localStorage.getItem(key)")
private external fun jsStorageGet(key: JsString): JsString?

@JsFun("(key, value) => localStorage.setItem(key, value)")
private external fun jsStorageSet(key: JsString, value: JsString): JsAny?

@JsFun("(key) => localStorage.removeItem(key)")
private external fun jsStorageRemove(key: JsString): JsAny?

class WasmPreferences : PlatformPreferences {
    override fun getString(key: String): String? =
        jsStorageGet(key.toJsString())?.toString()

    override fun putString(key: String, value: String) {
        jsStorageSet(key.toJsString(), value.toJsString())
    }

    override fun remove(key: String) {
        jsStorageRemove(key.toJsString())
    }
}

actual fun createPlatformPreferences(): PlatformPreferences = WasmPreferences()
