package com.katalystcode.razeandregrow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fml.ModList;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.Map;

/** Enhanced Hordes Tweaks grows back what hordes break. A place on its list belongs to it, and we keep our hands off. */
final class HordeTweaks {
    private static Field levels;
    private static boolean off;

    static boolean owns(ServerLevel level, BlockPos pos) {
        if (off) return false;
        try {
            if (levels == null) {
                if (!ModList.get().isLoaded("enhanced_hordes_tweaks")) { off = true; return false; }
                levels = Class.forName("com.enhancedhordes.tweaks.events.BlockRegenerationHandler").getDeclaredField("levelData");
                levels.setAccessible(true);
            }
            Object data = ((Map<?, ?>) levels.get(null)).get(level.dimension());
            if (data != null) for (String name : new String[]{"waitingForClear", "regenQueue", "pausedRegen"}) {
                Field f = data.getClass().getDeclaredField(name);
                f.setAccessible(true);
                if (((Map<?, ?>) f.get(data)).containsKey(pos)) return true;
            }
        } catch (Exception | LinkageError e) {
            off = true;
            LoggerFactory.getLogger("RazeAndRegrow").warn("Enhanced Hordes Tweaks has changed; its list of broken blocks cannot be read any more", e);
        }
        return false;
    }

    private HordeTweaks() { }
}
