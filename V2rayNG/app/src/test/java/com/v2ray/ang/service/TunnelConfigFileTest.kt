package com.v2ray.ang.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TunnelConfigFileTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun aStartRemovesOnlyItsOwnFile() {
        val file = File(dir, "tunnel.yaml")
        val first = TunnelConfigFile.write(file, "first")
        val second = TunnelConfigFile.write(file, "second") // a handover two seconds later
        TunnelConfigFile.deleteIfStill(first, file)
        assertEquals("second", file.readText())
        TunnelConfigFile.deleteIfStill(second, file)
        assertFalse(file.exists())
    }
}
