// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.armsx2.BuildConfig
import com.armsx2.EmuState
import com.armsx2.EnglishTitles
import com.armsx2.R
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ConfirmOverlay
import com.armsx2.ui.common.NotifyOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What stands between the player and the game. Checked before the core is started. */
private enum class Blocker { NoGame, NoBios, Unreachable, OldGpu }

private class NavEntry(val id: String, val icon: Int, val label: String, val onClick: () -> Unit)

@Composable
fun NexusLauncher() {
    val context = LocalContext.current
    val ready = MainActivityRuntime.nativeReady.value
    val folders = MainActivityRuntime.romsDirs.value
    val emuState = MainActivityRuntime.eState.value
    val game = NexusStore.primary.value
    val status = NexusStore.status.value
    var blocker by remember { mutableStateOf<Blocker?>(null) }

    // Scans need the core's disc reader; saves change while a game runs, so look again when it stops.
    LaunchedEffect(ready, folders) { if (ready) NexusStore.load(context) }
    LaunchedEffect(emuState) { if (emuState == EmuState.STOPPED) NexusStore.refreshStatus(context) }
    val biosPath = MainActivityRuntime.bios.value
    var bios by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(biosPath, ready) {
        bios = if (!ready) null else withContext(Dispatchers.IO) { NexusStore.biosFile()?.let(NexusStore::describeBios) }
    }

    val start: (Boolean) -> Unit = { fromState ->
        val newest = status?.newestState
        when {
            game == null -> blocker = Blocker.NoGame
            NexusStore.biosFile() == null -> blocker = Blocker.NoBios
            status != null && !status.reachable -> blocker = Blocker.Unreachable
            emuState == EmuState.RENDER_UNSUPPORTED -> blocker = Blocker.OldGpu
            fromState && newest != null -> NexusStore.resume(context, game, newest)
            else -> NexusStore.play(context, game)
        }
    }

    val entries = listOf(
        NavEntry("nexus.nav.home", R.drawable.ic_nx_play, tr("Menu Utama", "Main Menu")) { NexusStore.refresh(context) },
        NavEntry("nexus.nav.graphics", R.drawable.ic_nx_settings, tr("Pengaturan Grafis", "Graphics Settings")) {
            UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Graphics, game))
        },
        NavEntry("nexus.nav.iso", R.drawable.ic_nx_disc, tr("Kelola ISO & BIOS", "Manage ISO & BIOS")) {
            UiNavigator.navigate(AppRoute.NexusIso)
        },
        NavEntry("nexus.nav.save", R.drawable.ic_nx_save, tr("Save Data", "Save Data")) {
            UiNavigator.navigate(AppRoute.NexusSaves)
        },
        NavEntry("nexus.nav.controls", R.drawable.ic_nx_pad, tr("Pengaturan Kontrol", "Controls")) {
            UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Controls, game))
        },
        NavEntry("nexus.nav.info", R.drawable.ic_nx_info, tr("Informasi", "Information")) {
            UiNavigator.navigate(AppRoute.NexusInfo)
        },
    )

    NexusBackdrop {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewH = maxHeight
            val viewW = maxWidth
            val portrait = viewH > viewW
            val compact = !portrait && viewH < 520.dp
            // Left-aligned in its box, so a narrow window crops the shoulder and not the faded edge.
            HeroArt(
                Modifier.align(if (portrait) Alignment.TopCenter else Alignment.CenterEnd),
                if (portrait) viewW else (viewH * 0.945f).coerceAtMost(viewW * (if (compact) 0.37f else 0.5f)),
                portrait,
            )
            if (!portrait) NexusRails()

            if (portrait) {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Spacer(Modifier.height(viewH * 0.26f))
                    TitleBlock(Modifier.fillMaxWidth(), 110.dp, 13.sp)
                    GameInfoBlock(game?.let { it.displayTitle(EnglishTitles.enabled.value) }, bios, 150.dp, 14.sp, true)
                    PlayBlock(status, 72.dp, 22.sp, start)
                    NavPanel(entries, 54.dp, 16.sp, Modifier.fillMaxWidth())
                }
            } else {
                // Sizes follow the window's height: the layout is a fixed picture of a console menu,
                // so a phone gets the same proportions with a floor under the text and touch sizes.
                val unit = viewH / 941f
                val navW = if (compact) 198.dp else (unit * 340f).coerceAtLeast(236.dp)
                val gap = if (compact) 14.dp else unit * 40f
                val navText = if (compact) 13.sp else (unit.value * 23f).coerceIn(15f, 24f).sp
                val infoText = if (compact) 12.sp else (unit.value * 21f).coerceIn(14f, 22f).sp
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    TopBar(Modifier.fillMaxWidth().height(viewH * 0.1f), compact)
                    Row(Modifier.fillMaxSize().padding(top = viewH * (if (compact) 0.125f else 0.18f), bottom = viewH * (if (compact) 0.085f else 0.09f))) {
                        Column(Modifier.width(navW).fillMaxHeight()) {
                            NavPanel(
                                entries,
                                if (compact) ((viewH * 0.78f) / 6).coerceIn(38.dp, 54.dp) else (unit * 74f).coerceIn(48.dp, 84.dp),
                                navText,
                                Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.width(gap))
                        Column(Modifier.width(if (compact) viewW * 0.47f else (viewW * 0.67f - navW - gap).coerceIn(360.dp, unit * 700f)).fillMaxHeight()) {
                            TitleBlock(Modifier.fillMaxWidth(), if (compact) viewH * 0.19f else unit * 200f, if (compact) 9.sp else (unit.value * 21f).sp)
                            Spacer(Modifier.height(if (compact) 6.dp else unit * 16f))
                            GameInfoBlock(
                                game?.let { it.displayTitle(EnglishTitles.enabled.value) },
                                bios,
                                if (compact) viewH * 0.33f else unit * 250f,
                                infoText,
                                !compact,
                            )
                            if (compact) {
                                Spacer(Modifier.weight(1f))
                                PlayBlock(status, 52.dp, 17.sp, start)
                            }
                        }
                    }
                    if (!compact) {
                        Box(Modifier.align(Alignment.BottomStart).padding(bottom = viewH * 0.105f).width((unit * 740f).coerceAtMost(viewW * 0.62f))) {
                            PlayBlock(status, unit * 108f, (unit.value * 34f).sp, start)
                        }
                    }
                    Footer(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(viewH * 0.066f), compact)
                }
            }
        }
    }

    blocker?.let { why ->
        val close = { blocker = null }
        when (why) {
            Blocker.NoGame -> ConfirmOverlay(
                title = tr("ISO belum dipilih", "No ISO chosen"),
                message = tr("Pilih file ISO Ultraman Nexus milik Anda dulu.", "Choose your own Ultraman Nexus ISO first."),
                confirmLabel = tr("Pilih ISO", "Choose ISO"),
                onConfirm = { close(); UiNavigator.navigate(AppRoute.NexusIso) },
                onDismiss = close,
                idPrefix = "nexus-no-game",
            )
            Blocker.NoBios -> ConfirmOverlay(
                title = tr("BIOS PS2 belum diatur", "No PS2 BIOS set"),
                message = tr(
                    "Runtime PS2 butuh BIOS dari konsol PS2 milik Anda. Aplikasi ini tidak menyertakannya.",
                    "The PS2 runtime needs the BIOS of your own PS2 console. This app does not include one."),
                confirmLabel = tr("Atur BIOS", "Set BIOS"),
                onConfirm = { close(); UiNavigator.navigate(AppRoute.BiosManager()) },
                onDismiss = close,
                idPrefix = "nexus-no-bios",
            )
            Blocker.Unreachable -> ConfirmOverlay(
                title = tr("ISO tidak bisa dibuka", "The ISO cannot be opened"),
                message = tr(
                    "File sudah dipindah, dihapus, atau izinnya dicabut. Pilih lagi file ISO-nya.",
                    "The file was moved or deleted, or its permission was withdrawn. Choose the ISO again."),
                confirmLabel = tr("Pilih ISO", "Choose ISO"),
                onConfirm = { close(); UiNavigator.navigate(AppRoute.NexusIso) },
                onDismiss = close,
                idPrefix = "nexus-unreachable",
            )
            Blocker.OldGpu -> NotifyOverlay(
                title = tr("GPU tidak didukung", "This GPU is not supported"),
                message = tr("Runtime PS2 butuh OpenGL ES 3.1 atau lebih baru. Perangkat ini melaporkan versi yang lebih lama.",
                    "The PS2 runtime needs OpenGL ES 3.1 or newer. This device reports an older version."),
                onDismiss = close,
                idPrefix = "nexus-old-gpu",
            )
        }
    }
    NexusStore.bootFailure.value?.let { reason ->
        NotifyOverlay(
            title = tr("Game gagal dijalankan", "The game did not start"),
            message = reason,
            onDismiss = { NexusStore.bootFailure.value = null },
            idPrefix = "nexus-boot-failure",
        )
    }
    if (NexusStore.exitRequested.value) {
        ConfirmOverlay(
            title = tr("Keluar dari aplikasi?", "Close the app?"),
            message = tr("Save data tetap tersimpan.", "Your saves are kept."),
            confirmLabel = tr("Keluar", "Close"),
            onConfirm = { NexusStore.exitRequested.value = false; MainActivityRuntime.exitApp() },
            onDismiss = { NexusStore.exitRequested.value = false },
            idPrefix = "nexus-exit",
        )
    }
}

