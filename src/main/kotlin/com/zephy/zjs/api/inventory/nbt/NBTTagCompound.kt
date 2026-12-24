package com.zephy.zjs.api.inventory.nbt

import com.zephy.zjs.internal.mixins.CompoundTagAccessor
import com.zephy.zjs.internal.utils.asMixin
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import org.mozilla.javascript.NativeObject

class NBTTagCompound(override val mcValue: CompoundTag) : NBTBase(mcValue) {
    val tagMap: Map<String, Tag>
        get() = mcValue.asMixin<CompoundTagAccessor>().tags

    val keySet: Set<String>
        get() = mcValue.keySet()

    enum class NBTDataType {
        BYTE,
        SHORT,
        INTEGER,
        LONG,
        FLOAT,
        DOUBLE,
        STRING,
        BYTE_ARRAY,
        INT_ARRAY,
        LONG_ARRAY,
        BOOLEAN,
        COMPOUND_TAG,
        TAG_LIST,
		;
    }

    fun getTag(key: String): NBTBase? = mcValue.get(key)?.let(::fromMC)

    fun getTagId(key: String) = mcValue.get(key)?.type

    fun getByte(key: String) = mcValue.getByteOr(key, 0)

    fun getShort(key: String) = mcValue.getShortOr(key, 0)

    fun getInteger(key: String) = mcValue.getIntOr(key, 0)

    fun getLong(key: String) = mcValue.getLongOr(key, 0L)

    fun getFloat(key: String) = mcValue.getFloatOr(key, 0f)

    fun getDouble(key: String) = mcValue.getDoubleOr(key, 0.0)

    fun getString(key: String) = mcValue.getStringOr(key, "")

    fun getByteArray(key: String): ByteArray = mcValue.getByteArray(key).orElseGet { ByteArray(0) }

    fun getIntArray(key: String): IntArray = mcValue.getIntArray(key).orElseGet { IntArray(0) }

    fun getLongArray(key: String): LongArray = mcValue.getLongArray(key).orElseGet { LongArray(0) }

    fun getBoolean(key: String) = mcValue.getBooleanOr(key, false)

    fun getCompoundTag(key: String) = NBTTagCompound(mcValue.getCompoundOrEmpty(key))

    fun getTagList(key: String) = NBTTagList(mcValue.getListOrEmpty(key))

    fun get(key: String, type: NBTDataType, tagType: Int?): Any? {
        return when (type) {
            NBTDataType.BYTE -> getByte(key)
            NBTDataType.SHORT -> getShort(key)
            NBTDataType.INTEGER -> getInteger(key)
            NBTDataType.LONG -> getLong(key)
            NBTDataType.FLOAT -> getFloat(key)
            NBTDataType.DOUBLE -> getDouble(key)
            NBTDataType.STRING -> tagMap[key]?.let { tag -> tag.asString().orElseGet { tag.toString() } }
            NBTDataType.BYTE_ARRAY -> mcValue.getByteArray(key).orElse(null)
            NBTDataType.INT_ARRAY -> mcValue.getIntArray(key).orElse(null)
            NBTDataType.LONG_ARRAY -> mcValue.getLongArray(key).orElse(null)
            NBTDataType.BOOLEAN -> getBoolean(key)
            NBTDataType.COMPOUND_TAG -> getCompoundTag(key)
            NBTDataType.TAG_LIST -> getTagList(key)
        }
    }

    operator fun get(key: String): NBTBase? = getTag(key)

    fun setNBTBase(key: String, value: NBTBase) = setNBTBase(key, value.toMC())

    fun setNBTBase(key: String, value: Tag) = apply {
        mcValue.put(key, value)
    }

    fun setBoolean(key: String, value: Boolean) = apply {
        mcValue.putBoolean(key, value)
    }

    fun setByte(key: String, value: Byte) = apply {
        mcValue.putByte(key, value)
    }

    fun setShort(key: String, value: Short) = apply {
        mcValue.putShort(key, value)
    }

    fun setInteger(key: String, value: Int) = apply {
        mcValue.putInt(key, value)
    }

    fun setLong(key: String, value: Long) = apply {
        mcValue.putLong(key, value)
    }

    fun setFloat(key: String, value: Float) = apply {
        mcValue.putFloat(key, value)
    }

    fun setDouble(key: String, value: Double) = apply {
        mcValue.putDouble(key, value)
    }

    fun setString(key: String, value: String) = apply {
        mcValue.putString(key, value)
    }

    fun setByteArray(key: String, value: ByteArray) = apply {
        mcValue.putByteArray(key, value)
    }

    fun setIntArray(key: String, value: IntArray) = apply {
        mcValue.putIntArray(key, value)
    }

    fun putLongArray(key: String, value: LongArray) = apply {
        mcValue.putLongArray(key, value)
    }

    operator fun set(key: String, value: Any) = apply {
        when (value) {
            is NBTBase -> setNBTBase(key, value)
            is Tag -> setNBTBase(key, value)
            is Byte -> setByte(key, value)
            is Short -> setShort(key, value)
            is Int -> setInteger(key, value)
            is Long -> setLong(key, value)
            is Float -> setFloat(key, value)
            is Double -> setDouble(key, value)
            is CharSequence -> setString(key, value.toString())
            is ByteArray -> setByteArray(key, value)
            is IntArray -> setIntArray(key, value)
            is Boolean -> setBoolean(key, value)
            else -> throw IllegalArgumentException("Unsupported NBT type: ${value.javaClass.simpleName}")
        }
    }

    fun removeTag(key: String) = apply {
        mcValue.remove(key)
    }

    fun toObject(): NativeObject = mcValue.toObject()
}
