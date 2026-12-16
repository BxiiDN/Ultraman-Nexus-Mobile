#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""The changes this app makes to the engine's own Android sources.

Every edit names the exact text it replaces and how often that text occurs. If an engine update
moves it, this stops with the file's name instead of building something half patched.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(sys.argv[1]) / "platforms/android/app"
J = "src/main/java/com/armsx2/"


def edit(path, *changes):
    file = ROOT / path
    text = file.read_text(encoding="utf-8")
    for old, new, *count in changes:
        want = count[0] if count else 1
        found = text.count(old)
        if found != want:
            sys.exit(f"{path}: expected {want}x, found {found}x:\n{old}")
        text = text.replace(old, new)
    file.write_text(text, encoding="utf-8")
    print("patched", path)


def cut(path, start, end):
    """Removes from [start] up to, not including, the first [end] after it."""
    file = ROOT / path
    text = file.read_text(encoding="utf-8")
    if text.count(start) != 1:
        sys.exit(f"{path}: expected one:\n{start}")
    a = text.index(start)
    b = text.find(end, a)
    if b < 0:
        sys.exit(f"{path}: no end after:\n{start}")
    file.write_text(text[:a] + text[b:], encoding="utf-8")
    print("cut", path)


# ---- The launcher in place of the library ------------------------------------------------------
edit(J + "navigation/AppRoute.kt",
     ("    data object Home : AppRoute\n",
      "    data object Home : AppRoute\n"
      "    data object NexusIso : AppRoute\n"
      "    data object NexusSaves : AppRoute\n"
      "    data object NexusInfo : AppRoute\n"),
     # Back on the launcher asks to leave; there is no drawer here.
     ("        drawerOpen.value = true\n        return true\n    }\n}",
      "        com.nexusps2.NexusStore.exitRequested.value = true\n        return true\n    }\n}"),
     # Pages opened from one of the launcher's own pages go back to it.
     ("            else -> {\n                route.value = AppRoute.Home\n                return true\n            }",
      "            is AppRoute.MemoryCardManager, is AppRoute.SaveManager -> {\n"
      "                route.value = AppRoute.NexusSaves\n                return true\n            }\n"
      "            else -> {\n                route.value = AppRoute.Home\n                return true\n            }"),
     ("            AppRoute.About -> {\n                route.value = AppRoute.Settings(SettingsCategory.General)",
      "            AppRoute.About -> {\n                route.value = AppRoute.NexusInfo"),
     ("if (current.returnToArcade) AppRoute.Arcade else AppRoute.Home",
      "if (current.returnToArcade) AppRoute.Arcade else AppRoute.NexusIso"))

edit(J + "navigation/AppNavigation.kt",
     ("                AppRoute.Home -> HomeScreen(\n"
      "                    onOpenMenu = { UiNavigator.drawerOpen.value = true },\n"
      "                    onOpenGameSettings = { UiNavigator.navigate(AppRoute.Settings(game = it)) },\n"
      "                )\n",
      "                AppRoute.Home -> com.nexusps2.NexusLauncher()\n"
      "                AppRoute.NexusIso -> com.nexusps2.NexusIsoPage(onBack = UiNavigator::home)\n"
      "                AppRoute.NexusSaves -> com.nexusps2.NexusSavesPage(onBack = UiNavigator::home)\n"
      "                AppRoute.NexusInfo -> com.nexusps2.NexusInfoPage(onBack = UiNavigator::home)\n"),
     ("import com.armsx2.ui.home.HomeScreen\n", ""),
     ("onBack = if (destination.returnToArcade) ({ UiNavigator.navigate(AppRoute.Arcade) }) else UiNavigator::home,",
      "onBack = { UiNavigator.back() },"),
     ("MemoryCardScreen(onBack = UiNavigator::home,", "MemoryCardScreen(onBack = { UiNavigator.back() },"),
     ("SaveManagerScreen(onBack = UiNavigator::home,", "SaveManagerScreen(onBack = { UiNavigator.back() },"),
     ("AppRoute.About -> AboutScreen(onBack = UiNavigator::home)",
      "AppRoute.About -> AboutScreen(onBack = { UiNavigator.back() })"))

# Two lists of every page there is. Neither is reached from the launcher.
edit(J + "navigation/NavigationDrawer.kt",
     ("    AppRoute.Home -> current is AppRoute.Home\n",
      "    AppRoute.Home -> current is AppRoute.Home\n"
      "    AppRoute.NexusIso, AppRoute.NexusSaves, AppRoute.NexusInfo -> current == target\n"))
