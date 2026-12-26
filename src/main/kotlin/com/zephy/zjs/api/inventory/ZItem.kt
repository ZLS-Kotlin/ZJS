package com.zephy.zjs.api.inventory

import com.zephy.zjs.api.ZWrapper
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.api.client.ZPlayer
import org.zephy.zcore.ItemUtils
import org.zephy.zcore.TextComponent
import com.zephy.zjs.internal.Skippable
import com.zephy.zjs.internal.TooltipOverridable
import com.zephy.zjs.internal.utils.asMixin
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.TagParser
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.Item.TooltipContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.client.gui.GuiGraphicsExtractor
import org.zephy.zrenderlib.ItemTooltip
import org.zephy.zrenderlib.RenderUtils
import kotlin.jvm.optionals.getOrNull

class ZItem(override val mcValue: ItemStack) : ZWrapper<ItemStack> {
    val type: ItemType = ItemType(mcValue.item)

    init {
        require(!mcValue.isEmpty) {
            "Can not wrap empty ItemStack as an Item"
        }
    }

    constructor(type: ItemType) : this(type.toMC().defaultInstance)

    fun getStackSize(): Int = mcValue.count

    fun setStackSize(size: Int) = apply {
        mcValue.count = size
    }

    fun getEnchantments() = EnchantmentHelper.getEnchantmentsForCrafting(mcValue).keySet().associate {
        it.unwrapKey().getOrNull() to EnchantmentHelper.getItemEnchantmentLevel(it, mcValue)
    }

    fun getDamage() = mcValue.damageValue

    fun getName(): String = ItemUtils.getItemStackName(mcValue).formattedText

    fun setName(name: TextComponent?) = apply {
        mcValue.set(DataComponents.CUSTOM_NAME, name)
    }

    fun resetName() {
        setName(null)
    }

    @JvmOverloads
    fun getLore(advanced: Boolean = false): MutableList<TextComponent> {
        mcValue.asMixin<Skippable>().zjs_setShouldSkip(true)
        try {
            return mcValue
                .getTooltipLines(
                    TooltipContext.EMPTY,
                    ZPlayer.toMC(),
                    if (advanced) TooltipFlag.ADVANCED else TooltipFlag.NORMAL,
                ).mapTo(mutableListOf()) {
                    TextComponent(it)
                }
        } finally {
            mcValue.asMixin<Skippable>().zjs_setShouldSkip(false)
        }
    }

    fun setLore(lore: List<TextComponent>) {
        mcValue.asMixin<TooltipOverridable>().apply {
            zjs_setTooltip(lore)
            zjs_setShouldOverrideTooltip(true)
        }
    }

    fun resetLore() {
        mcValue.asMixin<TooltipOverridable>().zjs_setShouldOverrideTooltip(false)
    }

    // TODO: make a component wrapper?
    fun getComponents() = mcValue.components

    /**
     * Renders the item icon to the client's overlay.
     *
     * @param drawContext the draw context of the current render trigger
     * @param x the x location
     * @param y the y location
     * @param scale the scale
     */
    @JvmOverloads
    fun draw(drawContext: GuiGraphicsExtractor, x: Float = 0f, y: Float = 0f, scale: Float = 1f) {
        val matrix = RenderUtils.guiMatrix(drawContext)
        val pose = drawContext.pose()
        pose.pushMatrix()
        try {
            pose.set(matrix)
            pose.translate(x, y)
            pose.scale(scale, scale)
            drawContext.item(mcValue, 0, 0)
        } finally {
            pose.popMatrix()
        }
    }

    fun toNBTString(): String? {
        val registries = Client.getMinecraft().level?.registryAccess() ?: return null
        val ops = registries.createSerializationContext(NbtOps.INSTANCE)
        return ItemStack.CODEC.encodeStart(ops, mcValue).result().getOrNull()?.toString()
    }

    fun getTooltip(): ItemTooltip = ItemTooltip(mcValue)

    fun showTooltip(drawContext: GuiGraphicsExtractor, x: Int, y: Int) {
        drawContext.setTooltipForNextFrame(Client.getMinecraft().font, mcValue, x, y)
    }

    override fun toString(): String = "Item{name=${getName()}, type=${type.getRegistryName()}, size=${getStackSize()}}"

    companion object {
        @JvmStatic
        fun fromMC(mcValue: ItemStack): ZItem? {
            return if (mcValue.isEmpty) null
            else ZItem(mcValue)
        }

        @JvmStatic
        fun fromNBT(nbt: CompoundTag): ZItem? {
            val registries = Client.getMinecraft().level?.registryAccess() ?: return null
            val ops = registries.createSerializationContext(NbtOps.INSTANCE)
            return ItemStack.CODEC.parse(ops, nbt).result().getOrNull()?.let(::fromMC)
        }

        @JvmStatic
        fun fromNBTString(nbtString: String): ZItem? = fromNBT(TagParser.parseCompoundFully(nbtString))

        @JvmStatic
        fun getCountOf(mcValue: ItemStack): Int = mcValue.count
    }
}
