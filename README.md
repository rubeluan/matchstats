# Match Stats

A client-side Fabric mod for Minecraft 26.3 that shows a stats screen after a 1v1 PvP fight and keeps a history of your recent matches.

It tracks both you and your opponent, using only what the server already shows your client.

## Features

- **Stats after each match:** hits, combos, crits, damage, healing, shields, blocks, consumables, accuracy and CPS, plus mace, pot and crystal stats.
- **Match history:** the last 10 matches by default, adjustable from 1 to 50.
- **Records:** win rate, win streak, head-to-head and per-gamemode results.
- **Presets:** choose which stats show for each gamemode. The mod picks the preset from the server's queue or kit messages.
- **Filters:** skips bots and team fights by default.

Some stats, such as damage blocked, are estimates.

## Requirements

- Minecraft 26.3
- Java 25 or newer
- Fabric Loader 0.20.0 or newer
- Fabric API
- Mod Menu (optional, adds a settings button)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 26.3.
2. Download the Match Stats jar from the [latest release](https://github.com/rubeluan/matchstats/releases/latest).
3. Put it in your Minecraft `mods` folder along with [Fabric API](https://modrinth.com/mod/fabric-api).

## Default keys

| Key | Action |
| --- | --- |
| `-` (the key right of `0`) | Open the Match Stats menu |
| `Y` | Open match history |
| `U` | Turn tracking on or off |

You can change them in the Match Stats menu or in Minecraft's Controls screen.

## How a match is detected

A match starts when you hit another player. It ends when:

- one of you dies,
- a server kill message names both of you, or
- your opponent disappears or you change worlds (saved as "Ended", which doesn't count as a win or loss).

## Build from source

Windows:

```powershell
.\gradlew.bat build
```

macOS or Linux:

```sh
sh gradlew build
```

The mod is written to `build/libs/`. Gradle downloads Java 25 if it isn't installed.

`libs/modmenu-21.0.3.jar` is Mod Menu, a separate project with its own license. It is only used to compile the settings button and is not bundled into the mod.

## Saved data

Settings, history, records and server icons are stored in `config/matchstats/` in your Minecraft folder.

## License

Match Stats is open source under the [MIT License](LICENSE).