@Composable
private fun HeroArt(modifier: Modifier, width: Dp, portrait: Boolean) {
    val drift = rememberInfiniteTransition(label = "hero")
    val scale by drift.animateFloat(
        1f, 1.025f,
        infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hero-scale",
    )
    Image(
        painterResource(R.drawable.nexus_hero),
        contentDescription = null,
        contentScale = if (portrait) ContentScale.FillWidth else ContentScale.FillHeight,
        alignment = if (portrait) Alignment.TopCenter else Alignment.CenterStart,
        modifier = modifier.width(width)
            .then(if (portrait) Modifier else Modifier.fillMaxHeight())
            .graphicsLayer { scaleX = scale; scaleY = scale },
    )
}

@Composable
private fun TopBar(modifier: Modifier, compact: Boolean) {
    Row(modifier.padding(horizontal = if (compact) 18.dp else 30.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(if (compact) 22.dp else 34.dp)) {
            val s = size.width
            val core = Path().apply {
                moveTo(s * 0.5f, 0f); lineTo(s * 0.86f, s * 0.36f); lineTo(s * 0.5f, s); lineTo(s * 0.14f, s * 0.36f); close()
            }
            drawPath(core, Brush.verticalGradient(listOf(Nx.RedBright, Nx.RedDeep)))
            drawPath(core, Nx.Silver, style = Stroke(s * 0.05f))
        }
        Spacer(Modifier.width(if (compact) 8.dp else 14.dp))
        Text(
            "ULTRAMAN NEXUS PS2", color = Nx.Silver, fontSize = if (compact) 12.sp else 18.sp,
            letterSpacing = if (compact) 2.sp else 4.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        Text(
            "${runtimeLabel()}   |   v${BuildConfig.VERSION_NAME}",
            color = Nx.Silver, fontSize = if (compact) 11.sp else 16.sp, maxLines = 1,
        )
    }
}

@Composable
private fun runtimeLabel(): String =
    if (MainActivityRuntime.nativeReady.value) tr("RUNTIME PS2 SIAP", "PS2 RUNTIME READY") else tr("MENYIAPKAN RUNTIME", "STARTING RUNTIME")

@Composable
private fun TitleBlock(modifier: Modifier, logoHeight: Dp, tagline: TextUnit) {
    Column(modifier) {
        Image(
            painterResource(R.drawable.nexus_logo), contentDescription = "Ultraman Nexus",
            contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
            modifier = Modifier.height(logoHeight),
        )
        Text(
            "THE NEXT STAGE BEGINS...", color = Nx.Silver, fontSize = tagline, letterSpacing = tagline * 0.28f,
            fontStyle = FontStyle.Italic, maxLines = 1, modifier = Modifier.padding(top = 2.dp, start = 8.dp),
        )
        GlowRule(Modifier.fillMaxWidth(0.8f).height(2.dp).padding(top = 0.dp))
    }
}

@Composable
private fun NavPanel(entries: List<NavEntry>, rowHeight: Dp, text: TextUnit, modifier: Modifier) {
    val anySelected = entries.drop(1).any { nexusSelected(it.id) } ||
        nexusSelected("nexus.play") || nexusSelected("nexus.continue")
    Column(modifier) {
        entries.forEachIndexed { index, entry ->
            // The first row is this page, so it carries the highlight until the pad moves it.
            val lit = nexusSelected(entry.id) || (index == 0 && !anySelected)
            NavRow(entry, lit, index, rowHeight, text)
        }
    }
}

@Composable
private fun NavRow(entry: NavEntry, lit: Boolean, index: Int, height: Dp, text: TextUnit) {
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "nav-glow")
    val shape = CutCornerShape(topEnd = height * 0.28f, bottomEnd = height * 0.28f)
    Row(
        Modifier.fillMaxWidth().height(height).clip(shape)
            .background(Color(0xB805060C))
            .background(Brush.horizontalGradient(listOf(Nx.Red.copy(alpha = glow), Nx.RedDeep.copy(alpha = glow))))
            .border(if (lit) 1.5.dp else 0.5.dp, if (lit) Nx.RedBright else Nx.Line.copy(alpha = 0.6f), shape)
            .nexusButton(entry.id, entry.onClick)
            .padding(start = height * 0.42f, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexusIcon(entry.icon, if (lit) Color.White else Nx.Silver, Modifier.size(height * 0.5f))
        Spacer(Modifier.width(height * 0.34f))
        Text(
            entry.label, color = if (lit) Color.White else Nx.Silver, fontSize = text, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun GameInfoBlock(title: String?, bios: String?, coverHeight: Dp, text: TextUnit, describe: Boolean) {
    val game = NexusStore.primary.value
    val status = NexusStore.status.value
    val scanning = NexusStore.scanning.value
    val waiting = tr("Memeriksa…", "Checking…")
    val none = "—"
    Row(Modifier.fillMaxWidth()) {
        val frame = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)
        Box(Modifier.height(coverHeight).aspectRatio(0.76f).clip(frame).background(Nx.Panel).border(1.dp, Nx.Silver, frame)) {
            val fallback: @Composable () -> Unit = {
                Image(painterResource(R.drawable.nexus_cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            // The disc's own cover from the engine's cover source; offline or unlisted, the launcher's art.
            if (game?.coverUrl == null) fallback() else SubcomposeAsyncImage(
                model = game.coverUrl, contentDescription = title, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), loading = { fallback() }, error = { fallback() },
            )
        }
        Spacer(Modifier.width(coverHeight * 0.1f))
        Column(
            Modifier.weight(1f)
                // Fades out to the right, so the panel has no edge where it meets the art.
                .background(Brush.horizontalGradient(0f to Color(0x00030409), 0.12f to Color(0x99030409), 0.6f to Color(0x80030409), 1f to Color(0x00030409)))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (describe) 8.dp else 3.dp),
        ) {
            InfoRow(R.drawable.ic_nx_pad, tr("Game", "Game"), when {
                // The roomier layout has the serial on the ISO page; here the name must fit.
                title != null -> title + (game?.serial?.takeIf { !describe }?.let { "  ($it)" } ?: "")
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
            InfoRow(
                R.drawable.ic_nx_chip, "BIOS",
                bios ?: if (MainActivityRuntime.nativeReady.value) tr("Belum diatur", "Not set") else waiting,
                if (bios == null && MainActivityRuntime.nativeReady.value) Nx.Warn else Nx.Text, text,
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
private fun InfoRow(icon: Int, label: String, value: String, valueColor: Color, text: TextUnit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NexusIcon(icon, Nx.Silver, Modifier.size((text.value * 1.25f).dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Nx.Silver, fontSize = text, maxLines = 1, modifier = Modifier.width((text.value * 5.6f).dp))
        Text(":", color = Nx.SilverDim, fontSize = text)
        Spacer(Modifier.width(8.dp))
        Text(value, color = valueColor, fontSize = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlayBlock(status: GameStatus?, height: Dp, text: TextUnit, start: (Boolean) -> Unit) {
    val pulse = rememberInfiniteTransition(label = "play")
    val glow by pulse.animateFloat(
        0.72f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse), label = "play-glow",
    )
    val canContinue = status?.newestState != null
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val selected = nexusSelected("nexus.play")
        val shape = CutCornerShape(height * 0.3f)
        Row(
            Modifier.weight(1f).height(height).clip(shape)
                .background(Brush.horizontalGradient(listOf(Nx.Red.copy(alpha = glow), Nx.RedDeep, Nx.Red.copy(alpha = glow))))
                .border(if (selected) 3.dp else 1.5.dp, if (selected) Color.White else Nx.RedBright, shape)
                .nexusButton("nexus.play") { start(false) }
                .padding(horizontal = height * 0.42f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(height * 0.4f)) {
                for (i in 0..1) {
                    val x = size.width * 0.46f * i
                    val chevron = Path().apply {
                        moveTo(x, 0f); lineTo(x + size.width * 0.22f, 0f); lineTo(x + size.width * 0.54f, size.height / 2)
                        lineTo(x + size.width * 0.22f, size.height); lineTo(x, size.height); lineTo(x + size.width * 0.32f, size.height / 2); close()
                    }
                    drawPath(chevron, Color.White)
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
        if (canContinue) {
            val on = nexusSelected("nexus.continue")
            Box(
                Modifier.height(height).clip(shape).background(Color(0xE6101424))
                    .border(if (on) 3.dp else 1.dp, if (on) Color.White else Nx.Silver, shape)
                    .nexusButton("nexus.continue") { start(true) }
                    .padding(horizontal = height * 0.36f),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("LANJUTKAN", "CONTINUE"), color = Nx.Text, fontSize = text * 0.72f, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Footer(modifier: Modifier, compact: Boolean) {
    val size = if (compact) 10.sp else 15.sp
    Row(modifier.padding(horizontal = if (compact) 18.dp else 36.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("✚" to tr("Pilih", "Select"), "✕" to "OK", "○" to tr("Kembali", "Back")).forEach { (key, what) ->
            Text(key, color = Nx.Silver, fontSize = size, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(what, color = Nx.Silver, fontSize = size)
            Spacer(Modifier.width(if (compact) 16.dp else 28.dp))
        }
        Spacer(Modifier.weight(1f))
        Text("ULTRAMAN NEXUS PS2", color = Nx.SilverDim, fontSize = size, letterSpacing = if (compact) 3.sp else 6.sp)
    }
}
