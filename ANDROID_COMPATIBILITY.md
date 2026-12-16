# Kompatibilitas Android

| | |
|---|---|
| Android | 12 (API 31) atau lebih baru |
| CPU | ARM64-v8a saja. Dibangun untuk ARMv8.0 agar bisa berjalan di semua CPU ARM64 |
| Ukuran halaman memori | 4 KB dan 16 KB |
| GPU | Vulkan 1.1, atau OpenGL ES 3.1 |
| Layar | Lanskap secara bawaan, untuk ponsel dan tablet |
| Izin penyimpanan | Tidak ada. File dibuka lewat pemilih file Android |
| Root atau bootloader | Tidak diperlukan |

## Perangkat acuan

Perangkat acuan adalah Xiaomi Pad 6 (Snapdragon 870, Adreno 650, RAM 8 GB). **Aplikasi ini belum pernah diuji pada perangkat tersebut**, atau pada perangkat fisik lain. Uji otomatis memakai emulator Android tanpa GPU asli, sehingga tidak menunjukkan apa pun tentang kecepatan atau gambar game.

## Driver GPU

Driver sistem tidak bisa diganti oleh aplikasi biasa, dan aplikasi ini tidak mengklaim bisa melakukannya. Untuk GPU Adreno, runtime bisa memuat driver Vulkan Turnip di dalam prosesnya sendiri lewat libadrenotools. Pilihannya ada di **Pengaturan Grafis**, dan menghapusnya mengembalikan driver sistem.

## Data aplikasi

Save, memory card, dan pengaturan disimpan di penyimpanan aplikasi. Data itu tetap ada saat aplikasi diperbarui, tetapi **terhapus saat aplikasi dicopot**. Ekspor memory card sebelum mencopot.
