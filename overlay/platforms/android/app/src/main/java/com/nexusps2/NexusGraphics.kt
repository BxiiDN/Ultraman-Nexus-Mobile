// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.armsx2.R
import com.armsx2.config.ConfigStore
import com.armsx2.config.Settings
import com.armsx2.config.SettingsScope
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.runtime.MainActivityRuntime
import kotlin.math.abs

/** One picker: its choices, which one [Settings] holds now, and [Settings] with another picked. */
private class Choice(val id: String, val label: String, val options: List<String>, val read: (Settings) -> Int, val write: (Settings, Int) -> Settings)

private fun backend() = Choice(
    "backend", tr("Backend GPU", "GPU backend"), listOf("Vulkan", "OpenGL ES", tr("Otomatis", "Automatic"), "Software"),
    { listOf("vulkan", "opengl", "auto", "software").indexOf(it.output.renderer).coerceAtLeast(0) },
    { s, i -> s.copy(output = s.output.copy(renderer = listOf("vulkan", "opengl", "auto", "software")[i])) },
)

/** [current] is listed too when the full settings page set a scale that is not one of the usual steps. */
private fun resolution(current: Float): Choice {
    val steps = (listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 2.5f, 3f, 4f, 5f, 6f, 8f) + current).distinctBy { Math.round(it * 100) }.sorted()
    return Choice(
        "resolution", tr("Resolusi Internal", "Internal resolution"),
        steps.map { if (it == 1f) "Native PS2" else "${if (it % 1f == 0f) it.toInt().toString() else it.toString()}x Native" },
        { s -> steps.indices.minBy { abs(steps[it] - s.output.upscaleFloat) } },
        { s, i -> s.copy(output = s.output.copy(upscaleFloat = steps[i])) },
    )
}

private fun aspect(current: Int): Choice {
    val all = listOf(1 to tr("Otomatis", "Automatic"), 2 to "4:3 Original", 3 to "16:9 Widescreen", 4 to "10:7", 7 to "19.5:9", 6 to "20:9", 5 to "21:9", 0 to "Stretch") +
        if (current == 8) listOf(8 to tr("Kustom", "Custom")) else emptyList()
    return Choice("aspect", tr("Rasio Aspek", "Aspect ratio"), all.map { it.second },
        { s -> all.indexOfFirst { it.first == s.output.aspectRatio }.coerceAtLeast(0) },
        { s, i -> s.copy(output = s.output.copy(aspectRatio = all[i].first)) })
}

/** FSR 1 sharpens in its own second pass, so the runtime runs either it or CAS, never both. */
private fun upscaling() = Choice(
    "upscaling", "Upscaling", listOf(tr("Nonaktif", "Off"), "FSR + Sharpening", "SGSR", "SGSR Edge", "CAS Sharpening"),
    {
        when (it.graphics.upscaler) {
            Settings.UPSCALER_FSR1 -> 1
            Settings.UPSCALER_SGSR -> 2
            Settings.UPSCALER_SGSR_EDGE -> 3
            else -> if (it.graphics.casMode != 0) 4 else 0
        }
    },
    { s, i ->
        s.copy(graphics = s.graphics.copy(
            upscaler = listOf(Settings.UPSCALER_OFF, Settings.UPSCALER_FSR1, Settings.UPSCALER_SGSR, Settings.UPSCALER_SGSR_EDGE, Settings.UPSCALER_OFF)[i],
            casMode = if (i == 4) s.graphics.casMode.coerceAtLeast(1) else 0,
        ))
    },
)

private val AfLevels = listOf(0, 2, 4, 8, 16)

private fun textures() = Choice(
    "textures", tr("Filter Tekstur", "Texture filter"), AfLevels.map { if (it == 0) tr("Standar PS2", "PS2 standard") else "Anisotropic ${it}x AF" },
    { AfLevels.indexOf(it.hwFixes.maxAnisotropy).coerceAtLeast(0) },
    { s, i -> s.copy(hwFixes = s.hwFixes.copy(maxAnisotropy = AfLevels[i])) },
)

