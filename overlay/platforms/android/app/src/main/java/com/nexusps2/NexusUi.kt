// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.armsx2.ui.settings.SettingsControllerNav
import com.armsx2.ui.settings.controllerFocusable

internal object Nx {
    val Red = Color(0xFFE3122B)
    val RedBright = Color(0xFFFF3347)
    val RedSoft = Color(0xFFFF8A8E)
    val RedDeep = Color(0xFF4A0610)
    val Silver = Color(0xFFC3CBE3)
    val SilverDim = Color(0xFF8A93AE)
    val Text = Color(0xFFF2F4FB)
    val Panel = Color(0xFF0A0C16)
    val Line = Color(0xFF3A4159)
    val Good = Color(0xFF3BE067)
    val Warn = Color(0xFFFFB74A)
}

/**
 * Every size on the launcher. It is one fixed picture, 941 units high like the design, so a size is a
 * number of those units with a floor under what has to be read or touched.
 */
internal class NxDims(val w: Dp, val h: Dp) {
    val portrait = h > w
    val compact = !portrait && h < 520.dp
    val small = compact || portrait
    val unit: Dp = h / 941f
    fun u(v: Float): Dp = unit * v

    val navW: Dp = if (small) 188.dp else u(327f).coerceAtLeast(232.dp)
    val gap: Dp = if (small) 12.dp else u(40f)
    val top: Dp = if (portrait) 64.dp else h * 0.105f
    val bottom: Dp = if (portrait) 8.dp else h * 0.072f
    val body: TextUnit = if (small) 12.sp else (unit.value * 22f).coerceIn(14f, 24f).sp
    val minor: TextUnit = if (small) 11.sp else (unit.value * 19f).coerceIn(12f, 21f).sp
    val heading: TextUnit = if (small) 13.sp else (unit.value * 25f).coerceIn(15f, 28f).sp
    val title: TextUnit = if (small) 17.sp else (unit.value * 37f).coerceIn(21f, 42f).sp
    val row: Dp = if (small) 40.dp else u(66f).coerceIn(46.dp, 80.dp)
    val control: Dp = if (small) 34.dp else u(45f).coerceIn(38.dp, 54.dp)
    val pad: Dp = if (small) 12.dp else u(44f)
    val inner: Dp = if (small) 10.dp else u(26f)
    val stroke: Dp = if (small) 3.dp else u(7f).coerceAtLeast(4.dp)
}

