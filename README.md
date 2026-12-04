# Dog Fight at Night (DGAN)

An arcade flying-car shooter in a rainy neon city, made in libGDX for Windows desktop. You fly an armed hover cab through New Cincinnati in 2049: canyon streets between towers up to 720 m tall, stacked rivers of traffic, skybridges, signs and platforms sticking out into the streets, and rain the whole time. Guns and homing rockets, enemy drones and gunships, and a chase mode where you hunt a runner through the canyons. The controls stay simple: no pitch or roll to manage, the guns auto-aim up and down at whatever is in front of you.

## Modes

| Mode | Goal | Ends when |
|---|---|---|
| Dogfight | Survive waves of gang drones and gunships. Clearing a wave patches 35% hull and reloads rockets. | You're shot down |
| Chase | A courier in a magenta speeder runs a route through the canyons, weaving, changing levels and dropping mines. Shoot him down. | He's down, he gets more than 450 m away for 8 s, or you're shot down |
| Taxi Shift | Where the game started: pick up fares on rooftop pads (cyan beam), drop them off (amber beam) before the tip clock runs out. | 5 minutes, or your hull hits 0 |
| Free Fly | No damage, no goals. Guns still work. | You quit |

## Weapons

| Weapon | How it works |
|---|---|
| Guns | 13 rounds a second from two barrels. If an enemy is within about 11° of your nose and 320 m, the guns aim at it (including up and down) and lead it. Each shot adds heat; at 100% the guns lock for 1.6 s. |
| Rockets | 4 in the pod, one reloads every 2.2 s. If an enemy is within 20° of your nose and 420 m you get a LOCK and the rocket homes in. 70 damage plus splash. Without a lock it flies straight. |

## Enemies

| Enemy | HP | Score | Behaviour |
|---|---|---|---|
| Drone | 30 | 100 | Fast. Alternates between circling you and making strafing runs. Fires short bursts when it's pointed at you and can see you. |
| Gunship | 170 | 300 | Shows up from wave 4. Hangs back about 120 m and above you, fires slow guns and a homing missile every ~5 s. Missiles turn slowly and blow up on buildings, so duck behind a tower. |
| Runner (Chase) | 420 | 1000 + time bonus | Follows a route along the streets, picks heights that clear the skybridges, speeds up when you're close and slows down when you're far. Takes half damage from guns. Drops mines when you sit on his tail. Calls in two escort drones every 28 s. |

Ramming an enemy hurts both of you. Flying within 2.5 m of a building or past traffic at speed counts as a near miss (+10 in Chase and Dogfight).

## Controls

| Key | Action |
|---|---|
| W / Up | Throttle |
| S / Down | Brake / reverse |
| A / D or Left / Right | Turn |
| Space or R | Go up |
| Left Shift, C or F | Go down |
| E or Left Ctrl | Boost |
| J or left mouse | Guns (hold) |
| K, Q or right mouse | Rocket |
| V | Chase / cockpit camera |
| Esc | Pause |
| Enter | Start Dogfight from the title, or go again from results |

## HUD

- Top left: score (or money in Taxi Shift), wave or time, kills.
- Top centre: wave status, or the chase target's distance, height difference, health bar and a red "losing him" bar.
- Top right: hull, boost, gun heat, rocket pips and reload bar.
- Red brackets on enemies; a pink spinning diamond on the one your rocket is locked to.
- Bottom centre: radar, 400 m range, nose up. Red = enemies, pink = runner, amber = enemy missiles, cyan/amber = fare pad.
- "MISSILE" flashes and an alarm beeps when an enemy missile is within 160 m.

## Look and sound

- **Bloom:** bright things (neon, traffic lights, tracers, explosions) bleed light. Settings → Glow effects.
- **Speed blur:** above ~160 km/h each frame keeps a fading copy of the last few, plus streaks at the screen edges. Settings → Speed blur.
- **Camera:** field of view widens with speed and boost, the camera rolls a little into turns, and it shakes on near misses, hits and explosions.
- **Traffic:** about 1,500–2,000 cars in stacked lanes from 30 m to 330 m. East-west lanes are on even levels and north-south on odd levels, so streams never cross each other. They're all drawn in one batch (`LightMesh`), headlights fading to tail lights.
- **Music:** three synthesized lo-fi tracks. Menu: slow boom-bap with electric piano, vinyl crackle and tape wobble. Free Fly and Taxi: lo-fi with a plucked arpeggio. Dogfight and Chase: 104 bpm electro lo-fi with a pumping saw bass and square-wave lead. They crossfade when you switch modes.

## Running it

Clone it: `git clone https://github.com/saedarm/Dog-Fight-at-Night`


- **Windows:** double-click `Play DGAN.bat`. The first run builds the game (needs internet once). It looks for Java in `JAVA_HOME`, then Android Studio's bundled JDK, then `java` on the PATH.
- **Terminal:** `gradlew lwjgl3:run`
- **Jar:** `gradlew lwjgl3:dist` makes `lwjgl3/build/libs/DGAN.jar`, which runs on its own.

Debug flags (work with the .bat, the jar and `lwjgl3:run --args="..."`):