/** The two supersampling filters are the runtime's TV shaders 6 and 7; any other TV shader is left as it is. */
private fun antiAliasing() = Choice(
    "aa", "Anti-Aliasing", listOf(tr("Nonaktif", "Off"), "FXAA", "4xRGSS", "NxAGSS"),
    { if (it.graphics.tvShader in 6..7) it.graphics.tvShader - 4 else if (it.graphics.fxaa) 1 else 0 },
    { s, i ->
        val other = s.graphics.tvShader.takeIf { it !in 6..7 } ?: 0
        s.copy(graphics = s.graphics.copy(fxaa = i == 1, tvShader = if (i >= 2) i + 4 else other))
    },
)

private fun blending() = Choice(
    "blending", tr("Akurasi Blending", "Blending accuracy"), listOf("Minimum", "Basic", "Medium", "High", "Full", "Maximum"),
    { it.graphics.accurateBlendingUnit.coerceIn(0, 5) },
    { s, i -> s.copy(graphics = s.graphics.copy(accurateBlendingUnit = i)) },
)

private fun frameCap(current: Int): Choice {
    val all = (listOf(0, 30, 40, 50, 60) + current).distinct().sorted()
    return Choice("fps", "Frame Limiter", all.map { if (it == 0) tr("Ikuti game", "As the game") else "$it FPS" },
        { s -> all.indexOf(s.frameLimit.fpsLimit).coerceAtLeast(0) },
        { s, i -> s.copy(frameLimit = s.frameLimit.copy(fpsLimit = all[i])) })
}

/**
 * Vivid colour is the runtime's ShadeBoost. Its sliders are neutral at 50, where turning it on would
 * change nothing, so turning it on from neutral also gives it a setting that can be seen.
 */
private fun vivid(s: Settings, on: Boolean): Settings {
    val g = s.graphics
    val neutral = g.shadeBoostBrightness == 50 && g.shadeBoostContrast == 50 && g.shadeBoostSaturation == 50 && g.shadeBoostGamma == 50
    return s.copy(graphics = if (on && neutral) g.copy(shadeBoost = true, shadeBoostContrast = 55, shadeBoostSaturation = 64) else g.copy(shadeBoost = on))
}

/** The settings on this page at their defaults, and every other setting untouched. */
private fun withDefaults(s: Settings): Settings {
    val def = Settings()
    return s.copy(
        output = s.output.copy(renderer = def.output.renderer, upscaleFloat = def.output.upscaleFloat, aspectRatio = def.output.aspectRatio),
        graphics = s.graphics.copy(
            upscaler = def.graphics.upscaler, casMode = def.graphics.casMode, fxaa = def.graphics.fxaa, tvShader = def.graphics.tvShader,
            accurateBlendingUnit = def.graphics.accurateBlendingUnit, shadeBoost = def.graphics.shadeBoost,
            shadeBoostBrightness = def.graphics.shadeBoostBrightness, shadeBoostContrast = def.graphics.shadeBoostContrast,
            shadeBoostSaturation = def.graphics.shadeBoostSaturation, shadeBoostGamma = def.graphics.shadeBoostGamma,
        ),
        hwFixes = s.hwFixes.copy(maxAnisotropy = def.hwFixes.maxAnisotropy),
        display = s.display.copy(vsyncEnable = def.display.vsyncEnable),
        frameLimit = s.frameLimit.copy(fpsLimit = def.frameLimit.fpsLimit),
    )
}

