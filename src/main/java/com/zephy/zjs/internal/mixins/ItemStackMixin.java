package com.zephy.zjs.internal.mixins;

import com.zephy.zjs.internal.Skippable;
import com.zephy.zjs.internal.TooltipOverridable;
import com.zephy.zjs.api.triggers.TriggerType;
import com.zephy.zjs.internal.engine.JSLoader;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Mixin(ItemStack.class)
public class ItemStackMixin implements TooltipOverridable, Skippable {
    @Unique
    private boolean shouldOverrideTooltip = false;
    @Unique
    private List<Component> overriddenTooltip = new ArrayList<>();
    @Unique
    private boolean shouldSkipFabricEvent = false;

    @Inject(
        method = "getTooltipLines",
        at = @At(
            value = "HEAD"
        ),
        cancellable = true
    )
    private void injectGetTooltip(Item.TooltipContext context, @Nullable Player player, TooltipFlag type, CallbackInfoReturnable<List<Component>> cir) {
        if (shouldOverrideTooltip) {
            cir.setReturnValue(Objects.requireNonNull(overriddenTooltip));
        }
    }

    @Inject(
        method = "getTooltipLines",
        at = @At(
            value = "RETURN",
            ordinal = 1,
            shift = At.Shift.BEFORE
        ),
        cancellable = true
    )
    private void cancelFabricEvent(Item.TooltipContext context, @Nullable Player player, TooltipFlag type, CallbackInfoReturnable<List<Component>> cir, @Local List<Component> list) {
        if (shouldSkipFabricEvent) {
            cir.setReturnValue(list);
        }
    }

    @Inject(
        method = "getTooltipLines",
        at = @At("TAIL")
    )
    private void injectTooltipLines(Item.TooltipContext context, @Nullable Player player, TooltipFlag type, CallbackInfoReturnable<List<Component>> cir, @Local List<Component> list) {
        if (!JSLoader.hasTriggers(TriggerType.ITEM_TOOLTIP_LINES)) return;
        TriggerType.ITEM_TOOLTIP_LINES.triggerAll((ItemStack) (Object) this, list);
    }

    @Override
    public void zjs_setTooltip(List<Component> tooltip) {
        overriddenTooltip = tooltip;
    }

    @Override
    public void zjs_setShouldOverrideTooltip(boolean shouldOverrideTooltip) {
        this.shouldOverrideTooltip = shouldOverrideTooltip;
    }

    @Override
    public void zjs_setShouldSkip(boolean shouldSkip) {
        shouldSkipFabricEvent = shouldSkip;
    }
}
