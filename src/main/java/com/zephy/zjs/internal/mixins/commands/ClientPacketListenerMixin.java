package com.zephy.zjs.internal.mixins.commands;

import com.zephy.zjs.internal.engine.ZEvents;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//#if MC<26.4
//$$import net.minecraft.commands.SharedSuggestionProvider;
//#else
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
//#endif

//#if MC<26.4
//$$@Mixin(ClientPacketListener.class)
//#else
@Mixin(ClientCommonPacketListenerImpl.class)
//#endif
public class ClientPacketListenerMixin {
    //#if MC<26.4
    //$$@Shadow
    //$$private CommandDispatcher<SharedSuggestionProvider> commands;
    //#else
    @Shadow
    protected SuggestionBox commandSuggestions;
    //#endif

    @Inject(
        method = "handleCommands",
        at = @At(
            value = "TAIL"
        )
    )
    private void injectOnCommandTree(ClientboundCommandsPacket packet, CallbackInfo ci) {
        //#if MC<26.4
        //$$//noinspection unchecked
        //$$ZEvents.NETWORK_COMMAND_DISPATCHER_REGISTER.invoker().register(
        //$$    (CommandDispatcher<FabricClientCommandSource>) (Object) commands
        //$$);
        //#else
        if (!((Object) this instanceof ClientPacketListener)) return;
        //noinspection unchecked
        CommandDispatcher<SuggestionContext> dispatcher = ((CommandBoxAccessor<SuggestionContext>) (Object) commandSuggestions).getDispatcher();
        //noinspection unchecked
        ZEvents.NETWORK_COMMAND_DISPATCHER_REGISTER.invoker().register(
            (CommandDispatcher<FabricClientCommandSource>) (Object) dispatcher
        );
        //#endif
    }
}
