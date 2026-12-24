package com.zephy.zjs.internal.engine

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.triggers.ITriggerType
import com.zephy.zjs.api.triggers.Trigger
import com.zephy.zjs.engine.LogType
import com.zephy.zjs.engine.MixinCallback
import com.zephy.zjs.engine.printToConsole
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.JsonStringifyGuard
import com.zephy.zjs.internal.engine.module.Module
import com.zephy.zjs.internal.engine.module.ModuleInstance
import com.zephy.zjs.internal.engine.module.ModuleLinker
import com.zephy.zjs.internal.engine.module.ModuleOwnership
import com.zephy.zjs.internal.engine.module.ModuleRegistry
import com.zephy.zjs.internal.launch.IInjector
import com.zephy.zjs.internal.launch.Mixin
import com.zephy.zjs.internal.launch.MixinDetails
import org.apache.commons.io.FileUtils
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Context
import org.mozilla.javascript.ImporterTopLevel
import org.mozilla.javascript.Script
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.commonjs.module.ModuleScope
import org.mozilla.javascript.commonjs.module.ModuleScript
import org.mozilla.javascript.commonjs.module.ModuleScriptProvider
import org.mozilla.javascript.commonjs.module.Require
import org.mozilla.javascript.commonjs.module.provider.StrongCachingModuleScriptProvider
import org.mozilla.javascript.commonjs.module.provider.UrlModuleSourceProvider
import java.io.File
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListSet
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

@OptIn(ExperimentalContracts::class)
object JSLoader {
    private val triggers = ConcurrentHashMap<ITriggerType, ConcurrentSkipListSet<Trigger>>()

    private val currentModuleName = ThreadLocal<String>()
    private lateinit var moduleScope: Scriptable
    private lateinit var evalScope: Scriptable
    private lateinit var require: ZRequire
    private val requireLock = Any()

    private var mixinLibsLoaded = false
    private var mixinsFinalized = false
    private var nextMixinId = 0
    private val mixinIdMap = mutableMapOf<Int, MixinCallback>()
    private val mixins = mutableMapOf<Mixin, MixinDetails>()

    private val INVOKE_MIXIN_CALL = MethodHandles.lookup().findStatic(
        JSLoader::class.java,
        "invokeMixin",
        MethodType.methodType(Any::class.java, Callable::class.java, Array<Any?>::class.java),
    )

    fun setup(modules: List<Module>, jars: List<URL>) {
        // Ensure all active mixins are invalidated
        // TODO: It would be nice to do this, but it's possible to have a @Redirect or similar
        //       mixin try to call it's handler between when we start loading and when we finish
        //       loading, which would crash. So we need to be smarter about invalidation on load.
        // mixinIdMap.values.forEach(MixinCallback::release)

        JSContextFactory.addAllURLs(jars)

        val cx = JSContextFactory.enterContext()
        moduleScope = ImporterTopLevel(cx)
        evalScope = ImporterTopLevel(cx)
        require = ZRequire(null)
        ModuleRegistry.reset(modules, modules.associate { it.name to createInstance(it, ModuleInstance.State.LIVE) })
        require.install(moduleScope)
        require.install(evalScope)
        JsonStringifyGuard.install(moduleScope)
        JsonStringifyGuard.install(evalScope)
        Context.exit()

        mixinLibsLoaded = false
    }

    private fun createInstance(module: Module, state: ModuleInstance.State) =
        ModuleInstance(module.name, state).also { it.require = ZRequire(it) }

    internal fun loadCopy(module: Module, jars: List<URL>, otherFiles: Collection<URI>): ModuleInstance = wrapInContext {
        JSContextFactory.addAllURLs(jars)

        val copy = createInstance(module, ModuleInstance.State.LOADING)
        val require = copy.require as ZRequire
        try {
            currentModuleName.set(module.name)
            module.metadata.entry?.let { require.loadZModule(module.name, File(module.folder, it).toURI()) }
            otherFiles.filter { File(it).isFile }.forEach { require.loadZModule(it.toString(), it) }
        } catch (e: Throwable) {
            copy.recordFailure(e)
        } finally {
            currentModuleName.remove()
        }
        copy
    }

