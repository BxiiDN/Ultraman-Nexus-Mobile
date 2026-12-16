// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.armsx2.BuildConfig
import com.armsx2.CustomDriver
import com.armsx2.EnglishTitles
import com.armsx2.GameInfo
import com.armsx2.GpuInfo
import com.armsx2.config.ConfigStore
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ConfirmOverlay
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
private fun Note(text: String) = Text(text, color = Nx.SilverDim, fontSize = 13.sp, lineHeight = 19.sp)

// ---- ISO and BIOS ------------------------------------------------------------------------------

@Composable
fun NexusIsoPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val games = NexusStore.games.value
    val primary = NexusStore.primary.value
    val folders = MainActivityRuntime.romsDirs.value
    val ready = MainActivityRuntime.nativeReady.value
    val pickIso = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> NexusStore.addIso(context, uri) } }
    val copyIso = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> NexusStore.importIso(context, uri) } }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { tree -> NexusStore.addFolder(context, tree) } }
    var removing by remember { mutableStateOf<GameInfo?>(null) }
    LaunchedEffect(ready) { if (ready) NexusStore.load(context) }
    val any = arrayOf("*/*")

    NexusPage(tr("Kelola ISO & BIOS", "Manage ISO & BIOS"), tr("Gunakan ISO dan BIOS dari disc dan konsol milik Anda sendiri", "Use the ISO and BIOS of your own disc and console"), onBack) {
        NexusPanel(tr("Tambah game", "Add a game")) {
            Actions {
                NexusAction("nexus.iso.pick", tr("Pilih file ISO", "Choose ISO file"), primary = true) { pickIso.launch(any) }
                NexusAction("nexus.iso.folder", tr("Pindai folder", "Scan a folder")) { pickFolder.launch(null) }
                NexusAction("nexus.iso.copy", tr("Impor (salin) ke aplikasi", "Import (copy) into app")) { copyIso.launch(any) }
                NexusAction("nexus.iso.rescan", tr("Pindai ulang", "Scan again")) { NexusStore.refresh(context) }
            }
            Note(tr("ISO, CHD, CSO, ZSO, BIN, IMG, MDF, NRG, dan GZ didukung. Penyimpanan internal, kartu SD, dan USB dibuka lewat pemilih file Android.",
                "ISO, CHD, CSO, ZSO, BIN, IMG, MDF, NRG and GZ are supported. Internal storage, SD card and USB open in Android's file picker."))
            NexusStore.copy.value?.let { p ->
                Text("${p.name}  ${NexusLogic.formatSize(p.copied)} / ${NexusLogic.formatSize(p.total)}", color = Nx.Text, fontSize = 13.sp)
                LinearProgressIndicator(
                    progress = { if (p.total > 0) (p.copied.toFloat() / p.total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth(), color = Nx.Red, trackColor = Nx.Line,
                )
                NexusAction("nexus.iso.cancel", tr("Batalkan impor", "Cancel import")) { NexusStore.cancelImport() }
            }
        }

        NexusPanel(tr("Game ditemukan", "Games found") + " (${games.size})") {
            if (NexusStore.scanning.value) Note(tr("Memindai…", "Scanning…"))
            if (games.isEmpty() && !NexusStore.scanning.value) Note(tr("Belum ada game. Pilih file ISO di atas.", "No games yet. Choose an ISO file above."))
            games.forEach { game ->
                val id = game.uri.toString()
                val main = primary?.uri == game.uri
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(game.displayTitle(EnglishTitles.enabled.value), color = Nx.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(game.serial ?: tr("serial tidak terbaca", "no serial found"), game.region, game.extension.ifBlank { null },
                                if (main) tr("game utama", "main game") else null).joinToString("  ·  "),
                            color = if (main) Nx.Good else Nx.SilverDim, fontSize = 13.sp,
                        )
                    }
                    if (!main) NexusAction("nexus.iso.main.$id", tr("Jadikan utama", "Make main")) { NexusStore.setPrimary(context, id) }
                    if (NexusStore.isPicked(game)) NexusAction("nexus.iso.remove.$id", tr("Hapus", "Remove")) { removing = game }
                }
            }
        }

        if (folders.isNotEmpty()) NexusPanel(tr("Folder yang dipindai", "Scanned folders")) {
            folders.forEach { tree ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(Uri.decode(tree).substringAfterLast("/tree/"), color = Nx.Text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    NexusAction("nexus.folder.remove.$tree", tr("Lepas", "Remove")) { NexusStore.removeFolder(context, tree) }
                }
            }
        }

        NexusPanel("BIOS PS2") {
            val path = MainActivityRuntime.bios.value
            var info by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(path) { info = withContext(Dispatchers.IO) { NexusStore.biosFile()?.let(NexusStore::describeBios) } }
            NexusFact(tr("BIOS aktif", "Active BIOS"), info ?: tr("Belum diatur", "Not set"), if (info == null) Nx.Warn else Nx.Good)
            path?.let { NexusFact("File", File(it).name) }
            NexusAction("nexus.bios", tr("Atur BIOS", "Set BIOS"), primary = info == null) { UiNavigator.navigate(AppRoute.BiosManager()) }
        }
    }

    removing?.let { game ->
        val own = NexusStore.ownCopy(context, game.uri) != null
        ConfirmOverlay(
            title = tr("Hapus dari daftar?", "Remove from the list?"),
            message = if (own) tr("Salinan ISO di penyimpanan aplikasi ikut dihapus. Save data tidak disentuh.", "The ISO copy in app storage is deleted too. Saves are not touched.")
            else tr("File ISO asli tidak dihapus. Save data tidak disentuh.", "The original ISO is not deleted. Saves are not touched."),
            confirmLabel = tr("Hapus", "Remove"),
            destructive = own,
            onConfirm = { removing = null; NexusStore.removeIso(context, game) },
            onDismiss = { removing = null },
            idPrefix = "nexus-remove-iso",
        )
    }
}

