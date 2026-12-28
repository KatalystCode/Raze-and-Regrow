package com.katalystcode.razeandregrow;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

/** A broken chest: what is still in it when it comes back, and what falls out. Works on the copy we keep, the real one is already gone. */
final class Contents {
    static Holes.Part sort(ServerLevel level, Holes.Part p) {
        Settings.Contents how = Settings.CONTENTS.get();
        if (p.data == null || how == Settings.Contents.ALL_ITEMS || how == Settings.Contents.GONE_FOR_GOOD) return p;
        try {
            BlockEntity copy = BlockEntity.loadStatic(p.pos, p.state, p.data);
            if (copy == null) return p;
            copy.setLevel(level);
            if (copy instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty() && lost(level, how)) { fall(level, p, c.getItem(i).copy()); c.setItem(i, ItemStack.EMPTY); }
            } else {
                IItemHandler h = copy.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
                if (h == null) return p;
                for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty() && lost(level, how))
                    for (int n = 0; n < 64; n++) { ItemStack s = h.extractItem(i, Integer.MAX_VALUE, false); if (s.isEmpty()) break; fall(level, p, s); }
            }
            return new Holes.Part(p.pos, p.state, copy.saveWithFullMetadata());
        } catch (Exception e) {
            Holes.LOG.warn("The items in {} at {} could not be sorted; it comes back as it was", p.state.getBlock(), p.pos.toShortString(), e);
            return p;
        }
    }

    private static boolean lost(ServerLevel level, Settings.Contents how) { return how == Settings.Contents.EMPTY || level.random.nextInt(100) < Settings.LOST_PERCENT.get(); }

    private static void fall(ServerLevel level, Holes.Part p, ItemStack s) { if (Settings.SPILL.get()) Block.popResource(level, p.pos, s); }

    private Contents() { }
}
