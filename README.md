# Paplu Fighter

An offline stickman fighting game for Android, written in Kotlin. No backend, no game
engine, no third-party runtime libraries. Progress is saved on the device.

## Run it

- **Android Studio:** open this folder, then press Run.
- **Command line:** use JDK 17 (`JAVA_HOME`), then

      ./gradlew installDebug          # install on a connected phone or emulator
      ./gradlew testDebugUnitTest     # game logic and level balance tests
      ./gradlew bundleRelease         # Play Store bundle (needs your own signing key)

Requires Android 8.0 (API 26) or newer. Landscape only.

## Controls

Move with the arrows, jump with ▲. PUNCH three times for a combo, KICK for reach,
hold BLOCK to defend, BLAST when the blue energy bar is half full.

Keyboard: A/D or arrows move, W jump, S block, J punch, K kick, L blast.

## Levels

| World | Levels | Boss |
|---|---|---|
| Dojo | 1–4 | Big Bruno (armor, ground slam) |
| Rooftops | 5–8 | Master Bo (staff, slam) |
| Bamboo Forest | 9–12 | The Phantom (teleport) |
| Volcano | 13–16 | Inferno (armor, blasts, slam) |
| Shadow Temple | 17–20 | Shadow King (everything) |

All levels are open from the start. Stars depend on the health you have left.
Winning level 20 shows the champion screen and then restarts from the splash screen.

## Where to change things

| File | What it holds |
|---|---|
| `game/Levels.kt` | The 20 enemies and the difficulty curve |
| `game/Fighter.kt` | Attack damage, speed and reach |
| `game/Match.kt` | Fight rules, hits, physics |
| `game/Ai.kt` | Enemy behaviour |
| `ui/StickmanRenderer.kt` | Stickman poses and weapons |
| `ui/Backgrounds.kt` | World scenery and weather timing |
| `ui/Outfits.kt` | Clothes for Paplu and each enemy |
| `ui/Poses.kt` | Body poses and the menu routines |
| `ui/GameView.kt` | Menus, HUD and touch controls |

Paths are under `app/src/main/java/com/paplu/fighter/`.
