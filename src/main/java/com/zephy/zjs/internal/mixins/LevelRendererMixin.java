package com.zephy.zjs.internal.mixins;

import com.zephy.zjs.internal.listeners.WorldListener;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.state.level.CameraRenderState;

//#if MC<26.3
//$$import com.mojang.blaze3d.buffers.GpuBufferSlice;
//#else
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.state.level.LevelRenderState;
//#endif

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    //#if MC>=26.3
    @Shadow
    @Final
    private LevelRenderState levelRenderState;
    //#endif

    @ModifyExpressionValue(
        method = "submitFeatures",
        at = @At(
            value = "NEW",
            target = "()Lcom/mojang/blaze3d/vertex/PoseStack;"
        )
    )
    private PoseStack onMatrixStack(PoseStack original) {
        WorldListener.INSTANCE.setMatrixStack(original);
        return original;
    }

    @Inject(
        method = "render",
        at = @At("HEAD")
    )
    private void beforeRender(
        GraphicsResourceAllocator allocator,
        //#if MC<26.3
        //$$DeltaTracker tickCounter,
        //#endif
        boolean renderBlockOutline,
        CameraRenderState cameraState,
        //#if MC<26.3
        //$$Matrix4fc modelViewMatrix,
        //#endif
        GpuBufferSlice fogBuffer,
        //#if MC<26.4
        //$$Vector4f fogColor,
        //#endif
        boolean renderSky,
        //#if MC>=26.3 && MC<26.4
        //$$boolean consistentDepthRequired,
        //#endif
        CallbackInfo ci
    ) {
        WorldListener.INSTANCE.triggerRenderStart(
            //#if MC<26.3
            //$$tickCounter.getGameTimeDeltaPartialTick(false)
            //#else
            this.levelRenderState.worldPartialTicks
            //#endif
        );
    }

    @Inject(
        method = "render",
        at = @At("RETURN")
    )
    private void afterRender(
        GraphicsResourceAllocator resourceAllocator,
        //#if MC<26.3
        //$$DeltaTracker tickCounter,
        //#endif
        boolean renderOutline,
        CameraRenderState cameraState,
        //#if MC<26.3
        //$$Matrix4fc modelViewMatrix,
        //#endif
        GpuBufferSlice terrainFog,
        //#if MC<26.4
        //$$Vector4f fogColor,
        //#endif
        boolean shouldRenderSky,
        //#if MC>=26.3 && MC<26.4
        //$$boolean consistentDepthRequired,
        //#endif
        CallbackInfo ci
    ) {
        WorldListener.INSTANCE.triggerRenderLast();
    }
}
