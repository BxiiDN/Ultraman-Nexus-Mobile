# Build

## Lewat GitHub (tanpa memasang apa pun)

Setiap push ke `main` membuat APK debug dan release di tab **Actions**, workflow **Android**. Untuk build manual, buka workflow itu lalu tekan **Run workflow**. APK ada di bagian **Artifacts**.

Untuk merilis versi baru, ubah `VERSION_NAME` di `.github/workflows/android.yml` dan catatan di `docs/RELEASE_NOTES.md`. Setelah build dan uji launcher lulus di `main`, workflow membuat Release-nya satu kali.

## Di komputer sendiri

Butuh Linux atau macOS, JDK 17, Python 3, git, Android SDK, NDK `29.0.14206865`, CMake `3.31.6`, dan Rust dengan target `aarch64-linux-android`. Tanpa Rust build tetap jadi, tetapi shader RetroArch tidak ikut.

```bash
scripts/prepare_engine.sh
cd build/engine/platforms/android
python3 app/src/main/cpp/3rdparty/shaderc/utils/git-sync-deps
./gradlew :app:assemblePlayRelease -Parmsx2.minSdk=31 \
  -Parmsx2.march=armv8-a -Parmsx2.marchExtra=-moutline-atomics \
  -Parmsx2.applicationId=io.github.bxiidn.ultramannexusps2
```

Flavor `play` dipakai karena membuka file lewat Storage Access Framework, tanpa izin akses semua file, tanpa updater ARMSX2, dan tanpa LSFG.

## Tanda tangan APK

Semua build memakai satu kunci, `overlay/platforms/android/nexus-sideload.keystore`, supaya pembaruan bisa dipasang di atas versi lama dan save tetap ada.

**Kunci ini publik.** Kata sandinya `android`, jadi siapa pun bisa membuat APK dengan tanda tangan yang sama. Unduh APK hanya dari repository ini. Untuk kunci pribadi, set `NEXUS_KEYSTORE`, `NEXUS_KEYSTORE_PASSWORD`, `NEXUS_KEY_ALIAS`, dan `NEXUS_KEY_PASSWORD` saat build. Mengganti kunci membuat pengguna harus mencopot versi lama, jadi ekspor save dulu.

## Memperbarui engine

Ganti `COMMIT` di `engine/ENGINE.lock`, lalu jalankan `scripts/prepare_engine.sh`. Jika source ARMSX2 berubah di tempat yang ditambal, skrip berhenti dan menyebut file serta teks yang tidak cocok.

## Test

| Workflow | Yang diuji |
|---|---|
| Check | Kompilasi Kotlin dan unit test launcher |
| Android | Build APK, isi APK, dan launcher di emulator Android (ukuran tablet dan ponsel) |
| PS2 runtime tests (ARM64) | Unit test ARMSX2 pada CPU ARM64 asli |
