# Juragan Sales Hub — Paket Siap Build APK Android

Paket ini disusun agar langsung bisa di-compile menjadi file **.apk** dan di-install di HP Android tanpa konfigurasi rumit di awal.

## Cara tercepat mendapatkan file APK di HP Anda
1. Buat repository baru di GitHub (misalnya `juragan-sales-hub-android`) dan unggah isi folder proyek ini ke dalamnya.
2. Buka tab **Actions** di repository GitHub tersebut — workflow **Build Debug APK** akan otomatis berjalan dan menghasilkan artefak **`app-debug.apk`**.
3. Unduh `app-debug.apk` ke HP Android Anda, ketuk file-nya, izinkan *Install from unknown sources* jika diminta, dan aplikasi langsung bisa dipakai.

## Fleksibilitas penggunaan
- **Langsung pakai di HP (Mode Lokal Tersimpan):** Data tersimpan otomatis di perangkat melalui `SharedPreferences` (JSON) sehingga bisa langsung diuji/dipakai di lapangan tanpa menunggu server aktif.
- **Pindah Mode Admin & Sales:** Ketuk tombol **Ke Sales / Ke Admin** di pojok kanan atas untuk menguji alur Admin (alokasi/transfer kartu 201–1000, pemindahan cabang CRM, rekonsiliasi POS, dan audit) maupun alur Sales (input prospek, edit kartu lapangan, status antrean lokal/sinkronisasi, dan kirim WhatsApp langsung).
- **Koneksi Database Cloud (Supabase/PostgreSQL):** Jika nanti ingin menghubungkan ke database terpusat, isi `SUPABASE_URL` dan `SUPABASE_ANON_KEY` di `app/build.gradle.kts` (jangan menaruh `service_role` key di aplikasi Android).
