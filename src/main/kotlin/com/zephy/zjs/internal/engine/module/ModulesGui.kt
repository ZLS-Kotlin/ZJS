package com.zephy.zjs.internal.engine.module

import com.zephy.zjs.api.message.ChatLib
import com.zephy.zjs.api.render.Text
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component.literal
import net.minecraft.client.gui.GuiGraphicsExtractor
import org.zephy.zrenderlib.GUIRenderer
import org.zephy.zrenderlib.RenderUtils

object ModulesGui : Screen(literal("Modules")) {
    private val window = object {
        val title = Text("Modules").setScale(2f).setShadow(true)
        val exit = Text(ChatLib.addColor("&cx")).setScale(2f)
        var height = 0f
        var scroll = 0f
    }

    //#if MC<26.4
    //$$override fun extractRenderState(
    //$$    drawContext: GuiGraphicsExtractor,
    //$$    mouseX: Int, mouseY: Int, deltaTicks: Float) {
    //#else
    override fun extractRenderState(drawContext: GuiGraphicsExtractor) {
    //#endif
        drawContext.pose().pushMatrix()

        drawContext.fill(0, 0, drawContext.guiWidth(), drawContext.guiHeight(), 0x50000000)
        val middle = RenderUtils.screen.getWidth() / 2
        val width = (RenderUtils.screen.getWidth() - 100).coerceAtMost(500)

        GUIRenderer.drawRect(
            drawContext,
            0f,
            0f,
            RenderUtils.screen.getWidth().toFloat(),
            RenderUtils.screen.getHeight().toFloat(),
            0x50000000,
        )

        if (-window.scroll > window.height - RenderUtils.screen.getHeight() + 20)
            window.scroll = -window.height + RenderUtils.screen.getHeight() - 20
        if (-window.scroll < 0) window.scroll = 0f

        if (-window.scroll > 0) {
            val width = RenderUtils.screen.getWidth()
            val height = RenderUtils.screen.getHeight()
            GUIRenderer.drawRect(drawContext, width - 20f, height - 20f, 20f, 20f, 0xAA000000)
            GUIRenderer.drawString(drawContext, "^", width - 12f, height - 12f)
        }

        val ox = middle - width / 2
        val oy = window.scroll.toInt() + 95

        drawContext.fill(ox, oy, ox + width, oy + (window.height.toInt() - 90), 0x50000000)
        drawContext.fill(ox, oy, ox + width, oy + 25, 0xaa000000.toInt())

        window.title.draw(drawContext, (middle - width / 2 + 5) / 2, (window.scroll.toInt() + 100) / 2)
        window.exit.draw(drawContext, (middle + width / 2 - 17) / 2, (window.scroll.toInt() + 99) / 2)

        window.height = 125f
        ModuleManager.cachedModules.sortedBy { it.name }.forEach {
            window.height += it.draw(drawContext, middle - width / 2, (window.scroll + window.height).toInt(), width)
        }

        drawContext.pose().popMatrix()
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (event.button() == 0) {
            val middle = RenderUtils.screen.getWidth() / 2
            val width = (RenderUtils.screen.getWidth() - 100).coerceAtMost(500)
            val right = middle + width / 2
            val top = window.scroll.toInt() + 95

            if (event.x() >= right - 22 && event.x() < right && event.y() >= top && event.y() < top + 25) {
                onClose()
                return true
            }
            if (ModuleManager.cachedModules.any { it.mouseClicked(event.x(), event.y()) }) return true
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(
        mouseX: Double,
        mouseY: Double,
        horizontalAmount: Double,
        delta: Double
    ): Boolean {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, delta)
        window.scroll += delta.toFloat()
        return false
    }
}
