package com.v2ray.ang.ui.chapar

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChaparUpdateTest {
    private val base = "https://vpn.example.org"
    private val phone = listOf("arm64-v8a", "armeabi-v7a")

    private fun answer(
        version: String = "0.1.9",
        arm: String = "/files/Chapar_0.1.9_arm64-v8a.apk",
        universal: String = "/files/Chapar_0.1.9_universal.apk",
    ) = """{"android":{"version":"$version","arm64":"$arm","universal":"$universal"}}"""

    private fun parse(json: String, abis: List<String> = phone, baseUrl: String = base) = ChaparUpdate.parse(json, "0.1.8", baseUrl, abis)

    @Test
    fun aNewerVersionGivesTheFileForThisPhone() {
        assertEquals(AppUpdate("0.1.9", "$base/files/Chapar_0.1.9_arm64-v8a.apk"), parse(answer()))
        assertEquals("$base/files/Chapar_0.1.9_universal.apk", parse(answer(), listOf("armeabi-v7a"))?.url)
        assertEquals("$base/files/Chapar_0.1.9_arm64-v8a.apk", parse(answer(), baseUrl = "$base/")?.url)
    }

    @Test
    fun versionsAreComparedAsNumbers() {
        assertTrue(ChaparUpdate.isNewer("0.1.10", "0.1.9"))
        assertTrue(ChaparUpdate.isNewer("1.0.0", "0.9.9"))
        assertFalse(ChaparUpdate.isNewer("0.1.8", "0.1.8"))
        assertFalse(ChaparUpdate.isNewer("0.1.7", "0.1.8"))
        assertFalse(ChaparUpdate.isNewer("0.2", "0.1.8"))
        assertFalse(ChaparUpdate.isNewer("99999999999.0.0", "0.1.8"))
        assertNull(parse(answer(version = "0.1.8")))
    }

    @Test
    fun onlyOurOwnFileAddressIsAccepted() {
        for (bad in listOf(
            "https://evil.example/files/Chapar_0.1.9_arm64-v8a.apk", "//evil.example/x.apk", "@evil.example/files/Chapar_0.1.9_arm64-v8a.apk",
            "/files/../x.apk", "/files/other.apk", "/files/Chapar_0.1.9_arm64-v8a.apk?x=1", "",
        )) assertNull(parse(answer(arm = bad)), bad)
        assertNull(parse(answer(), baseUrl = "http://vpn.example.org"))
    }

    @Test
    fun aBrokenAnswerIsNoUpdate() {
        for (bad in listOf("", "<html>", "[]", "null", "{}", """{"android":1}""", """{"android":{"version":{}}}""", """{"android":{"version":"0.1.9"}}"""))
            assertNull(parse(bad), bad)
    }
}
