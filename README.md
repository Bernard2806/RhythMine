# RhythMine

RhythMine is a **Purpur/Paper 1.21.x** plugin (Java 21) for building a rhythm-based mining minigame.

Current state:

- Arena creation from a **flat WorldEdit/FAWE selection**
- Automatic **WorldGuard region** creation and protection
- **MIDI-driven** block spawns
- Session scoring (score + combo) + persistent **Top 10**
- Difficulty selection GUI (Geyser-friendly)

## Agent Work Log (Required)

Any agent (human or automated) that makes changes to this repository MUST record:

- Agent/tool name (example: `OpenCode`)
- Model identifier (example: `github-copilot/gpt-5.2`)

Where to record it (pick at least one):

- In the PR description (recommended)
- In the commit message body

This keeps changes auditable and reproducible.

## Requirements

- Java **21**
- Purpur (Minecraft **1.21.x**) or Paper-compatible fork
- WorldGuard
- WorldEdit **or** FAWE

## Bedrock Compatibility

This project aims to be compatible with Bedrock players through **Geyser**.

- Any in-game UI added by this plugin should use **vanilla inventory GUIs** (not client mods).
- Keep menu sizes small and simple to minimize Geyser friction.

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

### Files/Folders

- `plugins/RhythMine/config.yml` main configuration
- `plugins/RhythMine/messages.yml` translatable messages
- `plugins/RhythMine/songs/` MIDI files (`.mid`)
- `plugins/RhythMine/scores.yml` persistent tops

## MIDI Songs

Place MIDI files here:

`plugins/RhythMine/songs/<songId>.mid`

Notes:

- Only **PPQ** MIDI is supported (most MIDI files are).
- Every `NOTE_ON` (velocity > 0) becomes a beat event.

Tip: start with simple drum MIDIs (single track) while prototyping.

## Arena Setup (Flat Selection -> WorldGuard Region)

1. Use WorldEdit/FAWE to select a **flat** area (same Y for min/max).
2. Run:

```
/rmadmin create <id> [displayName...]
```

This will:

- Save the arena to `config.yml`
- Create/overwrite a WorldGuard region: `rhythm_<id>`
- Capture a snapshot for resets

Optional:

```
/rmadmin setspawn <id>
```

## Gameplay (MVP)

- Start spawning blocks from a MIDI:

```
/rmadmin start <arenaId> <songId>
```

You will be prompted to choose a **difficulty** (GUI). This changes the spawn speed.

- Join as a player (saves inventory, gives a diamond pickaxe):

```
/rmadmin join <arenaId>
```

- Leaving the WorldGuard region counts as **surrender**.
- Only blocks spawned by the plugin can be broken during a session.

### Difficulty Multipliers

Configured in `config.yml` under `rhythm.difficulties`.

### Spawn Block Palette

Configured in `config.yml` under `rhythm.blocks`.

The engine maps MIDI lanes to the palette deterministically (`lane % paletteSize`).

Stop and reset:

```
/rmadmin stop <arenaId>
```

## Top Scores

```
/rmtop <songId>
```

Scores are stored in `plugins/RhythMine/scores.yml`.

## Commands

Player:

- `/rmarenas` opens the arena selector
- `/rmplay` opens the rhythm play menu
- `/rmtop <songId>` shows Top 10 for a song

Admin:

- `/rmadmin create <id> [displayName...]` create arena from a flat WorldEdit selection
- `/rmadmin setspawn <id>` set arena spawn to your current location
- `/rmadmin start <arenaId> <songId>` open difficulty GUI and start the MIDI spawner
- `/rmadmin stop <arenaId>` stop and reset
- `/rmadmin join <arenaId>` saves inventory, gives a diamond pickaxe, teleports to arena
- `/rmadmin leave` restores inventory (also submits score as surrender)
- `/rmsounds` opens the Sounds management GUI

## Roadmap (Next)

- Proper hit windows (timing accuracy) and miss detection
- Better beat-to-lane mapping and patterns
- Persistent breakable-block tracking (optional)
- Nicer UI (bossbar/actionbar) for score/combo

## Troubleshooting

- "WorldEdit/FAWE is required": install WorldEdit or FAWE and restart.
- "WorldGuard is required": install WorldGuard and restart.
- MIDI not found: ensure the file exists at `plugins/RhythMine/songs/<songId>.mid`
- If Bedrock players have trouble with menus: keep GUIs minimal and avoid rapid menu reopen loops.

## License

Unlicensed for now. Add a LICENSE file when you decide how you want to distribute it.
