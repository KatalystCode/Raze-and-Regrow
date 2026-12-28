package com.katalystcode.razeandregrow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

final class Rules {
    enum Verdict { REGROWS, STAYS_WHOLE, NOT_OURS }

    static final TagKey<Block> NEVER_BROKEN = tag("never_broken"), NEVER_REGROWS = tag("never_regrows");

    private static TagKey<Block> tag(String s) { return TagKey.create(Registries.BLOCK, new ResourceLocation("razeandregrow", s)); }

    static Verdict judge(ServerLevel level, BlockPos pos, BlockState s) {
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
        if (s.is(NEVER_BROKEN) || Settings.matches(Settings.NEVER_BROKEN.get(), id)) return Verdict.STAYS_WHOLE;
        if (s.isAir() || s.getBlock() instanceof LiquidBlock || s.getBlock() instanceof BaseFireBlock || s.is(NEVER_REGROWS) || Settings.matches(Settings.NEVER_REGROWS.get(), id) || stayAway(s, id) || HordeTweaks.owns(level, pos)) return Verdict.NOT_OURS;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null && !s.hasBlockEntity()) return Verdict.REGROWS;
        boolean contents = be == null || be instanceof Container || be.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent() || be.getCapability(ForgeCapabilities.FLUID_HANDLER).isPresent()
                || be.getCapability(ForgeCapabilities.ENERGY).isPresent() || !Settings.matches(Settings.WITH_DATA.get(), id);
        if (!contents) return Verdict.REGROWS;
        if (!Settings.BREAK_CONTAINERS.get() || id.startsWith("minecolonies:blockhut")) return Verdict.STAYS_WHOLE; // a colony loses its building with the hut block
        return Settings.CONTENTS.get() == Settings.Contents.GONE_FOR_GOOD ? Verdict.NOT_OURS : Verdict.REGROWS;
    }

    /** Plants that are left to nature. */
    private static boolean stayAway(BlockState s, String id) {
        Block b = s.getBlock();
        if (s.is(BlockTags.SMALL_FLOWERS) || s.is(BlockTags.TALL_FLOWERS) || b instanceof FlowerBlock || b instanceof TallFlowerBlock || b instanceof PinkPetalsBlock || id.contains("wildflower")) return !Settings.FLOWERS.get();
        if (b instanceof TallGrassBlock) return !Settings.GRASS.get();
        if (b instanceof DoublePlantBlock) return !Settings.TALL_GRASS.get() && s.canBeReplaced();
        return false;
    }

    /** How a broken block comes back. */
    static BlockState asItReturns(BlockState s) {
        return s.getBlock() instanceof SpreadingSnowyDirtBlock && !Settings.GRASS_BLOCKS.get() ? Blocks.DIRT.defaultBlockState() : s;
    }

    /** Nothing here that a returning block would have to push aside: air, fire, water that ran in, grass, a bit of snow. */
    static boolean empty(BlockState s) { return s.isAir() || s.getBlock() instanceof BaseFireBlock || s.canBeReplaced(); }

    private Rules() { }
}