edit(J + "ui/ps2/Ps2Screen.kt",
     ("            AppRoute.Home -> {}\n",
      "            AppRoute.Home, AppRoute.NexusIso, AppRoute.NexusSaves, AppRoute.NexusInfo -> {}\n"))

edit(J + "data/library/GameLibraryRepository.kt",
     ("        // The discs a playlist lists are reached through it.\n        collected.keys.removeAll(",
      "        // Single files the player picked, outside any folder (Ultraman Nexus PS2 launcher).\n"
      "        com.nexusps2.NexusStore.pickedIsos().forEach { id ->\n"
      "            val uri = id.toUri()\n"
      "            val name = com.nexusps2.NexusStore.nameOf(context, id) ?: return@forEach\n"
      "            val extension = name.substringAfterLast('.', \"\").lowercase()\n"
      "            val probe = when {\n"
      "                extension !in probeExtensions -> null\n"
      "                uri.scheme == \"file\" -> uri.path?.let { probeRaw(File(it)) }\n"
      "                else -> probeDocument(uri)\n"
      "            }\n"
      "            collected.putIfAbsent(id, createGame(uri, name, extension, probe))\n"
      "        }\n"
      "        // The discs a playlist lists are reached through it.\n        collected.keys.removeAll("))

edit(J + "runtime/MainActivityRuntime.kt",
     # The launcher opens at once. BIOS and ISO are set from it, so the setup wizard never runs.
     ('setupComplete.value = prefs.getBoolean("setupComplete", false)',
      'setupComplete.value = prefs.getBoolean("setupComplete", true)'),
     ("        if (setupComplete.value && romsDirs.value.isNotEmpty() && !romsAccessible(this, romsDirs.value)) {\n"
      "            setupComplete.value = false\n            setupRecoveryNeeded.value = true\n        }\n", ""),
     # A boot that fails says why on the launcher.
     ("                com.armsx2.bugreport.BugReport.noteBootFailure(text)\n",
      "                com.nexusps2.NexusStore.bootFailure.value = text\n"),
     ("            else -> nav.drawerOpen.value = true\n",
      "            else -> com.nexusps2.NexusStore.exitRequested.value = true\n"),
     # Drivers are offered in Settings, not by a prompt over the launcher.
     ("                    com.armsx2.DriverUpdateOffer.lookOnce(applicationContext)\n",
      "                    com.armsx2.DriverUpdateOffer.settle()\n"),
     # The launcher is full screen on every device, one whose GPU is too old for the runtime included.
     ("                setupEditorVisible.value ||\n"
      "                eState.value == EmuState.RENDER_UNSUPPORTED ||\n"
      "                eState.value == EmuState.EMULATOR_UNSUPPORTED\n            val themeMode",
      "                setupEditorVisible.value\n            val themeMode"),
     # Lets the debug APK open on the Android emulator, for the interface test in CI.
     ('return Build.MODEL.startsWith("sdk_")', 'return !BuildConfig.DEBUG && Build.MODEL.startsWith("sdk_")'))

# ---- Defaults ----------------------------------------------------------------------------------
edit(J + "ui/theme/Theme.kt",
     ("getString(PreferenceKey, ThemeMode.System.name)", "getString(PreferenceKey, ThemeMode.Red.name)"),
     ("enabled.value = MainActivityRuntime.prefs.getBoolean(PreferenceKey, true)",
      "enabled.value = MainActivityRuntime.prefs.getBoolean(PreferenceKey, false)"),
     ("MainActivityRuntime.prefs.getInt(Key, 0).coerceIn(0, 3)", "MainActivityRuntime.prefs.getInt(Key, 1).coerceIn(0, 3)"),
     ("    accent = Color(0xFFFF9A90), accentContainer = Color(0xFF6B2B26), onAccentContainer = Color(0xFFFFDAD5),\n"
      "    background = Color(0xFF190F0E), surface = Color(0xFF211513), surfaceRaised = Color(0xFF2F1E1B),\n"
      "    outline = Color(0xFF503533),\n",
      "    accent = Color(0xFFFF4D5E), accentContainer = Color(0xFF6A0D1A), onAccentContainer = Color(0xFFFFDDE0),\n"
      "    background = Color(0xFF05060D), surface = Color(0xFF0A0C16), surfaceRaised = Color(0xFF151927),\n"
      "    outline = Color(0xFF353C55),\n"))
edit(J + "BootSplashActivity.kt", ('prefs.getBoolean("ui.bootLogo", true)', 'prefs.getBoolean("ui.bootLogo", false)'))
edit(J + "LibraryMusic.kt", ("prefs.getBoolean(EnabledKey, true)", "prefs.getBoolean(EnabledKey, false)"))
edit(J + "i18n/I18n.kt",
     ("if (saved != null && languages.any { it.code == saved }) saved else SYSTEM_CODE",
      'if (saved != null && languages.any { it.code == saved }) saved else "id"'))
