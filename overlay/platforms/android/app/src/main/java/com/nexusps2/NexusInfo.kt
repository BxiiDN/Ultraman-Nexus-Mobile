// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.armsx2.BuildConfig
import com.armsx2.CustomDriver
import com.armsx2.GpuInfo
import com.armsx2.R
import com.armsx2.config.ConfigStore
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.InGameOverlay
import com.armsx2.ui.bios.BiosManagerViewModel
import com.armsx2.ui.common.ChoiceOverlay
import com.armsx2.ui.common.NotifyOverlay
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class DeviceFacts(val api: String, val gpu: String, val driver: String, val memory: String)

private fun readDevice(context: Context, key: String?): DeviceFacts {
    val gl = GpuInfo.glStrings()
    val none = tr("Tidak tersedia dari Android", "Not offered by Android")
    val vulkan = context.packageManager.systemAvailableFeatures
        .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version?.let(NexusLogic::vulkanVersion)
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val output = ConfigStore.resolveForGame(key).output
    return DeviceFacts(
        api = when (output.renderer) {
            "vulkan" -> "Vulkan ${vulkan ?: ""}".trim()
            "opengl" -> gl.version?.let { Regex("OpenGL ES [0-9.]+").find(it)?.value } ?: "OpenGL ES"
            "software" -> "Software"
            else -> tr("Otomatis", "Automatic") + (vulkan?.let { " (Vulkan $it)" } ?: "")
        },
        gpu = gl.renderer ?: none,
        driver = CustomDriver.listInstalled(context).firstOrNull { it.id == output.customDriverId }?.name ?: tr("Driver sistem", "System driver"),
        memory = "${NexusLogic.formatSize(memory.availMem)} / ${NexusLogic.formatSize(memory.totalMem)}",
    )
}

private fun overlayShown(): Boolean = when (MainActivityRuntime.prefs.getString("ui.osdMode", null)) {
    InGameOverlay.OsdMode.Full.name, InGameOverlay.OsdMode.Min.name -> true
    InGameOverlay.OsdMode.Off.name -> false
    // Nothing chosen: the single figures picked in the settings page decide.
    else -> ConfigStore.loadGlobal().osd.let { it.osdShowFps || it.osdShowVps || it.osdShowSpeed || it.osdShowCpu || it.osdShowGpu || it.osdShowFrameTimes }
}

