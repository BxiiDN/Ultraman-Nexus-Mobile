// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.armsx2.BuildConfig
import com.armsx2.EmuState
import com.armsx2.R
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.ConfirmOverlay
import com.armsx2.ui.common.NotifyOverlay
import com.armsx2.ui.common.PadInput
import com.armsx2.ui.settings.ColumnControllerNav
import com.armsx2.ui.settings.SettingsControllerNav
import kotlinx.coroutines.delay

internal enum class NxPage(val icon: Int, val route: AppRoute, val id: String) {
    Home(R.drawable.ic_nx_play, AppRoute.Home, "Main Menu"),
    Graphics(R.drawable.ic_nx_settings, AppRoute.NexusGraphics, "Pengaturan Grafis"),
    Iso(R.drawable.ic_nx_disc, AppRoute.NexusIso, "Kelola ISO"),
    Saves(R.drawable.ic_nx_save, AppRoute.NexusSaves, "Save Data"),
    Controls(R.drawable.ic_nx_pad, AppRoute.NexusControls, "Pengaturan Kontrol"),
    Info(R.drawable.ic_nx_info, AppRoute.NexusInfo, "Informasi");

    val label: String
        get() = when (this) {
            Home -> "Main Menu"
            Graphics -> tr("Pengaturan Grafis", "Graphics")
            Iso -> tr("Kelola ISO", "Manage ISO")
            Saves -> "Save Data"
            Controls -> tr("Pengaturan Kontrol", "Controls")
            Info -> tr("Informasi", "Information")
        }
}

/**
 * A menu entry's name for the pad. Each page has its own, because the page being left is taken down
 * after the next one is up, and would take entries of the same name with it.
 */
private fun navId(page: NxPage, entry: NxPage) = "nexus.nav.${page.name}.${entry.name}"

/** Where the art sits on a screen of this size. Drawn sharp behind everything and blurred inside the glass. */
private class ArtPlace(d: NxDims) {
    val high: Dp = if (d.portrait) d.w * (850f / 972f) else d.h * (850f / 941f)
    val wide: Dp = high * (972f / 850f)
    val x: Dp = if (d.portrait) 0.dp else d.w - wide.coerceAtMost(d.w * (if (d.compact) 0.46f else 0.57f))
    val y: Dp = if (d.portrait) d.top else 0.dp
}

/**
 * The frame every launcher page is drawn in: the art, the rails, the header and footer, the menu on
 * the left, and the dialogs any page can raise.
 */
@Composable
internal fun NexusShell(page: NxPage, overlay: @Composable BoxScope.(NxDims) -> Unit = {}, content: @Composable (NxDims) -> Unit) {
    val context = LocalContext.current
    val ready = MainActivityRuntime.nativeReady.value
    val folders = MainActivityRuntime.romsDirs.value
    val emuState = MainActivityRuntime.eState.value
    // Scans need the core's disc reader; saves change while a game runs, so look again when it stops.
    LaunchedEffect(ready, folders) { if (ready) NexusStore.load(context) }
    LaunchedEffect(emuState) { if (emuState == EmuState.STOPPED) NexusStore.refreshStatus(context) }

    // Up and Down stay in the menu or in one column of the page, Left and Right step between them.
    ColumnControllerNav()
    // Opened with a pad: it starts on this page's own entry in the menu.
    LaunchedEffect(page) {
        repeat(20) {
            if (!PadInput.active.value || SettingsControllerNav.selectById(navId(page, page))) return@LaunchedEffect
            delay(30)
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF020205), Color(0xFF04050B), Color(0xFF080A18)))),
    ) {
        val d = remember(maxWidth, maxHeight) { NxDims(maxWidth, maxHeight) }
        val art = ImageBitmap.imageResource(R.drawable.nexus_art)
        val place = remember(d) { ArtPlace(d) }
        Canvas(Modifier.fillMaxSize()) {
            drawImage(
                art, dstOffset = IntOffset(place.x.roundToPx(), place.y.roundToPx()),
                dstSize = IntSize(place.wide.roundToPx(), place.high.roundToPx()),
            )
        }
        if (!d.portrait) NexusRails()
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Header(d, Modifier.fillMaxWidth().height(d.top))
            if (d.portrait) {
                Column(Modifier.fillMaxSize().padding(top = d.top)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NxPage.entries.forEach { entry ->
                            NxButton(d, navId(page, entry), entry.label, if (entry == page) NxLook.Red else NxLook.Quiet) { NexusGuard.go(entry.route) }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) { content(d) }
                }
            } else {
                Row(Modifier.fillMaxSize().padding(top = if (d.compact) d.h * 0.135f else d.h * 0.165f, bottom = if (d.compact) d.h * 0.085f else d.h * 0.118f)) {
                    NavPanel(d, page, Modifier.width(d.navW))
                    Spacer(Modifier.width(d.gap))
                    Box(Modifier.weight(1f).fillMaxHeight().padding(end = if (d.compact) 14.dp else d.u(48f))) { content(d) }
                }
                overlay(d)
                Footer(d, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(d.h * 0.066f))
            }
        }
    }
    NexusDialogs()
}

