package com.katalystcode.razeandregrow;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.util.UUID;

/** Repairs that cost something: only if switched on, and only with Homestead Market. */
final class Money {
    /** Once for each damaged place, when its blocks begin to return. Never into debt, and never a reason for a hole to stay. */
    static void charge(ServerLevel level, Holes.Wound r, int blocks) {
        if (r.paid) return;
        r.paid = true;
        Holes.of(level).soon();
        long price = (long) blocks * Settings.PRICE.get();
        if (!Settings.COSTS.get() || price <= 0 || r.payer == null || !ModList.get().isLoaded("homesteadmarket")) return;
        try {
            Class<?> bank = Class.forName("com.dragonpack.market.Bank");
            MinecraftServer s = level.getServer();
            long sum = Math.min(price, (long) bank.getMethod("balance", MinecraftServer.class, UUID.class).invoke(null, s, r.payer));
            if (sum > 0) bank.getMethod("spend", MinecraftServer.class, UUID.class, long.class, String.class, ItemStack.class).invoke(null, s, r.payer, sum, "razeandregrow.repairs", ItemStack.EMPTY);
        } catch (ReflectiveOperationException | LinkageError e) { Holes.LOG.warn("Homestead Market has changed; repairs are free", e); }
    }

    private Money() { }
}
