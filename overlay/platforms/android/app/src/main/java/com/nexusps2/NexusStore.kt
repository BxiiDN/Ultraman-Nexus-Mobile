// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.armsx2.GameInfo
import com.armsx2.data.library.GameLibraryRepository
import com.armsx2.i18n.I18n
import com.armsx2.memcard.Ps2MemoryCard
import com.armsx2.memcard.Ps2Save
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.saves.SaveCatalog
import com.armsx2.ui.saves.SaveEntry
import com.armsx2.ui.saves.SaveKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.co.iefriends.pcsx2.NativeApp
import org.json.JSONArray

/** Indonesian first, English for every other interface language. */
internal fun tr(id: String, en: String): String = if (I18n.current == "id") id else en

/** What the main page says about the game, every value read from the device. */
data class GameStatus(
    val uri: String,
    val fileName: String,
    val size: Long?,
    val location: String,
    val reachable: Boolean,
    val memoryCardSaves: Int,
    val stateSaves: Int,
    val newestState: SaveEntry?,
    /** Every live save state of this game: the numbered slots and the autosaves. */
    val states: List<SaveEntry>,
    /** What the image's own header says it is, read from the file. */
    val image: DiscImageKind,
)

/** What stands between the player and the game. Checked before the core is started. */
enum class Blocker { NoGame, NoBios, Unreachable, OldGpu }

data class CopyProgress(val name: String, val copied: Long, val total: Long)

/**
 * The launcher's game list. Scanning, serials and titles are the engine's own
 * ([GameLibraryRepository]); this adds single ISO files picked outside a folder, the choice of main
 * game, and the facts shown about it.
 */
object NexusStore {
    private const val KEY_PRIMARY = "nexus.primaryGame"
    private const val KEY_PICKED = "nexus.pickedIsos"
    private const val COPY_BUFFER = 1 shl 20

    val games = mutableStateOf<List<GameInfo>>(emptyList())
    val primary = mutableStateOf<GameInfo?>(null)
    val status = mutableStateOf<GameStatus?>(null)
    val scanning = mutableStateOf(false)
    val copy = mutableStateOf<CopyProgress?>(null)

    /** Why the last boot did not start, from the core. Shown on the launcher, which is where a failed boot lands. */
    val bootFailure = mutableStateOf<String?>(null)
    val exitRequested = mutableStateOf(false)
    val blocker = mutableStateOf<Blocker?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanJob: Job? = null
    private var scanAgain = false
    private var statusJob: Job? = null
    private var copyJob: Job? = null

    private fun entryOf(g: GameInfo) = NexusLogic.Entry(g.uri.toString(), g.serial, g.title, g.titleEn)

    fun isNexus(g: GameInfo): Boolean = NexusLogic.isNexus(entryOf(g))

    // ---- ISO files picked one at a time ----------------------------------------------------

    /** Read by the engine's library scan (see scripts/patch_engine.py). */
    fun pickedIsos(): List<String> = runCatching {
        val array = JSONArray(MainActivityRuntime.prefs.getString(KEY_PICKED, "[]"))
        List(array.length()) { array.getString(it) }
    }.getOrDefault(emptyList())

    private fun savePicked(list: List<String>) =
        MainActivityRuntime.prefs.edit { putString(KEY_PICKED, JSONArray(list.distinct()).toString()) }

    fun addIso(context: Context, uri: Uri) {
        val kept = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.isSuccess
        if (!kept) {
            toast(context, tr(
                "Penyedia file ini tidak memberi izin tetap. Salin ISO ke penyimpanan internal dulu.",
                "This file provider gives no lasting access. Copy the ISO to internal storage first."))
            return
        }
        savePicked(pickedIsos() + uri.toString())
        setPrimary(context, uri.toString())
        refresh(context)
    }

