package com.v2ray.ang.service

import java.io.File

/**
 * Chapar: the tunnel's config file holds the login of the local port, so every start writes it and removes it a few
 * seconds later. Starts can follow each other faster than that; a start removes only what it wrote itself.
 */
internal object TunnelConfigFile {
    private var version = 0

    /** Writes the file and returns the number [deleteIfStill] needs. */
    @Synchronized
    fun write(file: File, text: String): Int {
        file.writeText(text)
        return ++version
    }

    @Synchronized
    fun deleteIfStill(written: Int, file: File) {
        if (written == version) file.delete()
    }
}
