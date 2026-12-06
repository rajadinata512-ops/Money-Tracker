package com.example.moneytracker

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.moneytracker.ui.foundation.FirebaseCheckScreen
import com.example.moneytracker.ui.theme.MoneyTrackerTheme

/**
 * Satu-satunya Activity aplikasi. Tugasnya HANYA menyiapkan jendela dan
 * memasang tema; logika aplikasi ada di ViewModel/Repository (tahap
 * berikutnya), bukan di sini.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Aplikasi ini light-theme only. Gaya "light" memaksa ikon status bar
        // dan navigation bar berwarna gelap. Tanpa ini (template lama memakai
        // gaya otomatis), saat HP dalam mode gelap ikon status bar menjadi
        // putih di atas latar OffWhite sehingga jam/baterai tidak terlihat.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                scrim = LIGHT_NAV_SCRIM,
                darkScrim = DARK_NAV_SCRIM,
            ),
        )

        setContent {
            MoneyTrackerTheme {
                // SEMENTARA (Tahap 2): layar pemeriksaan koneksi Firebase.
                // (Layar cek tema Tahap 1, ThemeCheckScreen, tetap ada di kode
                // dan bisa dilihat lewat Preview.) Keduanya diganti dengan root
                // aplikasi + gerbang autentikasi di Tahap 3.
                FirebaseCheckScreen()
            }
        }
    }

    private companion object {
        // Nilai scrim navigation bar sama dengan default androidx.activity:
        // putih 90% (0xE6 = 230/255) untuk HP yang bisa menampilkan ikon gelap,
        // dan abu gelap 50% (0x80 = 128/255) untuk Android 8.0 (API 26) yang
        // belum bisa menampilkan ikon navigasi gelap.
        val LIGHT_NAV_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DARK_NAV_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
