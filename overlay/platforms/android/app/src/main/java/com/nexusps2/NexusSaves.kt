// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.armsx2.MemoryCardBackup
import com.armsx2.R
import com.armsx2.config.ConfigStore
import com.armsx2.memcard.Ps2MemoryCard
import com.armsx2.navigation.AppRoute
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ChoiceOverlay
import com.armsx2.ui.common.ConfirmOverlay
import com.armsx2.ui.common.NotifyOverlay
import com.armsx2.ui.memorycards.MemoryCardItem
import com.armsx2.ui.memorycards.MemoryCardViewModel
import com.armsx2.ui.saves.SaveEntry
import com.armsx2.ui.saves.SaveKind
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.co.iefriends.pcsx2.NativeApp

/** What is in a slot of the main game, read from the card itself. */
private class CardSlot(val slot: Int, val name: String, val enabled: Boolean, val file: File, val exists: Boolean, val totalKb: Long, val freeKb: Long?)

private fun readSlot(context: android.content.Context, slot: Int, key: String?): CardSlot {
    val system = ConfigStore.resolveForGame(key).system
    val name = if (slot == 1) system.memoryCardSlot1Filename else system.memoryCardSlot2Filename
    val file = File(MemoryCardBackup.cardsDir(context), name)
    val exists = file.exists()
    return CardSlot(
        slot, name, if (slot == 1) system.memoryCardSlot1Enabled else system.memoryCardSlot2Enabled, file, exists,
        // A folder card has no size of its own; games are told it is an 8 MB one.
        if (file.isFile) NexusLogic.cardCapacityKb(file.length()) else 8192L,
        if (exists) Ps2MemoryCard.freeKb(file) else null,
    )
}

private enum class CardAsk { Import, Restore, Delete }