| Flag | What it does |
|---|---|
| `--solo` | Skip the title and start a run |
| `--mode dogfight\|chase\|taxi\|free` | Which mode `--solo` starts (default dogfight) |
| `--autoplay` | The autopilot flies and shoots |
| `--shot file.png 10` | Save a screenshot after 10 seconds and quit |

Java 17 or newer. If the glow effects make it slow on an older laptop, turn off Glow effects and Speed blur in Settings.

## Project layout

```
core/      all game code
lwjgl3/    Launcher.java and the runnable-jar build
assets/    sfx/*.wav  music/*.wav  fonts/DejaVuSans-Bold.ttf
tools/     make_sfx.py
Play DGAN.bat
```

| File | What it does |
|---|---|
| `City.java` | All the rules, no graphics. City and obstacle generation, traffic lanes, flight, collisions, weapons, enemy AI, the chase route, waves, fares, scoring. Ticks at 60 Hz. |
| `Bot.java` | Autopilot. Fills the same input a player does: flies to pads, gets behind enemies, shoots when lined up, fires rockets on lock, climbs over what's in the way, dodges traffic. |
| `Sim.java` | Plays whole runs of every mode with bots, no window, and prints averages. |
| `DogFightAtNight.java` | Screens, camera, HUD, radar, rain, sparks, explosions, passenger and runner lines, sound triggers. |
| `Art.java` | Every model built in code. The whole city is baked into one model. Cab, drone, gunship, runner, rocket, mine, fireball. |
| `LightMesh.java` | Draws thousands of small glowing boxes (traffic, tracers, rocket flames) in a single draw call with a tiny shader that fades them into the fog. |
| `Post.java` | Bloom (bright pass, blur at quarter size, add back) and the speed blur (mixes each new frame over the last one). |
| `Sfx.java` | Sounds with distance falloff and pan, engine and rain loops, three music tracks that crossfade. Runs fine with no audio device. |
| `Save.java` | Settings and best scores, in libGDX Preferences. |
| `tools/make_sfx.py` | Generates every sound and all three music tracks (numpy + scipy). |

## How events reach the screen

`City` never plays sound or draws. When something happens (gun fired, hit, kill, explosion, near miss, missile launch, wave start...) it adds an `Event` with a type, a number and a position to `city.events`. After each tick `DogFightAtNight.handleEvents()` turns each one into sounds, banners, floating score text, sparks, fireballs, a light flash, camera shake and the red hurt flash, then clears the list.

## Tuning

All the numbers are constants at the top of `City.java`:

- City: `N`, `PITCH`, `STREET`, `LANE_LOW`, `LANE_STEP`, `LANE_LEVELS`
- Handling: `ACCEL`, `DRAG`, `SIDE_DRAG`, `TURN_RATE`, `LIFT`, `VDRAG`, `BOOST_MULT`
- Guns: `GUN_RATE`, `GUN_SPEED`, `GUN_DMG`, `GUN_HEAT`, `HEAT_COOL`, `OVERHEAT_LOCK`, `AIM_CONE`, `AIM_RANGE`
- Rockets: `ROCKETS_MAX`, `ROCKET_RELOAD`, `ROCKET_DMG`, `ROCKET_SPLASH`, `ROCKET_TURN`, `LOCK_CONE`, `LOCK_RANGE`
- Enemies: `ENEMY_HP`, `ENEMY_SCORE`, `DRONE_SPEED`, `GUNSHIP_SPEED`, `ENEMY_GUN_DMG`, `ENEMY_ROCKET_DMG`, `ENEMY_ROCKET_TURN`, `MINE_DMG`, `RUNNER_GUN_ARMOR`
- Chase: `CHASE_ESCAPE_DIST`, `CHASE_ESCAPE_TIME`
- Damage: `CRASH_MIN`, `CRASH_DMG`, `TRAFFIC_HIT_BONUS`, `NEAR_MISS_SPEED`, `NEAR_MISS_GAP`
- Fares: `SHIFT_LEN`, `FARE_SPEED`, `FARE_SLACK`, `BASE_FARE`, `PER_METER`, `TIP_MAX`

Wave size is in `updateWaves()`: drones = 1 + wave (max 8), gunships from wave 4.
Bloom strength and threshold are `bloom` and `threshold` in `Post.java`.

## Last balance run

`gradlew core:sim -Pruns=100`, 100 runs per line:

| Mode | Bot | Result |
|---|---|---|
| Dogfight | Good (skill 1.0) | score 11,325, 6.5 waves cleared, 42 kills, survives 100 s |
| Dogfight | Okay (skill 0.5) | score 10,253, 6.1 waves, 38 kills, survives 96 s |
| Chase | Good | caught 52%, escaped 44%, shot down 3%, catches in 72 s on average |
| Chase | Okay | caught 48%, escaped 39%, shot down 11%, catches in 80 s |
| Taxi | Good | $291, 5.7 fares, 4% towed |
| Taxi | Okay | $285, 5.5 fares, 14% towed |
| Taxi | Naive (ignores towers) | $0, towed 99% |

The autopilot never dodges missiles and climbs over buildings instead of flying through gaps, so a human who uses the canyons should last longer in Dogfight and lose the runner less often in Chase.

## Not in this version

- Pitch and roll control (on purpose: guns auto-aim vertically instead)
- Online multiplayer or leaderboards
- Weapon upgrades, unlocks or buying a better cab
- Gamepad support
- Android
