package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class AssetFileTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun aCompleteCopyGetsItsNameAndLeavesNothingElse() {
        val target = File(dir, "geoip.dat")
        SettingsManager.copyWhole(ByteArrayInputStream(byteArrayOf(1, 2, 3)), target)
        assertArrayEquals(byteArrayOf(1, 2, 3), target.readBytes())
        assertEquals(listOf("geoip.dat"), dir.list()!!.toList())
    }

    @Test
    fun anInterruptedCopyNeverLooksLikeAFinishedFile() {
        val target = File(dir, "geoip.dat")
        val broken = object : InputStream() {
            private var left = 5
            override fun read(): Int = if (left-- > 0) 7 else throw IOException("killed")
        }
        assertThrows(IOException::class.java) { SettingsManager.copyWhole(broken, target) }
        assertFalse(target.exists())
    }
}