@Composable
fun NexusSavesPage() = NexusShell(NxPage.Saves) { d ->
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: MemoryCardViewModel = viewModel()
    val game = NexusStore.primary.value
    val key = game?.settingsKey
    val ready = MainActivityRuntime.nativeReady.value
    var slots by remember { mutableStateOf<List<CardSlot>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<CardAsk?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<File?>(null) }
    var autosave by remember { mutableIntStateOf(MainActivityRuntime.prefs.getInt(MainActivityRuntime.KEY_AUTOSAVE_INTERVAL_MIN, 0)) }
    LaunchedEffect(Unit) { NexusStore.refreshStatus(context) }
    LaunchedEffect(reload, key, ready) {
        slots = withContext(Dispatchers.IO) {
            if (ready) vm.refresh()
            listOf(readSlot(context, 1, key), readSlot(context, 2, key))
        }
    }

    /** Runs one card operation off the main thread and says how it went, with the engine's reason when it did not. */
    val run = { done: String?, failed: String, work: () -> Unit ->
        scope.launch {
            vm.dismissMessage()
            withContext(Dispatchers.IO) { runCatching(work) }.exceptionOrNull()?.let { problem = failed + "\n" + it.message }
            val error = vm.state.value.error
            if (error != null) problem = "$failed\n$error" else if (problem == null && done != null) NexusStore.toast(context, done)
            vm.dismissMessage()
            reload++
            NexusStore.refreshStatus(context)
        }
        Unit
    }
    /** Puts [file] in [slot] for every game, and for the main game too when it has a card of its own there. */
    val put = { file: File, slot: Int ->
        run(tr("${file.name} dipasang di Slot $slot.", "${file.name} is in slot $slot."), tr("Card gagal dipasang.", "The card could not be put in.")) {
            vm.refresh()
            val item = vm.state.value.cards.firstOrNull { it.file.name == file.name } ?: MemoryCardItem(file, false, false, file.length())
            vm.assign(slot, item)
            if (key != null && !vm.perGameCard(key, slot).equals(file.name, true)) vm.assignToGame(key, slot, item)
        }
    }
    val importCard = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run(null, tr("Impor gagal.", "The import failed.")) { vm.import(uri) }
    }
    val first = slots.firstOrNull { it.slot == 1 }
    val exportCard = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null && first != null) run(tr("${first.name} diekspor.", "${first.name} exported."), tr("Ekspor gagal.", "The export failed.")) { vm.export(first.file, uri) }
    }

    NexusGlass(
        d, R.drawable.ic_nx_card, "SAVE DATA", tr("VIRTUAL MEMORY CARD PS2 & SAVE STATE", "VIRTUAL PS2 MEMORY CARD & SAVE STATES"),
        actions = {
            NxButton(d, "nexus.card.new", tr("+ Buat Memory Card", "+ New memory card"), NxLook.Red, enabled = ready) {
                run(null, tr("Memory card gagal dibuat.", "The memory card could not be made.")) {
                    val cards = MemoryCardBackup.cardsDir(context).apply { mkdirs() }.list().orEmpty().map { it.lowercase(Locale.ROOT) }
                    val name = (1..99).map { "Nexus%02d.ps2".format(Locale.ROOT, it) }.first { it.lowercase(Locale.ROOT) !in cards }
                    vm.create(name, 1, 1)
                    if (vm.state.value.error == null) created = File(MemoryCardBackup.cardsDir(context), name)
                }
            }
            NxButton(d, "nexus.card.import", "Import / Backup", NxLook.Silver) { ask = CardAsk.Import }
        },
    ) {
        NxPair(d, left = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_card, "MEMORY CARD VIRTUAL")
                if (first != null) NxList(d, lit = true) {
                    Row(Modifier.fillMaxWidth().padding(top = d.inner * 0.2f), verticalAlignment = Alignment.CenterVertically) {
                        NexusIcon(R.drawable.ic_nx_card, Nx.RedSoft, Modifier.size((d.body.value * 1.4f).dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Slot 1: ${first.name}", color = Nx.Text, fontSize = d.body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        NxTag(d, if (first.enabled) tr("AKTIF", "ACTIVE") else tr("DILEPAS", "OUT"))
                    }
                    val used = first.freeKb?.let { (first.totalKb - it).coerceAtLeast(0) }
                    NxNote(
                        d, when {
                            !first.exists -> tr("Belum dibuat. Runtime membuatnya saat game pertama kali jalan.", "Not made yet. The runtime makes it when the game first runs.")
                            used == null -> tr("${NexusLogic.megabytes(first.totalKb)} • belum diformat, game akan menawarkannya", "${NexusLogic.megabytes(first.totalKb)} • not formatted yet, the game will offer to")
                            else -> "${NexusLogic.megabytes(used)} / ${NexusLogic.megabytes(first.totalKb)}   •   " + tr("${NexusStore.status.value?.memoryCardSaves ?: 0} save game ini", "${NexusStore.status.value?.memoryCardSaves ?: 0} saves of this game")
                        }, Modifier.padding(vertical = d.inner * 0.25f),
                    )
                    val bar = RoundedCornerShape(4.dp)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(bar).background(Nx.Line)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(((used ?: 0L).toFloat() / first.totalKb.coerceAtLeast(1)).coerceIn(0f, 1f)).clip(bar).background(Nx.RedBright))
                    }
                    Row(Modifier.fillMaxWidth().height(d.row), verticalAlignment = Alignment.CenterVertically) {
                        NxValue(d, if (autosave > 0) tr("Auto-Save state: $autosave menit", "Auto-save state: $autosave min") else tr("Auto-Save state: Mati", "Auto-save state: off"), modifier = Modifier.weight(1f))
                        NxToggle(d, "nexus.autosave", "Auto-Save", autosave > 0) { on ->
                            autosave = if (on) 10 else 0
                            MainActivityRuntime.prefs.edit().putInt(MainActivityRuntime.KEY_AUTOSAVE_INTERVAL_MIN, autosave).apply()
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = d.inner * 0.3f), horizontalArrangement = Arrangement.spacedBy(d.inner * 0.5f)) {
                        NxButton(d, "nexus.card.export", "Export", NxLook.Silver, Modifier.weight(1f), enabled = first.file.isFile) { exportCard.launch(first.name) }
                        NxButton(d, "nexus.card.restore", "Restore", NxLook.Silver, Modifier.weight(1f)) { ask = CardAsk.Restore }
                        NxButton(d, "nexus.card.delete", tr("Hapus", "Delete"), NxLook.Red, Modifier.weight(1f), enabled = first.exists) { ask = CardAsk.Delete }
                    }
                } else NxNote(d, tr("Membaca…", "Reading…"))
                Spacer(Modifier.height(d.inner * 0.7f))
                slots.firstOrNull { it.slot == 2 }?.let { second ->
                    NxList(d) {
                        Row(Modifier.fillMaxWidth().padding(vertical = d.inner * 0.3f), verticalAlignment = Alignment.CenterVertically) {
                            NexusIcon(R.drawable.ic_nx_card, Nx.SilverDim, Modifier.size((d.body.value * 1.4f).dp))
                            Spacer(Modifier.width(8.dp))
                            val state = when {
                                !second.enabled -> tr("dilepas", "out")
                                !second.exists -> tr("belum dibuat", "not made yet")
                                else -> NexusLogic.megabytes(second.totalKb) + " • " + tr("siap", "ready")
                            }
                            Text("Slot 2: ${second.name} ($state)", color = Nx.Silver, fontSize = d.minor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(d.inner * 0.7f))
                }
                NxButton(d, "nexus.card.all", tr("Semua memory card", "All memory cards"), NxLook.Quiet) { NexusGuard.go(AppRoute.MemoryCardManager()) }
            }
        }, right = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_clock, "SAVE STATE & QUICK SAVE")
                val status = NexusStore.status.value
                val newest = status?.newestState
                Column(verticalArrangement = Arrangement.spacedBy(d.inner * 0.6f)) {
                    StateRow(d, if (newest == null) tr("Belum ada save state", "No save states yet") else tr("Terbaru", "Newest") + " • " + kindOf(newest), newest) {
                        NxButton(d, "nexus.state.quick", "Quick Load", NxLook.Red, enabled = newest != null) { newest?.let { NexusStore.start(context, it) } }
                    }
                    val bySlot = status?.states.orEmpty().filter { it.id.kind == SaveKind.Slot }.associateBy { it.id.slot ?: 0 }
                    (0..maxOf(1, bySlot.keys.maxOrNull() ?: 0).coerceAtMost(9)).forEach { n ->
                        val entry = bySlot[n]
                        StateRow(d, "Save State #${n + 1}", entry) {
                            if (entry != null) NxButton(d, "nexus.state.$n", "Load State", NxLook.Silver) { NexusStore.start(context, entry) }
                        }
                    }
                    NxNote(d, tr("State disimpan dari menu saat game berjalan.", "States are saved from the menu while the game runs."))
                    NxButton(d, "nexus.state.all", tr("Semua save state", "All save states"), NxLook.Quiet) { NexusGuard.go(AppRoute.SaveManager(game?.serial)) }
                }
            }
        })
    }

    val close = { ask = null }
    val clash = vm.state.value.clash
    val imported = vm.state.value.imported
    val place = created ?: imported?.takeIf { !it.replaced }?.file
    when {
        problem != null -> NotifyOverlay(tr("Tidak berhasil", "That did not work"), problem.orEmpty(), onDismiss = { problem = null }, idPrefix = "nexus-card-problem")
        clash != null -> ChoiceOverlay(
            title = tr("Nama card sudah ada", "A card has that name"),
            message = tr("${clash.existing.name} sudah ada. Jika diganti, card lama dicadangkan dulu.", "${clash.existing.name} is already here. If you replace it, the old card is backed up first."),
            choices = buildList {
                add(tr("Batal", "Cancel") to { vm.dismissClash() })
                add(tr("Simpan keduanya", "Keep both") to { run(null, tr("Impor gagal.", "The import failed.")) { vm.keepBoth(clash) } })
                if (clash.canReplace) add(tr("Ganti", "Replace") to { run(tr("Memory card diganti.", "Memory card replaced."), tr("Impor gagal.", "The import failed.")) { vm.replace(clash) } })
            },
            onDismiss = { vm.dismissClash() }, idPrefix = "nexus-card-clash", focus = 1, primary = 1,
        )
        place != null -> {
            val done = { created = null; vm.dismissImported() }
            ChoiceOverlay(
                title = tr("Pasang ${place.name}?", "Put ${place.name} in a slot?"),
                message = tr("Card yang sekarang terpasang tidak dihapus.", "The card that is in now is not deleted."),
                choices = listOf(
                    tr("Nanti", "Later") to done,
                    "Slot 2" to { done(); put(place, 2) },
                    "Slot 1" to { done(); put(place, 1) },
                ),
                onDismiss = done, idPrefix = "nexus-card-place",
            )
        }
        ask == CardAsk.Import -> ChoiceOverlay(
            title = "Import / Backup",
            message = tr("Impor card .ps2 (atau folder card dalam .zip), atau cadangkan card Slot 1 sekarang.", "Import a .ps2 card (or a folder card in a .zip), or back up the slot 1 card now."),
            choices = listOf(
                tr("Batal", "Cancel") to close,
                tr("Cadangkan Slot 1", "Back up slot 1") to {
                    close()
                    if (first != null) run(tr("${first.name} dicadangkan.", "${first.name} backed up."), tr("Cadangan gagal dibuat.", "The backup could not be made.")) { vm.backupNow(first.file) }
                },
                tr("Impor file", "Import a file") to { close(); importCard.launch(arrayOf("*/*")) },
            ),
            onDismiss = close, idPrefix = "nexus-card-import",
        )
        ask == CardAsk.Restore && first != null -> {
            val backups = remember(first) { vm.backups(first.file).take(3) }
            if (backups.isEmpty()) NotifyOverlay(
                tr("Belum ada cadangan", "No backups yet"),
                tr("Cadangan ${first.name} dibuat otomatis saat game dijalankan, atau lewat Import / Backup.", "Backups of ${first.name} are made when a game runs, or with Import / Backup."),
                onDismiss = close, idPrefix = "nexus-card-none",
            ) else ChoiceOverlay(
                title = "Restore ${first.name}",
                message = tr("Isi card sekarang dicadangkan dulu sebelum diganti.", "What is on the card now is backed up before it is replaced."),
                choices = listOf(tr("Batal", "Cancel") to close) + backups.map { snap ->
                    snap.takenAtText to {
                        close()
                        run(tr("Memory card dipulihkan.", "Memory card restored."), tr("Restore gagal.", "The restore failed.")) { vm.restoreBackup(snap) }
                    }
                },
                onDismiss = close, idPrefix = "nexus-card-restore", focus = 1, primary = 1,
            )
        }
        ask == CardAsk.Delete && first != null -> ConfirmOverlay(
            title = tr("Hapus ${first.name}?", "Delete ${first.name}?"),
            message = tr("Semua save di card ini hilang dari game. Cadangan dibuat dulu dan bisa dikembalikan lewat Restore.", "The game loses every save on this card. A backup is made first, and Restore brings it back."),
            confirmLabel = tr("Hapus", "Delete"), destructive = true,
            onConfirm = {
                close()
                run(tr("${first.name} dihapus. Cadangannya ada di Restore.", "${first.name} deleted. Its backup is under Restore."), tr("Card tidak dihapus.", "The card was not deleted.")) {
                    check(!NativeApp.hasActiveVM()) { tr("Hentikan game dulu.", "Stop the game first.") }
                    checkNotNull(MemoryCardBackup.snapshot(context.applicationContext, first.file, MemoryCardBackup.Reason.MANUAL, game = null)) { tr("Cadangan gagal dibuat.", "The backup could not be made.") }
                    check(if (first.file.isDirectory) first.file.deleteRecursively() else first.file.delete()) { tr("File tidak bisa dihapus.", "The file could not be deleted.") }
                }
            },
            onDismiss = close, idPrefix = "nexus-card-delete",
        )
    }
}

private fun kindOf(entry: SaveEntry): String = if (entry.id.kind == SaveKind.Autosave) "Auto-Save" else "Save State #${(entry.id.slot ?: 0) + 1}"

@Composable
private fun StateRow(d: NxDims, name: String, entry: SaveEntry?, action: @Composable () -> Unit) {
    NxList(d) {
        Row(Modifier.fillMaxWidth().height(d.row), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = Nx.Text, fontSize = d.body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                NxNote(d, entry?.let { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(it.modified)) } ?: tr("Slot kosong", "Empty"))
            }
            action()
        }
    }
}
