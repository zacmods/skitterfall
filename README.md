# Skycrawler

A Fabric, NeoForge and Forge mod that builds a giant arcade shooter in the Minecraft world. A long creature hangs in the sky, drops onto a wall-sized board, and crawls down it row by row. You stand well back and shoot it before it lands.

This branch is for Minecraft Java Edition 26.2. For the other versions, see [Minecraft versions](#minecraft-versions).

## Building

You need JDK 25.

```
./gradlew test                             # the game-rule unit tests
./gradlew :skycrawler-fabric:runClient     # start Minecraft with the Fabric mod
./gradlew :skycrawler-neoforge:runClient   # ... with the NeoForge mod
./gradlew :skycrawler-forge:runClient      # ... with the Forge mod
./gradlew build                            # build all three jars
```

| Loader | Jar | Also needs |
| --- | --- | --- |
| Fabric | `skycrawler-fabric/build/libs/skycrawler-1.0.0+26.2.jar` | Fabric API |
| NeoForge | `skycrawler-neoforge/build/libs/skycrawler-neoforge-1.0.0+26.2.jar` | |
| Forge | `skycrawler-forge/build/libs/skycrawler-forge-1.0.0+26.2.jar` | |

Every push to `main` or a `26.*` branch builds all three on GitHub, runs the unit tests, and plays a real game on a dedicated server for each loader, twice (the second time after a restart). Results go to the `builds` branch, or `builds-<branch>` for the others.

## Minecraft versions

Each jar works with one Minecraft version and its hotfixes. The end of its name says which.

| Minecraft | Branch | NeoForge | Forge |
| --- | --- | --- | --- |
| 26.4 | `main` | 26.4.1.4-beta or newer (Minecraft 26.4.1) | 67.0.8 or newer |
| 26.3 | `26.3` | 26.3.0.119 or newer | 66.1.13 or newer |
| 26.2 | `26.2` | 26.2.0.95 or newer | 65.1.10 or newer |
| 26.1 (26.1 to 26.1.2) | `26.1` | 26.1.2.130 or newer (Minecraft 26.1.2) | 64.1.8 or newer (Minecraft 26.1.2) |

The game is the same in all of them. Make changes on `main` first, then merge `main` into `26.3`, `26.3` into `26.2`, and `26.2` into `26.1`.

## Playing

1. Get a **Skycrawler Base** and a **Skycrawler Remote** from the Tools & Utilities creative tab, or craft them:

   ```
   Base                              Remote
   iron   glass      iron            .       arrow       .
   redst. dispenser  redst.          button  iron ingot  button
   smooth stone x3                   .       iron ingot  .
   ```

2. Place the base facing a clear space **26 wide and 29 tall**. Right-click it with the Remote to link them.
3. Right-click again for the setup menu, choose, and press **Start**.
4. Walk about **25 blocks back**, then left-click. After 3-2-1 it begins.

| Control | Default |
| --- | --- |
| Steer | Look left and right: the ship slides under your crosshair |
| Fire | Hold left click (or Up arrow) |
| Pause / carry on | Backspace |
| Stop a paused game | Sneak + Backspace |

Looking up and down doesn't move the ship, so you can watch the sky. If you'd rather look around freely, set **Steer** to **Arrow keys** in the setup menu.

Sneak + right-click the base stops the game; again puts the board away.

## Rules

- The creature crawls sideways. At a wall or an obstacle it turns round and comes down a row.
- A segment you hit becomes an obstacle, and cuts the creature in two. Each part gets its own head.
- An obstacle breaks after 3 hits and changes material as it wears. The creature crushes any it comes down on.
- Only 2 shots can be in the air at once, so a miss costs you time.
- From wave 2, blocks drop straight down from the sky, more often each wave, leaving obstacles behind them. One hit destroys one, and about a third come down right over your ship. If one lands on you, you lose a life.
- Every 25 to 40 seconds a golden moth flies across, just above the board. It does no harm and is worth a lot. Aim about 5 columns ahead of it.
- If a head reaches the bottom row you lose one of 3 lives, and the wave starts again.
- Clear every segment to win the wave. The next creature is longer, there are more obstacles, and every second wave is faster.

| | Points |
| --- | --- |
| Head | 50 |
| Golden moth | 200 + 50 x wave |
| Falling block | 75 |
| Body segment | 10 |
| Breaking an obstacle | 1 |
| Clearing wave *n* | 100 x *n* |

Each base keeps its own top-5 high scores.

## Rewards

When a game ends, the player whose click started it gets experience and emeralds for their score, if they're within 64 blocks. Harder settings pay more for the same score, because Easy games last longer and score higher.

| | Score that counts | Experience | Emeralds |
| --- | --- | --- | --- |
| Easy | 75% | 1 per 50 points | 1 per 3,000 points |
| Normal | 100% | same | same |
| Hard | 150% | same | same |

To change them, edit `skycrawler-core/.../Rewards.java`.

## Tuning

- **How it plays:** speeds, shots, lives, points, falling blocks, the golden moth and board size are in `skycrawler-core/.../GameRules.java`. The Easy, Normal and Hard presets are in `Difficulty.java`.
- **How it looks:** each theme is one entry in `skycrawler-fabric/.../game/BlockTheme.java`.
- **How smoothly things glide:** the `*_GLIDE` numbers at the top of `BoardVisuals.java`. Higher is smoother, but what you see trails further behind where things really are.

If you change the board width, also check `REACH` in `BoardOwnership.java`.

## Commands

For operators. Each acts on the nearest base within 64 blocks.

`/skycrawler start [easy|normal|hard]`, `stop`, `pause`, `resume`, `status`, `fire`

## Layout

| Module | What it is |
| --- | --- |
| `skycrawler-core` | The whole game with no Minecraft code: `SkycrawlerGame` (the game), `Creature`, `Field` (obstacles), `Aim` (look-to-steer), rules and high scores |
| `skycrawler-fabric` | The mod: `GameBaseBlockEntity` runs the game and places the obstacle blocks, `BoardVisuals` draws everything that moves, `RemoteControl` and `RemoteKeys` handle the Remote. All of it except the two `SkycrawlerFabric...` entrypoints is shared with NeoForge and Forge |
| `skycrawler-neoforge` | NeoForge's two entrypoints and its mod description; compiles the shared files from `skycrawler-fabric` |
| `skycrawler-forge` | The same for Forge |

`Platform` and `ClientPlatform` are the few things the shared code asks of a loader, such as sending a packet. Each entrypoint fills them in.
