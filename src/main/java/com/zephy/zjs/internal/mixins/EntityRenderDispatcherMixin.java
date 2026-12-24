package com.zephy.zjs.internal.mixins;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zephy.zjs.api.triggers.TriggerType;
import com.zephy.zjs.internal.engine.JSLoader;
import com.zephy.zjs.internal.engine.ZEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Unique
    private final Map<EntityRenderState, Object[]> zjs$stateToEntityData = new MapMaker().weakKeys().makeMap();

    @Inject(
        method = "extractEntity",
        at = @At("RETURN")
    )
    private <E extends Entity> void captureEntityData(E entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
        if (!JSLoader.hasTriggers(TriggerType.RENDER_ENTITY)) return;
        zjs$stateToEntityData.put(cir.getReturnValue(), new Object[]{ entity, partialTicks });
    }

    @Inject(
        method = "submit",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"
        ),
        cancellable = true
    )
    private <S extends EntityRenderState> void injectRender(
        S renderState,
        CameraRenderState cameraRenderState,
        double x,
        double y,
        double z,
        PoseStack matrixStack,
        SubmitNodeCollector queue,
        CallbackInfo ci
    ) {
        if (zjs$stateToEntityData.isEmpty()) return;

        Object[] data = zjs$stateToEntityData.remove(renderState);
        if (data == null) return;

        ZEvents.RENDER_ENTITY.invoker().render(matrixStack, (Entity) data[0], (float) data[1], ci);
        if (ci.isCancelled()) matrixStack.popPose();
    }
}