// ---- Saves -------------------------------------------------------------------------------------

@Composable
fun NexusSavesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val game = NexusStore.primary.value
    val status = NexusStore.status.value
    var autosave by remember { mutableStateOf(MainActivityRuntime.prefs.getInt(MainActivityRuntime.KEY_AUTOSAVE_INTERVAL_MIN, 0)) }
    LaunchedEffect(Unit) { NexusStore.refreshStatus(context) }

    NexusPage("Save Data", game?.displayTitle(EnglishTitles.enabled.value) ?: tr("Belum ada game utama", "No main game yet"), onBack) {
        NexusPanel("Memory Card PS2") {
            NexusFact(tr("Save game ini", "Saves of this game"), (status?.memoryCardSaves ?: 0).toString())
            Note(tr("Buat, impor, ekspor, cadangkan, pulihkan, dan hapus memory card. Dua slot dan banyak card didukung.",
                "Create, import, export, back up, restore and delete memory cards. Two slots and any number of cards."))
            NexusAction("nexus.save.cards", tr("Kelola Memory Card", "Manage memory cards"), primary = true) { UiNavigator.navigate(AppRoute.MemoryCardManager()) }
        }
        NexusPanel("Save State") {
            NexusFact(tr("State tersimpan", "Saved states"), (status?.stateSaves ?: 0).toString())
            Note(tr("Simpan dan muat cepat tersedia di menu saat game berjalan. Di sini state bisa dimuat, dicadangkan, diimpor, dan dihapus.",
                "Quick save and load are in the menu while a game runs. Here states can be loaded, backed up, imported and deleted."))
            NexusAction("nexus.save.states", tr("Kelola Save State", "Manage save states")) { UiNavigator.navigate(AppRoute.SaveManager(game?.serial)) }
        }
        NexusPanel(tr("Simpan otomatis", "Automatic save")) {
            Actions {
                listOf(0, 5, 10, 15).forEach { minutes ->
                    NexusAction("nexus.autosave.$minutes", if (minutes == 0) tr("Mati", "Off") else tr("$minutes menit", "$minutes min"), primary = autosave == minutes) {
                        autosave = minutes
                        MainActivityRuntime.prefs.edit().putInt(MainActivityRuntime.KEY_AUTOSAVE_INTERVAL_MIN, minutes).apply()
                    }
                }
            }
            Note(tr("Menulis save state berkala saat game berjalan. Bisa terasa tersendat sesaat ketika menyimpan.",
                "Writes a save state at this interval while a game runs. There can be a short hitch as it saves."))
        }
        Note(tr("Memperbarui aplikasi tidak menghapus save. Mencopot aplikasi menghapusnya, jadi ekspor dulu.",
            "Updating the app keeps your saves. Uninstalling it deletes them, so export first."))
    }
}

// ---- Information -------------------------------------------------------------------------------

private class DeviceFacts(val rows: List<Pair<String, String>>)

