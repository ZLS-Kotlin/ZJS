package com.zephy.zjs.internal.mixins.commands;

import com.zephy.zjs.internal.ClientCommandSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import java.util.HashMap;

//#if MC<26.4
//$$import net.minecraft.client.multiplayer.ClientSuggestionProvider;
//#else
import net.minecraft.client.multiplayer.ClientSuggestionContext;
//#endif

@SuppressWarnings("AddedMixinMembersNamePattern")
//#if MC<26.4
//$$@Mixin(ClientSuggestionProvider.class)
//#else
@Mixin(ClientSuggestionContext.class)
//#endif
public abstract class ClientSuggestionProviderMixin implements ClientCommandSource {
    @Unique
    private final HashMap<String, Object> contextValues = new HashMap<>();

    @Override
    public void setContextValue(String key, Object value) {
        contextValues.put(key, value);
    }

    @Override
    public HashMap<String, Object> getContextValues() {
        return contextValues;
    }
}