@Composable
private fun NexusRails(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val thin = (h * 0.0022f).coerceAtLeast(1.5f)
        val top = h * 0.106f
        val bottom = h * 0.934f
        val metal = Brush.horizontalGradient(0f to Nx.Silver, 0.12f to Nx.Red, 0.25f to Nx.Red, 0.3f to Nx.Silver, 0.48f to Nx.SilverDim, endX = w)
        val topRail = Path().apply {
            moveTo(0f, top); lineTo(w * 0.222f, top); lineTo(w * 0.245f, top - h * 0.028f); lineTo(w * 0.292f, top - h * 0.028f)
            lineTo(w * 0.326f, top - h * 0.068f); lineTo(w * 0.452f, top - h * 0.068f); lineTo(w * 0.478f, 0f)
        }
        drawPath(topRail, metal, style = Stroke(thin * 2f))
        // The broad silver step of the rail.
        drawPath(Path().apply {
            moveTo(w * 0.292f, top - h * 0.028f); lineTo(w * 0.326f, top - h * 0.068f); lineTo(w * 0.452f, top - h * 0.068f)
            lineTo(w * 0.457f, top - h * 0.076f); lineTo(w * 0.322f, top - h * 0.076f); lineTo(w * 0.282f, top - h * 0.028f); close()
        }, Brush.horizontalGradient(listOf(Nx.Silver, Nx.SilverDim), startX = w * 0.28f, endX = w * 0.457f))
        drawPath(Path().apply {
            moveTo(0f, top + thin * 5); lineTo(w * 0.1f, top + thin * 5); lineTo(w * 0.105f, top + thin * 3); lineTo(w * 0.224f, top + thin * 3)
        }, Nx.SilverDim.copy(alpha = 0.5f), style = Stroke(thin * 0.8f))
        listOf(0.250f, 0.274f).forEachIndexed { i, x ->
            drawPath(Path().apply {
                moveTo(w * x, top - h * 0.034f); lineTo(w * (x + 0.020f), top - h * 0.034f)
                lineTo(w * (x + 0.036f), top - h * 0.064f); lineTo(w * (x + 0.016f), top - h * 0.064f); close()
            }, if (i == 0) Nx.Red else Nx.Red.copy(alpha = 0.45f))
        }
        val bottomRail = Path().apply {
            moveTo(0f, bottom - h * 0.014f); lineTo(w * 0.296f, bottom - h * 0.014f); lineTo(w * 0.318f, bottom + h * 0.010f)
            lineTo(w * 0.690f, bottom + h * 0.010f); lineTo(w * 0.712f, bottom - h * 0.010f); lineTo(w * 0.910f, bottom - h * 0.010f)
            lineTo(w * 0.928f, bottom - h * 0.028f); lineTo(w, bottom - h * 0.028f)
        }
        drawPath(Path().apply { addPath(bottomRail); lineTo(w, h); lineTo(0f, h); close() }, Color(0xF2030409))
        drawPath(bottomRail, Brush.horizontalGradient(0f to Nx.Red, 0.2f to Nx.Silver, 0.6f to Nx.Silver, 0.75f to Nx.Silver, 1f to Nx.SilverDim, endX = w), style = Stroke(thin * 2.2f))
        listOf(0.940f, 0.958f, 0.976f).forEach { x ->
            drawPath(Path().apply {
                moveTo(w * x, bottom - h * 0.004f); lineTo(w * (x + 0.012f), bottom - h * 0.004f)
                lineTo(w * (x + 0.021f), bottom - h * 0.022f); lineTo(w * (x + 0.009f), bottom - h * 0.022f); close()
            }, Nx.Red)
        }
    }
}

/** A thin red line that fades at both ends. */
@Composable
internal fun GlowRule(modifier: Modifier = Modifier, color: Color = Nx.Red) {
    Canvas(modifier) {
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent)),
            Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = size.height,
        )
    }
}

