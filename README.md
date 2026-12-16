<img src="docs/icon.png" width="112" align="right" alt="">

# Ultraman Nexus PS2

Aplikasi Android mandiri untuk memainkan game PS2 **Ultraman Nexus** (SLPS-20420) dari file ISO milik Anda sendiri. Runtime PS2 ada di dalam APK, jadi tidak perlu aplikasi emulator lain, root, atau unlock bootloader.

> **Status: alpha.** Game belum pernah diuji boot oleh proyek ini, karena pengujiannya butuh BIOS dan ISO yang tidak boleh ada di repository. Apa yang sudah dan belum terbukti tercatat di [EMULATION_STATUS.md](EMULATION_STATUS.md).

## Yang Anda butuhkan

- Android 12 atau lebih baru, ARM64. Vulkan disarankan.
- BIOS dari konsol PS2 milik Anda.
- ISO dari disc Ultraman Nexus milik Anda.

Proyek ini tidak menyediakan BIOS atau game, dan tidak membantu mencarinya.

## Cara pakai

1. Pasang APK dari halaman [Releases](../../releases), atau dari artifact di tab [Actions](../../actions).
2. Buka **Kelola ISO**, lalu tekan **Pilih File ISO**.
3. Buka **Informasi**, lalu tekan **Pilih File BIOS**.
4. Buka **Main Menu**, lalu tekan **MULAI PERMAINAN**.

**LANJUTKAN** muncul jika game sudah punya save state, dan memuat yang terbaru.

## Isi aplikasi

| Bagian | Isi |
|---|---|
| Runtime | EE, IOP, VU0/VU1, GS, SPU2, DMA, CD/DVD, memory card, dan save state dari ARMSX2, dengan JIT ARM64 |
| Renderer | Vulkan, OpenGL ES, dan software |
| Grafis | Resolusi 0,25x sampai 8x atau kustom, rasio layar, FSR 1, SGSR, CAS, FXAA, anisotropic 2x-16x, trilinear, koreksi warna, shader |
| Save | Banyak memory card, impor/ekspor, cadangan, save state, simpan otomatis |
| Kontrol | Tombol layar yang bisa diatur, gamepad Bluetooth dan USB, pemetaan tombol |
| Performa | Overlay FPS, frame time, CPU, GPU, kecepatan emulasi, resolusi, dan suhu |

Pengaturan yang paling sering dipakai ada di halaman launcher. Sisanya ada di **Lanjutan & driver** dan **Mapping Tombol**.

Pilihan yang diminta tetapi tidak ada di runtime (misalnya MSAA dan ambient occlusion) tidak ditampilkan. Alasannya ada di [EMULATION_STATUS.md](EMULATION_STATUS.md).

## Cara repository ini disusun

```
engine/ENGINE.lock         commit ARMSX2 yang dipakai
overlay/                   kode Kotlin, gambar, dan test milik proyek ini
scripts/patch_engine.py    perubahan pada source Android ARMSX2
scripts/prepare_engine.sh  menggabungkan ketiganya menjadi source lengkap
```

Cara build ada di [BUILDING.md](BUILDING.md). Semua build juga dibuat otomatis oleh GitHub Actions.

## Lisensi

GPL-3.0, sama seperti ARMSX2 dan PCSX2. Lihat [LICENSE](LICENSE) dan [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Ini proyek penggemar tidak resmi, tidak terkait dengan Tsuburaya Productions, Bandai Namco, Sony, PCSX2, atau ARMSX2. Masalah pada aplikasi ini dilaporkan di repository ini, bukan ke tim ARMSX2.
