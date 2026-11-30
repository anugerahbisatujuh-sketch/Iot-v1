package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.masgumai.iot.ui.MasGumIotApp
import dagger.hilt.android.AndroidEntryPoint

/**
 * Menggunakan FragmentActivity agar BiometricPrompt dapat menampilkan verifikasi
 * sidik jari, wajah, atau PIN perangkat secara native tanpa Google Play Services.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MasGumIotApp()
        }
    }
}
