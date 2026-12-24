package com.zephy.zjs.api.client

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.triggers.RegularTrigger
import com.zephy.zjs.api.triggers.TriggerType
import com.zephy.zjs.api.world.World
import com.zephy.zjs.internal.BoundKeyUpdater
import com.zephy.zjs.internal.engine.module.ModuleInstance
import com.zephy.zjs.internal.engine.module.ModuleOwnership
import com.zephy.zjs.internal.mixins.OptionsAccessor
import com.zephy.zjs.internal.mixins.KeyMappingAccessor
import com.zephy.zjs.internal.utils.Initializer
import com.zephy.zjs.internal.utils.asMixin
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.KeyMapping
import net.minecraft.client.resources.language.I18n
import org.apache.commons.lang3.ArrayUtils
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.resources.Identifier

class KeyBind {
    private val keyBinding: KeyMapping
    private var onKeyPress: RegularTrigger? = null
    private var onKeyRelease: RegularTrigger? = null
    private var onKeyDown: RegularTrigger? = null

    private var down: Boolean = false
    private val owner = ModuleOwnership.current()

    /**
     * Creates a new keybind, editable in the user's controls.
     *
     * @param description what the keybind does
     * @param keyCode the keycode which the keybind will respond to, see Keyboard below. Ex. Keyboard.KEY_A
     * @param category the keybind category the keybind will be in
     * @see [org.lwjgl.input.Keyboard](http://legacy.lwjgl.org/javadoc/org/lwjgl/input/Keyboard.html)
     */
    @JvmOverloads
    constructor(description: String, keyCode: Int, category: String = ZJS.MOD_NAME) {
        val possibleDuplicate = Client.getMinecraft().options.keyMappings.find {
            I18n.get(it.name) == I18n.get(description) && getCategoryTitle(it.category) == I18n.get(category)
        }

        if (possibleDuplicate != null) {
            require(possibleDuplicate in customKeyBindings) {
                "KeyBind already exists! To get a KeyBind from an existing Minecraft KeyBinding, " +
                    "use the other KeyBind constructor or Client.getKeyBindFromKey."
            }
            keyBinding = possibleDuplicate
        } else {
            keyBinding = KeyMapping(description, keyCode, findOrCreateCategory(category))

            // We need to update the bound key for the KeyBind we just made to the previous binding,
            // just in case it existed last time the game was opened. This will only matter for the first
            // time launching the game, as subsequent CT loads will cause possibleDuplicate to be found.
            val previousKey = previousKeys.remove(keyBinding.name)
            if (previousKey != null) {
                keyBinding.setKey(previousKey)
            } else {
                Client.getMinecraft().options.asMixin<BoundKeyUpdater>().zjs_updateBoundKey(keyBinding)
            }
            KeyMapping.resetMapping()

            addKeyBinding(keyBinding)
            customKeyBindings.add(keyBinding)
        }

        keyBinds.add(this)
    }

    constructor(keyBinding: KeyMapping) {
        this.keyBinding = keyBinding
        keyBinds.add(this)
    }

    fun registerKeyPress(method: Any) = apply {
        onKeyPress = RegularTrigger(method, TriggerType.OTHER)
    }

    fun registerKeyRelease(method: Any) = apply {
        onKeyRelease = RegularTrigger(method, TriggerType.OTHER)
    }

    fun registerKeyDown(method: Any) = apply {
        onKeyDown = RegularTrigger(method, TriggerType.OTHER)
    }

    fun unregisterKeyPress() = apply {
        onKeyPress?.unregister()
        onKeyPress = null
    }

    fun unregisterKeyRelease() = apply {
        onKeyRelease?.unregister()
        onKeyRelease = null
    }

    fun unregisterKeyDown() = apply {
        onKeyDown?.unregister()
        onKeyDown = null
    }

    internal fun onTick() {
        if (owner?.isLive == false) return

        if (isPressed() && !down) {
            if (keyBinding in customKeyBindings) {
                while (keyBinding.consumeClick()) {
                    // consume the key press if not built-in keybinding
                }
            }

            onKeyPress?.trigger(arrayOf())
            down = true
        }

        if (isKeyDown()) {
            onKeyDown?.trigger(arrayOf())
            down = true
        }

        if (down && !isKeyDown()) {
            while (keyBinding.consumeClick()) {
                // consume the rest of the key presses
            }

            onKeyRelease?.trigger(arrayOf())
            down = false
        }
    }

    /**
     * Returns true if the key is pressed (used for continuous querying).
     *
     * @return whether the key is pressed
     */
    fun isKeyDown(): Boolean = keyBinding.isDown

