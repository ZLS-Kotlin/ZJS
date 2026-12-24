package com.zephy.zjs.internal.mixins;

import com.zephy.zjs.api.client.KeyBind;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.Category.class)
public class KeyMappingCategoryMixin {
    @Shadow
    @Final
    private Identifier id;

    @Inject(
        method = "label",
        at = @At("HEAD"),
        cancellable = true
    )
    private void useCustomTitle(CallbackInfoReturnable<Component> cir) {
        String title = KeyBind.getCustomCategoryTitle(id);
        if (title != null) cir.setReturnValue(Component.literal(title));
    }
}