/** The launcher's one clickable surface: touch, D-pad selection and the A button all end in [onClick]. */
@Composable
internal fun Modifier.nexusButton(id: String, onLeft: (() -> Unit)? = null, onRight: (() -> Unit)? = null, onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
        .controllerFocusable(id, RoundedCornerShape(4.dp), onConfirm = onClick, onLeft = onLeft, onRight = onRight, ring = false)

@Composable
internal fun nexusSelected(id: String): Boolean = SettingsControllerNav.isSelected(id)

@Composable
internal fun NexusIcon(res: Int, tint: Color = Nx.Silver, modifier: Modifier = Modifier) =
    Icon(painterResource(res), contentDescription = null, tint = tint, modifier = modifier)

// ---- Drawn chrome ------------------------------------------------------------------------------

private val SilverMetal = Brush.linearGradient(listOf(Color(0xFFEEF1FA), Color(0xFF9AA3BB), Color(0xFF565E75), Color(0xFFB9C1D6)))
private val SilverFace = Brush.verticalGradient(listOf(Color(0xFFE4E8F3), Color(0xFFB4BCCF), Color(0xFF8D96AD)))
private val RedFace = Brush.verticalGradient(listOf(Color(0xFFF0203A), Color(0xFFB80A1F), Color(0xFF7C0412)))

internal fun cutPath(size: Size, cut: Float, inset: Float = 0f): Path = Path().apply {
    val c = cut.coerceAtMost(minOf(size.width, size.height) / 2)
    val r = size.width - inset
    val b = size.height - inset
    moveTo(inset + c, inset); lineTo(r - c, inset); lineTo(r, inset + c); lineTo(r, b - c)
    lineTo(r - c, b); lineTo(inset + c, b); lineTo(inset, b - c); lineTo(inset, inset + c); close()
}

/** A red line with light around it. */
private fun DrawScope.glow(path: Path, width: Float, color: Color = Nx.RedBright, strength: Float = 1f) {
    drawPath(path, color.copy(alpha = 0.10f * strength), style = Stroke(width * 6f, join = StrokeJoin.Round))
    drawPath(path, color.copy(alpha = 0.22f * strength), style = Stroke(width * 3f, join = StrokeJoin.Round))
    drawPath(path, color.copy(alpha = 0.95f * strength), style = Stroke(width))
}

/** The metal corners of a panel: a silver bracket, a lit red line inside it, and slashes running out of it. */
internal fun DrawScope.chromeCorners(cut: Float, metal: Float, armX: Float, armY: Float, lit: Boolean) {
    for (sx in listOf(1f, -1f)) for (sy in listOf(1f, -1f)) {
        scale(sx, sy, pivot = center) {
            val half = metal / 2
            val bracket = Path().apply {
                moveTo(half, cut + armY); lineTo(half, cut); lineTo(cut, half); lineTo(cut + armX, half)
            }
            drawPath(bracket, SilverMetal, style = Stroke(metal, join = StrokeJoin.Miter))
            val i = metal * 1.55f
            val inner = Path().apply {
                moveTo(i, cut + armY * 0.8f); lineTo(i, cut + i * 0.42f); lineTo(cut + i * 0.42f, i); lineTo(cut + armX * 0.78f, i)
            }
            if (lit) glow(inner, metal * 0.34f) else drawPath(inner, Nx.Red.copy(alpha = 0.75f), style = Stroke(metal * 0.28f))
            var x = cut + armX + metal * 0.6f
            listOf(Nx.Silver.copy(alpha = 0.55f) to 1f, Nx.Red to 1f, Nx.Red to 1f, Nx.SilverDim to 4.4f).forEach { (color, len) ->
                val wide = metal * 1.15f * len
                drawPath(Path().apply {
                    moveTo(x + metal * 0.8f, 0f); lineTo(x + metal * 0.8f + wide, 0f); lineTo(x + wide, metal); lineTo(x, metal); close()
                }, color)
                x += wide + metal * 0.75f
            }
        }
    }
}

/** A dark sub-panel with small metal corners. [lit] is the one that is in use. */
@Composable
internal fun NxCard(d: NxDims, modifier: Modifier = Modifier, lit: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .drawBehind {
                val cut = d.inner.toPx() * 0.95f
                val metal = d.stroke.toPx() * 0.62f
                val body = cutPath(size, cut, metal * 0.6f)
                drawPath(body, Color(0x9E0B0E1B))
                if (lit) glow(body, metal * 0.3f, strength = 0.75f) else drawPath(body, Nx.Red.copy(alpha = 0.42f), style = Stroke(metal * 0.3f))
                chromeCorners(cut, metal, d.inner.toPx() * 1.7f, d.inner.toPx() * 1.5f, lit)
            }
            .padding(horizontal = d.inner * 1.2f, vertical = d.inner),
        content = content,
    )
}

@Composable
internal fun NxCardTitle(d: NxDims, icon: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NexusIcon(icon, Nx.Silver, Modifier.size((d.heading.value * 1.5f).dp))
        Spacer(Modifier.width(d.inner * 0.6f))
        Text(title, color = Nx.Text, fontSize = d.heading, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.height(d.inner * 0.5f))
    NxDivider()
    Spacer(Modifier.height(d.inner * 0.5f))
}

@Composable
internal fun NxDivider(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(1.dp).background(Nx.SilverDim.copy(alpha = 0.32f)))

enum class NxLook { Red, Silver, Quiet }