private fun readDevice(context: Context): DeviceFacts {
    val gl = GpuInfo.glStrings()
    val none = tr("Tidak tersedia dari Android", "Not offered by Android")
    val features = context.packageManager.systemAvailableFeatures
    val vulkan = features.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val output = ConfigStore.loadGlobal().output
    val driver = CustomDriver.listInstalled(context).firstOrNull { it.id == output.customDriverId }?.name
    return DeviceFacts(listOf(
        tr("Nama GPU", "GPU name") to (gl.renderer ?: none),
        tr("Vendor GPU", "GPU vendor") to (gl.vendor ?: none),
        tr("Versi Vulkan", "Vulkan version") to (vulkan?.let(NexusLogic::vulkanVersion) ?: none),
        tr("OpenGL ES & driver", "OpenGL ES & driver") to (gl.version ?: none),
        tr("Renderer terpilih", "Chosen renderer") to when (output.renderer) {
            "vulkan" -> "Vulkan"
            "opengl" -> "OpenGL ES"
            "software" -> "Software"
            else -> tr("Otomatis", "Automatic")
        },
        tr("Driver Vulkan", "Vulkan driver") to (driver ?: tr("Driver sistem", "System driver")),
        tr("RAM (dipakai bersama GPU)", "RAM (shared with the GPU)") to "${NexusLogic.formatSize(memory.availMem)} / ${NexusLogic.formatSize(memory.totalMem)}",
        tr("Perangkat", "Device") to "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}",
    ))
}

@Composable
fun NexusInfoPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var device by remember { mutableStateOf<DeviceFacts?>(null) }
    var exported by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { device = withContext(Dispatchers.IO) { readDevice(context.applicationContext) } }
    val saveLogs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val count = withContext(Dispatchers.IO) { runCatching { writeLogs(context.applicationContext, uri) }.getOrDefault(-1) }
            exported = when {
                count > 0 -> tr("$count file log tersimpan.", "$count log files saved.")
                count == 0 -> tr("Belum ada log. Jalankan game dulu.", "No logs yet. Run a game first.")
                else -> tr("Log gagal disimpan.", "The logs could not be saved.")
            }
        }
    }

    NexusPage(tr("Informasi", "Information"), "Ultraman Nexus PS2 v${BuildConfig.VERSION_NAME}", onBack) {
        NexusPanel(tr("GPU dan driver", "GPU and driver")) {
            device?.rows?.forEach { (label, value) -> NexusFact(label, value) } ?: Note(tr("Membaca…", "Reading…"))
            Note(tr("Driver Turnip bisa dipasang di dalam aplikasi untuk GPU Adreno tanpa root. Driver sistem tidak diubah.",
                "On Adreno GPUs a Turnip driver can be installed inside the app, without root. The system driver is not changed."))
            Actions {
                NexusAction("nexus.info.renderer", tr("Renderer & driver", "Renderer & driver"), primary = true) { UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Performance)) }
                NexusAction("nexus.info.overlay", tr("Monitor performa", "Performance monitor")) { UiNavigator.navigate(AppRoute.Settings(SettingsCategory.OnScreen)) }
                NexusAction("nexus.info.audio", tr("Pengaturan audio", "Audio settings")) { UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Audio)) }
                NexusAction("nexus.info.patches", tr("Patch & widescreen", "Patches & widescreen")) { UiNavigator.navigate(AppRoute.PatchManager) }
            }
        }
        NexusPanel(tr("Log diagnosa", "Diagnostic logs")) {
            Note(tr("Berisi error ISO, BIOS, CPU, GPU, audio, dan crash dari runtime. Tidak dikirim ke mana pun.",
                "Holds the runtime's ISO, BIOS, CPU, GPU, audio and crash errors. Nothing is sent anywhere."))
            NexusAction("nexus.info.logs", tr("Simpan log (.zip)", "Save logs (.zip)")) { saveLogs.launch("ultraman-nexus-ps2-logs.zip") }
            exported?.let { Text(it, color = Nx.Text, fontSize = 13.sp) }
        }
        NexusPanel(tr("Lisensi dan sumber", "Licence and sources")) {
            Note(tr("Runtime PS2: ARMSX2 ${BuildConfig.GIT_COMMIT}, turunan PCSX2, berlisensi GPL-3.0. Aplikasi ini proyek penggemar tidak resmi dan tidak terkait dengan Tsuburaya Productions, Bandai, atau Sony.",
                "PS2 runtime: ARMSX2 ${BuildConfig.GIT_COMMIT}, derived from PCSX2, under GPL-3.0. This is an unofficial fan project, not affiliated with Tsuburaya Productions, Bandai or Sony."))
            NexusAction("nexus.info.about", tr("Lihat lisensi lengkap", "See full licences")) { UiNavigator.navigate(AppRoute.About) }
        }
    }
}

private fun writeLogs(context: Context, target: Uri): Int {
    val folders = listOfNotNull(
        File(MainActivityRuntime.assetCopyRoot(context), "logs"),
        context.getExternalFilesDir(null)?.let { File(it, "logs") },
    ).distinctBy { it.absolutePath }
    val files = folders.flatMap { it.listFiles().orEmpty().filter(File::isFile) }.distinctBy { it.name }
    if (files.isEmpty()) return 0
    val output = context.contentResolver.openOutputStream(target) ?: return -1
    ZipOutputStream(output).use { zip ->
        files.forEach { file ->
            zip.putNextEntry(ZipEntry(file.name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return files.size
}