    fun addFolder(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure {
            toast(context, tr("Folder itu tidak bisa dibuka.", "That folder cannot be opened."))
            return
        }
        MainActivityRuntime.setRomsDirs((MainActivityRuntime.romsDirs.value + tree.toString()).distinct())
        refresh(context)
    }

    fun removeFolder(context: Context, tree: String) {
        MainActivityRuntime.setRomsDirs(MainActivityRuntime.romsDirs.value - tree)
        refresh(context)
    }

    /** Whether [game] was added as a single file, so it can be taken off the list again. */
    fun isPicked(game: GameInfo): Boolean = game.uri.toString() in pickedIsos()

    /** Takes a picked ISO off the list. The player's file is left alone; a copy this app made is deleted. */
    fun removeIso(context: Context, game: GameInfo) {
        val id = game.uri.toString()
        savePicked(pickedIsos() - id)
        ownCopy(context, game.uri)?.delete()
        if (MainActivityRuntime.prefs.getString(KEY_PRIMARY, null) == id) {
            MainActivityRuntime.prefs.edit { remove(KEY_PRIMARY) }
        }
        refresh(context)
    }

    private fun gamesDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "games")

    /** The file behind [uri] when it is a copy made by [importIso], else null. */
    fun ownCopy(context: Context, uri: Uri): File? {
        if (uri.scheme != "file") return null
        val file = File(uri.path ?: return null)
        return file.takeIf { it.parentFile?.absolutePath == gamesDir(context).absolutePath }
    }

    /** Copies an ISO into the app's storage, so it keeps working when the original moves. */
    fun importIso(context: Context, uri: Uri) {
        if (copyJob?.isActive == true) return
        val app = context.applicationContext
        copyJob = scope.launch {
            var partial: File? = null
            try {
                val done = withContext(Dispatchers.IO) {
                    val source = DocumentFile.fromSingleUri(app, uri)
                    val name = NexusLogic.safeFileName(source?.name ?: "game.iso")
                    val total = source?.length() ?: 0L
                    val dir = gamesDir(app).apply { mkdirs() }
                    if (total > 0 && dir.usableSpace < total + 256L * 1024 * 1024) {
                        throw IOException(tr("Ruang penyimpanan tidak cukup.", "Not enough free storage."))
                    }
                    var target = File(dir, name)
                    var n = 2
                    while (target.exists()) {
                        target = File(dir, "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.', "iso")}")
                        n++
                    }
                    val temp = File(dir, ".${target.name}.part").also { partial = it }
                    copy.value = CopyProgress(name, 0, total)
                    val input = app.contentResolver.openInputStream(uri)
                        ?: throw IOException(tr("File tidak bisa dibaca.", "The file cannot be read."))
                    input.use { from ->
                        temp.outputStream().use { to ->
                            val buffer = ByteArray(COPY_BUFFER)
                            var copied = 0L
                            var shown = 0L
                            while (true) {
                                ensureActive()
                                val read = from.read(buffer)
                                if (read < 0) break
                                to.write(buffer, 0, read)
                                copied += read
                                if (copied - shown >= 8L * COPY_BUFFER) {
                                    shown = copied
                                    copy.value = CopyProgress(name, copied, total)
                                }
                            }
                            to.fd.sync()
                            if (total > 0 && copied != total) {
                                throw IOException(tr("Salinan tidak lengkap.", "The copy is incomplete."))
                            }
                        }
                    }
                    if (!temp.renameTo(target)) throw IOException(tr("Gagal menyimpan salinan.", "Could not save the copy."))
                    target
                }
                val id = Uri.fromFile(done).toString()
                savePicked(pickedIsos() + id)
                setPrimary(app, id)
                refresh(app)
                toast(app, tr("ISO selesai diimpor.", "ISO imported."))
            } catch (stopped: CancellationException) {
                partial?.delete()
                throw stopped
            } catch (failure: Exception) {
                partial?.delete()
                toast(app, tr("Impor gagal: ", "Import failed: ") + (failure.message ?: failure.javaClass.simpleName))
            } finally {
                copy.value = null
            }
        }
    }

    fun cancelImport() { copyJob?.cancel() }

    // ---- The list and the main game --------------------------------------------------------

    /** Shows the list of the last scan at once, then scans again. */
    fun load(context: Context) {
        if (games.value.isEmpty()) {
            val cached = GameLibraryRepository(context.applicationContext).loadCached().games
            if (cached.isNotEmpty()) publish(context, cached)
        }
        refresh(context)
    }

    fun refresh() { MainActivityRuntime.instance?.let { refresh(it.applicationContext) } }

    fun refresh(context: Context) {
        if (scanJob?.isActive == true) {
            scanAgain = true
            return
        }
        val app = context.applicationContext
        scanJob = scope.launch {
            scanning.value = true
            do {
                scanAgain = false
                runCatching { GameLibraryRepository(app).scan(MainActivityRuntime.romsDirs.value) }
                    .onSuccess { publish(app, it) }
                    .onFailure {
                        if (it is CancellationException) throw it
                        println("@@NEXUS_ISO@@ scan failed: $it")
                    }
            } while (scanAgain)
            scanning.value = false
        }
    }

    private fun publish(context: Context, list: List<GameInfo>) {
        games.value = list
        choosePrimary(context)
    }

    fun setPrimary(context: Context, id: String) {
        MainActivityRuntime.prefs.edit { putString(KEY_PRIMARY, id) }
        choosePrimary(context)
    }

    private fun choosePrimary(context: Context) {
        val list = games.value
        val recent = GameLibraryRepository(context.applicationContext).recentGames(list).map { it.uri.toString() }
        val pick = NexusLogic.pickPrimary(
            list.map(::entryOf),
            MainActivityRuntime.prefs.getString(KEY_PRIMARY, null),
            recent,
        )
        primary.value = list.firstOrNull { it.uri.toString() == pick?.id }
        refreshStatus(context)
    }

    fun refreshStatus(context: Context) {
        val game = primary.value
        statusJob?.cancel()
        if (game == null) {
            status.value = null
            return
        }
        if (status.value?.uri != game.uri.toString()) status.value = null
        val app = context.applicationContext
        statusJob = scope.launch {
            status.value = withContext(Dispatchers.IO) { readStatus(app, game) }
        }
    }

    private fun readStatus(context: Context, game: GameInfo): GameStatus {
        val uri = game.uri
        val file = if (uri.scheme == "file") uri.path?.let(::File) else null
        val document = if (file == null) runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull() else null
        val size = file?.length()?.takeIf { it > 0 }
            ?: runCatching { document?.length() }.getOrNull()?.takeIf { it > 0 }
        val image = runCatching {
            val descriptor = if (file != null) ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            else context.contentResolver.openFileDescriptor(uri, "r")
            descriptor?.use { open ->
                java.io.FileInputStream(open.fileDescriptor).use { stream ->
                    val channel = stream.channel
                    NexusLogic.discImageKind { at, length ->
                        val buffer = java.nio.ByteBuffer.allocate(length)
                        while (buffer.hasRemaining() && channel.read(buffer, at + buffer.position()) > 0) Unit
                        buffer.array().copyOf(buffer.position())
                    }
                }
            }
        }.getOrNull()
        val reachable = image != null
        val location = when {
            file != null && ownCopy(context, uri) != null -> tr("Penyimpanan aplikasi", "App storage")
            file != null -> NexusLogic.folderOfPath(file.path)
            else -> NexusLogic.folderOfDocumentId(runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull())
                ?: tr("Dipilih lewat pengelola file", "Chosen in the file picker")
        }
        val name = file?.name ?: runCatching { document?.name }.getOrNull() ?: game.title

        val serial = game.serial
        val states = if (serial == null) emptyList() else
            SaveCatalog.scan(context).filter { !it.isBackup && it.serial.equals(serial, ignoreCase = true) }
        return GameStatus(
            uri = uri.toString(),
            fileName = name,
            size = size,
            location = location,
            reachable = reachable,
            memoryCardSaves = if (serial == null) 0 else countCardSaves(context, serial),
            stateSaves = states.size,
            newestState = states.maxByOrNull { it.modified },
            states = states,
            image = image ?: DiscImageKind.Unknown,
        )
    }

    private fun countCardSaves(context: Context, serial: String): Int =
        File(MainActivityRuntime.assetCopyRoot(context), "memcards").listFiles().orEmpty()
            .filter { it.isDirectory || it.extension.equals("ps2", ignoreCase = true) }
            .sumOf { card ->
                runCatching {
                    Ps2MemoryCard.saveNames(card).count { Ps2Save.serialOf(it).equals(serial, ignoreCase = true) }
                }.getOrDefault(0)
            }

    // ---- BIOS ------------------------------------------------------------------------------

    fun biosFile(): File? = MainActivityRuntime.bios.value?.let(::File)?.takeIf { it.isFile && it.length() > 0 }

    /** "v2.00 Japan", read from the BIOS image itself; null when the file is not a PS2 BIOS. Off the main thread. */
    fun describeBios(file: File): String? = runCatching {
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).detachFd()
        NativeApp.getBiosInfoFromFd(fd)?.let { "${it.versionString} ${it.zone}".trim() }
    }.getOrNull()

    // ---- Starting the game -----------------------------------------------------------------

    /**
     * The Play and Load buttons of every page: says what is missing, or starts the main game, from
     * [entry] when one is given.
     */
    fun start(context: Context, entry: SaveEntry? = null) {
        val game = primary.value
        blocker.value = when {
            game == null -> Blocker.NoGame
            biosFile() == null -> Blocker.NoBios
            status.value?.reachable == false -> Blocker.Unreachable
            MainActivityRuntime.eState.value == com.armsx2.EmuState.RENDER_UNSUPPORTED -> Blocker.OldGpu
            else -> null
        }
        if (blocker.value != null || game == null) return
        if (entry != null) resume(context, game, entry) else play(context, game)
    }

    /** Whether [game] is the one played last. */
    fun isLastPlayed(context: Context, game: GameInfo): Boolean =
        GameLibraryRepository(context.applicationContext).recentGames(games.value).firstOrNull()?.uri == game.uri

    private fun markPlayed(context: Context, game: GameInfo) =
        GameLibraryRepository(context.applicationContext).markPlayed(game)

    fun play(context: Context, game: GameInfo) {
        bootFailure.value = null
        markPlayed(context, game)
        val path = if (game.uri.scheme == "file") game.uri.path ?: game.uri.toString() else game.uri.toString()
        MainActivityRuntime.launchGame(path, game)
    }

    /** Boots the game and loads its newest save state once it runs. */
    fun resume(context: Context, game: GameInfo, entry: SaveEntry) {
        bootFailure.value = null
        markPlayed(context, game)
        val app = context.applicationContext
        val onResult = { ok: Boolean ->
            if (!ok) toast(app, tr("Save state gagal dimuat. Game berjalan dari awal.",
                "The save state did not load. The game started from the beginning."))
        }
        if (entry.id.kind == SaveKind.Autosave) {
            MainActivityRuntime.launchGameFromAutosave(game, entry.id.autosaveIndex ?: 1, onResult)
        } else {
            MainActivityRuntime.launchGameFromSaveFile(game, entry.file.absolutePath, onResult)
        }
    }

    internal fun toast(context: Context, text: String) {
        MainActivityRuntime.instance?.runOnUiThread {
            Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
        }
    }

    /** The engine's scan asks for the name of a picked file here, since a lone document has no folder listing. */
    fun nameOf(context: Context, id: String): String? {
        val uri = id.toUri()
        if (uri.scheme == "file") return uri.path?.let(::File)?.takeIf { it.isFile }?.name
        return runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
    }
}