@Composable
fun NexusInfoPage() = NexusShell(NxPage.Info) { d ->
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BiosManagerViewModel = viewModel()
    val key = NexusStore.primary.value?.settingsKey
    val bios = rememberBios()
    val ready = MainActivityRuntime.nativeReady.value
    val settings = remember(key) { ConfigStore.resolveForGame(key) }
    var device by remember { mutableStateOf<DeviceFacts?>(null) }
    var overlay by remember { mutableStateOf(overlayShown()) }
    var licences by remember { mutableStateOf(false) }
    LaunchedEffect(key) { device = withContext(Dispatchers.IO) { readDevice(context.applicationContext, key) } }
    val pickBios = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }
    val saveLogs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val count = withContext(Dispatchers.IO) { runCatching { writeLogs(context.applicationContext, uri) }.getOrDefault(-1) }
            NexusStore.toast(context, when {
                count > 0 -> tr("$count file log tersimpan.", "$count log files saved.")
                count == 0 -> tr("Belum ada log. Jalankan game dulu.", "No logs yet. Run a game first.")
                else -> tr("Log gagal disimpan.", "The logs could not be saved.")
            })
        }
    }

    NexusGlass(
        d, R.drawable.ic_nx_info, tr("INFORMASI", "INFORMATION"),
        tr("KONFIGURASI BIOS, TELEMETRI PERANGKAT & STATUS RUNTIME", "BIOS, DEVICE AND RUNTIME STATUS"),
        actions = {
            NxButton(d, "nexus.info.bios", tr("Pilih File BIOS", "Choose BIOS file"), NxLook.Red, enabled = ready && !vm.state.value.busy) { pickBios.launch(arrayOf("*/*")) }
            NxButton(d, "nexus.info.licence", tr("Lisensi & Log", "Licences & logs"), NxLook.Silver) { licences = true }
        },
    ) {
        val waiting = tr("Memeriksa…", "Checking…")
        NxPair(d, left = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_chip, tr("KONFIGURASI BIOS & RUNTIME", "BIOS & RUNTIME"))
                NxList(d) {
                    NxRow(d, tr("File BIOS PS2", "PS2 BIOS file")) {
                        val file = MainActivityRuntime.bios.value?.let { File(it).name }
                        NxValue(
                            d, when {
                                bios != null -> "$file (Valid, $bios)"
                                !ready || vm.state.value.busy -> waiting
                                file != null -> tr("$file (tidak valid)", "$file (not valid)")
                                else -> tr("Belum diatur", "Not set")
                            },
                            if (bios != null || !ready) Nx.Text else Nx.Warn, Modifier.weight(1f, fill = false),
                        )
                        if (bios != null) {
                            Spacer(Modifier.width(6.dp))
                            NexusIcon(R.drawable.ic_nx_check, Nx.Good, Modifier.size((d.body.value * 1.3f).dp))
                        }
                    }
                    NxDivider()
                    NxRow(d, tr("Arsitektur CPU", "CPU")) {
                        val jit = listOfNotNull("EE".takeIf { settings.cpu.recEE }, "IOP".takeIf { settings.cpu.recIOP }, "VU".takeIf { settings.cpu.recVU0 && settings.cpu.recVU1 })
                        NxValue(d, "${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()} (${if (jit.isEmpty()) "interpreter" else jit.joinToString("/") + " JIT"})")
                    }
                    NxDivider()
                    NxRow(d, "Audio SPU2") {
                        NxValue(d, if (settings.audio.audioMuted) tr("Dibisukan", "Muted") else "Buffer ${settings.audio.audioBufferMs} ms • Output ${settings.audio.audioOutputLatencyMs} ms")
                    }
                    NxDivider()
                    NxRow(d, tr("Overlay Performa", "Performance overlay")) {
                        NxValue(d, if (overlay) tr("Aktif", "On") else tr("Mati", "Off"), modifier = Modifier.weight(1f))
                        NxToggle(d, "nexus.info.osd", tr("Overlay Performa", "Performance overlay"), overlay) { on ->
                            if (ready) {
                                InGameOverlay.setOsdMode(if (on) InGameOverlay.OsdMode.Full else InGameOverlay.OsdMode.Off)
                                overlay = on
                            }
                        }
                    }
                }
                Spacer(Modifier.height(d.inner * 0.7f))
                NxButtons(d) {
                    NxButton(d, "nexus.info.bioses", tr("Kelola BIOS", "Manage BIOS"), NxLook.Quiet) { NexusGuard.go(AppRoute.BiosManager()) }
                    NxButton(d, "nexus.info.audio", "Audio", NxLook.Quiet) { NexusGuard.go(AppRoute.Settings(SettingsCategory.Audio)) }
                    NxButton(d, "nexus.info.monitor", "Overlay", NxLook.Quiet) { NexusGuard.go(AppRoute.Settings(SettingsCategory.OnScreen)) }
                }
            }
        }, right = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_gpu, tr("TELEMETRI GPU & SISTEM", "GPU & SYSTEM"))
                NxList(d) {
                    listOf(
                        "Graphics API" to device?.api, "GPU Renderer" to device?.gpu, "Driver GPU" to device?.driver, "RAM" to device?.memory,
                        tr("Sistem Android", "Android") to "Android ${Build.VERSION.RELEASE} (${Build.MODEL})",
                        tr("Versi Aplikasi", "App version") to "v${BuildConfig.VERSION_NAME} Open Source",
                    ).forEachIndexed { i, (label, value) ->
                        if (i > 0) NxDivider()
                        NxRow(d, label) { NxValue(d, value ?: waiting) }
                    }
                }
                Spacer(Modifier.height(d.inner * 0.7f))
                NxButtons(d) {
                    NxButton(d, "nexus.info.driver", "Driver GPU", NxLook.Quiet) { NexusGuard.go(AppRoute.Settings(SettingsCategory.Graphics)) }
                    NxButton(d, "nexus.info.patches", "Patch & Widescreen", NxLook.Quiet) { NexusGuard.go(AppRoute.PatchManager) }
                }
            }
        })
    }

    vm.state.value.error?.let { why ->
        NotifyOverlay(
            title = tr("File BIOS tidak bisa dipakai", "This BIOS file cannot be used"),
            message = tr("Pilih dump BIOS dari konsol PS2 milik Anda (biasanya .bin, 4 MB).", "Choose a BIOS dumped from your own PS2 console (usually .bin, 4 MB).") + "\n\n" + why,
            onDismiss = { vm.dismissError() }, idPrefix = "nexus-bios-error",
        )
    }
    if (licences) ChoiceOverlay(
        title = tr("Lisensi & Log", "Licences & logs"),
        message = tr("Runtime PS2: ARMSX2 ${BuildConfig.GIT_COMMIT}, turunan PCSX2, berlisensi GPL-3.0. Aplikasi ini proyek penggemar tidak resmi dan tidak terkait dengan Tsuburaya Productions, Bandai, atau Sony.\n\nLog berisi error ISO, BIOS, CPU, GPU, audio, dan crash. Tidak dikirim ke mana pun.",
            "PS2 runtime: ARMSX2 ${BuildConfig.GIT_COMMIT}, derived from PCSX2, under GPL-3.0. This is an unofficial fan project, not affiliated with Tsuburaya Productions, Bandai or Sony.\n\nLogs hold ISO, BIOS, CPU, GPU, audio and crash errors. Nothing is sent anywhere."),
        choices = listOf(
            tr("Tutup", "Close") to { licences = false },
            tr("Simpan log", "Save logs") to { licences = false; saveLogs.launch("ultraman-nexus-ps2-logs.zip") },
            tr("Lisensi lengkap", "Full licences") to { licences = false; NexusGuard.go(AppRoute.About) },
        ),
        onDismiss = { licences = false }, idPrefix = "nexus-licences",
    )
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
