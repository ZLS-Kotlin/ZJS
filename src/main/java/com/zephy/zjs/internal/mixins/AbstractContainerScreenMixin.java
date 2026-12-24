package com.zephy.zjs.internal.mixins;

import com.zephy.zjs.api.inventory.ZItem;
import org.zephy.zcore.TextComponent;
import com.zephy.zjs.api.triggers.TriggerType;
import com.zephy.zjs.internal.engine.JSLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

import net.minecraft.client.gui.GuiGraphicsExtractor;

//#if MC<26.4
//$$import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
//$$import net.minecraft.world.inventory.AbstractContainerMenu;
//$$import net.minecraft.network.chat.Component;
//#else
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif

//#if MC<26.4
//$$@Mixin(AbstractContainerScreen.class)
//$$public class AbstractContainerScreenMixin extends Screen {
//$$    @Shadow
//$$    protected Slot hoveredSlot;
//$$
//$$    @Shadow
//$$    @Final
//$$    protected AbstractContainerMenu menu;
//$$
//$$    private AbstractContainerScreenMixin(Component title) {
//$$        super(title);
//$$    }
//$$
//$$    @Inject(
//$$        method = "extractTooltip",
//$$        at = @At(
//$$            value = "INVOKE",
//$$            //#if MC<26.3
//$$            //$$target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;)V"
//$$            //#else
//$$            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;Z)V"
//$$            //#endif
//$$        ),
//$$        cancellable = true
//$$    )
//$$    private void injectDrawMouseoverTooltip(
//$$        GuiGraphicsExtractor drawContext,
//$$        int x,
//$$        int y,
//$$        CallbackInfo ci
//$$    ) {
//$$        if (!JSLoader.hasTriggers(TriggerType.ITEM_TOOLTIP)) return;
//$$        ItemStack stack = hoveredSlot.getItem();
//$$        TriggerType.ITEM_TOOLTIP.triggerAll(
//$$            getTooltipFromItem(Objects.requireNonNull(minecraft), stack)
//$$                .stream()
//$$                .map(line -> new TextComponent(line))
//$$                .toList(),
//$$            ZItem.fromMC(stack),
//$$            ci
//$$        );
//$$    }
//$$}
//#else
@Mixin(SlotWidget.class)
public class AbstractContainerScreenMixin {
    @Shadow
    @Final
    private Slot slot;

    @Shadow
    @Final
    protected Minecraft minecraft;

    @Inject(
        method = "extractTooltipForNextRenderPass",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/inventory/SlotWidget;updateTooltip()V"
        ),
        cancellable = true
    )
    private void injectDrawMouseoverTooltip(
        GuiGraphicsExtractor drawContext,
        CallbackInfo ci
    ) {
        if (!slot.hasItem() || !JSLoader.hasTriggers(TriggerType.ITEM_TOOLTIP)) return;
        ItemStack stack = slot.getItem();
        TriggerType.ITEM_TOOLTIP.triggerAll(
            Screen.getTooltipFromItem(Objects.requireNonNull(minecraft), stack)
                .stream()
                .map(line -> new TextComponent(line))
                .toList(),
            ZItem.fromMC(stack),
            ci
        );
    }
}
//#endif
