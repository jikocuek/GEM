# Kart Rush - game balap kart online (Kotlin + OpenGL ES 3)

## Build APK
1. Upload semua isi folder ini ke repo GitHub.
2. Tab Actions > "Build APK" > unduh artifact `KartRush-debug-apk`.
(Atau lokal: `gradle assembleDebug` dengan JDK 17 + Android SDK.)

## Jalankan server multiplayer
```
cd server && npm install && node server.js
```
- Emulator: alamat server `ws://10.0.2.2:8080`
- HP asli: `ws://IP-KOMPUTER:8080`, atau deploy ke Render/Railway/VPS lalu pakai `wss://domain-kamu`
- Pemain dengan kode room yang sama balapan bersama (maks 8).

## Kontrol
◀ ▶ belok, GAS maju, REM rem/mundur, NOS boost (energi di bar kanan atas).
