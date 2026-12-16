// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import com.nexusps2.NexusLogic.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusLogicTest {
    private val nexus = Entry("n", "SLPS-20420", "ウルトラマンネクサス", "Ultraman Nexus")
    private val other = Entry("o", "SLUS-20776", "Spider-Man 2")

    @Test fun nexusIsKnownBySerialFirst() {
        assertTrue(NexusLogic.isNexus(nexus))
        assertTrue(NexusLogic.isNexus(Entry("x", "slps-20420", "disc")))
        assertTrue(NexusLogic.isNexus(Entry("x", null, "Ultraman Nexus (Japan)")))
        // A different disc that only carries the name is not the game.
        assertFalse(NexusLogic.isNexus(Entry("x", "SLPS-99999", "Ultraman Nexus")))
        assertFalse(NexusLogic.isNexus(other))
    }

    @Test fun mainGamePrefersThePinThenNexusThenRecent() {
        val third = Entry("t", null, "Third")
        assertEquals(other, NexusLogic.pickPrimary(listOf(nexus, other), "o", listOf("n")))
        assertEquals(nexus, NexusLogic.pickPrimary(listOf(other, nexus), null, listOf("o")))
        assertEquals(nexus, NexusLogic.pickPrimary(listOf(other, nexus), "gone", emptyList()))
        assertEquals(third, NexusLogic.pickPrimary(listOf(other, third), null, listOf("gone", "t")))
        assertEquals(other, NexusLogic.pickPrimary(listOf(other, third), null, emptyList()))
        assertNull(NexusLogic.pickPrimary(emptyList(), "n", listOf("n")))
    }

    @Test fun sizes() {
        assertEquals("4.37 GB", NexusLogic.formatSize(4_692_251_770L))
        assertEquals("700 MB", NexusLogic.formatSize(734_003_200L))
        assertEquals("—", NexusLogic.formatSize(0))
        assertEquals("—", NexusLogic.formatSize(null))
    }

    @Test fun locations() {
        assertEquals("/Download/ISO/", NexusLogic.folderOfDocumentId("primary:Download/ISO/nexus.iso"))
        assertEquals("/", NexusLogic.folderOfDocumentId("primary:nexus.iso"))
        assertEquals("SD 1A2B-3C4D/PS2/", NexusLogic.folderOfDocumentId("1A2B-3C4D:PS2/nexus.iso"))
        assertEquals("/Download/", NexusLogic.folderOfDocumentId("raw:/storage/emulated/0/Download/nexus.iso"))
        assertNull(NexusLogic.folderOfDocumentId("msf:1000012"))
        assertNull(NexusLogic.folderOfDocumentId(null))
    }

    @Test fun fileNamesStayInsideTheFolder() {
        assertEquals("_.._evil.iso", NexusLogic.safeFileName("/../evil.iso"))
        assertEquals("game.iso", NexusLogic.safeFileName("  "))
        assertEquals("Ultraman Nexus.iso", NexusLogic.safeFileName("Ultraman Nexus.iso"))
    }

    @Test fun vulkanVersions() {
        assertEquals("1.1.0", NexusLogic.vulkanVersion((1 shl 22) or (1 shl 12)))
        assertEquals("1.3.128", NexusLogic.vulkanVersion((1 shl 22) or (3 shl 12) or 128))
        assertNull(NexusLogic.vulkanVersion(0))
    }
}