    /**
     * Returns true on the initial key press. For continuous querying use [isKeyDown].
     *
     * @return whether the key has just been pressed
     */
    fun isPressed(): Boolean = keyBinding.asMixin<KeyMappingAccessor>().clickCount > 0

    /**
     * Gets the description of the key.
     *
     * @return the description
     */
    fun getDescription(): String = keyBinding.name

    /**
     * Gets the key code of the key.
     *
     * @return the integer key code
     */
    fun getKeyCode(): Int = keyBinding.asMixin<KeyMappingAccessor>().key.value

    /**
     * Gets the category of the key.
     *
     * @return the category
     */
    fun getCategory(): String = getCategoryTitle(keyBinding.category)

    /**
     * Sets the state of the key.
     *
     * @param pressed True to press, False to release
     */
    fun setState(pressed: Boolean) = KeyMapping.set(keyBinding.asMixin<KeyMappingAccessor>().key, pressed)

    override fun toString() =
        "KeyBind{" +
            "description=${getDescription()}, " +
            "keyCode=${getKeyCode()}, " +
            "category=${getCategory()}" +
        "}"

    companion object : Initializer {
        private val customKeyBindings = mutableSetOf<KeyMapping>()
        private val customCategories = ConcurrentHashMap<Identifier, String>()
        private val previousKeys = mutableMapOf<String, InputConstants.Key>()
        private val keyBinds = CopyOnWriteArrayList<KeyBind>()

        internal fun getKeyBinds() = keyBinds

        override fun init() {
            ClientTickEvents.START_CLIENT_TICK.register {
                if (!World.isLoaded()) return@register

                keyBinds.forEach {
                    // This used to cause crashes on legacy sometimes. If it starts crashing again,
                    // we'll add the empty try-catch block back
                    it.onTick()
                }
            }
        }

        internal fun clearKeyBinds() {
            keyBinds.toList().forEach(::removeKeyBind)
            customKeyBindings.clear()
            keyBinds.clear()
        }

        internal fun clearOwnedKeyBinds(instances: Collection<ModuleInstance>) {
            val owned = keyBinds.filter { it.owner in instances }
            keyBinds.removeAll(owned.toSet())
            owned.map { it.keyBinding }.distinct().forEach { keyBinding ->
                if (keyBinding !in customKeyBindings || keyBinds.any { it.keyBinding === keyBinding }) return@forEach
                removeKeyBinding(keyBinding)
                customKeyBindings.remove(keyBinding)
            }
        }

        @JvmStatic
        fun getCustomCategoryTitle(id: Identifier): String? = customCategories[id]

        private fun getCategoryTitle(category: KeyMapping.Category): String =
            customCategories[category.id] ?: I18n.get(category.id.toLanguageKey("key.category"))

        private fun findOrCreateCategory(name: String): KeyMapping.Category {
            val title = I18n.get(name)
            val categories = KeyMappingAccessor.Category.getCategoryList()
            categories.find { getCategoryTitle(it) == title }?.let { return it }

            val path = name.lowercase().replace(Regex("[^a-z0-9/._-]"), "_")
            val id = Identifier.fromNamespaceAndPath(ZJS.MOD_ID, path)
            categories.find { it.id == id }?.let { return it }

            customCategories[id] = title
            return KeyMapping.Category.register(id)
        }

        private fun removeKeyBinding(keyBinding: KeyMapping) {
            Client.getMinecraft().options.asMixin<OptionsAccessor>().setKeyMappings(
                ArrayUtils.removeElement(
                    Client.getMinecraft().options.keyMappings,
                    keyBinding,
                ),
            )
            if (!keyBinding.isDefault) {
                previousKeys[keyBinding.name] = keyBinding.asMixin<KeyMappingAccessor>().key
            }

            val category = keyBinding.category
            if (!customCategories.containsKey(category.id)) return
            if (Client.getMinecraft().options.keyMappings.any { it.category == category }) return
            customCategories.remove(category.id)
            KeyMappingAccessor.Category.getCategoryList().remove(category)
        }

        private fun removeKeyBind(keyBind: KeyBind) {
            val keyBinding = keyBind.keyBinding
            if (keyBinding !in customKeyBindings) return

            removeKeyBinding(keyBinding)
            customKeyBindings.remove(keyBinding)
            keyBinds.remove(keyBind)
        }

        private fun addKeyBinding(keyBinding: KeyMapping): KeyMapping {
            Client.getMinecraft().options.asMixin<OptionsAccessor>().setKeyMappings(
                ArrayUtils.add(
                    Client.getMinecraft().options.keyMappings,
                    keyBinding,
                ),
            )
            return keyBinding
        }
    }
}
