// SPDX-License-Identifier: GPL-3.0-or-later
package com.nexusps2

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.armsx2.R
import com.armsx2.input.ControllerMappings
import com.armsx2.input.PadRouter
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.InGameOverlay
import com.armsx2.ui.touch.TouchButtonId
import com.armsx2.ui.touch.TouchControls
import com.armsx2.ui.touch.TouchLayout
import com.armsx2.ui.touch.TouchProfile
import kotlinx.coroutines.delay

private const val COMBAT = "Nexus Combat"
private const val DEFAULT = "Default"

/** The engine's own keys: the profile one game starts with, and the layout it keeps after edits made in game. */
private fun boundKey(serial: String) = "touch.active.game.$serial"
private fun customKey(serial: String) = "touch.layout.game.$serial"
private fun scaleKey(profile: String) = "nexus.touch.scale.$profile"

private data class Controls(
    val player: Int = 0, val rumble: Boolean = true, val deadzone: Int = 5, val sensitivity: Int = 100,
    val visibility: Int = TouchControls.VISIBILITY_AUTO, val scale: Int = 100, val opacity: Int = 55, val preset: String = DEFAULT,
)

private fun scaleOf(profile: String) = MainActivityRuntime.prefs.getInt(scaleKey(profile), 100)

private fun readControls(serial: String?): Controls {
    TouchControls.ensureLoaded()
    val bound = if (serial != null) MainActivityRuntime.prefs.getString(boundKey(serial), null) ?: DEFAULT else TouchControls.activeProfileName.value
    val preset = bound.takeIf { name -> TouchControls.profiles.any { it.name == name } } ?: DEFAULT
    return Controls(
        player = TouchControls.touchPlayer.intValue,
        rumble = ControllerMappings.rumbleEnabled(),
        deadzone = Math.round(ControllerMappings.stickDeadzone(true) * 100),
        sensitivity = Math.round(ControllerMappings.stickSensitivity(true) * 100),
        visibility = TouchControls.visibilityChoice(),
        scale = scaleOf(preset),
        opacity = Math.round(TouchControls.opacity.floatValue * 100),
        preset = preset,
    )
}

/** For a fighting game: a bigger face diamond set further in, and bigger L1 and R1. */
private fun combatLayout(): TouchLayout {
    val places = mapOf(
        TouchButtonId.TRIANGLE to Triple(0.855f, 0.42f, 66f), TouchButtonId.SQUARE to Triple(0.785f, 0.54f, 66f),
        TouchButtonId.CIRCLE to Triple(0.925f, 0.54f, 66f), TouchButtonId.CROSS to Triple(0.855f, 0.66f, 66f),
        TouchButtonId.L1 to Triple(0.08f, 0.25f, 62f), TouchButtonId.R1 to Triple(0.92f, 0.25f, 62f),
    )
    return TouchLayout(TouchLayout.default().buttons.map { button ->
        places[button.id]?.let { (x, y, size) -> button.copy(xFrac = x, yFrac = y, sizeDp = size) } ?: button
    })
}

private fun TouchLayout.scaled(from: Int, to: Int) = TouchLayout(buttons.map { it.copy(sizeDp = NexusLogic.rescale(it.sizeDp, from, to)) })

