package com.katalystcode.razeandregrow;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** config/razeandregrow-mobs.toml: one line for each mob, true = what it breaks grows back. New mobs add themselves. */
final class MobList {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("razeandregrow-mobs.toml");
    private static final String HEAD = """
            # Raze & Regrow: whose damage grows back.
            # true  = what this mob breaks or blows up grows back.
            # false = left alone, as in plain Minecraft. For mobs whose digging is no damage: sheep eating grass, villagers bringing in the harvest.
            # Any other mob adds itself here the first time it breaks something. Changes count within a few seconds, no restart needed.

            """;
    private static final Map<String, Boolean> MOBS = new TreeMap<>();
    private static long read = -1;

    private static void presets() {
        for (String s : new String[]{"creeper", "ghast", "wither", "ender_dragon", "ravager", "zombie", "zombie_villager", "husk", "vindicator"}) MOBS.putIfAbsent("minecraft:" + s, true);
        for (String s : new String[]{"enderman", "silverfish", "sheep", "villager", "rabbit", "fox"}) MOBS.putIfAbsent("minecraft:" + s, false);
        for (String s : new String[]{"minecolonies:citizen", "minecolonies:visitor"}) if (BuiltInRegistries.ENTITY_TYPE.containsKey(new ResourceLocation(s))) MOBS.putIfAbsent(s, false); // miners and builders
    }

    /** Reads the file if it is new or somebody has edited it. */
    static synchronized void refresh() {
        try {
            if (!Files.exists(FILE)) { MOBS.clear(); presets(); write(); return; }
            long t = Files.getLastModifiedTime(FILE).toMillis();
            if (t == read) return;
            Map<String, Boolean> now = new TreeMap<>();
            for (String l : Files.readAllLines(FILE)) {
                int cut = l.indexOf('#'); if (cut >= 0) l = l.substring(0, cut);
                int eq = l.indexOf('='); if (eq < 0) continue;
                String id = l.substring(0, eq).trim().replace("\"", "").replace("'", ""), v = l.substring(eq + 1).trim().toLowerCase(Locale.ROOT);
                if (id.isEmpty() || !v.equals("true") && !v.equals("false")) { Holes.LOG.warn("razeandregrow-mobs.toml: can't read \"{}\"", l.trim()); continue; }
                now.put(id.contains(":") ? id : "minecraft:" + id, v.equals("true"));
            }
            MOBS.clear(); MOBS.putAll(now);
            read = t;
        } catch (IOException e) { Holes.LOG.warn("razeandregrow-mobs.toml could not be read", e); if (MOBS.isEmpty()) presets(); }
    }

    private static void write() {
        StringBuilder s = new StringBuilder(HEAD);
        MOBS.forEach((id, on) -> s.append('"').append(id).append("\" = ").append(on).append('\n'));
        try { Files.writeString(FILE, s.toString()); read = Files.getLastModifiedTime(FILE).toMillis(); }
        catch (IOException e) { Holes.LOG.warn("razeandregrow-mobs.toml could not be written", e); }
    }

    static synchronized boolean regrows(Entity mob, boolean blast, BlockState broken) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        Boolean on = MOBS.get(id);
        if (on != null) return on;
        refresh(); // somebody may have typed it in a moment ago
        on = MOBS.get(id);
        if (on != null) return on;
        boolean monster = mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER;
        Settings.NewMobs rule = Settings.NEW_MOBS.get();
        boolean solid = broken != null && broken.blocksMotion() && !(broken.getBlock() instanceof LeavesBlock) && !(broken.getBlock() instanceof IPlantable);
        if (rule == Settings.NewMobs.AUTO && !monster && !blast && !(mob instanceof Npc) && !solid) return false; // it is only eating: nothing decided yet
        on = blast && Settings.MOB_BLASTS.get() || switch (rule) { case ALL -> true; case NONE -> false; case MONSTERS -> monster; case AUTO -> monster || !(mob instanceof Npc); };
        MOBS.put(id, on);
        write();
        Holes.LOG.info("{} has broken its first block and is now in razeandregrow-mobs.toml: {}", id, on ? "grows back" : "left alone");
        return on;
    }

    private MobList() { }
}