edit(J + "config/Settings.kt", ("    val orientation: Int = 0,\n", "    val orientation: Int = 1,\n"))

# "Ultraman Nexus" rather than the game database's Japanese title. Still a choice in Settings.
edit(J + "GameInfo.kt",
     ('    private const val KEY = "library.englishTitles"\n    val enabled = mutableStateOf(false)\n'
      '    fun load() { enabled.value = MainActivityRuntime.prefs.getBoolean(KEY, false) }',
      '    private const val KEY = "library.englishTitles"\n    val enabled = mutableStateOf(true)\n'
      '    fun load() { enabled.value = MainActivityRuntime.prefs.getBoolean(KEY, true) }'))

# ---- Problem reports go to the engine's developers, who cannot support this app ----------------
cut(J + "ui/settings/AppTab.kt", "        // Past problem reports: the codes,", "        // Theme picker. NOT a SegmentedRow")
cut(J + "ui/emulation/EmulationMenuScreen.kt", "        // Best place to report graphics and slowness:", "    ) + arcadeActions(viewModel)")
edit(J + "ui/emulation/EmulationMenuScreen.kt",
     ("            com.armsx2.ui.bugreport.askGsDumpChoice {\n"
      "                runCatching { kr.co.iefriends.pcsx2.NativeApp.captureGsDump(1) }\n"
      "                com.armsx2.ui.ps2.ps2Toast(context, gsDumpQueued, long = true)\n"
      "                viewModel.resume()\n            }\n",
      "            runCatching { kr.co.iefriends.pcsx2.NativeApp.captureGsDump(1) }\n"
      "            com.armsx2.ui.ps2.ps2Toast(context, gsDumpQueued, long = true)\n"
      "            viewModel.resume()\n"))
edit(J + "ui/WindowImpl.kt", ("                com.armsx2.ui.bugreport.BugReportFlowHost()\n", ""))

# ---- Name, signing, manifest -------------------------------------------------------------------
edit("src/main/res/values/strings.xml", (">ARMSX2</string>", ">Ultraman Nexus PS2</string>"))
edit("build.gradle.kts",
     # One key for every build, so an update installs over the last one and the saves stay.
     ('                signingConfigs.getByName("debug")\n            }\n            proguardFiles(',
      '                signingConfigs.getByName("nexus")\n            }\n            proguardFiles('),
     ('    signingConfigs {\n',
      '    signingConfigs {\n'
      '        create("nexus") {\n'
      '            storeFile = rootProject.file(System.getenv("NEXUS_KEYSTORE") ?: "nexus-sideload.keystore")\n'
      '            storePassword = System.getenv("NEXUS_KEYSTORE_PASSWORD") ?: "android"\n'
      '            keyAlias = System.getenv("NEXUS_KEY_ALIAS") ?: "nexus"\n'
      '            keyPassword = System.getenv("NEXUS_KEY_PASSWORD") ?: System.getenv("NEXUS_KEYSTORE_PASSWORD") ?: "android"\n'
      '        }\n'),
     ('        debug {\n', '        debug {\n            signingConfig = signingConfigs.getByName("nexus")\n'))

# Only downloads a JDK where none is installed, and the plugin portal often answers "not found" for it.
edit("../settings.gradle.kts",
     ('plugins {\n    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"\n}\n', ""))

manifest = ROOT / "src/main/AndroidManifest.xml"
text = manifest.read_text(encoding="utf-8")
# The sign-in page of an SDK this build does not contain, claiming the engine's own link scheme.
text, n = re.subn(r'        <activity\s+android:name="com\.discord\.socialsdk\.AuthenticationActivity".*?</activity>\n', "", text, flags=re.S)
if n != 1:
    sys.exit("AndroidManifest.xml: the Discord activity was not found")
# Three activities offer to open the same files, so "Open with" listed the app three times.
for name in (r'activity\s+android:name="\.Main"', r'activity-alias\s+android:name="\.MainActivity"'):
    tag = name.split("\\")[0]
    m = re.search(rf"        <{name}.*?</{tag}>\n", text, flags=re.S)
    if not m:
        sys.exit(f"AndroidManifest.xml: not found: {name}")
    text = text[:m.start()] + re.sub(r"\s*<intent-filter>.*?</intent-filter>", "", m.group(0), flags=re.S) + text[m.end():]
manifest.write_text(text, encoding="utf-8")
print("patched AndroidManifest.xml")