/** Stores [c]. The launcher only shows while no game runs, so the touch profiles are safe to write here. */
private fun writeControls(c: Controls, serial: String?) {
    TouchControls.setTouchPlayer(c.player)
    ControllerMappings.setRumbleEnabled(c.rumble)
    TouchControls.setTouchHaptics(c.rumble)
    for (left in listOf(true, false)) {
        ControllerMappings.setStickDeadzone(left, c.deadzone / 100f)
        ControllerMappings.setStickSensitivity(left, c.sensitivity / 100f)
    }
    if (c.visibility != TouchControls.visibilityChoice()) TouchControls.chooseVisibility(c.visibility)
    TouchControls.setOpacity(c.opacity / 100f)

    if (c.preset == COMBAT && TouchControls.profiles.none { it.name == COMBAT }) TouchControls.profiles.add(TouchProfile(COMBAT, combatLayout()))
    val index = TouchControls.profiles.indexOfFirst { it.name == c.preset }
    val from = scaleOf(c.preset)
    if (index >= 0 && from != c.scale) {
        val profile = TouchControls.profiles[index]
        TouchControls.profiles[index] = profile.copy(layout = profile.layout.scaled(from, c.scale), portraitLayout = profile.portraitLayout?.scaled(from, c.scale))
    }
    MainActivityRuntime.prefs.edit {
        putInt(scaleKey(c.preset), c.scale)
        // A game starts with "Default" unless one is named for it.
        if (serial != null) if (c.preset == DEFAULT) remove(boundKey(serial)) else putString(boundKey(serial), c.preset)
    }
    TouchControls.switchProfile(c.preset)
}

private fun visibilityName(choice: Int) = when (choice) {
    TouchControls.VISIBILITY_ALWAYS -> tr("Selalu tampil", "Always")
    TouchControls.VISIBILITY_OFF -> tr("Mati", "Off")
    TouchControls.CHOICE_AUTO_HIDE -> tr("Sembunyi saat diam", "Hide when idle")
    else -> tr("Otomatis", "Automatic")
}

