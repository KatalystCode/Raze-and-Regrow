package com.katalystcode.razeandregrow;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.*;

import java.util.List;

/** config/razeandregrow-common.toml. Which mobs count is in config/razeandregrow-mobs.toml, see MobList. */
public final class Settings {
    public enum Order { BOTTOM_UP, TOP_DOWN, OUTSIDE_IN, INSIDE_OUT, RANDOM, ALL_AT_ONCE }
    public enum Effect { NONE, GLOW, SPARKLE, GREEN, SOUL, DUST }
    public enum Contents { ALL_ITEMS, SOME_ITEMS_MISSING, EMPTY, GONE_FOR_GOOD }
    public enum NewMobs { AUTO, MONSTERS, ALL, NONE }

    public static final ForgeConfigSpec SPEC;
    public static final BooleanValue TNT_PLAYER, TNT_OTHER, OTHER_BLASTS, MOB_BLASTS, DROPS, PICTURES, COSTS, GRASS, TALL_GRASS, FLOWERS, GRASS_BLOCKS, BREAK_CONTAINERS, SPILL;
    public static final EnumValue<NewMobs> NEW_MOBS;
    public static final EnumValue<Contents> CONTENTS;
    public static final EnumValue<Order> ORDER;
    public static final EnumValue<Effect> EFFECT;
    public static final IntValue DELAY, PACE, LONGEST, WAIT_MOST, PRICE, LOST_PERCENT;
    public static final DoubleValue VOLUME;
    public static final ConfigValue<List<? extends String>> NEVER_BROKEN, NEVER_REGROWS, WITH_DATA;