    internal fun mixinSetup(modules: List<Module>): Map<Mixin, MixinDetails> {
        loadMixinLibs()

        wrapInContext {
            modules.forEach { module ->
                try {
                    val uri = File(module.folder, module.metadata.mixinEntry!!).normalize().toURI()
                    require.loadZModule(uri.toString(), uri)
                } catch (e: Throwable) {
                    e.printTraceToConsole()
                }
            }
        }

        mixinsFinalized = true
        mixinLibsLoaded = true

        return mixins
    }

    fun entrySetup(): Unit = wrapInContext {
        if (!mixinLibsLoaded) {
            loadMixinLibs()
        }

        val moduleProvidedLibs = saveResource(
            "/assets/zjs/js/moduleProvidedLibs.js",
            File(ZJS.MOD_FOLDER, "modules-provided-libs.js"),
        )

        try {
            val script = it.compileString(moduleProvidedLibs, "moduleProvided", 1, null)
            script.exec(it, moduleScope)
            script.exec(it, evalScope)
        } catch (e: Throwable) {
            e.printTraceToConsole()
        }
    }

    fun entryPass(module: Module, entryURI: URI): Unit = wrapInContext {
        try {
            currentModuleName.set(module.name)
            require.loadZModule(module.name, entryURI)
        } catch (e: Throwable) {
            println("Error loading module ${module.name}")
            "Error loading module ${module.name}".printToConsole(LogType.ERROR)
            e.printTraceToConsole()
        } finally {
            currentModuleName.remove()
        }
    }

    @JvmStatic
    fun hasTriggers(type: ITriggerType): Boolean {
        val list = triggers[type]
        return list != null && list.isNotEmpty()
    }

    internal fun execOwned(type: ITriggerType, owners: Collection<ModuleInstance>) {
        val list = triggers[type]?.filter { it.owner in owners } ?: return
        wrapInContext {
            list.forEach { it.trigger(emptyArray()) }
        }
    }

    internal fun removeOwnedTriggers(owners: Collection<ModuleInstance>) {
        triggers.values.forEach { list -> list.removeIf { it.owner in owners } }
    }

    fun exec(type: ITriggerType, args: Array<out Any?>) {
        val list = triggers[type] ?: return
        if (list.isEmpty()) return
        wrapInContext {
            list.forEach { it.trigger(args) }
        }
    }

    fun addTrigger(trigger: Trigger) {
        if (trigger.owner?.state == ModuleInstance.State.RETIRED) return
        triggers.getOrPut(trigger.type, ::ConcurrentSkipListSet).add(trigger)
    }

    fun clearTriggers() {
        triggers.clear()
    }

    fun removeTrigger(trigger: Trigger) {
        triggers[trigger.type]?.remove(trigger)
    }

    // Note: block takes a Context since most caller use it. Context.getContext() is a threadlocal access, so we might
    //       as well avoid it if we can
    internal inline fun <T> wrapInContext(context: Context? = null, crossinline block: (Context) -> T): T {
        contract {
            callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        }

        var cx = context ?: Context.getCurrentContext()
        val missingContext = cx == null
        if (missingContext)
            cx = JSContextFactory.enterContext()

        try {
            return block(cx)
        } finally {
            if (missingContext) Context.exit()
        }
    }

    fun eval(code: String): String? {
        return wrapInContext {
            ScriptRuntime.doTopCall(
                { cx, scope, thisObj, args ->
                    try {
                        ScriptRuntime.toString(cx.evaluateString(scope, code, "<eval>", 1, null))
                    } catch (e: Throwable) {
                        e.printTraceToConsole()
                    }
                },
                it,
                evalScope,
                evalScope,
                emptyArray(),
                true,
            ) as? String
        }
    }

    fun invoke(method: Callable, args: Array<out Any?>, thisObj: Scriptable = moduleScope): Any? {
        return wrapInContext {
            ModuleOwnership.runAs(ModuleOwnership.current() ?: ModuleOwnership.ofFunction(method)) {
                Context.jsToJava(method.call(it, moduleScope, thisObj, args), Any::class.java)
            }
        }
    }

    fun trigger(trigger: Trigger, method: Any, args: Array<out Any?>) {
        try {
            require(method is Callable) { "Need to pass actual function to the register function, not the name!" }
            ModuleOwnership.runAs(trigger.owner) { invoke(method, args) }
        } catch (e: Throwable) {
            e.printTraceToConsole(trigger.errorContext())
            removeTrigger(trigger)
        }
    }