@Composable
private fun Header(d: NxDims, modifier: Modifier) {
    val size = if (d.small) 11.sp else (d.unit.value * 25f).coerceIn(14f, 28f).sp
    Row(modifier.padding(horizontal = if (d.small) 18.dp else d.u(46f)), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(if (d.small) 22.dp else d.u(46f))) {
            val s = this.size.width
            val core = Path().apply { moveTo(s * 0.5f, 0f); lineTo(s * 0.86f, s * 0.36f); lineTo(s * 0.5f, s); lineTo(s * 0.14f, s * 0.36f); close() }
            drawPath(core, Brush.verticalGradient(listOf(Nx.RedBright, Nx.RedDeep)))
            drawPath(core, Nx.Silver, style = Stroke(s * 0.05f))
        }
        Spacer(Modifier.width(if (d.small) 10.dp else d.u(26f)))
        Column {
            val line = TextStyle(color = Nx.Silver, fontSize = size, letterSpacing = size * 0.2f, fontStyle = FontStyle.Italic, lineHeight = size * 1.12f)
            Text("ULTRAMAN", style = line, maxLines = 1)
            Row {
                Text("//", style = line.copy(color = Nx.SilverDim.copy(alpha = 0.7f)), maxLines = 1)
                Spacer(Modifier.width(size.value.dp * 0.4f))
                Text("NEXUS", style = line, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        val right = if (d.small) 11.sp else (d.unit.value * 21f).coerceIn(13f, 24f).sp
        // What the runtime is doing, so the header says something true: it is either up or still starting.
        Text(
            if (MainActivityRuntime.nativeReady.value) "PS2 EMULATION" else tr("MENYIAPKAN RUNTIME", "STARTING RUNTIME"),
            color = Nx.Silver, fontSize = right, maxLines = 1,
        )
        Text("   |   v${BuildConfig.VERSION_NAME}", color = Nx.Silver, fontSize = right, maxLines = 1)
    }
}

@Composable
private fun Footer(d: NxDims, modifier: Modifier) {
    val size = if (d.small) 10.sp else (d.unit.value * 21f).coerceIn(13f, 22f).sp
    Row(modifier.padding(horizontal = if (d.small) 18.dp else d.u(54f)), verticalAlignment = Alignment.CenterVertically) {
        listOf("✚" to tr("Pilih", "Select"), "✕" to "OK", "○" to tr("Kembali", "Back")).forEach { (key, what) ->
            if (key == "○") Box(Modifier.size((size.value * 0.95f).dp).border(2.dp, Nx.Silver, CircleShape))
            else Text(key, color = Nx.Silver, fontSize = size, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(what, color = Nx.Silver, fontSize = size)
            Spacer(Modifier.width(if (d.small) 16.dp else d.u(40f)))
        }
        Spacer(Modifier.weight(1f))
        Text("ULTRAMAN NEXUS PS2", color = Nx.Silver, fontSize = size, letterSpacing = size * 0.42f, maxLines = 1)
    }
}

@Composable
private fun NavPanel(d: NxDims, page: NxPage, modifier: Modifier) {
    val rowH = if (d.compact) ((d.h * 0.76f) / 6f).coerceIn(36.dp, 52.dp) else d.u(75f).coerceIn(48.dp, 92.dp)
    val edge = if (d.compact) 2.dp else d.u(28f)
    val padOnMenu = NxPage.entries.any { it != page && nexusSelected(navId(page, it)) }
    Column(
        modifier.drawBehind {
            val w = size.width * 0.985f
            val h = size.height
            val c = d.inner.toPx()
            val body = Path().apply {
                moveTo(0f, 0f); lineTo(w * 0.34f, 0f); lineTo(w * 0.36f, c * 0.2f); lineTo(w * 0.9f, c * 0.2f); lineTo(w, c * 1.1f)
                lineTo(w, h - c * 1.6f); lineTo(w * 0.9f, h - c * 0.5f); lineTo(w * 0.62f, h - c * 0.45f); lineTo(w * 0.56f, h); lineTo(0f, h); close()
            }
            drawPath(body, Brush.verticalGradient(listOf(Color(0xD90A0D18), Color(0xCC070914), Color(0xE0101728))))
            drawPath(body, Nx.SilverDim.copy(alpha = 0.55f), style = Stroke(1.dp.toPx()))
            val rail = d.stroke.toPx() * 0.6f
            drawLine(Nx.Silver, Offset(0f, 0f), Offset(w * 0.34f, 0f), rail)
            drawLine(Nx.Silver, Offset(0f, h), Offset(w * 0.34f, h), rail)
        }.padding(vertical = edge),
    ) {
        NxPage.entries.forEachIndexed { index, entry ->
            if (index > 0) NxDivider(Modifier.padding(start = d.inner, end = d.inner * 1.3f))
            // The page that is open carries the light; a pad moves it along the menu.
            val lit = nexusSelected(navId(page, entry)) || (entry == page && !padOnMenu)
            NavRow(d, page, entry, lit, rowH)
        }
    }
}

@Composable
private fun NavRow(d: NxDims, page: NxPage, entry: NxPage, lit: Boolean, height: Dp) {
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "nav-glow")
    Row(
        Modifier.fillMaxWidth().height(height)
            .drawBehind {
                if (glow <= 0f) return@drawBehind
                val w = size.width
                val h = size.height
                val c = h * 0.3f
                val shape = Path().apply {
                    moveTo(c, 0f); lineTo(w - c * 0.8f, 0f); lineTo(w, c); lineTo(w, h - c); lineTo(w - c * 0.8f, h); lineTo(0f, h); lineTo(0f, c * 1.2f); close()
                }
                drawPath(shape, Nx.RedBright.copy(alpha = 0.16f * glow), style = Stroke(h * 0.26f))
                drawPath(shape, Brush.horizontalGradient(listOf(Color(0xFFFF2A45), Color(0xFFB50C22), Color(0xFF6E0514))), alpha = glow)
                drawPath(shape, Nx.RedBright.copy(alpha = glow), style = Stroke(1.5.dp.toPx()))
                drawPath(Path().apply { moveTo(0f, c * 1.2f); lineTo(c, 0f); lineTo(c * 0.72f, h); lineTo(0f, h); close() }, Color.White.copy(alpha = 0.16f * glow))
            }
            .nexusButton(navId(page, entry)) { if (entry != page) NexusGuard.go(entry.route) else if (entry == NxPage.Home) NexusStore.refresh() }
            .padding(start = if (d.compact) 16.dp else d.u(40f), end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexusIcon(entry.icon, if (lit) Color.White else Nx.Silver, Modifier.size(if (d.compact) 20.dp else d.u(40f)))
        Spacer(Modifier.width(if (d.compact) 12.dp else d.u(22f)))
        Text(
            entry.label, color = if (lit) Color.White else Nx.Silver, fontSize = if (d.compact) 13.sp else (d.unit.value * 21f).coerceIn(14f, 25f).sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** The big glass panel of a page: title bar, then a body that scrolls when the screen is short. */
@Composable
internal fun NexusGlass(
    d: NxDims, icon: Int, title: String, subtitle: String,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val blur = ImageBitmap.imageResource(R.drawable.nexus_art_blur)
    val place = remember(d) { ArtPlace(d) }
    var at by remember { mutableStateOf(Offset.Zero) }
    Column(
        Modifier.fillMaxSize()
            .onGloballyPositioned { at = it.positionInRoot() }
            .drawBehind {
                val cut = d.u(34f).toPx().coerceAtLeast(14.dp.toPx())
                val metal = d.stroke.toPx()
                val body = cutPath(size, cut, metal * 0.5f)
                clipPath(body) {
                    drawRect(Color(0xFF05070F))
                    drawImage(
                        blur, dstOffset = IntOffset((place.x.toPx() - at.x).toInt(), (place.y.toPx() - at.y).toInt()),
                        dstSize = IntSize(place.wide.roundToPx(), place.high.roundToPx()),
                    )
                    drawRect(Brush.verticalGradient(listOf(Color(0x8C0D111E), Color(0x990A0D18), Color(0x85090C16))))
                }
                drawPath(body, Nx.Silver.copy(alpha = 0.4f), style = Stroke(1.2.dp.toPx()))
                chromeCorners(cut, metal, d.u(74f).toPx().coerceAtLeast(26.dp.toPx()), d.u(86f).toPx().coerceAtLeast(26.dp.toPx()), lit = true)
            }
            .padding(horizontal = d.pad, vertical = if (d.small) 10.dp else d.u(34f)),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NexusIcon(icon, Nx.RedSoft, Modifier.size((d.title.value * 1.5f).dp))
            Spacer(Modifier.width(d.inner * 0.8f))
            Column(Modifier.weight(1f)) {
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFFE0DE), Color(0xFFFF7F83), Color(0xFFFF4A58))),
                        fontSize = d.title, fontWeight = FontWeight.Bold, lineHeight = d.title * 1.1f,
                    ),
                )
                Text(subtitle, color = Nx.SilverDim, fontSize = d.minor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(d.inner * 0.5f))
            NxButtons(d, actions)
        }
        Spacer(Modifier.height(d.inner * 0.5f))
        NxDivider()
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = d.inner * 0.6f), content = content)
        bottom?.invoke()
    }
}

