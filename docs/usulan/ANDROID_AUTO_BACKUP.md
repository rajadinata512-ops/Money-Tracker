# Usulan audit Auto Backup — tidak mengubah manifest production

Temuan dari referensi: AndroidManifest `android:allowBackup="true"`; XML backup/data extraction tampak masih template. Status aturan **aktual di tag9 belum terverifikasi**.

**Risiko:** Auto Backup dapat memindahkan preferensi atau database lokal ke perangkat lain. Snapshot guest transfer di `noBackupFilesDir` seharusnya dikecualikan otomatis. Kunci Android Keystore terikat perangkat; file terenkripsi yang bergantung pada kunci itu tidak boleh dipulihkan terpisah.

Rekomendasi kebijakan (perlu keputusan produk sebelum diterapkan): kecualikan penyimpanan autentikasi/sesi dan seluruh database cache Firestore serta pending writes dari backup cloud dan device transfer. Alternatif yang lebih sederhana ialah menonaktifkan backup (`allowBackup=false`) **setelah** mengukur konsekuensinya. Firebase cloud tetap sumber data yang aman bila user login lagi, tetapi pending writes yang belum naik ke server **bisa hilang** ketika perangkat rusak/diganti. Data akun tamu **belum tentu bisa dipulihkan** setelah aplikasi dihapus atau perangkat diganti. Berikan peringatan dalam UX jika membuat kebijakan demikian.

## Contoh saja — Android 11 ke bawah (`backup_rules.xml`)

```xml
<?xml version="1.0" encoding="utf-8"?>
<full-backup-content>
    <exclude domain="database" path="." />
    <exclude domain="sharedpref" path="." />
</full-backup-content>
```

## Contoh saja — Android 12+ (`data_extraction_rules.xml`)

```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
    </cloud-backup>
    <device-transfer>
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
    </device-transfer>
</data-extraction-rules>
```

Contoh ini dapat memengaruhi preferensi yang memang ingin dipulihkan. Pastikan AndroidManifest menunjuk resource XML yang tepat, periksa lokasi penyimpanan SDK Firebase yang dipakai, lalu uji restore antar perangkat dan offline pending write. **Belum dipasang** ke kode dan **belum diuji** di perangkat.

Referensi Android resmi: https://developer.android.com/identity/data/autobackup.
