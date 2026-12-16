# Komponen pihak ketiga

## Runtime PS2

| Komponen | Lisensi | Sumber |
|---|---|---|
| ARMSX2 (commit di `engine/ENGINE.lock`) | GPL-3.0-or-later | https://github.com/ARMSX2/ARMSX2 |
| PCSX2, dasar ARMSX2 | GPL-3.0-or-later | https://github.com/PCSX2/pcsx2 |

Source yang sesuai dengan setiap APK adalah commit ARMSX2 tersebut ditambah isi repository ini. `scripts/prepare_engine.sh` menyusunnya menjadi satu folder.

ARMSX2 membawa banyak pustaka lain, seperti VIXL, shaderc, librashader, Oboe, SDL, libadrenotools, dan Jetpack Compose. Daftar lengkap dan teks lisensinya ada di dalam aplikasi: **Informasi > Lihat lisensi lengkap**. Daftar yang sama ada di source ARMSX2, di `bin/docs/ThirdPartyLicenses.html` dan `platforms/android/app/src/main/assets/licenses/android.html`.

Discord SDK dan LSFG tidak disertakan dalam build ini.

## Ikon antarmuka

`ic_nx_*.xml` berasal dari Material Icons (Google), Apache-2.0.

## Gambar

Ikon aplikasi, latar, logo, dan cover di `overlay/.../drawable-nodpi/` dibuat dari gambar yang diberikan pemilik proyek. **Gambar itu tidak berada di bawah GPL.** Ultraman dan Ultraman Nexus adalah milik Tsuburaya Productions, dan game PS2-nya milik pemegang haknya. Siapa pun yang menyebarkan ulang proyek ini bertanggung jawab atas izin gambar tersebut, atau bisa menggantinya dengan file lain bernama sama.

Logo Bandai, tanda rating CERO, dan logo PlayStation sengaja tidak dipakai, karena aplikasi ini bukan produk resmi dan tidak dinilai oleh CERO.

Cover game diunduh saat dibutuhkan dari https://github.com/xlenore/ps2-covers dan tidak disertakan dalam APK.

## Yang tidak disertakan

BIOS PS2, game, dan file milik Sony tidak ada di repository maupun APK. `scripts/check_no_game_files.sh` dan `scripts/verify_apk.sh` memeriksanya pada setiap build.
