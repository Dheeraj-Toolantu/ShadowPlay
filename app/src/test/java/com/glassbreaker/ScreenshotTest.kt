package com.glassbreaker

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import com.glassbreaker.audio.AudioManager
import com.glassbreaker.core.AutoPilot
import com.glassbreaker.data.Profile
import com.glassbreaker.data.SaveManager
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.GameView
import com.glassbreaker.engine.Screen
import com.glassbreaker.game.RunScreen
import com.glassbreaker.screens.BallsScreen
import com.glassbreaker.screens.CharactersScreen
import com.glassbreaker.screens.HomeScreen
import com.glassbreaker.screens.HowToScreen
import com.glassbreaker.screens.MissionsScreen
import com.glassbreaker.screens.SettingsScreen
import com.glassbreaker.screens.ShopScreen
import com.glassbreaker.screens.SplashScreen
import com.glassbreaker.screens.UpgradesScreen
import com.glassbreaker.screens.WorldScreen
import com.glassbreaker.ui.Theme
import com.glassbreaker.ui.TouchEvent
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders every screen with the real drawing code (Robolectric native graphics) to PNGs in
 * docs/screenshots, and drives real runs with the autopilot and simulated touches.
 * Run with: gradle testDebugUnitTest -Pscreenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {
    private val pxW = 720
    private val pxH = 1560
    private lateinit var view: GameView
    private val out = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }

    private fun boot(first: Screen, profile: Profile = Profile()) {
        val ctx = RuntimeEnvironment.getApplication()
        Theme.init(ctx.assets)
        Game.appContext = ctx
        Game.saves = SaveManager(ctx)
        Game.profile = profile
        Game.audio = AudioManager(ctx)
        Game.initialised = true
        view = GameView(ctx, first)
        Game.view = view
        view.measure(View.MeasureSpec.makeMeasureSpec(pxW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(pxH, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pxW, pxH)
    }

    private fun run(seconds: Float, dt: Float = 1f / 30f) {
        var t = 0f
        while (t < seconds) { view.tick(dt); t += dt }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun go(s: Screen, settle: Float = 1.0f) { Game.go(s); run(settle) }

    private fun shot(name: String) {
        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        view.render(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(action: Int, x: Float, y: Float, time: Float = Game.time) = view.current().touch(TouchEvent(action, x, y, time))

    private fun progressed(): Profile = Profile().apply {
        coins = 12450; bestDistance = 5200; bestScore = 18640; bestCombo = 14; bestGlass = 120; bestTime = 260
        totalDistance = 41000; totalGlass = 1650; totalCoins = 9800; totalRuns = 38; totalPerfect = 31; totalNearMiss = 64
        tutorialDone = true
        upgrades["BALL_POWER"] = 2; upgrades["COMBO_TIME"] = 1; upgrades["MAGNET_RANGE"] = 3
        ownedCharacters.addAll(listOf("nova", "rex")); character = "blaze"
        ownedBalls.addAll(listOf("chrome", "gold")); ball = "chrome"
        boosts["shield"] = 1
    }

    /** Starts a bot-driven run and advances until something is breaking on screen. */
    private fun botRun(world: String, seconds: Float, seed: Long): RunScreen {
        go(RunScreen(tutorial = false, seed = seed, worldId = world), 0.6f)
        val rs = view.current() as RunScreen
        rs.bot = AutoPilot(rs.sim)
        run(seconds, 1f / 60f)
        var guard = 0
        while (guard++ < 240 && !(rs.r.glass.count > 12 && rs.sim.balls.isNotEmpty())) run(1f / 60f, 1f / 60f)
        assertTrue("bot crashed in $world", !rs.sim.over)
        return rs
    }

    @Test
    fun menusAndPages() {
        boot(SplashScreen())
        run(1.0f); shot("01_splash")
        go(HomeScreen()); shot("02_home_first_launch")
        Game.profile = progressed()
        go(HomeScreen()); shot("03_home")
        go(HowToScreen()); shot("20_how_to_play")
        go(WorldScreen()); shot("21_world_select")
        go(CharactersScreen()); shot("22_runners")
        go(BallsScreen()); shot("23_ball_workshop")
        go(UpgradesScreen()); shot("24_upgrades")
        Game.profile.dailyProgress.clear()
        go(MissionsScreen()); shot("25_missions")
        go(ShopScreen()); shot("26_shop")
        go(SettingsScreen()); shot("27_settings")
    }

    @Test
    fun tutorialWithTouches() {
        boot(SplashScreen())
        go(RunScreen(tutorial = true, seed = 1), 0.3f)
        val rs = view.current() as RunScreen
        // wait for the first prompt (glass)
        var guard = 0
        while (guard++ < 600 && !(rs.sim.tutorialPromptVisible && rs.sim.tutorialFreeze > 0.8f)) run(1f / 60f, 1f / 60f)
        shot("04_tutorial_tap_glass")
        // tap the glass panel through the real touch path
        val glass = rs.sim.obstacles.first { it.isGlass && it.tutorialStep == 0 }
        val r = RectF()
        assertTrue(rs.r.glassRect(glass, r, 0f))
        touch(MotionEvent.ACTION_DOWN, r.centerX(), r.centerY(), 10f)
        touch(MotionEvent.ACTION_UP, r.centerX(), r.centerY(), 10.05f)
        assertTrue("tap should throw a ball", rs.sim.balls.isNotEmpty())
        run(0.5f, 1f / 60f)
        shot("05_tutorial_smash")
        // next prompt: swipe left
        guard = 0
        while (guard++ < 600 && !(rs.sim.tutorialStep == 1 && rs.sim.tutorialFreeze > 0.8f)) run(1f / 60f, 1f / 60f)
        shot("06_tutorial_swipe")
        touch(MotionEvent.ACTION_DOWN, 500f, 1100f, 20f)
        touch(MotionEvent.ACTION_MOVE, 420f, 1105f, 20.05f)
        touch(MotionEvent.ACTION_UP, 380f, 1105f, 20.1f)
        assertTrue("swipe left should change lane", rs.sim.lane == 0)
    }

    @Test
    fun gameplayAcrossWorlds() {
        boot(SplashScreen(), progressed())
        val rs = botRun("neon", 18f, 7)
        shot("07_run_neon_city")
        // tap targeting through the real touch path
        run(0.2f, 1f / 60f)
        rs.bot = null
        val target = rs.sim.obstacles.filter { rs.inRange(it) && rs.r.needsBall(rs.sim, it) }.minByOrNull { it.z }
        if (target != null) {
            val r = RectF()
            rs.r.glassRect(target, r, 0f)
            val before = rs.sim.balls.size
            run(0.15f, 1f / 60f)
            touch(MotionEvent.ACTION_DOWN, r.centerX(), r.centerY(), 100f)
            touch(MotionEvent.ACTION_UP, r.centerX(), r.centerY(), 100.05f)
            assertTrue("tapping glass throws", rs.sim.balls.size > before || rs.sim.balls.isNotEmpty())
        }
        botRun("neon", 75f, 11); shot("08_run_combo_tier3")
        // boss glass wall: bot runs toward the 1000 m mark, capture when the boss is close
        val boss = botRun("neon", 4f, 13)
        var g2 = 0
        while (g2++ < 60 * 120 && !boss.sim.over && boss.sim.stats.distance < 860f) run(1f / 60f, 1f / 60f)
        boss.bot?.fire = false // hold fire so the wall is intact on camera
        g2 = 0
        while (g2++ < 60 * 30 && !boss.sim.over && boss.sim.obstacles.none { it.glass == com.glassbreaker.core.GlassType.BOSS && it.hp > 0f && it.z - boss.sim.stats.distance < 12f }) run(1f / 60f, 1f / 60f)
        assertTrue("boss glass should appear", boss.sim.obstacles.any { it.glass == com.glassbreaker.core.GlassType.BOSS })
        shot("08b_run_boss_glass")
        botRun("temple", 12f, 3); shot("09_run_temple")
        botRun("frozen", 14f, 4); shot("10_run_frozen")
        botRun("space", 16f, 5); shot("11_run_space")
        botRun("bridge", 20f, 6); shot("12_run_bridge")
        // pause
        val p = botRun("neon", 6f, 8)
        p.pause(); run(0.6f); shot("13_pause")
        // crash → game over → results
        go(RunScreen(tutorial = false, seed = 21, worldId = "neon"), 0.3f)
        val crash = view.current() as RunScreen
        var guard = 0
        while (guard++ < 60 * 40 && crash.record == null) run(1f / 60f, 1f / 60f)
        assertTrue("an idle runner must eventually crash", crash.record != null)
        run(2.0f); shot("14_game_over")
        Game.go(com.glassbreaker.screens.ResultsScreen(crash.record!!, "neon")); run(1.6f); shot("15_results")
    }
}

