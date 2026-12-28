<img src="logo.png" width="160" alt="Raze & Regrow logo">

# Raze & Regrow

Let mobs be destructive again. Whatever they break or blow up grows back on its own after a while, block by block, just as it was.

For **Minecraft 1.20.1** with **Forge 47** or newer.

## What it does

- **Everything comes back as it was:** direction, door halves, torches on the wall, the text on a sign.
- **You choose whose damage regrows.** Every mob has its own switch. Endermen keep what they take, unless you say otherwise.
- **Made for modpacks.** Modded mobs are noticed the first time they break something and added to the list by themselves.
- **Nothing for free:** blocks that regrow don't drop items. What you build in the hole stays.
- **Your look:** from the bottom up, from the rim inwards, at random or all at once, with a soft glow, sparks or nothing.
- **Chests are safe.** Or let mobs break them, and choose how they come back: full, empty, or with some of the items missing.
- **Nature heals by itself:** stone comes back as stone and planks as planks, but where a grass block was, dirt comes back and slowly turns green again from the edges. Want every blade of grass and flower back in its place instead? There are settings for grass, tall grass, flowers and grass blocks.

## Settings

| File | What's in it |
|---|---|
| `config/razeandregrow-common.toml` | what regrows, what mobs can break, how long it takes and how it looks |
| `config/razeandregrow-mobs.toml` | one switch for each mob; edits count within a few seconds |

- `/gamerule regrowMobDamage false` switches it off. New damage then stays, what is already waiting still comes back.
- `/razeandregrow status` and `/razeandregrow now` (operators): what is waiting, and everything back at once.

## Tested with

Minecraft's own creepers, ghasts, withers, ravagers, zombies, endermen and the ender dragon; Skarrier Mobs, Saint's Dragons, Enhanced Hordes with Enhanced Hordes Tweaks. Most other mods should work too, they just haven't been tested. If a mob's damage doesn't come back, please [report it](../../issues).

## Good to know

- TNT lit by players or redstone doesn't regrow by default. There is a setting for each.
- Plants that were blown up drop as usual and don't regrow by default. Plain Minecraft only spreads grass blocks, so flowers need replanting or bone meal.
- Blocks burnt by spreading fire don't come back.
- The gamerule `mobGriefing` and other mods that forbid damage go first. Where nothing breaks, nothing regrows.

## For other mods

Nothing is needed for ordinary mobs. `RazeApi` can break blocks that grow back, and keep the holes around a place open during a raid or boss fight. Block tags: `razeandregrow:never_broken`, `razeandregrow:never_regrows`.

## Building

`./gradlew build` with Java 17; the mod ends up in `build/libs`. The mixins use the names of the finished game, so try it in a normal Forge instance, not with `runClient`.

## License

[Mozilla Public License 2.0](LICENSE). By KatalystCode, made with Claude (Anthropic's AI). The logo is AI-generated.