@Composable
fun NexusControlsPage() = NexusShell(NxPage.Controls) { d ->
    val context = LocalContext.current
    val game = NexusStore.primary.value
    val serial = game?.serial
    var saved by remember(serial) { mutableStateOf(readControls(serial)) }
    var draft by remember(serial) { mutableStateOf(saved) }
    var custom by remember(serial) { mutableStateOf(serial != null && MainActivityRuntime.prefs.contains(customKey(serial))) }
    var pads by remember { mutableStateOf(PadRouter.connectedPads().map { it.name }) }
    LaunchedEffect(Unit) { while (true) { delay(2000); pads = PadRouter.connectedPads().map { it.name } } }
    val changed = draft != saved
    val save = {
        writeControls(draft, serial)
        saved = readControls(serial)
        draft = saved
        NexusStore.toast(context, tr("Pengaturan kontrol tersimpan.", "Control settings saved."))
    }
    SideEffect { NexusGuard.hold(if (changed) save else null) }
    DisposableEffect(Unit) { onDispose { NexusGuard.hold(null) } }
    val presets = (TouchControls.profiles.map { it.name } + COMBAT).distinct()

    val keep = @Composable {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            NxButtons(d) {
                NxButton(d, "nexus.pad.reset", "Reset Default", NxLook.Silver) { draft = Controls() }
                NxButton(d, "nexus.pad.save", tr("Simpan Pengaturan", "Save settings"), NxLook.Red, enabled = changed, onClick = save)
            }
        }
    }

    NexusGlass(
        d, R.drawable.ic_nx_pad, tr("PENGATURAN KONTROL", "CONTROLS"),
        tr("TOUCHSCREEN VIRTUAL PAD & GAMEPAD BLUETOOTH / USB", "ON-SCREEN PAD & BLUETOOTH / USB GAMEPAD"),
        actions = {
            NxButton(d, "nexus.pad.layout", tr("Atur Tata Letak", "Edit layout"), NxLook.Red) {
                NexusGuard.leave {
                    draft = saved
                    TouchControls.switchProfile(saved.preset)
                    InGameOverlay.editTouchLayout()
                }
            }
            NxButton(d, "nexus.pad.map", tr("Mapping Tombol", "Button mapping"), NxLook.Silver) { NexusGuard.go(AppRoute.Settings(SettingsCategory.Controls, game)) }
        },
        // On a small screen the cards scroll, and these two stay in view under them.
        bottom = if (d.small) keep else null,
    ) {
        NxPair(d, left = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_pad, tr("PERANGKAT & GAMEPAD", "DEVICE & GAMEPAD"))
                NxList(d) {
                    NxRow(d, tr("Mode Input", "Input mode"), labelWeight = 0.32f) {
                        NxStepper(d, "nexus.pad.mode", tr("Mode Input", "Input mode"), listOf("Hybrid (Touch + Pad)", tr("Touch = Pemain 2", "Touch = player 2")), draft.player, framed = false) { draft = draft.copy(player = it) }
                    }
                    NxDivider()
                    NxRow(d, tr("Perangkat", "Device")) {
                        NxValue(d, if (pads.isEmpty()) tr("Layar sentuh", "Touch screen") else pads.joinToString() + tr(" (Siap)", " (ready)"))
                    }
                    NxDivider()
                    NxRow(d, tr("Getaran / Haptic", "Rumble / haptics")) {
                        NxValue(d, if (draft.rumble) tr("Aktif", "On") else tr("Mati", "Off"), modifier = Modifier.weight(1f))
                        NxToggle(d, "nexus.pad.rumble", tr("Getaran", "Rumble"), draft.rumble) { draft = draft.copy(rumble = it) }
                    }
                    NxDivider()
                    Percent(d, "nexus.pad.deadzone", "Deadzone Analog", draft.deadzone, 0..40, 1) { draft = draft.copy(deadzone = it) }
                    NxDivider()
                    Percent(d, "nexus.pad.sensitivity", tr("Sensitivitas Analog", "Analog sensitivity"), draft.sensitivity, 50..200, 5) { draft = draft.copy(sensitivity = it) }
                }
            }
        }, right = { modifier ->
            NxCard(d, modifier) {
                NxCardTitle(d, R.drawable.ic_nx_touch, tr("TOMBOL VIRTUAL LAYAR", "ON-SCREEN BUTTONS"))
                NxList(d) {
                    val choices = TouchControls.visibilityChoices
                    NxRow(d, "Touch Overlay", labelWeight = 0.38f) {
                        NxStepper(d, "nexus.pad.overlay", "Touch Overlay", choices.map(::visibilityName), choices.indexOf(draft.visibility).coerceAtLeast(0), framed = false) { draft = draft.copy(visibility = choices[it]) }
                    }
                    NxDivider()
                    Percent(d, "nexus.pad.scale", tr("Skala Tombol", "Button size"), draft.scale, 70..150, 5) { draft = draft.copy(scale = it) }
                    NxDivider()
                    Percent(d, "nexus.pad.opacity", tr("Opasitas UI", "Opacity"), draft.opacity, 10..100, 5) { draft = draft.copy(opacity = it) }
                    NxDivider()
                    NxRow(d, "Preset Layout", labelWeight = 0.38f) {
                        // Each preset keeps its own button size.
                        NxStepper(d, "nexus.pad.preset", "Preset Layout", presets, presets.indexOf(draft.preset).coerceAtLeast(0), framed = false) { draft = draft.copy(preset = presets[it], scale = scaleOf(presets[it])) }
                    }
                }
                if (custom && serial != null) {
                    Spacer(Modifier.height(d.inner * 0.6f))
                    NxNote(d, tr("Game ini memakai tata letak yang Anda ubah saat bermain, jadi preset di atas tidak dipakai.", "This game uses a layout you edited while playing, so the preset above is not used."))
                    NxButton(d, "nexus.pad.custom", tr("Pakai preset lagi", "Use the preset again"), NxLook.Quiet, Modifier.padding(top = 6.dp)) {
                        TouchControls.clearGameLayout(serial)
                        custom = false
                    }
                }
                if (!d.small) {
                    Spacer(Modifier.height(d.inner * 0.8f))
                    keep()
                }
            }
        })
    }
}

@Composable
private fun Percent(d: NxDims, id: String, label: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    NxRow(d, label, labelWeight = if (d.small) 0.42f else 0.47f) {
        NxValue(d, "$value%", modifier = Modifier.width((d.body.value * 3f).dp))
        NxSlider(d, id, label, value, range, step, Modifier.weight(1f), onChange)
    }
}
