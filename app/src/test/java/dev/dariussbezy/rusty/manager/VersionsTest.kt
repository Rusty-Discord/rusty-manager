package dev.dariussbezy.rusty.manager

import dev.dariussbezy.rusty.manager.domain.manager.InstalledApk
import dev.dariussbezy.rusty.manager.domain.manager.isNewerLoader
import dev.dariussbezy.rusty.manager.utils.DiscordVersion
import dev.dariussbezy.rusty.manager.utils.isNewerVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VersionsTest {

    @Test
    fun loaderVersions() {
        val latest = "2026.12.08.1709-3e3b735"
        assertTrue(isNewerLoader(latest, null))
        assertFalse(isNewerLoader(latest, latest))
        assertTrue(isNewerLoader(latest, "2026.12.07.0900-aaaaaaa"))
        assertFalse(isNewerLoader(latest, "2026.12.09.0000-bbbbbbb"))
        // Same build time, another commit: offered
        assertTrue(isNewerLoader(latest, "2026.12.08.1709-ccccccc"))
    }

    @Test
    fun managerVersions() {
        assertTrue(isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("v1.10.0", "1.9.9"))
        assertFalse(isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("v0.9.0", "1.0.0"))
    }

    @Test
    fun discordVersionCodes() {
        assertEquals("359.1 - Alpha", DiscordVersion.fromVersionCode("359201").toString())
    }

    @Test
    fun loaderMarker() {
        val file = File.createTempFile("libphoenix", ".so")
        try {
            // Put the marker across the scanner's 64 KiB read boundary.
            val padding = ByteArray((1 shl 16) - 7) { 0x7f }
            file.writeBytes(padding + "phoenix-version:2026.12.08.1709-3e3b735;".toByteArray() + ByteArray(100))
            assertEquals("2026.12.08.1709-3e3b735", InstalledApk.loaderVersion(file))

            file.writeBytes(ByteArray(200_000))
            assertNull(InstalledApk.loaderVersion(file))
        } finally {
            file.delete()
        }
    }
}
