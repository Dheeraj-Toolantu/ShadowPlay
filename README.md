# Glass Breaker

A neon 3D endless runner for Android. You sprint down a three-lane road, smash glass panels by
tapping them, and dodge traffic, gaps, beams and trucks with swipes. Runs get faster the longer
you survive. The game works fully offline and has no real-money purchases.

![Home](docs/screenshots/03_home.png)
![Gameplay](docs/screenshots/07_run_neon_city.png)

## Controls

There are no on-screen gameplay buttons; everything is a gesture.

| Gesture | Action |
|---|---|
| Tap glass | Throw a metal ball. The runner keeps running. Keep tapping to break reinforced panels. |
| Swipe up | Jump over low walls, barricades, cars, gaps and damaged road |
| Swipe down | Slide under overhead beams (also cancels a jump) |
| Swipe left / right | Change lanes |

Input priority: UI first, then swipe, then glass tap. A swipe that starts on glass is still a swipe.
Taps use padded hit areas, so small, far panels are easy to hit.

## Look

The Neon City world uses a sunset palette: purple and orange sky, golden glowing lane lines, star
coins, lava-cracked damaged road, striped barricades, and a train running on an elevated track.

- **Run HUD:** avatar with name, level and XP bar; a checkered-flag distance pill; a blue pause
  button; a bar with the `xN` combo multiplier, score and coins.
- **Combo banner:** a tilted gold `COMBO xN` with a red ribbon that shows the points earned.
- **Tap ripple:** shown wherever you tap.
- **Home:** a big PLAY button, then purple menu rows for Missions, Upgrade, Characters and Shop.
- **How to Play:** gesture cards plus a feature grid.

## Features

- **Glass types.**
  - Standard: 1 hit.
  - Reinforced: 3 hits, with visible crack stages.
  - Crystal: 2 hits, bonus coins.
  - Neon: pulsing glow.
  - Armoured: steel bars, 5 hits.
  - Mystery: safe random reward.
  - Moving panels that slide between lanes.
  - Linked multi-panel walls that break as a chain.
  - Boss glass: every 1,000 m a full-width, 8-hit wall with a health bar and a robot behind it.
- **Shards and effects.** Pooled, pre-fractured shards fly radially from the impact point and
  bounce on the road. Impact flashes, cracks, sparks and screen shake. The *reduced effects*
  setting halves all of this.
- **Difficulty tiers.** The pace rises smoothly with time:

  | Tier | Time | Speed |
  |---|---|---|
  | Warm-up | 0–30 s | 1.0x |
  | Tier 2 | 30–60 s | ~1.1x |
  | Tier 3 | 60–100 s | ~1.2–1.3x |
  | Tier 4 | 100–150 s | ~1.35–1.45x |
  | Tier 5 | 150–210 s | ~1.5–1.65x |
  | Endurance | 210 s+ | up to 1.9x (cap) |

  Patterns are timed in seconds, so reaction windows stay fair at every speed. Recovery
  patterns follow intense ones.
- **Fairness validator.** A route planner checks every spawned sequence (and the joint with
  the previous one) against human reaction, timing and lane-change budgets. Unfair patterns are
  pushed back or replaced. An autopilot uses the same planner, and tests prove it survives
  5+ minute runs on many seeds.
- **Scoring.**

  | Event | Points |
  |---|---|
  | Distance | 1 per metre |
  | Standard glass | 25 |
  | Reinforced glass | 60 |
  | Perfect jump or slide | 40 |
  | Near miss | 30 |
  | 3-combo bonus | +100 |
  | 5-combo bonus | +250 |

  Glass score is boosted by a combo multiplier. A brief slow-motion moment plays at 3, 5 and 8 breaks.
- **Power-ups:** Multi-Ball, Shield, Coin Magnet, Slow Motion, Mega Smash.
- **Upgrades:** Ball Power, Combo Window, Magnet Range, Shield Duration (5 levels each).
- **Five worlds,** unlocked by best distance: Neon City, Ancient Temple, Frozen Zone,
  Space Station, Cyberpunk Bridge. Each world has its own sky, scenery, road and glass tint.
- **Collection.** Five runners and six ball skins in the Ball Workshop.
- **Missions.** Three optional daily goals, run milestones and lifetime achievements, all with
  coin rewards.
- **Shop.** Starting boosts and a free daily gift. Everything is bought with coins earned in game.
- **Guided tutorial.** It slows time until you perform each gesture, and it can't kill you.
  You can replay it from Settings or *How to Play*.
- **Settings.** Music, sound effects, haptics, reduced effects, reduced camera motion, a QA debug
  overlay (FPS, speed, tier, pattern, lane occupancy, gesture, ball and shard counts), reset
  progress, and about & privacy.
- **Procedural audio.** Distinct shatter sounds per glass type, and synthwave music that
  intensifies from Tier 3. Everything is synthesised on first launch, so the game ships no audio
  files.
- **Saving.** Versioned JSON with atomic writes and a backup copy.

## Screenshots

| | | |
|---|---|---|
| ![](docs/screenshots/08b_run_boss_glass.png) | ![](docs/screenshots/20_how_to_play.png) | ![](docs/screenshots/08_run_combo_tier3.png) |
| ![](docs/screenshots/04_tutorial_tap_glass.png) | ![](docs/screenshots/09_run_temple.png) | ![](docs/screenshots/10_run_frozen.png) |
| ![](docs/screenshots/11_run_space.png) | ![](docs/screenshots/12_run_bridge.png) | ![](docs/screenshots/14_game_over.png) |
| ![](docs/screenshots/15_results.png) | ![](docs/screenshots/21_world_select.png) | ![](docs/screenshots/24_upgrades.png) |

All screenshots in `docs/screenshots` are rendered by the real drawing code in tests.

## Build

Requirements: JDK 17 and the Android SDK (compile SDK 36). Native Kotlin, no third-party runtime
libraries.

```bash
gradle :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For Google Play, build an app bundle with `gradle :app:bundleRelease`. Release builds are unsigned
unless a git-ignored `keystore.properties` provides the upload key. The full publishing guide, store
listing text, policy answers and store graphics are in [`docs/play-store`](docs/play-store/README.md).

## Tests

To run the core tests (gestures, difficulty curve, pattern fairness, glass damage, fire-rate caps,
tutorial completion, long bot survival runs on 10 seeds):

```bash
gradle :app:testDebugUnitTest
```

To also render every screen, play the tutorial with simulated touches, and drive bot runs
through all five worlds:

```bash
gradle :app:testDebugUnitTest -Pscreenshots
```

## Code map

| Package | Contents |
|---|---|
| `core` | Pure-Kotlin simulation: tuning, catalogues, gestures, patterns, difficulty director, fairness planner, `RunSim`, `AutoPilot` |
| `render` | Pseudo-3D camera, world renderer, glass and shard effects, runner art, generated textures |
| `game` | Run screen (input, HUD, camera director, effects, tutorial prompts), pause and game-over overlays |
| `screens` | Splash, Home, How to Play, Worlds, Runners, Ball Workshop, Upgrades, Missions, Shop, Settings, Results |
| `engine`, `ui`, `audio`, `data` | Render loop, widgets, icons, theme, synthesised audio, save system |
