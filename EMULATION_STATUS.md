# Status emulasi

Dokumen ini mencatat apa yang benar-benar sudah diuji. "Ada di runtime" berarti kodenya ada dan dibangun, bukan berarti sudah terbukti berjalan dengan Ultraman Nexus.

## Audit runtime

| Pilihan | Temuan | Keputusan |
|---|---|---|
| PCSX2 | Versi resminya hanya punya interpreter di ARM64. JIT-nya khusus x86-64 | Tidak dipakai langsung, terlalu lambat |
| **ARMSX2** | Fork PCSX2 dengan JIT ARM64 untuk EE, IOP, VU0/VU1, dan port Android. GPL-3.0 | **Dipakai** |
| Play! | Emulator terpisah berlisensi BSD dengan BIOS tiruan | Tidak diuji dengan game ini |

Ultraman Nexus tercatat di GameDB runtime sebagai `SLPS-20420` (NTSC-J), tanpa nilai kompatibilitas dan tanpa perbaikan khusus. Jadi GameDB tidak menjamin game ini berjalan.

## Hasil uji

<!-- RESULTS -->

## Pilihan grafis

| Diminta | Di aplikasi |
|---|---|
| Resolusi internal | Ada: 0,25x sampai 8x, atau persentase kustom |
| Rasio layar | Ada: Stretch, Auto, 4:3, 16:9, 10:7, 21:9, 20:9, 19.5:9, kustom, dan integer scaling |
| FSR dan penajaman | Ada: FSR 1, SGSR, dan CAS dengan ketajaman yang bisa diatur |
| Filter tekstur | Ada: Nearest, Forced, PS2, Sprite, trilinear, dan anisotropic 2x-16x |
| FXAA | Ada |
| Koreksi warna | Ada: kecerahan, kontras, saturasi, dan gamma |
| V-Sync dan batas FPS | Ada |
| Post-processing | Ada: filter TV dan shader RetroArch |
| MSAA 2x/4x | **Tidak ada.** Renderer PCSX2 tidak memakai MSAA. Resolusi internal lebih tinggi memberi hasil serupa |
| TAA | **Tidak ada.** Butuh vektor gerak, yang tidak dikeluarkan game PS2 |
| Shadow dan Lighting | **Tidak ada.** Keduanya digambar oleh game, dan emulator tidak bisa membedakannya dari gambar lain |
| Ambient occlusion dan efek screen-space | **Tidak ada** sebagai pengaturan |
| Bloom | Hanya lewat shader RetroArch yang menyediakannya |

## Pemantau performa

FPS, frame time, CPU, GPU, kecepatan emulasi, resolusi, dan suhu tersedia. Pemakaian GPU dan suhu bergantung pada izin kernel perangkat. **Pemakaian RAM tidak ada di overlay**. RAM perangkat ditampilkan di halaman Informasi.

## Keterbatasan

- Kecepatan dan kebenaran gambar Ultraman Nexus di perangkat nyata belum diketahui.
- Cover diunduh dari internet. Saat offline atau jika tidak tersedia, gambar bawaan dipakai.
- Teks launcher tersedia dalam bahasa Indonesia dan Inggris. Halaman pengaturan runtime punya 20 bahasa.

## Cara membantu pengujian

1. Pasang APK dan jalankan game dengan BIOS serta ISO milik Anda.
2. Jika gagal, buka **Informasi > Simpan log (.zip)**.
3. Buka issue dengan model perangkat, versi Android, renderer yang dipakai, sejauh mana game berjalan, dan file log itu. Jangan lampirkan BIOS atau ISO.
