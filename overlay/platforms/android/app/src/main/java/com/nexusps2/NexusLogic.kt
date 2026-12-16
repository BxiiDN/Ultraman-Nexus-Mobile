// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

/** Plain launcher rules with no Android types in them, so they run in JVM unit tests. */
object NexusLogic {
    /** Ultraman Nexus (NTSC-J), as listed in the engine's game database. */
    const val NEXUS_SERIAL = "SLPS-20420"

    data class Entry(val id: String, val serial: String?, val title: String, val titleEn: String = "")

    fun isNexus(e: Entry): Boolean {
        if (e.serial != null) return e.serial.equals(NEXUS_SERIAL, ignoreCase = true)
        // No serial could be read: fall back on the name, which is all there is.
        val names = e.title + " " + e.titleEn
        return names.contains("ultraman nexus", ignoreCase = true) || names.contains("ウルトラマンネクサス")
    }

    /** The game on the main page: the player's pick, else Ultraman Nexus, else the last played, else the first. */
    fun pickPrimary(all: List<Entry>, pinned: String?, recent: List<String>): Entry? =
        all.firstOrNull { it.id == pinned }
            ?: all.firstOrNull(::isNexus)
            ?: recent.firstNotNullOfOrNull { id -> all.firstOrNull { it.id == id } }
            ?: all.firstOrNull()

    fun formatSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "—"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        else String.format(java.util.Locale.US, "%.0f MB", mb)
    }

    /**
     * The folder a storage document sits in, as a person would write it: "primary:Download/ISO/a.iso"
     * is "/Download/ISO/". Null when the provider's id says nothing about a path (a media id, a
     * cloud file).
     */
    fun folderOfDocumentId(documentId: String?): String? {
        if (documentId.isNullOrBlank()) return null
        if (documentId.startsWith("raw:")) return folderOfPath(documentId.removePrefix("raw:"))
        val volume = documentId.substringBefore(':', "")
        val path = documentId.substringAfter(':', "")
        if (volume.isEmpty() || path.isEmpty()) return null
        if (volume in setOf("msf", "msd", "image", "video", "audio", "document", "acc")) return null
        val folder = path.substringBeforeLast('/', "")
        val shown = if (folder.isEmpty()) "/" else "/$folder/"
        return if (volume == "primary") shown else "SD $volume$shown"
    }

    fun folderOfPath(path: String): String {
        val folder = path.substringBeforeLast('/', "") + "/"
        return folder.removePrefix("/storage/emulated/0").ifEmpty { "/" }
    }

    /** A file name safe to keep in the app's own storage. */
    fun safeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_").trim().trimStart('.').ifBlank { "game.iso" }

    /** The packed version PackageManager reports for android.hardware.vulkan.version. */
    fun vulkanVersion(packed: Int): String? =
        if (packed <= 0) null else "${packed ushr 22}.${(packed ushr 12) and 0x3ff}.${packed and 0xfff}"
}
