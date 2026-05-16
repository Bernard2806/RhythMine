# RhythMine

RhythMine is a **Purpur/Paper 1.21.x** plugin (Java 21) for building a rhythm-based mining minigame.

Current state: **project base + arena creation from WorldEdit selection + WorldGuard region protection + MIDI-driven block spawns + scoring/top**.

## Requirements

- Java **21**
- Purpur (Minecraft **1.21.x**) or Paper-compatible fork
- WorldGuard
- WorldEdit **or** FAWE

## Build

```bash
mvn -DskipTests package
```

The jar will be created at:

`target/rhythmine-0.1.0-SNAPSHOT.jar`

## Install

1. Drop the jar into your server `plugins/` folder.
2. Ensure **WorldGuard** and **WorldEdit/FAWE** are installed.
3. Start the server once to generate `plugins/RhythMine/config.yml`.

## MIDI Songs

Place MIDI files here:

`plugins/RhythMine/songs/<songId>.mid`

Notes:

- Only **PPQ** MIDI is supported (most MIDI files are).
- Every `NOTE_ON` (velocity > 0) becomes a beat event.

## Arena Setup (Flat Selection -> WorldGuard Region)

1. Use WorldEdit/FAWE to select a **flat** area (same Y for min/max).
2. Run:

```
/arena create <id> [displayName...]
```

This will:

- Save the arena to `config.yml`
- Create/overwrite a WorldGuard region: `rhythm_<id>`
- Capture a snapshot for resets

Optional:

```
/arena setspawn <id>
```

## Gameplay (MVP)

- Start spawning blocks from a MIDI:

```
/arena start <arenaId> <songId>
```

You will be prompted to choose a **difficulty** (GUI). This changes the spawn speed.

- Join as a player (saves inventory, gives a diamond pickaxe):

```
/arena join <arenaId>
```

- Leaving the WorldGuard region counts as **surrender**.
- Only blocks spawned by the plugin can be broken during a session.

Stop and reset:

```
/arena stop <arenaId>
```

## Top Scores

```
/top <songId>
```

Scores are stored in `plugins/RhythMine/scores.yml`.

## Roadmap (Next)

- Proper hit windows (timing accuracy) and miss detection
- Better beat-to-lane mapping and patterns
- Persistent breakable-block tracking (optional)
- Nicer UI (bossbar/actionbar) for score/combo

## License

Unlicensed for now. Add a LICENSE file when you decide how you want to distribute it.
