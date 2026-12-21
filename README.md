# DreadAC

Free, open-source Minecraft anticheat for **Paper, Purpur, Spigot and Bukkit** servers, from **Minecraft 1.8.x to 26.4.1**.

DreadAC checks reach, aim, velocity, movement, world actions, player state and client details. It also checks VPNs and proxies, sends alerts to staff, supports punishments, and has an in-game configuration GUI.

## Features

- **115 checks** in five groups: Combat, Movement, World, Player and Misc.
- **One jar for every version.** The plugin is built for Java 8 and reads newer server methods by reflection. It runs on 1.8.x and on 26.x.
- **Punishments.** Kick or ban at a chosen violation level (VL). Ban durations look like `30d`, `12h`, `5m`, `30s` or `perm`.
- **VPN and proxy detection.** Uses proxycheck.io and ip-api.com. Results are cached per player.
- **Client profile.** Shows the player's Minecraft version, client brand, launcher, ping, IP address and VPN status.
- **In-game config GUI.** Use `/dread gui` to toggle checks, change `min-violations` and edit punishment rules.
- **Flag log.** Every flag is written to `plugins/DreadAC/logs/flags.log`.
- **Client mod support.** Flag alerts can also go to the DreadAC Client Mod (Fabric) through the `dreadac:alerts` plugin channel.

## Supported servers

| Server | Support |
| --- | --- |
| Paper | Full |
| Purpur | Full |
| Spigot | Yes. Some client details fall back to `unknown` or `0` |
| Bukkit | Yes. Same limits as Spigot |
| Folia | No. Folia needs region schedulers |
| Sponge | No. Sponge uses a different plugin API |
| BungeeCord, Velocity, Waterfall | No. These are proxies. Put the plugin on the backend servers instead |

Supported Minecraft versions: **1.8.x to 26.4.1**. Use `/dread version` to check the running server.

## Installation

1. Download `DreadAC-1.0.0.jar` from the latest release.
2. Put the jar in the `plugins` folder of your Paper, Purpur, Spigot or Bukkit server.
3. Start the server. DreadAC creates `plugins/DreadAC/config.yml`.
4. Edit the config, then run `/dread reload`.

## Building

You only need a JDK (version 8 or newer) and `bash`. No Maven or Gradle is needed.

```bash
cd Plugin
bash build.sh
```

The script downloads the Spigot 1.8.8 API and Paper API jars, compiles the sources and creates `Plugin/build/DreadAC-1.0.0.jar`.

## Commands

The main command is `/dread`. Aliases: `/dreadac` and `/ac`.

| Command | What it does | Permission |
| --- | --- | --- |
| `/dread alerts` | Turn live flag alerts on or off | `dreadac.alerts` |
| `/dread profile [player]` | Show a player's client version, launcher, brand, IP, ping and VPN status | `dreadac.profile` |
| `/dread logs [player]` | Show recent flags for a player | `dreadac.logs` |
| `/dread vpn [player]` | Check a player's VPN or proxy status | `dreadac.vpn` |
| `/dread reload` | Reload the configuration | `dreadac.reload` |
| `/dread version [list\|version]` | Show the plugin version and the supported Minecraft versions | `dreadac.version` |
| `/dread gui` | Open the config GUI | `dreadac.gui` |
| `/dread help` | List all commands | `dreadac.help` |

## Permissions

| Permission | Default | What it does |
| --- | --- | --- |
| `dreadac.*` | OP | Gives every DreadAC permission |
| `dreadac.alerts` | OP | Toggle and get flag alerts |
| `dreadac.profile` | OP | View a player's profile |
| `dreadac.logs` | OP | View flag logs |
| `dreadac.vpn` | OP | Check VPN status |
| `dreadac.reload` | OP | Reload the config |
| `dreadac.version` | OP | Show version info |
| `dreadac.gui` | OP | Open the config GUI |
| `dreadac.help` | OP | Use `/dread` |
| `dreadac.bypass` | OP | Players with this permission are never flagged |

## Configuration

DreadAC creates `plugins/DreadAC/config.yml` on first start. Main sections:

- `behavior` — active game modes, attribute limits and flag cooldown.
- `checks` — one section per check with `enabled`, `min-violations`, tuning values and `punishments`.
- `vpn` — VPN check settings and the proxycheck.io API key.
- `alerts` — join alert options.
- `logs` — flag log options.
- `violation-reset-seconds` — time before a violation level resets.

Each check has the same settings:

```yaml
checks:
  reach:
    enabled: true
    max-reach: 3.1
    min-violations: 2
    punishments:
      - violations: 2
        action: kick
        duration: ""
        reason: "Unfair reach"
```

## Checks

DreadAC has 115 checks. The main checks are enabled by default: **Reach**, **Aimbot**, **Velocity** and **VPN**. Every other check is listed in `config.yml` and can be turned on.

- **Combat** — Killaura, Reach, Aimbot, Triggerbot, Velocity, AutoClicker, Criticals, Hitbox, NoSwing, AimAssist, AimSnap, AutoCrystal, AutoTotem and more.
- **Movement** — Fly, Speed, Strafe, Step, Timer, NoFall, Jesus, Phase, Blink, ElytraFly, Spider, HighJump, FastPlace and more.
- **World** — Dupe, Scaffold, Tower, Xray, Nuker, FastBreak, BlockReach, GodMode, PingSpoof and more.
- **Player** — Regen, Absorption, HealthSpoof, ItemSpoof, BadPackets, PacketRate, Teleport and more.
- **Misc** — VPN, Proxy, BadClient, ClientBrand, LauncherCheck, Bot, AltAccount, ChatFlood and more.

Check the GUI (`/dread gui`) for the full list.

## License

GPL-3.0-or-later.