    static {
        Builder b = new Builder();
        b.comment("Everything can also be switched off in the game: /gamerule regrowMobDamage false").push("what_regrows");
        NEW_MOBS = b.comment("Mobs that are not in razeandregrow-mobs.toml yet are added to it the first time they break a block.", "AUTO = switched on for hostile mobs, and for all others once they break something solid. Animals eating plants and villagers at work don't count as damage.", "MONSTERS = on for hostile mobs, off for the rest. ALL = on for every mob. NONE = off, you choose.").defineEnum("newMobs", NewMobs.AUTO);
        MOB_BLASTS = b.comment("A new mob that blows something up is switched on, hostile or not.").define("newMobsThatExplode", true);
        TNT_PLAYER = b.comment("TNT lit by a player.").define("tntLitByPlayers", false);
        TNT_OTHER = b.comment("TNT lit by redstone, a dispenser, fire or lava. TNT set off by a mob follows that mob's switch.").define("tntLitByAnythingElse", false);
        OTHER_BLASTS = b.comment("All other explosions without a mob behind them: beds in the Nether, end crystals, machines.").define("otherExplosions", false);
        NEVER_REGROWS = b.comment("Blocks that stay broken, on top of the block tag razeandregrow:never_regrows. * stands for anything, e.g. \"somemod:*\" or \"*:*_ore\".").defineList("neverRegrows", List.of(), o -> o instanceof String);
        b.comment("Let nature heal: with all of these false, grass blocks come back as dirt, which turns green again from the edges, and small plants stay away.", "All other blocks come back as themselves, whatever is set here.", "Plain Minecraft doesn't bring back plants by itself; replant them or use bone meal. What was broken drops as usual.", "Set them to true and everything comes back exactly as it was.").push("plants");
        GRASS = b.comment("Short grass and ferns come back.").define("grass", false);
        TALL_GRASS = b.comment("Tall grass and large ferns come back.").define("tallGrass", false);
        FLOWERS = b.comment("Flowers, small and tall, wildflowers and petals come back.").define("flowers", false);
        GRASS_BLOCKS = b.comment("Grass blocks come back as grass blocks. false = dirt comes back in their place.").define("grassBlocks", false);
        b.pop();
        b.pop().push("what_breaks");
        DROPS = b.comment("true = broken blocks drop their items AND grow back. Careful: that makes blocks out of nothing.").define("dropItems", false);
        b.comment("Chests, barrels, furnaces, machines and everything else with something inside.").push("containers");
        BREAK_CONTAINERS = b.comment("false = mobs from the list can't break them, they stay whole. true = they break like any other block.").define("mobsBreakContainers", false);
        CONTENTS = b.comment("If they do break, how they come back:", "ALL_ITEMS = exactly as they were. SOME_ITEMS_MISSING = each stack may be lost, by chance. EMPTY = without any items.", "GONE_FOR_GOOD = not at all, as in plain Minecraft.").defineEnum("comeBackWith", Contents.ALL_ITEMS);
        LOST_PERCENT = b.comment("For SOME_ITEMS_MISSING: the chance for each stack to be lost, in percent.").defineInRange("lostPercent", 50, 0, 100);
        SPILL = b.comment("Where the missing items go. true = they fall out when the container breaks, and you can pick them up. false = they are destroyed.").define("lostItemsFallOut", true);
        b.pop();
        PICTURES = b.comment("Blocks with a painting, item frame or lead on them stay whole. false = the picture drops as in plain Minecraft.").define("protectPictures", true);
        NEVER_BROKEN = b.comment("Blocks that mobs from the list can't break at all, on top of the block tag razeandregrow:never_broken. * stands for anything.").defineList("neverBroken", List.of(), o -> o instanceof String);
        WITH_DATA = b.comment("Blocks that carry extra data without being a container. They come back with it (the text on a sign, the pattern of a banner).", "Other blocks with extra data are treated as containers.")
                .defineList("remembersData", List.of("*:*sign", "*:*banner", "*:*_head", "*:*_skull", "*:*_bed", "minecraft:bell", "minecraft:decorated_pot", "minecraft:enchanting_table", "minecraft:conduit", "minecraft:daylight_detector", "minecraft:comparator", "minecraft:sculk_*", "domum_ornamentum:*"), o -> o instanceof String);
        b.pop().push("how_it_regrows");
        DELAY = b.comment("Seconds without new damage nearby before the first block returns.").defineInRange("delaySeconds", 60, 0, 604800);
        WAIT_MOST = b.comment("New damage nearby starts the wait again, but never for longer than this many seconds.").defineInRange("longestWaitSeconds", 600, 0, 604800);
        PACE = b.comment("Ticks between one block and the next (20 = a second).").defineInRange("ticksBetweenBlocks", 10, 1, 72000);
        LONGEST = b.comment("Big holes fill faster, so that they take about this many seconds at most.").defineInRange("longestSeconds", 120, 1, 604800);
        ORDER = b.comment("BOTTOM_UP, TOP_DOWN, OUTSIDE_IN (from the rim to the middle), INSIDE_OUT, RANDOM or ALL_AT_ONCE.", "Torches, doors, sand and the like always wait for what they stand or hang on.").defineEnum("order", Order.BOTTOM_UP);
        EFFECT = b.comment("What is seen where a block returns: NONE, GLOW, SPARKLE (white sparks), GREEN (green stars), SOUL (small souls) or DUST (dust of the block).").defineEnum("effect", Effect.GLOW);
        VOLUME = b.comment("Loudness of the sound when a block returns. 0 = silent.").defineInRange("volume", 0.35, 0, 1);
        b.pop().push("costs");
        COSTS = b.comment("Only with the mod Homestead Market: true = regrowing costs money, taken once for each damaged place from whoever was nearest.", "Whoever can't pay all of it pays what is there, and everything still comes back.").define("repairCosts", false);
        PRICE = b.comment("Price for each block, in copper coins.").defineInRange("copperForEachBlock", 1, 0, 1000000);
        b.pop();
        SPEC = b.build();
    }

    static boolean matches(List<? extends String> patterns, String id) {
        for (String p : patterns) if (glob(p, id)) return true;
        return false;
    }

    /** Plain wildcard match, * = anything. */
    static boolean glob(String p, String s) {
        int i = 0, j = 0, star = -1, mark = 0;
        while (j < s.length()) {
            if (i < p.length() && p.charAt(i) == '*') { star = i++; mark = j; }
            else if (i < p.length() && p.charAt(i) == s.charAt(j)) { i++; j++; }
            else if (star >= 0) { i = star + 1; j = ++mark; }
            else return false;
        }
        while (i < p.length() && p.charAt(i) == '*') i++;
        return i == p.length();
    }

    private Settings() { }
}
