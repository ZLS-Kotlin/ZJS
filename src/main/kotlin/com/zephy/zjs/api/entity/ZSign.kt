package com.zephy.zjs.api.entity

import com.zephy.zjs.api.vec.Vec3f
import net.minecraft.world.level.block.SignBlock
import net.minecraft.world.level.block.WallSignBlock
import net.minecraft.world.level.block.entity.SignBlockEntity
import net.minecraft.world.level.block.entity.SignText

//#if MC>=26.3
import net.minecraft.world.level.block.entity.SignTextSlot
//#endif

class ZSign(override val mcValue: SignBlockEntity) : ZBlockEntity(mcValue) {
    fun isWallSign(): Boolean = mcValue.blockState.block is WallSignBlock

    fun getCenter(): Vec3f {
        val state = mcValue.blockState
        val center = (state.block as SignBlock).getSignHitboxCenterPosition(state)
        return Vec3f(center.x.toFloat(), center.y.toFloat(), center.z.toFloat())
    }

    //#if MC<26.3
    //$$fun getFrontLines(): List<String> = getTextLines(mcValue.frontText)
    //$$fun getBackLines(): List<String> = getTextLines(mcValue.backText)
    //#else
    fun getFrontLines(): List<String> = getTextLines(mcValue.getText(SignTextSlot.FRONT))
    fun getBackLines(): List<String> = getTextLines(mcValue.getText(SignTextSlot.BACK))
    //#endif

    fun getLines(): List<String> = getFrontLines() + getBackLines()

    private fun getTextLines(text: SignText): List<String> = text.getMessages(false).map { it.string }

    override fun toString(): String = "Sign(pos=[${getX()}, ${getY()}, ${getZ()}], lines=${getLines()})"
}
