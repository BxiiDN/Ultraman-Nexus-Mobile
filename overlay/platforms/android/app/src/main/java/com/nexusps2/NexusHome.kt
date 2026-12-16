// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.armsx2.EnglishTitles
import com.armsx2.R
import com.armsx2.runtime.MainActivityRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NexusLauncher() = NexusShell(
    NxPage.Home,
    // Play runs under both the menu and the game's facts, so it is laid over the two.
    overlay = { d ->
        if (!d.small) Box(Modifier.align(Alignment.BottomStart).padding(bottom = d.h * 0.105f).width(d.u(740f).coerceAtMost(d.w * 0.62f))) {
            PlayBlock(d.u(108f), (d.unit.value * 34f).sp)
        }
    },
) { d ->
    val bios = rememberBios()
    if (d.portrait) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(d.h * 0.28f))
            TitleBlock(Modifier.fillMaxWidth(), 100.dp, 13.sp)
            GameInfoBlock(d, bios, 150.dp, 14.sp, true)
            PlayBlock(72.dp, 22.sp)
        }
        return@NexusShell
    }
    val infoText = if (d.compact) 12.sp else (d.unit.value * 21f).coerceIn(14f, 24f).sp
    Column(Modifier.width(if (d.compact) d.w * 0.47f else (d.w * 0.67f - d.navW - d.gap).coerceIn(360.dp, d.u(700f))).fillMaxHeight()) {
        TitleBlock(Modifier.fillMaxWidth(), if (d.compact) d.h * 0.19f else d.u(200f), if (d.compact) 9.sp else (d.unit.value * 21f).sp)
        Spacer(Modifier.height(if (d.compact) 6.dp else d.u(16f)))
        GameInfoBlock(d, bios, if (d.compact) d.h * 0.33f else d.u(250f), infoText, !d.compact)
        if (d.compact) {
            Spacer(Modifier.weight(1f))
            PlayBlock(50.dp, 17.sp)
        }
    }
}

/** The active BIOS as "v2.00 Japan", null while unknown or not set. */
@Composable
internal fun rememberBios(): String? {
    val path = MainActivityRuntime.bios.value
    val ready = MainActivityRuntime.nativeReady.value
    var bios by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(path, ready) {
        bios = if (!ready) null else withContext(Dispatchers.IO) { NexusStore.biosFile()?.let(NexusStore::describeBios) }
    }
    return bios
}

@Composable
private fun TitleBlock(modifier: Modifier, logoHeight: Dp, tagline: TextUnit) {
    Column(modifier) {
        Image(
            painterResource(R.drawable.nexus_logo), contentDescription = "Ultraman Nexus",
            contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.height(logoHeight),
        )
        Text(
            "THE NEXT STAGE BEGINS...", color = Nx.Silver, fontSize = tagline, letterSpacing = tagline * 0.28f,
            fontStyle = FontStyle.Italic, maxLines = 1, modifier = Modifier.padding(top = 2.dp, start = 8.dp),
        )
        GlowRule(Modifier.fillMaxWidth(0.8f).height(2.dp))
    }
}

