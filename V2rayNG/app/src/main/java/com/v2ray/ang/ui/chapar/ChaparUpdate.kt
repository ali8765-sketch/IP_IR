package com.v2ray.ang.ui.chapar

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.v2ray.ang.handler.MmkvManager

/** A newer version of the app: its number and the address of the file for this phone. */
data class AppUpdate(val version: String, val url: String)

/**
 * Reads the website's `/version.json` (D-086): `{"android": {"version": "0.1.8", "arm64": "/files/….apk",
 * "universal": "/files/….apk"}}`. The address is always [baseUrl] plus a path of the known form, so a wrong or
 * tampered answer cannot send the user to another site. Android itself refuses a file with another signature.
 * Pure, so it runs as a JVM test.
 */
object ChaparUpdate {

    /** The newer version, or null when the app is up to date or the answer is not what we expect. */
    fun parse(json: String, installed: String, baseUrl: String, abis: List<String>): AppUpdate? {
        val android = runCatching { Gson().fromJson(json, JsonObject::class.java)?.getAsJsonObject("android") }.getOrNull() ?: return null
        val version = android.text("version") ?: return null
        if (!isNewer(version, installed)) return null
        val path = android.text(if ("arm64-v8a" in abis) "arm64" else "universal") ?: return null
        if (!FILE.matches(path) || !baseUrl.startsWith("https://")) return null
        return AppUpdate(version, baseUrl.trimEnd('/') + path)
    }

    fun isNewer(offered: String, installed: String): Boolean {
        val new = numbers(offered) ?: return false
        val old = numbers(installed) ?: return false
        for (i in new.indices) if (new[i] != old[i]) return new[i] > old[i]
        return false
    }

    private fun numbers(version: String): List<Int>? =
        VERSION.matchEntire(version)?.groupValues?.drop(1)?.map { it.toInt() }

    private fun JsonObject.text(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive }?.asString

    private val VERSION = Regex("""(\d{1,4})\.(\d{1,4})\.(\d{1,4})""")
    private val FILE = Regex("""/files/Chapar_\d{1,4}\.\d{1,4}\.\d{1,4}_(arm64-v8a|universal)\.apk""")
}

/** The newest version the user was told about, so that one version gives one notification. */
interface UpdateNoticeStore {
    fun lastNotified(): String?
    fun setNotified(version: String)
}

class MmkvUpdateNoticeStore : UpdateNoticeStore {
    override fun lastNotified(): String? = MmkvManager.decodeSettingsString(KEY)

    override fun setNotified(version: String) {
        MmkvManager.encodeSettings(KEY, version)
    }

    private companion object {
        const val KEY = "chapar_update_notified"
    }
}