@Composable
internal fun NxButton(d: NxDims, id: String, label: String, look: NxLook, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val selected = nexusSelected(id)
    Box(
        modifier
            .heightIn(min = d.control)
            .drawBehind {
                val cut = size.height * 0.24f
                val line = (d.stroke.toPx() * 0.3f).coerceAtLeast(1f)
                val rim = cutPath(size, cut)
                val face = cutPath(size, cut, line * 2.6f)
                when (look) {
                    NxLook.Red -> { glow(rim, line, strength = if (selected) 1f else 0.6f); drawPath(face, RedFace) }
                    NxLook.Silver -> { drawPath(rim, Nx.Silver, style = Stroke(line)); drawPath(face, SilverFace) }
                    NxLook.Quiet -> { drawPath(face, Color(0xB3161B2B)); drawPath(rim, Nx.Line, style = Stroke(line)) }
                }
                if (selected) drawPath(rim, Color.White, style = Stroke(line * 2f))
                if (!enabled) drawPath(rim, Color(0xB3060810))
            }
            .then(if (enabled) Modifier.nexusButton(id, onClick = onClick) else Modifier)
            .padding(horizontal = d.control * 0.42f, vertical = d.control * 0.16f),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (!enabled) Nx.SilverDim else if (look == NxLook.Silver) Color(0xFF151A28) else Nx.Text, fontSize = d.minor, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

/** Set inside [NxList], whose rows are half as wide as the page's: their text is a step smaller. */
private val LocalDense = staticCompositionLocalOf { false }

@Composable
private fun rowText(d: NxDims): TextUnit = if (LocalDense.current && !d.small) d.minor else d.body

/** A row of a settings card: name, colon, and whatever sets it. */
@Composable
internal fun NxRow(d: NxDims, label: String, modifier: Modifier = Modifier, labelWeight: Float = 0.42f, control: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = d.row), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(labelWeight), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Nx.Text, fontSize = rowText(d), maxLines = 2, lineHeight = rowText(d) * 1.15f, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(":", color = Nx.SilverDim, fontSize = d.body, modifier = Modifier.padding(horizontal = d.inner * 0.35f))
        }
        Row(Modifier.weight(1f - labelWeight), verticalAlignment = Alignment.CenterVertically, content = control)
    }
}

