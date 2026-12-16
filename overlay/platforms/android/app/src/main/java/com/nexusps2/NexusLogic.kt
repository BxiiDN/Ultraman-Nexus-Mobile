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

    /** [value] on the nearest step of [range]. */
    fun snap(value: Float, range: IntRange, step: Int): Int =
        (range.first + Math.round((value - range.first) / step) * step).coerceIn(range)

    /** A memory card image's space for saves in KB: file cards carry 16 bytes of ECC with every 512. */
    fun cardCapacityKb(fileBytes: Long): Long =
        (if (fileBytes % 528L == 0L) fileBytes / 528L * 512L else fileBytes) / 1024L

    fun megabytes(kb: Long): String = String.format(java.util.Locale.US, "%.2f MB", kb / 1024.0)

    /** The new size of a touch button when the scale of its layout goes from [from] to [to] percent. */
    fun rescale(sizeDp: Float, from: Int, to: Int): Float = (sizeDp * to / from.coerceAtLeast(1)).coerceIn(28f, 220f)

    /**
     * What kind of disc image a file is, by its contents. [read] gives up to so many bytes at an
     * offset. An uncompressed image has the ISO 9660 descriptor in sector 16, 2048 bytes a sector or
     * raw at 2352; a compressed one only its container's own mark.
     */
    fun discImageKind(read: (Long, Int) -> ByteArray): DiscImageKind {
        fun at(offset: Long, text: String) = read(offset, text.length).decodeToString() == text
        val head = read(0, 8)
        return when {
            at(16L * 2048 + 1, "CD001") -> DiscImageKind.Iso
            at(16L * 2352 + 16 + 1, "CD001") || at(16L * 2352 + 24 + 1, "CD001") -> DiscImageKind.RawIso
            head.decodeToString() == "MComprHD" -> DiscImageKind.Chd
            head.size >= 4 && head.decodeToString(0, 4) == "CISO" -> DiscImageKind.Cso
            head.size >= 4 && head.decodeToString(0, 4) == "ZISO" -> DiscImageKind.Zso
            head.size >= 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte() -> DiscImageKind.Gzip
            else -> DiscImageKind.Unknown
        }
    }

    /** The packed version PackageManager reports for android.hardware.vulkan.version. */
    fun vulkanVersion(packed: Int): String? =
        if (packed <= 0) null else "${packed ushr 22}.${(packed ushr 12) and 0x3ff}.${packed and 0xfff}"
}

enum class DiscImageKind(val label: String) {
    Iso("ISO-9660"), RawIso("ISO-9660, raw"), Chd("CHD"), Cso("CSO"), Zso("ZSO"), Gzip("GZIP"), Unknown("");

    val compressed: Boolean get() = this == Chd || this == Cso || this == Zso || this == Gzip
}
