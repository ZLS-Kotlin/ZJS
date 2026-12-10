package com.zephy.zjs.internal.mixins;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

//#if MC<26.4
//$$import net.minecraft.world.inventory.Slot;
//#else
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Invoker
    //#if MC<26.4
    //$$Slot invokeGetHoveredSlot(double x, double y);
    //#else
    SlotWidget invokeGetHoveredSlot();
    //#endif
}