@Composable
internal fun NxValue(d: NxDims, value: String, color: Color = Nx.Text, modifier: Modifier = Modifier) =
    Text(value, color = color, fontSize = rowText(d), maxLines = 2, lineHeight = rowText(d) * 1.15f, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** Picks one of [options] with an arrow either side. The list goes round, and a pad's left and right step it too. */
@Composable
internal fun NxStepper(d: NxDims, id: String, label: String, options: List<String>, index: Int, framed: Boolean = true, onPick: (Int) -> Unit) {
    val step = { by: Int -> if (options.isNotEmpty()) onPick((index + by + options.size) % options.size) }
    val selected = nexusSelected(id)
    val shape = CutCornerShape(d.control * 0.16f)
    Row(
        Modifier.fillMaxWidth().height(d.control).clip(shape)
            .background(if (framed) Color(0x8C1A2032) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else if (framed) Nx.SilverDim.copy(alpha = 0.6f) else Color.Transparent, shape)
            .controllerFocusable(id, RoundedCornerShape(4.dp), onConfirm = { step(1) }, onLeft = { step(-1) }, onRight = { step(1) }, ring = false),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NxArrow(d, "$label: " + tr("sebelumnya", "previous"), false, framed) { step(-1) }
        Text(
            options.getOrElse(index) { "—" }, color = Nx.Text, fontSize = rowText(d), maxLines = 1, textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        NxArrow(d, "$label: " + tr("berikutnya", "next"), true, framed) { step(1) }
    }
}

@Composable
private fun NxArrow(d: NxDims, name: String, right: Boolean, wide: Boolean, onClick: () -> Unit) {
    Canvas(Modifier.fillMaxHeight().width(d.control * (if (wide) 0.95f else 0.75f)).clickable(onClick = onClick).semantics { contentDescription = name }) {
        val r = size.height * 0.2f
        val dir = if (right) 1f else -1f
        val p = Path().apply {
            moveTo(center.x - dir * r * 0.5f, center.y - r); lineTo(center.x + dir * r * 0.5f, center.y); lineTo(center.x - dir * r * 0.5f, center.y + r)
        }
        drawPath(p, Nx.RedBright.copy(alpha = 0.25f), style = Stroke(size.height * 0.14f))
        drawPath(p, Nx.RedSoft, style = Stroke(size.height * 0.065f))
    }
}

@Composable
internal fun NxToggle(d: NxDims, id: String, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val knob by animateFloatAsState(if (on) 1f else 0f, tween(160), label = "knob")
    val track by animateColorAsState(if (on) Color(0xFFC91C2E) else Color(0xFF2A3042), tween(160), label = "track")
    val selected = nexusSelected(id)
    val high = d.control * 0.68f
    Box(
        Modifier.size(d.control * 1.6f, d.control).nexusButton(id) { onChange(!on) }
            .semantics { contentDescription = label + if (on) tr(": aktif", ": on") else tr(": mati", ": off") },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Canvas(Modifier.size(high * 1.9f, high)) {
            val r = size.height / 2
            val round = androidx.compose.ui.geometry.CornerRadius(r, r)
            drawRoundRect(track, cornerRadius = round)
            drawRoundRect(if (selected) Color.White else if (on) Nx.RedSoft else Nx.SilverDim, cornerRadius = round, style = Stroke(if (selected) 2.dp.toPx() else 1.dp.toPx()))
            val x = r + (size.width - 2 * r) * knob
            drawCircle(if (on) Color(0xFFFFD3D2) else Nx.SilverDim, r * 0.74f, Offset(x, r))
        }
    }
}

/** Drag, tap, or a pad's left and right. */
@Composable
internal fun NxSlider(d: NxDims, id: String, label: String, value: Int, range: IntRange, step: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var width by remember { mutableIntStateOf(1) }
    val change by rememberUpdatedState(onChange)
    val selected = nexusSelected(id)
    val set = { x: Float -> change(NexusLogic.snap(range.first + (x / width).coerceIn(0f, 1f) * (range.last - range.first), range, step)) }
    val nudge = { by: Int -> change((value + by).coerceIn(range)) }
    Canvas(
        modifier.height(d.control).onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(range, step) { detectTapGestures { set(it.x) } }
            .pointerInput(range, step) { detectHorizontalDragGestures { event, _ -> event.consume(); set(event.position.x) } }
            .semantics { contentDescription = "$label: $value" }
            .controllerFocusable(id, RoundedCornerShape(4.dp), onConfirm = null, onLeft = { nudge(-step) }, onRight = { nudge(step) }, ring = false),
    ) {
        val at = (value - range.first).toFloat() / (range.last - range.first).coerceAtLeast(1)
        val line = size.height * 0.16f
        val round = androidx.compose.ui.geometry.CornerRadius(line, line)
        val y = (size.height - line) / 2
        drawRoundRect(Color(0xFF394056), Offset(0f, y), Size(size.width, line), round)
        drawRoundRect(Brush.horizontalGradient(listOf(Nx.Red, Nx.RedSoft)), Offset(0f, y), Size(size.width * at, line), round)
        val r = size.height * 0.25f
        val c = Offset((size.width * at).coerceIn(r, size.width - r), size.height / 2)
        drawCircle(Nx.RedBright.copy(alpha = 0.3f), r * 1.5f, c)
        drawCircle(Color(0xFFFFC9C8), r, c)
        if (selected) drawCircle(Color.White, r * 1.3f, c, style = Stroke(2.dp.toPx()))
    }
}

/** A row of buttons that takes its natural width, for a page's header. */
@Composable
internal fun NxButtons(d: NxDims, content: @Composable RowScope.() -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(d.inner * 0.6f), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
internal fun NxNote(d: NxDims, text: String, modifier: Modifier = Modifier) =
    Text(text, color = Nx.SilverDim, fontSize = d.minor, lineHeight = d.minor * 1.3f, modifier = modifier)

/** The box of rows inside a card. [lit] marks the one that is in use. */
@Composable
internal fun NxList(d: NxDims, modifier: Modifier = Modifier, lit: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(d.inner * 0.35f)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(if (lit) Brush.verticalGradient(listOf(Color(0x66801420), Color(0x40401018))) else Brush.verticalGradient(listOf(Color(0x40253046), Color(0x30151B2A))))
            .border(if (lit) 1.5.dp else 1.dp, if (lit) Nx.RedSoft.copy(alpha = 0.8f) else Nx.SilverDim.copy(alpha = 0.4f), shape)
            .padding(horizontal = d.inner * 0.8f, vertical = d.inner * 0.35f),
    ) { CompositionLocalProvider(LocalDense provides true) { content() } }
}

@Composable
internal fun NxTag(d: NxDims, text: String, color: Color = Nx.RedSoft) {
    val shape = RoundedCornerShape(4.dp)
    Text(
        text, color = Nx.Text, fontSize = d.minor * 0.92f, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(shape).background(color.copy(alpha = 0.3f)).border(1.dp, color, shape).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Two cards side by side, one above the other on a narrow screen. */
@Composable
internal fun NxPair(d: NxDims, left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    if (d.portrait) Column(verticalArrangement = Arrangement.spacedBy(d.inner)) {
        left(Modifier.fillMaxWidth()); right(Modifier.fillMaxWidth())
    } else Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(d.inner * 1.2f)) {
        left(Modifier.weight(1f).fillMaxHeight()); right(Modifier.weight(1f).fillMaxHeight())
    }
}
