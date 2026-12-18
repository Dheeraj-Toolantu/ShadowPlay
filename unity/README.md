# Glass Breaker 3D (Unity)

A full 3D Unity version of Glass Breaker: an endless runner where you smash glass, dodge trucks,
jump barricades and slide under gantries, with a 3D animated avatar and five 3D worlds.

| Home | Neon City | Temple | Frozen | Space | Bridge |
|---|---|---|---|---|---|
| ![](preview/home.png) | ![](preview/world_neon_city.png) | ![](preview/world_temple.png) | ![](preview/world_frozen.png) | ![](preview/world_space.png) | ![](preview/world_bridge.png) |

![Runners](preview/runners.png)

*The previews were rendered from the game's own mesh code in a WebGL preview, not captured from Unity,
so lighting in the Editor will differ slightly.*

## What's inside

- **Avatars**: 5 runners (Blaze, Nova, Rex, Vex, Kai) built from code. Each has a hoodie with the
  triangle emblem, a hood, sunglasses with a glowing lens, their own hair style (spiky, long, short,
  mohawk, helmet), glowing cuffs and sneakers.
  They are animated by code: run cycle, jump (every third jump is a front flip), slide, overhand
  throw, hero idle, cheer and crash.
- **Maps**: Neon City (towers with lit windows, neon signs, trees, street lamps, wet-road reflections),
  Ancient Temple (stone road, lanterns, torii gates, step pyramids, jungle), Frozen Zone (ice road,
  snow banks, pine trees, glowing crystals, snowfall), Space Station (metal corridor, neon ribs,
  ringed planet) and Cyber Bridge (suspension towers, cables, holograms, purple skyline).
  Each world has its own sky, sun or planet, 360° skyline, fog and lighting.
- **Gameplay**: swipe to change lane, jump or slide; tap to throw balls at the glass. Glass comes in
  Standard, Reinforced, Crystal, Armoured and Boss types, with cracks that grow as you hit them.
  There are combos and score multipliers, coins, Magnet and Shield power-ups, a first-run tutorial,
  speed that rises with distance, characters to buy with coins and worlds that unlock by distance.
- **Audio**: sound effects and a synthwave music loop, all generated at runtime.
- **No art assets**: everything is made from code, plus the Oswald font (SIL OFL), so the project is
  small and easy to change.

## Open and run

1. Install **Unity Hub** and **Unity 2022.3 LTS** (Unity 6 also works) with **Android Build Support**
   (including the OpenJDK and Android SDK & NDK tools).
2. In Unity Hub choose **Add → Add project from disk** and select `unity/GlassBreaker3D`.
3. When the project opens, it runs **Glass Breaker → Set Up Project** by itself. This creates
   `Assets/Scenes/Main.unity` and sets the package name `com.glassbreaker.game`, portrait mode,
   Android 8.0+ (API 26), IL2CPP ARM64 and App Bundle output.
4. Press **Play**. In the Editor, use the arrow keys or WASD to move, and Space to throw. You can also
   drag with the mouse to swipe and click to throw.

The project uses the **Built-in Render Pipeline**. If you copy the scripts into a URP project, the
custom shaders will show pink, so use this project as it is.

## Build for Google Play

1. **File → Build Settings → Android → Switch Platform**.
2. **Player Settings → Publishing Settings**: create or select your upload keystore.
3. **Build** to get the `.aab`.

The package name is the same as the Android (Kotlin) app's. If you upload this build as an update to
that existing Play listing, you must:

- Raise **Bundle Version Code** above the version already uploaded.
- Sign it with the **same upload key**.

## Code map

| Folder | Contents |
|---|---|
| `Assets/Scripts/Core` | tuning, characters, worlds, save data, synth audio |
| `Assets/Scripts/Art` | mesh builder, avatar and its animation, obstacle and pickup meshes, materials |
| `Assets/Scripts/World` | scenery chunk generator for each world, sky and skyline, chunk streaming |
| `Assets/Scripts/Game` | game states, camera, runner, spawner and collisions, effects, swipe input |
| `Assets/Scripts/UI` | menus and HUD |
| `Assets/Resources/Shaders` | lit vertex-colour, sky, glow and glass shaders |
