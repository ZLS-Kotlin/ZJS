package com.zephy.zjs.api.world

import com.zephy.zjs.api.ZWrapper
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.internal.mixins.BossHealthOverlayAccessor
import com.zephy.zjs.internal.utils.asMixin
import net.minecraft.client.gui.components.BossHealthOverlay
import net.minecraft.client.gui.components.LerpingBossEvent
import org.zephy.zcore.TextComponent

object BossBars {
    @JvmStatic
    fun toMC(): BossHealthOverlay = Client.getMinecraft().gui.hud.bossOverlay

    @JvmStatic
    fun getBars(): List<BossBar> = toMC().asMixin<BossHealthOverlayAccessor>().events.values.map(::BossBar)

    class BossBar(override val mcValue: LerpingBossEvent) : ZWrapper<LerpingBossEvent> {
        fun getName(): TextComponent = TextComponent(mcValue.name)

        fun getProgress(): Float = mcValue.progress

        override fun toString(): String = getName().formattedText
    }
}
