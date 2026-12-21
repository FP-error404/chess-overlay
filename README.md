# Chess Overlay v1.3 — Chess Club Optimized

Konfigurasi target utama:
- Perangkat: Oppo A92 (1080 x 2400, ColorOS 7/11 — Android 10/11), portrait
- Geometri papan: LEFT = 31f, TOP = 661f, CELL = 127.4f (BoardGeometry), diukur dari
  screenshot Chess Club di Oppo A92. Redmi Note 10 Pro (1080 x 2400) memakai nilai lama
  yang selisihnya kurang dari 1 px per petak.
- Deteksi highlight: strip bawah dalam petak + threshold kuning/emas Chess Club
- Pelacakan: validasi langkah legal sesuai giliran aktif tanpa tebakan langkah
- Hanya portrait yang didukung. Kalau layar dirotasi, papan dianggap "tidak terlihat".

## Cara pakai yang benar

1. Di game Chess Club, tekan **Restart** supaya papan di posisi awal.
2. Di app: **Aktifkan Overlay & Rekam Layar**, lalu **Mulai Pelacakan** (harus dari posisi awal).
3. Mainkan seperti biasa. Orientasi papan dan warna bidak kamu dideteksi otomatis dari
   langkah pertama (kalau kamu hitam, game memutar papan 180 derajat; app mengikutinya).
4. Kalau panah tidak muncul, baca baris **Diagnosis** di layar utama app: di situ tertulis
   highlight yang terbaca dan alasan panah tidak tampil.

Pelacakan tidak bisa dimulai di tengah permainan karena app hanya mengenal posisi awal
dan langkah-langkah sesudahnya.

## Build dan tes

```bash
chmod +x gradlew            # sekali saja; di Git: git update-index --chmod=+x gradlew
./gradlew testDebugUnitTest # unit test engine, pembaca papan, sinkronisasi, geometri
./gradlew assembleDebug
./gradlew lintDebug
```

## Catatan Android 12+

Overlay memakai `FLAG_NOT_TOUCHABLE`. Android 12 memblokir sentuhan yang menembus
overlay tidak tepercaya dengan opacity di atas 0,8, jadi di Android 12+ jendela overlay
diberi alpha 0,79 (Android 10/11 tetap alpha penuh). Cek dengan:

```bash
adb logcat -v time | grep -i "Untrusted touch"
```

## Diagnostik di perangkat

```bash
adb shell dumpsys meminfo com.bot.chessoverlay
adb shell top -H -p $(adb shell pidof com.bot.chessoverlay)
adb logcat -v time | grep -Ei "AndroidRuntime|FATAL EXCEPTION|ANR|MediaProjection|Untrusted touch|ChessOverlay"
```
