// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.armsx2.EnglishTitles
import com.armsx2.GameInfo
import com.armsx2.R
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ConfirmOverlay

@Composable
fun NexusIsoPage() = NexusShell(NxPage.Iso) { d ->
    val context = LocalContext.current
    val any = arrayOf("*/*")
    val games = NexusStore.games.value
    val main = NexusStore.primary.value
    val folders = MainActivityRuntime.romsDirs.value
    val english = EnglishTitles.enabled.value
    val pickIso = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> NexusStore.addIso(context, uri) } }
    val copyIso = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> NexusStore.importIso(context, uri) } }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { tree -> NexusStore.addFolder(context, tree) } }
    var removing by remember { mutableStateOf<GameInfo?>(null) }

    NexusGlass(
        d, R.drawable.ic_nx_disc, tr("KELOLA ISO", "MANAGE ISO"),
        tr("MANAJEMEN FILE GAME & STORAGE ACCESS FRAMEWORK", "GAME FILES THROUGH THE STORAGE ACCESS FRAMEWORK"),
        actions = {
            NxButton(d, "nexus.iso.pick", tr("+ Pilih File ISO", "+ Choose ISO file"), NxLook.Red) { pickIso.launch(any) }
            NxButton(d, "nexus.iso.folder", tr("Pindai Folder", "Scan a folder"), NxLook.Silver) { pickFolder.launch(null) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(d.inner)) {
            if (main != null) MainGame(d, main) { removing = main }

            Row(
                Modifier.fillMaxWidth()
                    .drawBehind {
                        val dash = 8.dp.toPx()
                        drawRoundRect(
                            if (main == null) Nx.RedSoft else Nx.SilverDim, cornerRadius = CornerRadius(8.dp.toPx()),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.7f))),
                        )
                    }
                    .nexusButton("nexus.iso.add") { pickIso.launch(any) }
                    .padding(d.inner * 1.3f),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                NexusIcon(R.drawable.ic_nx_add_folder, if (nexusSelected("nexus.iso.add")) Nx.Text else Nx.SilverDim, Modifier.size(d.control * 1.1f))
                Spacer(Modifier.width(d.inner))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        if (main == null) tr("Pilih ISO Ultraman Nexus dari Penyimpanan Internal / SD Card", "Choose your Ultraman Nexus ISO from internal storage or SD card")
                        else tr("Tambahkan ISO PS2 Lainnya melalui Penyimpanan Internal / SD Card", "Add another PS2 ISO from internal storage or SD card"),
                        color = Nx.Text, fontSize = d.heading, fontWeight = FontWeight.Medium, lineHeight = d.heading * 1.2f,
                    )
                    NxNote(d, tr("ISO, CHD, CSO, ZSO, BIN, IMG, MDF, NRG, atau GZ, dari disc milik Anda sendiri.", "ISO, CHD, CSO, ZSO, BIN, IMG, MDF, NRG or GZ, from a disc you own."))
                }
            }

            NexusStore.copy.value?.let { p ->
                NxList(d) {
                    Text("${p.name}   ${NexusLogic.formatSize(p.copied)} / ${NexusLogic.formatSize(p.total)}", color = Nx.Text, fontSize = d.minor)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (p.total > 0) (p.copied.toFloat() / p.total).coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth(), color = Nx.Red, trackColor = Nx.Line,
                    )
                    Spacer(Modifier.height(6.dp))
                    NxButton(d, "nexus.iso.cancel", tr("Batalkan impor", "Cancel import"), NxLook.Quiet) { NexusStore.cancelImport() }
                }
            }

            val others = games.filter { it.uri != main?.uri }
            if (others.isNotEmpty()) NxList(d) {
                others.forEachIndexed { i, game ->
                    val id = game.uri.toString()
                    if (i > 0) NxDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = d.inner * 0.3f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.inner * 0.5f)) {
                        Column(Modifier.weight(1f)) {
                            Text(game.displayTitle(english), color = Nx.Text, fontSize = d.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NxNote(d, listOfNotNull(game.serial ?: tr("serial tidak terbaca", "no serial found"), game.region, game.extension.ifBlank { null }).joinToString("  •  "))
                        }
                        NxButton(d, "nexus.iso.main.$id", tr("Jadikan utama", "Make main"), NxLook.Silver) { NexusStore.setPrimary(context, id) }
                        if (NexusStore.isPicked(game)) NxButton(d, "nexus.iso.remove.$id", tr("Hapus", "Remove"), NxLook.Quiet) { removing = game }
                    }
                }
            }

            if (folders.isNotEmpty()) NxList(d) {
                folders.forEachIndexed { i, tree ->
                    if (i > 0) NxDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = d.inner * 0.3f), verticalAlignment = Alignment.CenterVertically) {
                        NexusIcon(R.drawable.ic_nx_folder, Nx.Silver, Modifier.size(d.control * 0.55f))
                        Spacer(Modifier.width(d.inner * 0.5f))
                        Text(
                            "/" + Uri.decode(tree).substringAfterLast("/tree/").substringAfter(':'), color = Nx.Text, fontSize = d.body,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        NxButton(d, "nexus.folder.remove.$tree", tr("Lepas", "Remove"), NxLook.Quiet) { NexusStore.removeFolder(context, tree) }
                    }
                }
            }

            NxButtons(d) {
                NxButton(d, "nexus.iso.copy", tr("Impor (salin) ke aplikasi", "Import (copy) into the app"), NxLook.Quiet) { copyIso.launch(any) }
                NxButton(d, "nexus.iso.rescan", if (NexusStore.scanning.value) tr("Memindai…", "Scanning…") else tr("Pindai ulang", "Scan again"), NxLook.Quiet) { NexusStore.refresh(context) }
            }
        }
    }

    removing?.let { game ->
        val own = NexusStore.ownCopy(context, game.uri) != null
        ConfirmOverlay(
            title = tr("Hapus dari daftar?", "Remove from the list?"),
            message = if (own) tr("Salinan ISO di penyimpanan aplikasi ikut dihapus. Save data tidak disentuh.", "The ISO copy in app storage is deleted too. Saves are not touched.")
            else tr("File ISO asli tidak dihapus. Save data tidak disentuh.", "The original ISO is not deleted. Saves are not touched."),
            confirmLabel = tr("Hapus", "Remove"), destructive = own,
            onConfirm = { removing = null; NexusStore.removeIso(context, game) },
            onDismiss = { removing = null }, idPrefix = "nexus-remove-iso",
        )
    }
}

