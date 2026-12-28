package com.katalystcode.razeandregrow.mixin;

import com.katalystcode.razeandregrow.Culprit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every change of a block passes through these two: setBlock and destroyBlock. */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "m_6933_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void razeandregrow$set(BlockPos pos, BlockState to, int flags, int depth, CallbackInfoReturnable<Boolean> back) {
        if (!((Object) this instanceof ServerLevel level)) return;
        Boolean b = Culprit.breaks(level, pos, to, null);
        if (b != null) back.setReturnValue(b);
    }

    @Inject(method = "m_7740_(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void razeandregrow$destroy(BlockPos pos, boolean drop, Entity by, int depth, CallbackInfoReturnable<Boolean> back) {
        if (!((Object) this instanceof ServerLevel level)) return;
        BlockState was = level.getBlockState(pos);
        Boolean b = Culprit.breaks(level, pos, Blocks.AIR.defaultBlockState(), by);
        if (b == null) return;
        if (b) level.levelEvent(2001, pos, Block.getId(was));
        back.setReturnValue(b);
    }
}
