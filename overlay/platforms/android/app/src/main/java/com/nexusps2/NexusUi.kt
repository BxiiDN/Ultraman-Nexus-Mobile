// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.armsx2.ui.settings.SettingsControllerNav
import com.armsx2.ui.settings.controllerFocusable

internal object Nx {
    val Red = Color(0xFFE3122B)
    val RedBright = Color(0xFFFF3347)
    val RedDeep = Color(0xFF4A0610)
    val Silver = Color(0xFFC3CBE3)
    val SilverDim = Color(0xFF7C86A3)
    val Text = Color(0xFFF2F4FB)
    val Panel = Color(0xFF0A0C16)
    val Line = Color(0xFF2A3046)
    val Good = Color(0xFF3BE067)
    val Warn = Color(0xFFFFB74A)
}

/** The launcher's one clickable surface: touch, D-pad selection and the A button all end in [onClick]. */
@Composable
internal fun Modifier.nexusButton(id: String, onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
        .controllerFocusable(id, RoundedCornerShape(4.dp), onConfirm = onClick, ring = false)

@Composable
internal fun nexusSelected(id: String): Boolean = SettingsControllerNav.isSelected(id)

/** Black with the angular red and silver rails of the launcher. Drawn, so it is sharp on any screen. */
@Composable
internal fun NexusBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(Color(0xFF020205), Color(0xFF05060D), Color(0xFF0A0D1E))),
        ),
        content = content,
    )
}

@Composable
internal fun NexusRails(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val thin = (h * 0.0022f).coerceAtLeast(1.5f)
        val top = h * 0.106f
        val bottom = h * 0.934f

        val topRail = Path().apply {
            moveTo(0f, top)
            lineTo(w * 0.222f, top)
            lineTo(w * 0.245f, top - h * 0.028f)
            lineTo(w * 0.292f, top - h * 0.028f)
            lineTo(w * 0.326f, top - h * 0.068f)
            lineTo(w * 0.452f, top - h * 0.068f)
            lineTo(w * 0.478f, 0f)
        }
        drawPath(topRail, Brush.horizontalGradient(0f to Nx.Silver, 0.12f to Nx.Red, 0.25f to Nx.Red, 0.3f to Nx.Silver, 0.48f to Nx.SilverDim, endX = w), style = Stroke(thin * 2f))
        listOf(0.250f, 0.274f).forEachIndexed { i, x ->
            val slash = Path().apply {
                moveTo(w * x, top - h * 0.034f)
                lineTo(w * (x + 0.020f), top - h * 0.034f)
                lineTo(w * (x + 0.036f), top - h * 0.064f)
                lineTo(w * (x + 0.016f), top - h * 0.064f)
                close()
            }
            drawPath(slash, if (i == 0) Nx.Red else Nx.Red.copy(alpha = 0.45f))
        }

        val bottomRail = Path().apply {
            moveTo(0f, bottom - h * 0.014f)
            lineTo(w * 0.296f, bottom - h * 0.014f)
            lineTo(w * 0.318f, bottom + h * 0.010f)
            lineTo(w * 0.690f, bottom + h * 0.010f)
            lineTo(w * 0.712f, bottom - h * 0.010f)
            lineTo(w * 0.910f, bottom - h * 0.010f)
            lineTo(w * 0.928f, bottom - h * 0.028f)
            lineTo(w, bottom - h * 0.028f)
        }
        val floor = Path().apply {
            addPath(bottomRail)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(floor, Color(0xF2030409))
        drawPath(bottomRail, Brush.horizontalGradient(0f to Nx.Red, 0.2f to Nx.Silver, 0.6f to Nx.Silver, 0.75f to Nx.Red, 1f to Nx.SilverDim, endX = w), style = Stroke(thin * 1.8f))
        listOf(0.940f, 0.958f, 0.976f).forEach { x ->
            val slash = Path().apply {
                moveTo(w * x, bottom - h * 0.004f)
                lineTo(w * (x + 0.012f), bottom - h * 0.004f)
                lineTo(w * (x + 0.021f), bottom - h * 0.022f)
                lineTo(w * (x + 0.009f), bottom - h * 0.022f)
                close()
            }
            drawPath(slash, Nx.Red)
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
internal fun NexusIcon(res: Int, tint: Color = Nx.Silver, modifier: Modifier = Modifier) =
    Icon(painterResource(res), contentDescription = null, tint = tint, modifier = modifier)

/** The frame of the launcher's inner pages: a title bar with Back, and a scrolling body. */
@Composable
internal fun NexusPage(title: String, subtitle: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    NexusBackdrop {
        Column(Modifier.fillMaxSize().displayCutoutPadding()) {
            Row(
                Modifier.fillMaxWidth().background(Nx.Panel).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NexusAction("nexus.page.back", tr("Kembali", "Back"), onClick = onBack)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = Nx.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                    Text(subtitle, color = Nx.SilverDim, fontSize = 13.sp)
                }
            }
            GlowRule(Modifier.fillMaxWidth().size(height = 2.dp, width = 1.dp))
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun NexusPanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp))
            .background(Nx.Panel.copy(alpha = 0.92f))
            .border(1.dp, Nx.Line, CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = Nx.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
internal fun NexusAction(id: String, label: String, primary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val selected = nexusSelected(id)
    val shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
    Box(
        modifier.clip(shape)
            .background(if (primary) Nx.Red.copy(alpha = if (selected) 1f else 0.78f) else if (selected) Nx.RedDeep else Color(0xFF141827))
            .border(if (selected) 2.dp else 1.dp, if (selected || primary) Nx.RedBright else Nx.Line, shape)
            .nexusButton(id, onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Nx.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun NexusFact(label: String, value: String, valueColor: Color = Nx.Text) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Nx.SilverDim, fontSize = 14.sp, modifier = Modifier.width(170.dp))
        Text(value, color = valueColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
