package com.glassbreaker

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import com.glassbreaker.audio.AudioManager
import com.glassbreaker.data.SaveManager
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.GameView
import com.glassbreaker.screens.SplashScreen
import com.glassbreaker.ui.Theme

class MainActivity : Activity() {
    private lateinit var view: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Theme.init(assets)
        Game.appContext = applicationContext
        if (!Game.initialised) {
            Game.saves = SaveManager(applicationContext)
            Game.profile = Game.saves.load()
            Game.audio = AudioManager(applicationContext)
            Game.initialised = true
        }
        Game.applySettings()
        view = GameView(this, SplashScreen())
        Game.view = view
        setContentView(view)
        hideSystemUi()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            // Android 13+: back gestures arrive here (on Android 16, onBackPressed is no longer called)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { view.back() }
        }
    }

    private fun hideSystemUi() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onPause() {
        super.onPause()
        view.pause()
        Game.audio.pause()
        Game.save()
    }

    override fun onResume() {
        super.onResume()
        Game.audio.resume()
    }

    /** Android 12 and older. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        view.back()
    }
}
