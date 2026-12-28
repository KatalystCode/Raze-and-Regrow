package com.katalystcode.razeandregrow.mixin;

import com.katalystcode.razeandregrow.Culprit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** popResource: the one place where blocks drop items. */
@Mixin(Block.class)
public abstract class BlockMixin {
    @Inject(method = "m_49840_(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void razeandregrow$drop(Level level, BlockPos pos, ItemStack what, CallbackInfo i) {
        if (level instanceof ServerLevel s && Culprit.swallowsDrop(s, pos)) i.cancel();
    }
}
