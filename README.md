# Shadow Play

An offline puzzle-adventure game for Android. You drag a glowing light orb, and the
shadows of ancient ruins stretch and swing. Some shadows become solid bridges that
the explorer can walk across to reach the portal.

![Home](docs/screenshots/03_home.png)
![Gameplay](docs/screenshots/08_game_bridge_formed.png)

## Highlights

- **20 handcrafted levels** in the world *The Lost Ruins*. Mechanics arrive gradually:
  - 1–3: the basics
  - 4–6: gaps
  - 7–9: blocks you can move
  - 10–12: several shadow casters at once
  - 13–15: star collecting
  - 16–18: rotating walls and limited light
  - 19–20: everything combined
- **Deterministic shadow projection.** Each caster is a box. The point light projects
  its top corners onto the ground, and the shadow is the convex hull of those points
  plus the footprint. A shadow-zone tile turns into a walkable bridge when the shadow
  covers it.
- **Tap to move** with BFS pathfinding. The **hint, undo, reset and pause** controls
  all work.
- **Three stars per level:** one for finishing, plus two rule-based stars (move limit,
  time limit or collecting all star relics).
- **Automated solvability check.** A built-in solver proves that every level can be
  solved and that every star can be reached. The same solver drives the in-game hints.
- **Graphics drawn entirely in code:** an isometric board, glowing orb, portal,
  explorer character, castles and floating islands, particles, and animated UI that
  follows the design system (colours `#FFD64D / #7A3CFF / #FF6A00 / #1B0E3D`; fonts
  Baloo 2 for headers and Nunito for body text).
- **Procedural audio:** music loops and sound effects are synthesised on the device.
  Haptics are included too.
- **Screens:** Splash, Story intro, Home, World map, Level select, Gameplay, Level
  complete, Pause, How to play, Characters, Light orbs, Collection, Daily challenge,
  Events, Achievements, Shop and Settings.
- **Fully offline.** No ads, in-app purchases, accounts or analytics. Progress is saved
  locally as versioned JSON. Saves are atomic (write to a temp file, then rename) and
  keep a backup copy.

## Tech note

The requirements suggested Unity. The game is instead built as a **native Kotlin
Android app** using a custom `View` render loop and has no third-party runtime
libraries, so the APK is only about 1.5 MB. The game logic in `core/` (level parser,
shadow field and solver) is pure Kotlin. It could be ported to another engine without
much work.

## Project layout

```
app/src/main/java/com/shadowplay/
  core/     Geometry, Level + parser, Shadows (projection & walkability), Solver
  game/     GameScreen (input, HUD, win flow), Board (isometric renderer), Session, overlays
  screens/  Menus and content pages
  engine/   Game singleton, GameView render loop, Screen/Overlay base, particles
  art/      Procedural art: backgrounds, explorer, orb, portal, relics
  ui/       Theme (design system), icons, buttons/toggles
  audio/    Procedural synth + SoundPool/MediaPlayer playback, haptics
  data/     Save system, catalog of characters/orbs/relics/achievements
app/src/main/assets/levels.txt   All level data (text format, see below)
```

## Building

You need JDK 17+ and the Android SDK (platform 34, build-tools 34).

```bash
gradle :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To build a minified
release APK instead, run `gradle :app:assembleRelease`. It is signed with the debug key
for now, so swap in your own keystore before publishing.

## Tests

```bash
gradle :app:testDebugUnitTest
```

`LevelValidationTest` checks every level for these conditions:

- the bounds are valid;
- every caster sits on floor;
- the level is not already solved at the start;
- it is solvable;
- every star can be reached;
- each move-limit star is achievable.

The test prints an ASCII report of each level and its solution.

`ScreenshotTest` uses Robolectric native graphics to render every screen and play
Level 1 from start to finish headlessly. It writes PNGs to `docs/screenshots/`.

```bash
gradle :app:testDebugUnitTest -Pscreenshots
```

## Level format (`levels.txt`)

```
level W1_L01 | First Light
tip Drag the light orb to shape the pillar's shadow into a bridge.
light 2.5 1.0            # starting light position (cells)
height 3.2               # light height
bounds 0 0 4 2           # light drag rectangle(s), repeatable
rule moves 4             # star rules: moves N | time S | allstars
map
S#~~~G
endmap
caster 1 0 h=1.6 type=pillar            # pillar | block | wall | obelisk
caster 3 1 h=1 type=block sockets=3,1;4,1;5,1   # a block you can move between sockets
caster 2 2 h=1.4 type=wall w=2 rotate           # a wall you tap to rotate
endlevel
```

Map characters:

| Character | Meaning |
|---|---|
| `#` | floor |
| `~` | shadow zone (walkable only while in shadow) |
| `.` | void |
| `S` | spawn |
| `G` | goal portal |
| `*` | star relic on floor |
| `+` | star relic on a shadow zone |
