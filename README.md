# MyShorts

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0%2B-7F52FF.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4.svg)](https://developer.android.com/jetpack/compose)
[![Firebase](https://img.shields.io/badge/Firebase-BaaS%20(No%20Custom%20Backend)-FFCA28.svg)](https://firebase.google.com)
[![Version](https://img.shields.io/badge/Version-1.0%20Beta-FF0050.svg)](#)
[![License: MIT](https://img.shields.io/badge/License-MIT-22C55E.svg)](#license)

> **Short videos. Big moments.** / **Video pendek. Momen besar.**

---

## English | [Bahasa Indonesia](#-bahasa-indonesia)

### Overview
**MyShorts** is a modern Android short-video sharing application built in Kotlin & Jetpack Compose with **no custom backend**. Authentication, database, file storage, push notifications, and automated community moderation run directly on **Firebase (BaaS)**.

### Unique Community Rules
- **100 Video Reports → Auto-Delete**: Any video reaching 100 community reports is automatically soft-deleted and hidden from feeds via Firebase Cloud Functions (`functions/index.js`), including cleanup of its media files in Firebase Storage.
- **200 Profile Reports → Auto-Delete / Suspension**: Any user profile reaching 200 community reports is automatically suspended (`suspended: true`), blocking access and publishing.
- **Strict Upload Limits**: Maximum video duration is **3 minutes (180 seconds)** and maximum file size is **500 MB** (validated before upload without compression).
- **Mandatory Google Login**: Users sign in exclusively with Google via Credential Manager; returning accounts sign in automatically.
- **Anti-Spam Rate Limits**: Max **10 reports/day** per user and max **50 direct messages/minute**.
- **Mutual User Blocking**: Blocking a user hides both sides across feeds, comments, DMs, search, and profiles.

### Key Features
- **Auth & One-Time Onboarding**: Google Identity Services auto-login for returning users, unique `@username` registration (3–20 chars), avatar upload, and logout.
- **Vertical Video Feed**: Full-screen vertical swipe (`VerticalPager`) with `For You` and `Following` tabs, Media3 `ExoPlayer` auto-play, double-tap like, mute/unmute, pull-to-refresh, and pagination.
- **Video Upload**: Local video picker (`OpenDocument`), duration/size validation, middle-frame thumbnail extraction (`MediaMetadataRetriever`), preview, resumable Firebase Storage upload with progress indicator, and hashtag extraction.
- **Interactions**: Atomic likes, real-time nested comments (1-level replies, delete own, report/block), video saving, deep-link sharing (`myshorts://video/{id}`), and report modal.
- **Direct Messages (DM)**: Real-time chat list & room (`chatId = sorted(uid1, uid2).join("_")`), text + max-5MB image attachments, read receipts, recipient DM privacy (`Everyone` / `Following` / `Nobody`), and mutual block checks.
- **Multi-Language (EN + ID)**: Full English (`values/strings.xml`) & Bahasa Indonesia (`values-in/strings.xml`) with instant in-app switching via `AppCompatDelegate.setApplicationLocales()`.
- **Offline Support & Settings**: Room cache for recent feed & search history, connectivity banner, Light/Dark/System theme, privacy controls, blocked users list, cache cleaner, and notification center.

### Screenshots
| Home Feed | Video Upload | Direct Messages | Profile & Settings |
| :---: | :---: | :---: | :---: |
| *Screenshot placeholder: Full-screen vertical player* | *Screenshot placeholder: 3m/500MB upload preview* | *Screenshot placeholder: Real-time DM room* | *Screenshot placeholder: 3-column video grid* |

### Firebase Setup Guide (Step-by-Step)
1. **Create Firebase Project**: Open the [Firebase Console](https://console.firebase.google.com/), create or select your project, and register Android app package **`com.myshorts`** with your SHA-1 & SHA-256 signing fingerprints (`keytool -list -v`).
2. **Download Configuration**: Place the generated `google-services.json` inside `app/google-services.json` and update `app/src/main/res/values/firebase_applet_config.xml` if using a named Firestore database.
3. **Enable Authentication**: Go to *Authentication → Sign-in method → Enable Google*. Make sure your OAuth Web Client ID is synced in `google-services.json`.
4. **Enable Cloud Firestore & Deploy Rules**: Create Firestore database, then run:
   ```bash
   firebase deploy --only firestore:rules
   ```
5. **Enable Firebase Storage & Deploy Rules**: Activate Storage in the Firebase Console, then run:
   ```bash
   firebase deploy --only storage
   ```
6. **Upgrade to Blaze Plan & Deploy Cloud Functions** *(Required for auto-delete at 100/200 reports & FCM pushes)*:
   ```bash
   cd functions && npm install && cd ..
   firebase deploy --only functions
   ```
7. **Enable Cloud Messaging (FCM)**: Ensure the Firebase Cloud Messaging API is enabled in your Google Cloud / Firebase project for background push notifications.

### Installation & Usage
1. Clone repository:
   ```bash
   git clone https://github.com/zaiverid/myshorts.git
   ```
2. Open the project in **Android Studio** (or build via CLI with `gradle assembleDebug`).
3. Ensure `app/google-services.json` matches your Firebase project.
4. Launch on an Android device/emulator (`minSdk 24`, Android 7.0+).
5. Sign in with Google, pick your unique `@username` once, and switch language anytime under **Profile → Settings → Language**.

### Tech Stack
- **Language & UI**: Kotlin, Jetpack Compose, Material 3, AppCompat (`AppCompatDelegate` per-app locales)
- **Video**: AndroidX Media3 (`ExoPlayer`, `PlayerView`), `MediaMetadataRetriever`
- **Firebase (BaaS)**: Auth, Cloud Firestore, Firebase Storage, Cloud Functions (Node.js 20), Cloud Messaging (FCM)
- **Auth & Identity**: AndroidX Credential Manager + Google Identity Services (`GetSignInWithGoogleOption`, `GetGoogleIdOption`)
- **Local & Async**: Room, DataStore Preferences, Coil, Kotlin Coroutines & Flow, Navigation Compose (`kotlinx.serialization`)

### Project Structure
```text
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/com/example/
│   │   ├── MainActivity.kt              # Navigation, auth gate, deep links
│   │   ├── auth/                        # Google Credential Manager + Firebase Auth
│   │   ├── block/                       # Mutual user blocking repository & filters
│   │   ├── chat/                        # Real-time DM repository & rate limiter
│   │   ├── comment/                     # Comments & 1-level replies repository
│   │   ├── data/                        # Room offline cache & DataStore preferences
│   │   ├── firebase/                    # User, Video, Notification repositories & FCM
│   │   ├── model/                       # Firestore & UI models
│   │   ├── profile/                     # Follow repository
│   │   ├── report/                      # Abuse-limited community report repository
│   │   ├── ui/                          # ViewModels, theme, components, Compose screens
│   │   ├── utils/                       # LocaleHelper, Date/NumberFormat, NetworkUtils
│   │   └── video/                       # Validator, ThumbnailGenerator, Uploader, Player
│   └── res/
│       ├── values/strings.xml           # English (default)
│       └── values-in/strings.xml        # Bahasa Indonesia
├── functions/index.js                   # Auto-delete (100/200 reports) & FCM triggers
├── firestore.rules                      # Zero-trust Firestore security rules
├── storage.rules                        # Video (500MB), avatar & chat image (5MB) rules
└── firestore.test.js                    # Local Firestore Emulator security tests
```

### Requirements
- Android 7.0+ (`minSdk = 24`, `targetSdk = 36`)
- Active Google account on device
- Firebase project (**Blaze plan** required to deploy Cloud Functions)

### Known Limitations (Transparent & Honest)
1. **Blaze Plan Required for Auto-Moderation & FCM Triggers**: Firebase Cloud Functions (`functions/index.js`) cannot be deployed on the free Spark plan; billing must be upgraded to Blaze (pay-as-you-go).
2. **Firebase Storage Free Tier Cap**: Spark offers 5 GB total storage / 1 GB daily download; beyond that, Blaze charges per GB stored and egress bandwidth.
3. **Firestore Free Quota**: 1 GB storage, ~50,000 reads and ~20,000 writes per day on Spark.
4. **500 MB Max Video Impact**: Allowing uncompressed 500 MB videos can exhaust storage & bandwidth quotas quickly in multi-user production without transcoding or tighter caps.
5. **No Custom Backend Trade-off**: Pure Firebase BaaS simplifies deployment, but advanced feed ranking, server-side transcoding, and complex moderation workflows are constrained compared to a custom backend.
6. **DM & Mutual Block Scaling**: Client-filtered mutual blocking (`blocked` + `blockedBy`) and subcollection message queries work cleanly for small-to-medium communities, while massive scale would benefit from dedicated fan-out services.

### Roadmap
- [ ] Optional client-side video compression (Media3 Transformer) before upload
- [ ] Paginated search indexes (Algolia / Typesense extension)
- [ ] Video analytics dashboard for creators
- [ ] Admin appeal workflow for auto-removed content

### License & Disclaimer
Licensed under the **MIT License**.
**Disclaimer**: *This is a beta / educational project and is not affiliated with TikTok, ByteDance, YouTube, or Google LLC.*
Repository: [https://github.com/zaiverid/myshorts](https://github.com/zaiverid/myshorts)

---

## Bahasa Indonesia

### Ringkasan
**MyShorts** adalah aplikasi berbagi video pendek Android modern menggunakan Kotlin & Jetpack Compose **tanpa backend custom**. Autentikasi, database, penyimpanan file, notifikasi push, dan moderasi otomatis berjalan langsung di **Firebase (BaaS)**.

### Aturan Komunitas Unik
- **100 Report Video → Auto-Hapus**: Video yang menerima 100 laporan komunitas otomatis dihapus/disembunyikan oleh Firebase Cloud Functions (`functions/index.js`), termasuk file videonya di Storage.
- **200 Report Profil → Auto-Hapus / Suspend**: Akun yang mencapai 200 laporan komunitas otomatis disuspend (`suspended: true`).
- **Batas Upload Ketat**: Durasi video maksimal **3 menit (180 detik)** dan ukuran maksimal **500 MB** (validasi sebelum upload tanpa kompresi).
- **Wajib Login Google**: Pengguna login memakai akun Google (Credential Manager); pengguna lama langsung masuk otomatis (*auto-login*).
- **Anti-Spam**: Maksimal **10 report/hari** per pengguna dan **50 pesan DM/menit**.
- **Blokir Mutual**: Memblokir pengguna menyembunyikan kedua belah pihak di feed, komentar, DM, pencarian, dan profil.

### Fitur Lengkap
- **Auth & Onboarding**: Google Sign-In + auto-login pengguna lama, onboarding username unik (3–20 karakter) & foto profil, serta logout aman.
- **Feed Video Vertikal**: Swipe vertikal penuh layar (`VerticalPager`) dengan tab *Untuk Anda* & *Mengikuti*, Media3 `ExoPlayer` auto-play, double-tap like, mute/unmute, pull-to-refresh, dan paginasi.
- **Upload Video**: Pilih video (`OpenDocument`), validasi durasi & ukuran, thumbnail otomatis frame tengah, preview, upload resumable ke Firebase Storage dengan persentase progres, serta hashtag.
- **Interaksi**: Like atomik, komentar real-time dengan balasan 1 level, hapus komentar sendiri, simpan video, bagikan (`myshorts://video/{id}`), dan lapor konten.
- **Direct Messages (DM)**: Daftar chat & ruang chat real-time (`chatId = sorted(uid1, uid2).join("_")`), teks + foto maksimal 5 MB, centang terbaca, izin pesan (*Semua orang* / *Yang Anda ikuti* / *Tidak ada*), dan cek blokir mutual.
- **Multi-Bahasa (EN + ID)**: Bahasa Inggris & Bahasa Indonesia lengkap tanpa hardcoded string, bisa diganti langsung di **Pengaturan → Bahasa**.
- **Cache Offline & Pengaturan**: Cache Room untuk feed & riwayat pencarian, banner offline, tema Terang/Gelap/Sistem, akun privat, daftar pengguna diblokir, bersihkan cache, dan pusat notifikasi.

### Pengaturan Firebase (Langkah demi Langkah)
1. Buat project di Firebase Console dan daftarkan package **`com.myshorts`** beserta SHA-1 & SHA-256 keystore Anda.
2. Unduh `google-services.json` ke folder `app/google-services.json`.
3. Aktifkan **Google Sign-In** di *Authentication → Sign-in method*.
4. Aktifkan **Cloud Firestore** lalu deploy rules: `firebase deploy --only firestore:rules`.
5. Aktifkan **Firebase Storage** lalu deploy rules: `firebase deploy --only storage`.
6. Upgrade project ke **Blaze Plan** lalu deploy Cloud Functions:
   ```bash
   cd functions && npm install && cd ..
   firebase deploy --only functions
   ```
7. Aktifkan **Firebase Cloud Messaging (FCM)** untuk notifikasi push.

### Keterbatasan yang Perlu Diketahui (Jujur & Transparan)
1. **Wajib Paket Blaze**: Cloud Functions (untuk auto-hapus 100/200 report dan FCM push) memerlukan paket Blaze (*pay-as-you-go*).
2. **Kuota Storage Terbatas**: Paket gratis Spark hanya menyediakan 5 GB Storage; video berukuran hingga 500 MB akan cepat menghabiskan kuota penyimpanan dan bandwidth egress.
3. **Kuota Firestore**: Paket gratis memiliki batas ~50.000 read/hari dan ~20.000 write/hari serta 1 GB penyimpanan.
4. **Tanpa Backend Custom**: Mengandalkan BaaS memudahkan deployment, namun fleksibilitas transcoding video server-side dan algoritma rekomendasi kompleks tetap terbatas.
5. **Skalabilitas DM & Blokir**: Filter blokir mutual dan kueri subkoleksi bekerja sangat baik untuk skala kecil–menengah, namun skala masif memerlukan arsitektur fan-out khusus.

### Lisensi & Penafian
Dirilis di bawah lisensi **MIT**.
**Penafian**: *Ini adalah proyek beta/belajar. Tidak berafiliasi dengan TikTok atau YouTube.*
Repositori: [https://github.com/zaiverid/myshorts](https://github.com/zaiverid/myshorts)