/** The disc's own cover from the engine's cover source; offline or unlisted, the launcher's art. */
@Composable
internal fun GameCover(height: Dp) {
    val url = NexusStore.primary.value?.coverUrl
    val frame = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)
    Box(Modifier.height(height).aspectRatio(0.76f).clip(frame).background(Nx.Panel).border(1.dp, Nx.Silver, frame)) {
        val fallback: @Composable () -> Unit = {
            Image(painterResource(R.drawable.nexus_cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (url == null) fallback() else SubcomposeAsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(), loading = { fallback() }, error = { fallback() },
        )
    }
}

@Composable
private fun GameInfoBlock(d: NxDims, bios: String?, coverHeight: Dp, text: TextUnit, describe: Boolean) {
    val game = NexusStore.primary.value
    val status = NexusStore.status.value
    val scanning = NexusStore.scanning.value
    val title = game?.displayTitle(EnglishTitles.enabled.value)
    val waiting = tr("Memeriksa…", "Checking…")
    val none = "—"
    Row(Modifier.fillMaxWidth()) {
        GameCover(coverHeight)
        Spacer(Modifier.width(coverHeight * 0.1f))
        Column(
            Modifier.weight(1f)
                // Fades out to the right, so the panel has no edge where it meets the art.
                .background(Brush.horizontalGradient(0f to Color(0x00030409), 0.12f to Color(0x99030409), 0.6f to Color(0x80030409), 1f to Color(0x00030409)))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (describe) 8.dp else 3.dp),
        ) {
            InfoRow(R.drawable.ic_nx_pad, "Game", when {
                // The roomier layout has the serial on the ISO page; here the name must fit.
                title != null -> title + (game.serial?.takeIf { !describe }?.let { "  ($it)" } ?: "")
                scanning -> waiting
                else -> tr("Belum dipilih", "Not chosen")
            }, if (game == null && !scanning) Nx.Warn else Nx.Text, text)
            InfoRow(R.drawable.ic_nx_storage, tr("Ukuran", "Size"), if (game == null) none else status?.let { NexusLogic.formatSize(it.size) } ?: waiting, Nx.Text, text)
            InfoRow(
                R.drawable.ic_nx_folder, tr("Lokasi", "Location"),
                if (game == null) none else status?.let { if (it.reachable) it.location else tr("File tidak bisa dibuka", "The file cannot be opened") } ?: waiting,
                if (status?.reachable == false) Nx.Warn else Nx.Text, text,
            )
            val saves = status?.let { it.memoryCardSaves + it.stateSaves } ?: 0
            InfoRow(
                R.drawable.ic_nx_save, "Save Data",
                when {
                    game == null -> none
                    status == null -> waiting
                    saves > 0 -> tr("Ada", "Yes") + "  (card ${status.memoryCardSaves}, state ${status.stateSaves})"
                    else -> tr("Belum ada", "None yet")
                },
                if (saves > 0) Nx.Good else Nx.Text, text,
            )
            val ready = MainActivityRuntime.nativeReady.value
            InfoRow(
                R.drawable.ic_nx_chip, "BIOS", bios ?: if (ready) tr("Belum diatur", "Not set") else waiting,
                if (bios == null && ready) Nx.Warn else Nx.Text, text,
            )
            if (describe && game != null && NexusStore.isNexus(game)) {
                Text(
                    tr("Ultraman Nexus, pertarungan melawan kejahatan di dunia yang penuh harapan.",
                        "Ultraman Nexus, the fight against evil in a world full of hope."),
                    color = Nx.Silver, fontSize = text * 0.92f, lineHeight = text * 1.25f,
                )
            }
        }
    }
}

@Composable
internal fun InfoRow(icon: Int, label: String, value: String, valueColor: Color, text: TextUnit, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NexusIcon(icon, Nx.Silver, Modifier.size((text.value * 1.25f).dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Nx.Silver, fontSize = text, maxLines = 1, modifier = Modifier.width((text.value * 5.6f).dp))
        Text(":", color = Nx.SilverDim, fontSize = text)
        Spacer(Modifier.width(8.dp))
        extra?.invoke()
        Text(value, color = valueColor, fontSize = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlayBlock(height: Dp, text: TextUnit) {
    val context = LocalContext.current
    val newest = NexusStore.status.value?.newestState
    val pulse = rememberInfiniteTransition(label = "play")
    val glow by pulse.animateFloat(
        0.72f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse), label = "play-glow",
    )
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val selected = nexusSelected("nexus.play")
        val shape = CutCornerShape(height * 0.3f)
        Row(
            Modifier.weight(1f).height(height).clip(shape)
                .background(Brush.horizontalGradient(listOf(Nx.Red.copy(alpha = glow), Nx.RedDeep, Nx.Red.copy(alpha = glow))))
                .border(if (selected) 3.dp else 1.5.dp, if (selected) Color.White else Nx.RedBright, shape)
                .nexusButton("nexus.play") { NexusStore.start(context) }
                .padding(horizontal = height * 0.42f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(height * 0.4f)) {
                for (i in 0..1) {
                    val x = size.width * 0.46f * i
                    drawPath(Path().apply {
                        moveTo(x, 0f); lineTo(x + size.width * 0.22f, 0f); lineTo(x + size.width * 0.54f, size.height / 2)
                        lineTo(x + size.width * 0.22f, size.height); lineTo(x, size.height); lineTo(x + size.width * 0.32f, size.height / 2); close()
                    }, Color.White)
                }
            }
            Spacer(Modifier.width(height * 0.28f))
            Column {
                Text(tr("MULAI PERMAINAN", "PLAY GAME"), color = Color.White, fontSize = text, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1)
                if (height > 60.dp) Text(
                    tr("Jalankan ISO dengan runtime PS2 internal", "Run the ISO on the built-in PS2 runtime"),
                    color = Nx.Silver, fontSize = text * 0.46f, fontStyle = FontStyle.Italic, maxLines = 1,
                )
            }
        }
        if (newest != null) {
            val on = nexusSelected("nexus.continue")
            Box(
                Modifier.height(height).clip(shape).background(Color(0xE6101424))
                    .border(if (on) 3.dp else 1.dp, if (on) Color.White else Nx.Silver, shape)
                    .nexusButton("nexus.continue") { NexusStore.start(context, newest) }
                    .padding(horizontal = height * 0.36f),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("LANJUTKAN", "CONTINUE"), color = Nx.Text, fontSize = text * 0.72f, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1)
            }
        }
    }
}
