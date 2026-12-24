package com.zephy.zjs.internal.listeners

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.api.entity.ZBlockEntity
import com.zephy.zjs.api.entity.ZEntity
import org.zephy.zcore.TextComponent
import com.zephy.zjs.api.triggers.CancellableEvent
import com.zephy.zjs.api.triggers.ChatTrigger
import com.zephy.zjs.api.triggers.TriggerType
import com.zephy.zjs.api.world.Scoreboard
import com.zephy.zjs.api.world.TabList
import com.zephy.zjs.api.world.World
import com.zephy.zjs.internal.engine.ZEvents
import com.zephy.zjs.internal.engine.JSContextFactory
import com.zephy.zjs.internal.utils.Initializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.minecraft.client.DeltaTracker
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import org.mozilla.javascript.Context
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.gui.GuiGraphicsExtractor
import org.zephy.zkeys.ZKeys
import org.zephy.zrenderlib.HudRenderLayer
import org.zephy.zrenderlib.RenderUtils
import org.zephy.zrenderlib.UMatrixStack

object ClientListener : Initializer {
    private var ticksPassed: Int = 0
    val chatHistory = mutableListOf<TextComponent>()
    private lateinit var packetContext: Context

    override fun init() {
        packetContext = JSContextFactory.enterContext()
        Context.exit()

        ClientReceiveMessageEvents.ALLOW_CHAT.register { message, _, _, _, _ ->
            handleChatMessage(message)
        }
        ClientReceiveMessageEvents.ALLOW_GAME.register { message, overlay ->
            overlay || handleChatMessage(message)
        }

        ClientTickEvents.START_CLIENT_TICK.register {
            if (World.isLoaded() && World.toMC()?.tickRateManager()?.runsNormally() == true) {
                TriggerType.TICK.triggerAll(ticksPassed)
                ticksPassed++

                Scoreboard.resetCache()
                TabList.resetCache()
            }
        }

        // Sleep layer isn't affected by screen hiding (F1)
        HudElementRegistry.attachElementAfter(
            HudRenderLayer.SLEEP.toMC(),
            Identifier.fromNamespaceAndPath(ZJS.MOD_ID, "screen_overlay"))
        {
            //#if MC<26.4
            //$$drawContext: GuiGraphicsExtractor,
            //$$tickCounter: DeltaTracker ->
            //#else
            drawContext: GuiGraphicsExtractor ->
            //#endif
            // Don't render if a screen is open, calls trigger twice otherwise
            if (Client.currentGui.get() != null) return@attachElementAfter

            //#if MC<26.4
            //$$val partialTicks = tickCounter.getGameTimeDeltaPartialTick(false)
            //#else
            val partialTicks = drawContext.deltaTracker().getGameTimeDeltaPartialTick(false)
            //#endif
            RenderUtils.withMatrix(UMatrixStack(drawContext.pose()).toMC(), partialTicks) {
                TriggerType.RENDER_SCREEN_OVERLAY.triggerAll(drawContext, partialTicks)
            }
        }

        // Subtitles is last HUD layer to render
        HudElementRegistry.attachElementAfter(
            HudRenderLayer.SUBTITLES.toMC(),
            Identifier.fromNamespaceAndPath(ZJS.MOD_ID, "hideable_screen_overlay"))
        {
            //#if MC<26.4
            //$$drawContext: GuiGraphicsExtractor,
            //$$tickCounter: DeltaTracker ->
            //#else
            drawContext: GuiGraphicsExtractor ->
            //#endif
            // Don't render if a screen is open, calls trigger twice otherwise
            if (Client.currentGui.get() != null) return@attachElementAfter

            //#if MC<26.4
            //$$val partialTicks = tickCounter.getGameTimeDeltaPartialTick(false)
            //#else
            val partialTicks = drawContext.deltaTracker().getGameTimeDeltaPartialTick(false)
            //#endif
            RenderUtils.withMatrix(UMatrixStack(drawContext.pose()).toMC(), partialTicks) {
                TriggerType.RENDER_HIDEABLE_SCREEN_OVERLAY.triggerAll(drawContext, partialTicks)
            }
        }

        ScreenEvents.BEFORE_INIT.register { _, screen, _, _ ->
            ScreenKeyboardEvents.allowKeyPress(screen).register { _, input ->
                val event = CancellableEvent()
                TriggerType.GUI_KEY.triggerAll(ZKeys.getKeyCodePrettyName(input.key), input.key, screen, event)
                !event.isCancelled()
            }

            // Only ran while a screen is open (e.g. inventory, chat, etc.)
            //#if MC<26.4
            //$$ScreenEvents.beforeExtract(screen).register { _, drawContext, mouseX, mouseY, partialTicks ->
            //#else
            ScreenEvents.beforeExtract(screen).register { _, drawContext ->
                val mouseX = drawContext.mouseX()
                val mouseY = drawContext.mouseY()
                val partialTicks = drawContext.partialTicks()
            //#endif
                RenderUtils.withMatrix(UMatrixStack(drawContext.pose()).toMC(), partialTicks) {
                    TriggerType.PRE_RENDER_GUI.triggerAll(drawContext, mouseX, mouseY, screen, partialTicks)
                }
            }

            // Only ran while a screen is open (e.g. inventory, chat, etc.)
            //#if MC<26.4
            //$$ScreenEvents.afterExtract(screen).register { _, drawContext, mouseX, mouseY, partialTicks ->
            //#else
            ScreenEvents.afterExtract(screen).register { _, drawContext ->
                val mouseX = drawContext.mouseX()
                val mouseY = drawContext.mouseY()
                val partialTicks = drawContext.partialTicks()
            //#endif
                RenderUtils.withMatrix(UMatrixStack(drawContext.pose()).toMC(), partialTicks) {
                    TriggerType.POST_RENDER_GUI.triggerAll(drawContext, mouseX, mouseY, screen, partialTicks, )

                    TriggerType.RENDER_SCREEN_OVERLAY.triggerAll(drawContext, partialTicks)
                    TriggerType.RENDER_HIDEABLE_SCREEN_OVERLAY.triggerAll(drawContext, partialTicks)
                }
            }
        }

        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            ScreenEvents.remove(screen).register {
                TriggerType.GUI_CLOSED.triggerAll(screen)
            }
        }