@Composable
fun NexusGraphicsPage() = NexusShell(NxPage.Graphics) { d ->
    val context = LocalContext.current
    val game = NexusStore.primary.value
    // The main game's own settings when there is one, else the settings every game starts from.
    val key = game?.settingsKey
    var saved by remember(key) { mutableStateOf(ConfigStore.resolveForGame(key)) }
    var draft by remember(key) { mutableStateOf(saved) }
    val changed = draft != saved
    val save = {
        runCatching {
            ConfigStore.save(if (key != null) SettingsScope.Game else SettingsScope.Global, key, draft, saved)
            if (key == null) {
                MainActivityRuntime.renderer.value = draft.output.renderer
                MainActivityRuntime.upscale.value = draft.output.upscaleFloat
            }
        }.onSuccess {
            saved = ConfigStore.resolveForGame(key)
            draft = saved
            NexusStore.toast(context, tr("Pengaturan tersimpan. Berlaku saat game dijalankan.", "Settings saved. They apply when the game starts."))
        }.onFailure { NexusStore.toast(context, tr("Pengaturan gagal disimpan: ", "Could not save: ") + (it.message ?: "")) }
        Unit
    }
    SideEffect { NexusGuard.hold(if (changed) save else null) }
    DisposableEffect(Unit) { onDispose { NexusGuard.hold(null) } }

    NexusGlass(
        d, R.drawable.ic_nx_settings, tr("PENGATURAN GRAFIS", "GRAPHICS SETTINGS"),
        if (key != null) tr("KHUSUS ", "ONLY FOR ") + (game.titleEn.ifEmpty { game.title }).uppercase() else tr("KONFIGURASI EMULATOR & KINERJA VISUAL", "EMULATOR AND PICTURE SETUP"),
        bottom = {
            Row(Modifier.fillMaxWidth().padding(top = d.inner * 0.4f), verticalAlignment = Alignment.CenterVertically) {
                NxButton(d, "nexus.gfx.more", tr("Lanjutan & driver", "Advanced & driver"), NxLook.Quiet) { NexusGuard.go(AppRoute.Settings(SettingsCategory.Graphics, game)) }
                Spacer(Modifier.weight(1f))
                NxButtons(d) {
                    NxButton(d, "nexus.gfx.reset", "Reset Default", NxLook.Silver) { draft = withDefaults(draft) }
                    NxButton(d, "nexus.gfx.save", tr("Simpan Pengaturan", "Save settings"), NxLook.Red, enabled = changed, onClick = save)
                }
            }
        },
    ) {
        val pick: @Composable (Choice) -> Unit = { c ->
            NxRow(d, c.label, labelWeight = 0.4f) { NxStepper(d, "nexus.gfx.${c.id}", c.label, c.options, c.read(draft)) { draft = c.write(draft, it) } }
        }
        val left: @Composable () -> Unit = {
            val rows = listOf(backend(), resolution(saved.output.upscaleFloat), aspect(saved.output.aspectRatio), upscaling(), textures())
            rows.forEachIndexed { i, c -> pick(c); if (i < rows.lastIndex) NxDivider() }
        }
        val right: @Composable () -> Unit = {
            pick(antiAliasing()); NxDivider()
            pick(blending()); NxDivider()
            NxRow(d, tr("Warna Vivid", "Vivid colour"), labelWeight = 0.4f) {
                Spacer(Modifier.weight(1f))
                NxValue(d, if (draft.graphics.shadeBoost) tr("Aktif", "On") else tr("Mati", "Off"), modifier = Modifier.padding(end = d.inner * 0.5f))
                NxToggle(d, "nexus.gfx.vivid", tr("Warna Vivid", "Vivid colour"), draft.graphics.shadeBoost) { draft = vivid(draft, it) }
            }
            NxDivider()
            NxRow(d, "V-Sync", labelWeight = 0.4f) {
                Spacer(Modifier.weight(1f))
                NxValue(d, if (draft.display.vsyncEnable) tr("Aktif", "On") else tr("Mati", "Off"), modifier = Modifier.padding(end = d.inner * 0.5f))
                NxToggle(d, "nexus.gfx.vsync", "V-Sync", draft.display.vsyncEnable) { draft = draft.copy(display = draft.display.copy(vsyncEnable = it)) }
            }
            NxDivider()
            pick(frameCap(saved.frameLimit.fpsLimit))
        }
        if (d.portrait) { left(); NxDivider(); right() } else Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { left() }
            Spacer(Modifier.width(d.inner * 2f))
            Column(Modifier.weight(1f)) { right() }
        }
    }
}
