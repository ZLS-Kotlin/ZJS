package com.zephy.zjs.api.inventory.nbt

import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import org.mozilla.javascript.NativeArray

class NBTTagList(override val mcValue: ListTag) : NBTBase(mcValue) {
    val tagCount: Int
        get() = mcValue.size

    fun appendTag(nbt: NBTBase) = appendTag(nbt.toMC())

    fun appendTag(nbt: Tag) = apply {
        mcValue.add(nbt)
    }

    operator fun set(id: Int, nbt: NBTBase) = set(id, nbt.toMC())

    operator fun set(id: Int, nbt: Tag) = apply {
        mcValue[id] = nbt
    }

    fun insertTag(index: Int, nbt: NBTBase) = insertTag(index, nbt.toMC())

    fun insertTag(index: Int, nbt: Tag) = apply {
        mcValue.add(index, nbt)
    }

    fun removeTag(index: Int) = fromMC(mcValue.removeAt(index))

    fun getShortAt(index: Int) = mcValue.getShortOr(index, 0)

    fun getIntAt(index: Int) = mcValue.getIntOr(index, 0)

    fun getFloatAt(index: Int) = mcValue.getFloatOr(index, 0f)

    fun getDoubleAt(index: Int) = mcValue.getDoubleOr(index, 0.0)

    fun getStringTagAt(index: Int): String = mcValue.getStringOr(index, "")

    fun getListAt(index: Int) = NBTTagList(mcValue.getListOrEmpty(index))

    fun getCompoundTagAt(index: Int) = NBTTagCompound(mcValue.getCompoundOrEmpty(index))

    fun getIntArrayAt(index: Int): IntArray = mcValue.getIntArray(index).orElseGet { IntArray(0) }

    fun getLongArrayAt(index: Int): LongArray = mcValue.getLongArray(index).orElseGet { LongArray(0) }

    operator fun get(index: Int): Tag = mcValue[index]

    fun get(index: Int, type: Byte): Any = when (type) {
        Tag.TAG_SHORT -> getShortAt(index)
        Tag.TAG_INT -> getIntAt(index)
        Tag.TAG_FLOAT -> getFloatAt(index)
        Tag.TAG_DOUBLE -> getDoubleAt(index)
        Tag.TAG_STRING -> getStringTagAt(index)
        Tag.TAG_LIST -> getListAt(index)
        Tag.TAG_COMPOUND -> getCompoundTagAt(index)
        Tag.TAG_INT_ARRAY -> getIntArrayAt(index)
        Tag.TAG_LONG_ARRAY -> getLongArrayAt(index)
        else -> get(index)
    }

    fun toArray(): NativeArray = mcValue.toObject()
}
