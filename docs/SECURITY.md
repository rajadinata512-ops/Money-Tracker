# Keamanan Money Tracker

Money Tracker menyimpan informasi keuangan pribadi pengguna. Oleh karena itu, keamanan akun, penyimpanan transaksi, dan privasi pengguna menjadi bagian penting dalam pengembangan aplikasi ini.

## Keamanan Akun

Money Tracker menggunakan Firebase Authentication untuk mengelola akun pengguna, baik melalui email dan password, akun Google, maupun akun tamu.

Setiap akun memiliki identitas unik (UID) yang digunakan untuk membedakan data transaksi antar pengguna.

## Keamanan Data Transaksi

Data transaksi disimpan menggunakan Cloud Firestore. Akses terhadap data diatur melalui Firestore Security Rules agar pengguna hanya dapat membaca, menambahkan, mengubah, dan menghapus transaksi milik akunnya sendiri.

Aplikasi juga menggunakan Firebase App Check sebagai perlindungan tambahan terhadap akses yang tidak sah ke layanan Firebase.

## Pemindahan Transaksi Akun Tamu

Pengguna yang menggunakan akun tamu dapat memindahkan transaksi ke akun terdaftar.

Selama proses pemindahan, data sementara dilindungi menggunakan enkripsi AES-256-GCM dengan kunci yang dikelola melalui Android Keystore.

Aplikasi menyediakan fitur pemulihan transaksi apabila proses pemindahan belum selesai. Transaksi yang belum memiliki status penyimpanan yang jelas tidak langsung dikirim ulang untuk menghindari duplikasi atau munculnya kembali transaksi yang sudah dihapus.

## Privasi Scan Struk

Fitur scan struk menggunakan Gemini melalui Firebase AI Logic untuk membaca informasi pada gambar struk belanja.

Beberapa ketentuan penggunaan fitur ini:

- Gambar diproses setelah pengguna memilih atau mengambil foto struk.
- Hasil pembacaan AI dapat diperiksa dan diperbaiki sebelum transaksi disimpan.
- Hasil scan dari sesi akun sebelumnya tidak boleh digunakan pada akun lain.
- Foto sementara dari kamera dibersihkan setelah digunakan.
- Gambar asli yang dipilih dari galeri tidak dihapus.
- Pengguna disarankan untuk menghindari pemindaian gambar yang memuat informasi pribadi atau sensitif.

## Penyimpanan Tanpa Internet

Money Tracker mendukung pencatatan transaksi manual ketika perangkat tidak terhubung dengan internet.

Perubahan transaksi akan menunggu proses penyimpanan online hingga koneksi kembali tersedia. Aplikasi menampilkan pemberitahuan agar pengguna mengetahui status penyimpanan transaksinya.

## Keamanan Konfigurasi Project

Beberapa hal yang perlu diperhatikan dalam pengembangan Money Tracker:

- Tidak membagikan kredensial pribadi dan service account Firebase.
- Tidak mengunggah token debug App Check.
- Menjaga keamanan keystore dan password signing.
- Memeriksa Firestore Security Rules sebelum melakukan perubahan.
- Memisahkan konfigurasi debug dan release.
- Tidak menyimpan informasi sensitif pengguna pada log aplikasi.
- Tidak mengunggah laporan keuangan pribadi ke repository publik.

## Pengujian Keamanan

Pengujian keamanan dilakukan untuk memastikan aplikasi dapat digunakan sesuai dengan fungsi dan batasan akses yang telah ditentukan.

Beberapa bagian yang perlu diuji meliputi:

- Pembatasan akses transaksi antar akun.
- Validasi data sebelum transaksi disimpan.
- Pemindahan dan pemulihan transaksi akun tamu.
- Penyimpanan transaksi tanpa internet.
- Keamanan pemindaian struk saat pergantian akun.
- Penghapusan foto sementara.
- Konfigurasi Firebase App Check.
- Keamanan build release.

Pengujian integrasi Firebase, perangkat Android, dan konfigurasi release masih perlu diselesaikan sebelum aplikasi didistribusikan secara resmi.

## Pelaporan Masalah Keamanan

Apabila ditemukan masalah keamanan atau potensi kebocoran data, silakan menghubungi pengembang Money Tracker secara langsung.

Sertakan informasi mengenai masalah yang ditemukan, langkah untuk mengulanginya, dan dampak yang mungkin terjadi.

Hindari membagikan informasi akun, token, password, atau data transaksi pribadi melalui issue publik.

## Referensi

- [Firebase Authentication](https://firebase.google.com/docs/auth)
- [Cloud Firestore Security Rules](https://firebase.google.com/docs/firestore/security/get-started)
- [Firebase App Check](https://firebase.google.com/docs/app-check)
- [Firebase AI Logic](https://firebase.google.com/docs/ai-logic)
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