    @JvmStatic
    fun getModulePath(): String? {
        val name = currentModuleName.get() ?: return null
        return File(ZJS.MODULES_FOLDER, name).absolutePath
    }

    @JvmStatic
    fun keepOnReload(name: String, holder: Any): Any {
        val instance = ModuleOwnership.current() ?: return holder
        val running = if (instance.isLoading) ModuleRegistry.live(instance.name) else null
        val kept = running?.kept?.get(name) ?: holder
        instance.kept[name] = kept
        return kept
    }

    private fun loadMixinLibs() {
        val mixinProvidedLibs = saveResource(
            "/assets/zjs/js/mixinProvidedLibs.js",
            File(ZJS.MOD_FOLDER, "mixin-provided-libs.js"),
        )

        wrapInContext {
            try {
                it.evaluateString(
                    moduleScope,
                    mixinProvidedLibs,
                    "mixinProvided",
                    1,
                    null,
                )
            } catch (e: Throwable) {
                e.printTraceToConsole()
            }
        }
    }

    @JvmStatic
    fun mixinIsAttached(id: Int) = mixinIdMap[id]?.method != null

    fun invokeMixinLookup(id: Int): MixinCallback {
        val callback = mixinIdMap[id] ?: error("Unknown mixin id $id for loader ${this::class.simpleName}")

        callback.handle = if (callback.method != null) {
            try {
                require(callback.method is Callable) {
                    "The value passed to MixinCallback.attach() must be a function"
                }

                INVOKE_MIXIN_CALL.bindTo(callback.method)
            } catch (e: Throwable) {
                // This is a pretty vague error, but the trace should make the issue clear
                // since it will include the stack trace from the Mixed-into class
                "Error loading mixin callback".printToConsole()
                e.printTraceToConsole()

                MethodHandles.dropArguments(
                    MethodHandles.constant(Any::class.java, null),
                    0,
                    Array<Any?>::class.java,
                )
            }
        } else {
            null
        }

        return callback
    }

    @JvmStatic
    fun invokeMixin(func: Callable, args: Array<Any?>): Any? = wrapInContext {
            Context.jsToJava(func.call(it, moduleScope, moduleScope, args), Any::class.java)
        }

    fun registerInjector(mixin: Mixin, injector: IInjector): MixinCallback? {
        return if (mixinsFinalized) {
            // We are reprocessing the mixin entry file from a ct reload, so we can
            // just return the existing mixin callback. If none exists, then the user
            // has added a mixin, which requires a reload

            val existing = mixins[mixin]?.injectors?.find { it.injector == injector }
            if (existing != null) {
                existing
            } else {
                ("A new injector mixin was registered at runtime. This will require a restart, and will " +
                    "have no effect until then!").printToConsole()
                null
            }
        } else {
            val id = nextMixinId++
            MixinCallback(id, injector).also {
                mixinIdMap[id] = it
                mixins.getOrPut(mixin, ::MixinDetails).injectors.add(it)
            }
        }
    }

    fun registerFieldWidener(mixin: Mixin, fieldName: String, isMutable: Boolean) {
        if (!mixinsFinalized) {
            mixins.getOrPut(mixin, ::MixinDetails).fieldWideners[fieldName] = isMutable
        }
    }

    fun registerMethodWidener(mixin: Mixin, methodName: String, isMutable: Boolean) {
        if (!mixinsFinalized) {
            mixins.getOrPut(mixin, ::MixinDetails).methodWideners[methodName] = isMutable
        }
    }

    /**
     * Save a resource to the OS's filesystem from inside the jar
     *
     * @param resourceName name of the file inside the jar
     * @param outputFile file to save to
     */
    private fun saveResource(resourceName: String?, outputFile: File): String {
        require(resourceName != null && resourceName != "") {
            "ResourcePath cannot be null or empty"
        }

        val parsedResourceName = resourceName.replace('\\', '/')
        val resource = javaClass.getResourceAsStream(parsedResourceName)
            ?: throw IllegalArgumentException("The embedded resource '$parsedResourceName' cannot be found.")

        val res = resource.bufferedReader().readText()
        FileUtils.write(outputFile, res, Charset.defaultCharset())
        return res
    }