@Composable
private fun MainGame(d: NxDims, game: GameInfo, onRemove: () -> Unit) {
    val context = LocalContext.current
    val status = NexusStore.status.value
    val played = remember(game.uri, NexusStore.games.value) { NexusStore.isLastPlayed(context, game) }
    val waiting = tr("Memeriksa…", "Checking…")
    NxCard(d, Modifier.fillMaxWidth(), lit = true) {
        Row {
            GameCover(if (d.small) 104.dp else d.u(212f))
            Spacer(Modifier.width(d.inner))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (d.small) 3.dp else d.u(9f))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        game.displayTitle(EnglishTitles.enabled.value), color = Nx.Text, fontSize = d.title * 0.86f, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    NxTag(d, if (played) tr("AKTIF • TERAKHIR DIMAINKAN", "ACTIVE • LAST PLAYED") else tr("AKTIF", "ACTIVE"))
                }
                NxDivider()
                InfoRow(R.drawable.ic_nx_tag, "Serial", (game.serial ?: tr("tidak terbaca", "not found")) + (game.region?.let { " ($it)" } ?: ""), Nx.Text, d.body)
                InfoRow(R.drawable.ic_nx_storage, tr("Ukuran", "Size"), status?.let { NexusLogic.formatSize(it.size) } ?: waiting, Nx.Text, d.body)
                InfoRow(R.drawable.ic_nx_folder, tr("Lokasi", "Location"), status?.let { "${it.location.trimEnd('/')}/${it.fileName}" } ?: waiting, Nx.Text, d.body)
                val good = status != null && status.reachable && status.image != DiscImageKind.Unknown
                InfoRow(
                    R.drawable.ic_nx_info, "Status",
                    when {
                        status == null -> waiting
                        !status.reachable -> tr("File tidak bisa dibuka. Pilih lagi.", "The file cannot be opened. Choose it again.")
                        status.image == DiscImageKind.Unknown -> tr("Format disc tidak dikenali", "Not a known disc format")
                        status.image.compressed -> tr("Terkompresi", "Compressed") + " (${status.image.label})"
                        else -> "Valid (${status.image.label})"
                    },
                    if (status == null || good) Nx.Text else Nx.Warn, d.body,
                ) {
                    if (good) {
                        NexusIcon(R.drawable.ic_nx_check, Nx.Good, Modifier.size((d.body.value * 1.25f).dp))
                        Spacer(Modifier.width(6.dp))
                    }
                }
                if (NexusStore.isPicked(game)) NxButton(d, "nexus.iso.remove.main", tr("Hapus dari daftar", "Remove from the list"), NxLook.Quiet, onClick = onRemove)
            }
        }
    }
}
