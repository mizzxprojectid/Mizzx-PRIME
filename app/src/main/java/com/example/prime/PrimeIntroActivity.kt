package com.example.prime

import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.gamespace.GameSpaceMainActivity

/**
 * Activity khusus untuk intro PRIME (selalu landscape, layar penuh).
 * Setelah animasi selesai membuka Game Space lalu menutup dirinya sendiri.
 * Dibuat terpisah supaya layar Home tidak perlu diputar / dibuat ulang.
 */
class PrimeIntroActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).let {
            it.hide(WindowInsetsCompat.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        SoundFx.init(applicationContext)
        if (savedInstanceState == null) SoundFx.play("intro")

        setContent {
            IntroScreen {
                startActivity(
                    Intent(this, GameSpaceMainActivity::class.java),
                    ActivityOptions.makeCustomAnimation(
                        this, android.R.anim.fade_in, android.R.anim.fade_out
                    ).toBundle()
                )
                finish()
            }
        }
    }
}