        ZEvents.RENDER_TICK.register {
            TriggerType.STEP.triggerAll()
        }

        ZEvents.RENDER_HUD_OVERLAY.register { ctx, stack, partialTicks ->
            RenderUtils.withMatrix(UMatrixStack(stack).toMC(), partialTicks) {
                TriggerType.RENDER_HUD_OVERLAY.triggerAll(ctx, partialTicks)
            }
        }

        ZEvents.RENDER_ENTITY.register { stack, entity, partialTicks, ci ->
            RenderUtils.withMatrix(UMatrixStack(stack).toMC(), partialTicks) {
                TriggerType.RENDER_ENTITY.triggerAll(ZEntity.fromMC(entity), partialTicks, ci)
            }
        }

        ZEvents.RENDER_BLOCK_ENTITY.register { stack, blockEntity, partialTicks, ci ->
            RenderUtils.withMatrix(UMatrixStack(stack).toMC(), partialTicks) {
                TriggerType.RENDER_BLOCK_ENTITY.triggerAll(ZBlockEntity(blockEntity), partialTicks, ci)
            }
        }
    }

    private fun handleChatMessage(message: Component): Boolean {
        val textComponent = TextComponent(message)
        val event = ChatTrigger.Event(textComponent)

        chatHistory += textComponent
        if (chatHistory.size > 1000) {
            chatHistory.removeAt(0)
        }

        TriggerType.CHAT.triggerAll(event)

        return !event.isCancelled()
    }
}
