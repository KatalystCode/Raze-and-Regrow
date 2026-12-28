package com.katalystcode.razeandregrow.mixin;

import com.katalystcode.razeandregrow.Culprit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whose turn it is. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "m_8647_(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), remap = false)
    private void razeandregrow$begin(Entity e, CallbackInfo i) { Culprit.begin(e); }

    @Inject(method = "m_8647_(Lnet/minecraft/world/entity/Entity;)V", at = @At("RETURN"), remap = false)
    private void razeandregrow$end(Entity e, CallbackInfo i) { Culprit.end(); }

    @Inject(method = "m_8662_(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), remap = false)
    private void razeandregrow$beginRider(Entity on, Entity e, CallbackInfo i) { Culprit.begin(e); }

    @Inject(method = "m_8662_(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V", at = @At("RETURN"), remap = false)
    private void razeandregrow$endRider(Entity on, Entity e, CallbackInfo i) { Culprit.end(); }
}
