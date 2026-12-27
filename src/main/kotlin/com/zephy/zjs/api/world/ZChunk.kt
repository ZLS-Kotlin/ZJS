package com.zephy.zjs.api.world

import com.zephy.zjs.api.ZWrapper
import com.zephy.zjs.api.entity.ZBlockEntity
import com.zephy.zjs.api.entity.ZEntity
import com.zephy.zjs.internal.mixins.ChunkAccessAccessor
import com.zephy.zjs.internal.utils.asMixin
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.chunk.ChunkAccess
import net.minecraft.world.phys.AABB

// TODO: Add more methods here?
class ZChunk(override val mcValue: ChunkAccess) : ZWrapper<ChunkAccess> {
    /**
     * Gets the x position of the chunk
     */
    fun getX() = mcValue.pos.x

    /**
     * Gets the z position of the chunk
     */
    fun getZ() = mcValue.pos.z

    /**
     * Gets the minimum x coordinate of a block in the chunk
     *
     * @return the minimum x coordinate
     */
    fun getMinBlockX() = getX() * 16

    /**
     * Gets the minimum z coordinate of a block in the chunk
     *
     * @return the minimum z coordinate
     */
    fun getMinBlockZ() = getZ() * 16

    /**
     * Gets the lowest y coordinate a block can have in the chunk
     *
     * @return the minimum y coordinate
     */
    fun getMinY() = mcValue.minY

    /**
     * Gets the y coordinate of the highest block that isn't air in a column of the chunk
     *
     * @param x the x coordinate, either a world coordinate or 0-15
     * @param z the z coordinate, either a world coordinate or 0-15
     * @return the y coordinate, lower than [getMinY] if the column is empty
     */
    fun getHeight(x: Int, z: Int): Int {
        val sections = mcValue.sections
        for (sectionIndex in sections.indices.reversed()) {
            val section = sections[sectionIndex]
            if (section.hasOnlyAir()) continue
            for (y in 15 downTo 0) {
                if (!section.getBlockState(x and 15, y, z and 15).isAir) return mcValue.minY + sectionIndex * 16 + y
            }
        }
        return mcValue.minY - 1
    }

    /**
     * Gets every entity in this chunk
     *
     * @return the entity list
     */
    fun getAllEntities(): List<ZEntity> = getAllEntitiesOfType(Entity::class.java)

    /**
     * Gets every entity in this chunk of a certain class
     *
     * @param clazz the class to filter for (Use `Java.type().class` to get this)
     * @return the entity list
     */
    fun getAllEntitiesOfType(clazz: Class<Entity>): List<ZEntity> {
        val minX = getMinBlockX().toDouble()
        val minZ = getMinBlockZ().toDouble()
        val box = AABB(minX, mcValue.minY.toDouble(), minZ, minX + 16.0, mcValue.maxY + 1.0, minZ + 16.0)

        return World.toMC()?.getEntitiesOfClass(clazz, box) { it.chunkPosition() == mcValue.pos }?.map(ZEntity::fromMC) ?: listOf()
    }

    /**
     * Gets every block entity in this chunk
     *
     * @return the block entity list
     */
    fun getAllBlockEntities(): List<ZBlockEntity> = mcValue.asMixin<ChunkAccessAccessor>().blockEntities.values.map(::ZBlockEntity)

    /**
     * Gets every block entity in this chunk of a certain class
     *
     * @param clazz the class to filter for (Use `Java.type().class` to get this)
     * @return the block entity list
     */
    fun getAllBlockEntitiesOfType(clazz: Class<*>): List<ZBlockEntity> {
        return getAllBlockEntities().filter {
            clazz.isInstance(it.toMC())
        }
    }
}
