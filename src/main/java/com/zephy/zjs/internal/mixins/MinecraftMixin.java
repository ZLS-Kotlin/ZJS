package com.zephy.zjs.internal.mixins;

import com.zephy.zjs.internal.engine.ZEvents;
import com.zephy.zjs.api.triggers.TriggerType;
import com.zephy.zjs.internal.engine.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow @Nullable public ClientLevel level;

    @Unique private boolean zjs$reconfiguring = false;

    @Shadow public abstract ServerData getCurrentServer();
    @Shadow public abstract boolean hasSingleplayerServer();

    @Inject(
        method = "setLevel",
        at = @At(
            value = "HEAD"
        )
    )
    private void injectWorldUnload(ClientLevel world, CallbackInfo ci) {
        if (this.level == null && world != null) {
            if (!zjs$reconfiguring) {
                TriggerType.SERVER_CONNECT.triggerAll();
            }
        } else if (this.level != null && world == null) {
            TriggerType.SERVER_DISCONNECT.triggerAll();
        }

        if (this.level != null) {
            TriggerType.WORLD_UNLOAD.triggerAll();
        }
        zjs$reconfiguring = false;
    }

    @Inject(
        method = "clearClientLevel",
        at = @At(
            value = "HEAD"
        )
    )
    private void injectReconfiguration(Screen screen, CallbackInfo ci) {
        if (this.level != null) {
            TriggerType.WORLD_UNLOAD.triggerAll();
        }
        zjs$reconfiguring = true;
    }

    @Inject(
        method = "setLevel",
        at = @At(
            value = "TAIL"
        )
    )
    private void injectWorldLoad(ClientLevel world, CallbackInfo ci) {
        if (world != null) {
            TriggerType.WORLD_LOAD.triggerAll();
        }
    }

    @Inject(
        method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
        at = @At(
            value = "HEAD"
        )
    )
    private void injectDisconnect(Screen disconnectionScreen, boolean transferring, boolean bl, CallbackInfo ci) {
        // disconnect() is also called when connecting, so we check that there is
        // an existing server
        if (this.hasSingleplayerServer() || this.getCurrentServer() != null) {
            if (!zjs$reconfiguring) {
                TriggerType.WORLD_UNLOAD.triggerAll();
            }
            TriggerType.SERVER_DISCONNECT.triggerAll();
        }
        zjs$reconfiguring = false;
    }

    @Inject(
        method = "run",
        at = @At(
            value = "HEAD"
        )
    )
    private void injectRun(CallbackInfo ci) {
        Thread loader = new Thread(() -> {
            ModuleManager.INSTANCE.entryPass();
            TriggerType.GAME_LOAD.triggerAll();
        }, "ZJS Module Loader");
        loader.setDaemon(true);
        loader.start();
    }

    @Inject(
        method = "runTick",
        at = @At(
            value = "HEAD"
        )
    )
    private void injectRender(boolean tick, CallbackInfo ci) {
        ZEvents.RENDER_GAME.invoker().run();
    }
}
