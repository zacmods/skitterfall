# Skitterfall

A Fabric mod that builds a giant arcade shooter in the Minecraft world. A long creature hangs in the sky, drops onto a wall-sized board, and crawls down it row by row. You stand well back and shoot it before it lands.

This is an early version (0.4.0). "Skitterfall" is a working title.

Target: Minecraft Java Edition 26.4, Fabric Loader 0.20.1, Fabric API 0.169.2+26.4, JDK 25. The build setup is the same as Blockfall's.

## Building

```
./gradlew test                            # the game-rule unit tests
./gradlew :skitterfall-fabric:runClient   # start Minecraft with the mod
./gradlew build                           # build the mod jar
```

The jar ends up in `skitterfall-fabric/build/libs/skitterfall-0.4.0+26.4.jar`. To play outside the dev environment, put it in your `mods` folder along with Fabric API for 26.4.

Every push to `main` on GitHub builds the jar, runs the unit tests, and plays a real game on a dedicated server, twice (the second time after a restart). Results go to the `builds` branch.

## Playing

1. Get a **Skitterfall Base** and a **Skitterfall Remote** from the Tools & Utilities creative tab, or craft them:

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

To change them, edit `skitterfall-core/.../Rewards.java`.

## Tuning

- **How it plays:** speeds, shots, lives, points, falling blocks, the golden moth and board size are in `skitterfall-core/.../GameRules.java`. The Easy, Normal and Hard presets are in `Difficulty.java`.
- **How it looks:** each theme is one entry in `skitterfall-fabric/.../game/BlockTheme.java`.
- **How smoothly things glide:** the `*_GLIDE` numbers at the top of `BoardVisuals.java`. Higher is smoother, but what you see trails further behind where things really are.

If you change the board width, also check `REACH` in `BoardOwnership.java`.

## Commands

For operators. Each acts on the nearest base within 64 blocks.

`/skitterfall start [easy|normal|hard]`, `stop`, `pause`, `resume`, `status`, `fire`

## Check in the game

These need a person looking at the screen:

1. **Steering:** does the ship keep up with your crosshair, and does it feel good?
2. **Aim:** do shots hit where the creature appears to be? If it seems to lag, lower `CREATURE_GLIDE`.
3. **Distance:** from 25 blocks back, can you see the top of the board and the ship together?
4. **Sound:** can you hear hits from there, and is the fire sound annoying?
5. **Alongside Blockfall:** with both mods installed, do both Remotes' arrow keys still work?

## Layout

| Module | What it is |
| --- | --- |
| `skitterfall-core` | The whole game with no Minecraft code: `SkitterGame` (the game), `Creature`, `Field` (obstacles), `Aim` (look-to-steer), rules and high scores |
| `skitterfall-fabric` | The mod: `GameBaseBlockEntity` runs the game and places the obstacle blocks, `BoardVisuals` draws everything that moves, `RemoteControl` and `RemoteKeys` handle the Remote |
