# Checklist persiapan rilis Money Tracker

**Keputusan saat dokumen dibuat:** **BELUM SIAP DIPUBLIKASIKAN** karena integrasi Firebase, pengujian perangkat, source tag9, artifact release, signing, dan kebijakan privasi belum diverifikasi dalam audit ini. Tidak ada build/publikasi/penandatanganan yang dilakukan.

## Gate 0 — baseline & versi

- [ ] Cocokkan sumber dengan tag lokal `tahap-9` yang benar; verifikasi perubahan Tahap 8–9 ada.
- [ ] Catat `applicationId` dan `namespace` = `com.example.moneytracker`.
- [ ] Baca `versionCode`, `versionName`, `minSdk`, `targetSdk`, `compileSdk` **dari Gradle asli**; evaluasi ketentuan target API Google Play saat rilis, jangan upgrade tanpa rencana.
- [ ] Verifikasi icon, label aplikasi, Roboto, maskot, resources, bahasa Indonesia, tema, serta navigasi.
- [ ] Pastikan file `google-services.json` cocok dengan package, lingkungan, dan fingerprint sertifikat yang diizinkan.

## Gate 1 — kualitas

- [ ] `testDebugUnitTest --rerun-tasks`: semua unit test lama dan baru lulus.
- [ ] `assembleDebug`: lulus.
- [ ] `lintDebug`: tidak ada temuan blocker.
- [ ] `connectedDebugAndroidTest`: lulus atau hasil belum tersedia dicatat sebagai blocker yang dievaluasi.
- [ ] Firebase Emulator: isolasi UID dan validasi Rules, pending write, transaction conditional, retry, logout/linking.
- [ ] Manual pada Samsung SM-A805F: seluruh skenario prioritas Critical/High.
- [ ] Uji kondisi offline, latensi, timeout, background/restart, pergantian sesi, font besar, TalkBack.

## Gate 2 — keamanan & privasi

- [ ] Tidak ada private API key, password, service-account credential, debug token, atau keystore dalam repository/artifact.
- [ ] App Check provider release adalah **Play Integrity**; debug provider/token tidak ikut release.
- [ ] Firebase Console: registrasi aplikasi/sertifikat SHA-256 dan App Check enforcement sesuai rencana.
- [ ] Firestore Rules telah diuji dengan akun A/B dan unauthenticated; tidak melakukan deploy tanpa persetujuan.
- [ ] Snapshot tamu terenkripsi, noBackup, atomic replacement, pembersihan `.tmp`, serta kasus `KeyLost`/`KeystoreUnavailable` diuji.
- [ ] Tombol Buang tidak menyiratkan pembatalan operasi Firestore; `REVIEW_REQUIRED` terdokumentasi dan diterima secara sadar sebelum release.
- [ ] FileProvider hanya memaparkan cache pemindaian yang diperlukan; permission minimum; network security cleartext sesuai kebutuhan.
- [ ] Kebijakan privasi dan pengungkapan pemrosesan gambar oleh Firebase AI Logic/Gemini tersedia dan dipahami.
- [ ] Data Safety / deklarasi pemrosesan data mengikuti produk dan konfigurasi yang benar-benar digunakan.

## Gate 3 — build & signing

- [ ] Cek `buildTypes.release`, konfigurasi R8/ProGuard dan crash reporting, tanpa perubahan prematur.
- [ ] Jalankan `assembleRelease`, simpan log, exit code, ukuran artifact; **bedakan unsigned vs signed**.
- [ ] Jalankan `bundleRelease`, simpan bukti AAB.
- [ ] Bila akan distribusi, konfigurasi signing **hanya dengan persetujuan pemilik**, gunakan kunci produksi yang dikelola secara aman di luar paket ini.
- [ ] Verifikasi signature dan sertifikat; uji pemasangan/update release signed di perangkat uji.
- [ ] Lakukan smoke test release signed: Auth, Rules, App Check, Firestore, Gemini, kamera, notifikasi/permission, dan UI.

## Gate 4 — keputusan go/no-go

- [ ] Semua temuan Critical/High ditutup dengan bukti atau ada persetujuan produk yang terdokumentasi.
- [ ] Checklist manual terisi hasil aktual, bukan status otomatis lulus.
- [ ] Ada rencana monitoring, rollback, dan prosedur dukungan; klaim performa hanya bila benchmark dilakukan.
- [ ] Pemilik menyetujui rilis, signing, deploy, serta publikasi secara terpisah.

**TIDAK ADA** commit/tag/merge, deploy Firebase, atau publikasi Play Store dari paket Tahap 10 ini.

Rujukan resmi: https://developer.android.com/build/build-for-release dan https://developer.android.com/studio/publish/app-signing