    private class ZRequire(
        private val instance: ModuleInstance?,
    ) : Require(Context.getContext(), moduleScope, createProvider(instance), null, null, false) {
        private val modulesDir = ZJS.MODULES_FOLDER.canonicalFile
        private val modulesBaseUri = modulesDir.toURI()
        private val loaded = ConcurrentHashMap<String, Scriptable>()

        fun loadZModule(cachedName: String, uri: URI): Scriptable =
            getExportedModuleInterface(Context.getContext(), cachedName, uri, modulesBaseUri, false)

        override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable?, args: Array<out Any?>?): Any? {
            val exports = super.call(cx, scope, thisObj, args)
            ModuleLinker.recordImport(thisObj, exports)
            return exports
        }

        override fun getExportedModuleInterface(
            cx: Context,
            id: String,
            uri: URI?,
            base: URI?,
            isMain: Boolean,
        ): Scriptable {
            val resolved = resolveCanonicalFile(id, uri)
                ?: return super.getExportedModuleInterface(cx, id, uri, base, isMain)
            return requireFor(resolved).load(cx, resolved.toURI(), isMain)
        }

        private fun requireFor(file: File): ZRequire {
            val name = ModuleRegistry.moduleOf(file)
            if (name == instance?.name) return this
            if (name == null) return require

            instance?.imports?.add(name)
            return ModuleRegistry.live(name)?.require as ZRequire? ?: require
        }

        private fun load(cx: Context, uri: URI, isMain: Boolean): Scriptable {
            val id = uri.toString()
            loaded[id]?.let { return it }

            synchronized(requireLock) {
                val key = this to id
                loadDepth++
                try {
                    return super.getExportedModuleInterface(cx, id, uri, modulesBaseUri, isMain).also {
                        justLoaded[key] = it
                    }
                } catch (e: Throwable) {
                    justLoaded.remove(key)
                    throw e
                } finally {
                    if (--loadDepth == 0) {
                        justLoaded.forEach { (key, exports) -> key.first.loaded[key.second] = exports }
                        justLoaded.clear()
                    }
                }
            }
        }

        private fun resolveCanonicalFile(id: String, uri: URI?): File? {
            val candidate = if (uri != null && uri.scheme == "file") {
                runCatching { File(uri) }.getOrNull() ?: return null
            } else {
                File(modulesDir, id)
            }
            val file = when {
                candidate.isFile -> candidate
                File("${candidate.path}.js").isFile -> File("${candidate.path}.js")
                candidate.isDirectory && File(candidate, "index.js").isFile -> File(candidate, "index.js")
                else -> return null
            }
            return file.canonicalFile
        }

        companion object {
            private var loadDepth = 0
            private val justLoaded = LinkedHashMap<Pair<ZRequire, String>, Scriptable>()

            private fun createProvider(instance: ModuleInstance?): ModuleScriptProvider {
                val sourceProvider = UrlModuleSourceProvider(listOf(ZJS.MODULES_FOLDER.toURI()), listOf())
                val provider = StrongCachingModuleScriptProvider(sourceProvider)
                return if (instance == null) provider else OwnedScriptProvider(provider, instance)
            }
        }
    }

    private class OwnedScriptProvider(
        private val provider: ModuleScriptProvider,
        private val instance: ModuleInstance,
    ) : ModuleScriptProvider {
        override fun getModuleScript(
            cx: Context,
            moduleId: String,
            moduleUri: URI?,
            baseUri: URI?,
            paths: Scriptable?,
        ): ModuleScript? = recordFailure {
            provider.getModuleScript(cx, moduleId, moduleUri, baseUri, paths)
        }?.let { module ->
            val script = Script { context, scope ->
                ModuleOwnership.tagScope(scope, instance)
                instance.addFile(module.uri, ModuleInstance.LoadedFile(scope as ModuleScope))
                ModuleOwnership.runAs(instance, isLoadingFile = true) {
                    try {
                        recordFailure { module.script.exec(context, scope) }
                    } catch (e: Throwable) {
                        instance.removeFile(module.uri)
                        throw e
                    }
                }
            }
            ModuleScript(script, module.uri, module.base)
        }

        private inline fun <T> recordFailure(block: () -> T): T = try {
            block()
        } catch (e: Throwable) {
            instance.recordFailure(e)
            throw e
        }
    }
}