// ---- Leaving a page with unsaved changes, and dialogs ------------------------------------------

/** A settings page with changes that are not saved yet asks before it is left, by menu, Back or pad. */
internal object NexusGuard {
    private var save: (() -> Unit)? = null
    val asking = mutableStateOf<(() -> Unit)?>(null)

    fun go(route: AppRoute) = leave { UiNavigator.navigate(route) }

    fun leave(then: () -> Unit) {
        if (save == null) then() else asking.value = then
    }

    /** [onSave] while there is something to save, null when there is not. */
    fun hold(onSave: (() -> Unit)?) {
        save = onSave
        UiNavigator.innerBack = if (onSave == null) null else ({ leave { UiNavigator.home() } })
    }

    fun answer(keep: Boolean) {
        val then = asking.value
        if (keep) save?.invoke()
        hold(null)
        asking.value = null
        then?.invoke()
    }
}

@Composable
private fun NexusDialogs() {
    NexusGuard.asking.value?.let {
        com.armsx2.ui.common.ChoiceOverlay(
            title = tr("Simpan perubahan?", "Save your changes?"),
            message = tr("Ada pengaturan yang belum disimpan.", "Some settings have not been saved."),
            choices = listOf(
                tr("Batal", "Cancel") to { NexusGuard.asking.value = null },
                tr("Buang", "Discard") to { NexusGuard.answer(false) },
                tr("Simpan", "Save") to { NexusGuard.answer(true) },
            ),
            onDismiss = { NexusGuard.asking.value = null },
            idPrefix = "nexus-unsaved",
            focus = 2,
        )
    }
    NexusStore.blocker.value?.let { why ->
        val close = { NexusStore.blocker.value = null }
        when (why) {
            Blocker.NoGame -> ConfirmOverlay(
                title = tr("ISO belum dipilih", "No ISO chosen"),
                message = tr("Pilih file ISO Ultraman Nexus milik Anda dulu.", "Choose your own Ultraman Nexus ISO first."),
                confirmLabel = tr("Pilih ISO", "Choose ISO"),
                onConfirm = { close(); NexusGuard.go(AppRoute.NexusIso) }, onDismiss = close, idPrefix = "nexus-no-game",
            )
            Blocker.NoBios -> ConfirmOverlay(
                title = tr("BIOS PS2 belum diatur", "No PS2 BIOS set"),
                message = tr("Runtime PS2 butuh BIOS dari konsol PS2 milik Anda. Aplikasi ini tidak menyertakannya.",
                    "The PS2 runtime needs the BIOS of your own PS2 console. This app does not include one."),
                confirmLabel = tr("Atur BIOS", "Set BIOS"),
                onConfirm = { close(); NexusGuard.go(AppRoute.NexusInfo) }, onDismiss = close, idPrefix = "nexus-no-bios",
            )
            Blocker.Unreachable -> ConfirmOverlay(
                title = tr("ISO tidak bisa dibuka", "The ISO cannot be opened"),
                message = tr("File sudah dipindah, dihapus, atau izinnya dicabut. Pilih lagi file ISO-nya.",
                    "The file was moved or deleted, or its permission was withdrawn. Choose the ISO again."),
                confirmLabel = tr("Pilih ISO", "Choose ISO"),
                onConfirm = { close(); NexusGuard.go(AppRoute.NexusIso) }, onDismiss = close, idPrefix = "nexus-unreachable",
            )
            Blocker.OldGpu -> NotifyOverlay(
                title = tr("GPU tidak didukung", "This GPU is not supported"),
                message = tr("Runtime PS2 butuh OpenGL ES 3.1 atau lebih baru. Perangkat ini melaporkan versi yang lebih lama.",
                    "The PS2 runtime needs OpenGL ES 3.1 or newer. This device reports an older version."),
                onDismiss = close, idPrefix = "nexus-old-gpu",
            )
        }
    }
    NexusStore.bootFailure.value?.let { reason ->
        NotifyOverlay(
            title = tr("Game gagal dijalankan", "The game did not start"), message = reason,
            onDismiss = { NexusStore.bootFailure.value = null }, idPrefix = "nexus-boot-failure",
        )
    }
    if (NexusStore.exitRequested.value) {
        ConfirmOverlay(
            title = tr("Keluar dari aplikasi?", "Close the app?"),
            message = tr("Save data tetap tersimpan.", "Your saves are kept."),
            confirmLabel = tr("Keluar", "Close"),
            onConfirm = { NexusStore.exitRequested.value = false; MainActivityRuntime.exitApp() },
            onDismiss = { NexusStore.exitRequested.value = false }, idPrefix = "nexus-exit",
        )
    }
}
