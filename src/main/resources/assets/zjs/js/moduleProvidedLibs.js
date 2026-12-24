(function(global) {
    global.Mappings = com.zephy.zjs.api.Mappings;

    function getJavaType(clazz) {
        const mappedName = (Mappings.mapClassName(clazz) ?? clazz).replaceAll("/", ".");
        return mappedName.split(".").reduce((pkg, part) => pkg?.[part], Packages);
    }

    const Class = getJavaType("java.lang.Class");

    function getJavaClass(clazz) {
        const type = getJavaType(clazz);
        if (!(type.class instanceof Class))
            throw new Error(`Unknown class: ${clazz}`);
        return type;
    }

    global.Java = {
        type: getJavaType,
        class: getJavaClass,
    };

    global.sync = (func, lock) => new org.mozilla.javascript.Synchronizer(func, lock);

    global.setTimeout = function (func, delay) {
        new Thread(function () {
            Thread.sleep(delay);
            func();
        }).start();
    };

    const getClassName = path => path.substring(path.lastIndexOf('.') + 1)

    function loadClass(path, className = getClassName(path)) {
        global[className] = Java.class(path);
    }

    // Minecraft
    loadClass("net.minecraft.world.entity.EquipmentSlot");
    loadClass("net.minecraft.world.item.component.ItemLore");
    loadClass("net.minecraft.client.player.RemotePlayer");
    loadClass("net.minecraft.world.item.Items");
    loadClass("net.minecraft.core.component.DataComponents");
    loadClass("net.minecraft.world.item.component.CustomData");
    loadClass("net.minecraft.world.item.component.DyedItemColor");
    loadClass("net.minecraft.nbt.CompoundTag");
    loadClass("net.minecraft.nbt.Tag");
    loadClass("net.minecraft.nbt.ByteArrayTag");
    loadClass("net.minecraft.nbt.ByteTag");
    loadClass("net.minecraft.nbt.DoubleTag");
    loadClass("net.minecraft.nbt.FloatTag");
    loadClass("net.minecraft.nbt.IntArrayTag");
    loadClass("net.minecraft.nbt.IntTag");
    loadClass("net.minecraft.nbt.LongArrayTag");
    loadClass("net.minecraft.nbt.LongTag");
    loadClass("net.minecraft.nbt.ShortTag");
    loadClass("net.minecraft.nbt.StringTag");
    loadClass("net.minecraft.nbt.CollectionTag");
    loadClass("net.minecraft.nbt.ListTag");
    loadClass("net.minecraft.nbt.NbtIo");
    loadClass("net.minecraft.nbt.NbtAccounter");
    loadClass("net.minecraft.nbt.TagParser");
    loadClass("net.minecraft.nbt.NbtOps");
    loadClass("net.minecraft.world.level.block.WallSignBlock");
    loadClass("net.minecraft.world.level.block.entity.SignBlockEntity");

    // ZJS
    loadClass("com.zephy.zjs.api.client.Client");
    loadClass("com.zephy.zjs.api.client.FileLib");
    loadClass("com.zephy.zjs.api.client.KeyBind");
    loadClass("com.zephy.zjs.api.client.MathLib");
    loadClass("com.zephy.zjs.api.client.Settings");
    loadClass("com.zephy.zjs.api.client.ZPlayer");
    loadClass("com.zephy.zjs.api.client.ZSound");

    loadClass("com.zephy.zjs.api.commands.DynamicCommands", "Commands");
    loadClass("com.zephy.zjs.api.commands.RootCommand", "RootCommand");

    loadClass("com.zephy.zjs.api.entity.PlayerMP");
    loadClass("com.zephy.zjs.api.entity.ZBlockEntity");
    loadClass("com.zephy.zjs.api.entity.ZEntity");
    loadClass("com.zephy.zjs.api.entity.ZSign");
    loadClass("com.zephy.zjs.api.entity.ZTeam");

    loadClass("com.zephy.zjs.api.inventory.nbt.NBT");
    loadClass("com.zephy.zjs.api.inventory.nbt.NBTBase");
    loadClass("com.zephy.zjs.api.inventory.nbt.NBTTagCompound");
    loadClass("com.zephy.zjs.api.inventory.nbt.NBTTagList");

    loadClass("com.zephy.zjs.api.inventory.Inventory");
    loadClass("com.zephy.zjs.api.inventory.ItemType");
    loadClass("com.zephy.zjs.api.inventory.ZItem");
    loadClass("com.zephy.zjs.api.inventory.ZSlot");

    loadClass("com.zephy.zjs.api.message.ChatLib");
    loadClass("org.zephy.zcore.TextComponent");

    loadClass("com.zephy.zjs.api.render.Gui");
    loadClass("com.zephy.zjs.api.render.Text");

    loadClass("org.zephy.zrenderlib.renderstates.GradientGUIRenderState");
    loadClass("org.zephy.zrenderlib.renderstates.GUIRenderState");
    loadClass("org.zephy.zrenderlib.renderstates.TexturedGUIRenderState");

    loadClass("org.zephy.zrenderlib.AdvancedDrawContext");
    loadClass("org.zephy.zrenderlib.BaseGUIRenderer");
    loadClass("org.zephy.zrenderlib.BaseWorldRenderer");
    loadClass("org.zephy.zrenderlib.DrawMode");
    loadClass("org.zephy.zrenderlib.GUIEntityRenderer");
    loadClass("org.zephy.zrenderlib.GUIRenderer");
    loadClass("org.zephy.zrenderlib.HudRenderLayer");
    loadClass("org.zephy.zrenderlib.Image");
    loadClass("org.zephy.zrenderlib.PipelineBuilder");
    loadClass("org.zephy.zrenderlib.RenderLayers");
    loadClass("org.zephy.zrenderlib.RenderPipelines");
    loadClass("org.zephy.zrenderlib.RenderSnippet");
    loadClass("org.zephy.zrenderlib.RenderUtils");
    loadClass("org.zephy.zrenderlib.TemporaryTextureAllocator");
    loadClass("org.zephy.zrenderlib.UMatrixStack");
    loadClass("org.zephy.zrenderlib.UScreen");
    loadClass("org.zephy.zrenderlib.VertexFormat");
    loadClass("org.zephy.zrenderlib.WorldRenderer");
    loadClass("org.zephy.zrenderlib.ZRenderLib");

    loadClass("org.zephy.zcore.ZCore", "ZCoreKt");
    (function () {
        const ItemUtils = Java.class("org.zephy.zcore.ItemUtils");
        const toJS = Java.class("com.zephy.zjs.internal.engine.JSValues").toJS;
        const ZItemUtils = {};
        for (const key in ItemUtils)
            ZItemUtils[key] = ItemUtils[key];
        ["getItemStackNBTObject", "convertNBTToNBTObject", "getValueOfNBTTag", "getReadableNBTDump"].forEach(name => {
            const method = ItemUtils[name];
            ZItemUtils[name] = function () {
                return toJS(method.apply(ItemUtils, arguments));
            };
        });
        global.ZItemUtils = ZItemUtils;
    })();
    loadClass("org.zephy.zcore.TextUtils", "ZTextUtils");
    loadClass("org.zephy.zcore.FormatUtils", "ZFormatUtils");
    loadClass("org.zephy.zcore.LRUCacheMap", "ZLRUCacheMap");

    loadClass("org.zephy.znbt.ZNBT");
    loadClass("org.zephy.zlore.ZLore");

    // For module authors to use with custom triggers
    loadClass("com.zephy.zjs.api.triggers.CancellableEvent");
    loadClass("com.zephy.zjs.api.triggers.ChatTrigger");
    loadClass("com.zephy.zjs.api.triggers.ClassFilterTrigger");
    loadClass("com.zephy.zjs.api.triggers.CommandTrigger");
    loadClass("com.zephy.zjs.api.triggers.EventTrigger");
    loadClass("com.zephy.zjs.api.triggers.RegularTrigger");
    loadClass("com.zephy.zjs.api.triggers.StepTrigger");
    loadClass("com.zephy.zjs.api.triggers.Trigger");
    loadClass("com.zephy.zjs.api.triggers.TriggerType");

    loadClass("com.zephy.zjs.api.vec.Vec2f");
    loadClass("com.zephy.zjs.api.vec.Vec3f");
    loadClass("com.zephy.zjs.api.vec.Vec3i");

    loadClass("com.zephy.zjs.api.world.block.BlockFace");
    loadClass("com.zephy.zjs.api.world.block.ZBlock");
    loadClass("com.zephy.zjs.api.world.block.ZBlockPos");
    loadClass("com.zephy.zjs.api.world.block.ZBlockType");

    loadClass("com.zephy.zjs.api.world.BossBars");
    loadClass("com.zephy.zjs.api.world.Scoreboard");
    loadClass("com.zephy.zjs.api.world.Server");
    loadClass("com.zephy.zjs.api.world.TabList");
    loadClass("com.zephy.zjs.api.world.World");
    loadClass("com.zephy.zjs.api.world.ZChunk");

    loadClass("com.zephy.zjs.ZJS", "ZJS");
    loadClass("com.zephy.zjs.engine.Register", "TriggerRegister");
    loadClass("com.zephy.zjs.engine.WrappedThread", "Thread");
    global.Priority = Java.class("com.zephy.zjs.api.triggers.Trigger").Priority;
    global.Console = Java.type("com.zephy.zjs.engine.Console").INSTANCE;

    // Misc
    loadClass("org.zephy.zkeys.ZKeys");
    loadClass("java.util.ArrayList");
    loadClass("java.util.HashMap");
    loadClass("java.nio.file.Paths");
    loadClass("java.nio.file.Files");
    loadClass("java.io.File", "JavaFile");
    loadClass("java.util.zip.ZipInputStream");
    loadClass("java.io.FileInputStream");
    loadClass("java.io.FileOutputStream");
    loadClass("java.lang.reflect.Array", "JavaArray");
    loadClass("java.lang.Byte");
    loadClass("java.lang.System");
    loadClass("java.util.concurrent.CountDownLatch");
    loadClass("java.util.concurrent.atomic.AtomicInteger");
    loadClass("java.util.concurrent.atomic.AtomicReference");
    loadClass("java.util.concurrent.Executors");
    loadClass("java.awt.Desktop");
    loadClass("java.net.URL", "JavaURL");
    loadClass("java.net.URI");
    loadClass("java.awt.Color");
    loadClass("java.lang.Class");
    loadClass("java.util.UUID");
    loadClass("javax.net.ssl.SSLContext");
    loadClass("javax.net.ssl.TrustManagerFactory");
    loadClass("java.security.KeyStore");
    loadClass("java.security.cert.CertificateFactory");
    loadClass("java.io.DataInputStream");
    loadClass("java.io.DataOutputStream");
    loadClass("java.io.ByteArrayInputStream");
    loadClass("java.io.ByteArrayOutputStream");
    loadClass("java.io.InputStreamReader");
    loadClass("java.io.OutputStreamWriter");
    loadClass("java.util.zip.GZIPInputStream");
    loadClass("java.io.BufferedReader");
    loadClass("java.net.URLEncoder");
    loadClass("java.net.URLConnection");
    loadClass("net.fabricmc.loader.api.FabricLoader");
    loadClass("java.io.FileReader");
    loadClass("java.util.Base64");
    loadClass("java.nio.file.StandardCopyOption");
    loadClass("java.lang.reflect.Field");
    loadClass("java.lang.reflect.Method");
    loadClass("java.util.Timer");
    loadClass("java.util.TimerTask");
    loadClass("java.util.zip.Inflater");
    loadClass("java.util.zip.Deflater");

    // GL
    loadClass("org.lwjgl.opengl.GL11");
    loadClass("org.lwjgl.opengl.GL12");
    loadClass("org.lwjgl.opengl.GL13");
    loadClass("org.lwjgl.opengl.GL14");
    loadClass("org.lwjgl.opengl.GL15");
    loadClass("org.lwjgl.opengl.GL20");
    loadClass("org.lwjgl.opengl.GL21");
    loadClass("org.lwjgl.opengl.GL30");
    loadClass("org.lwjgl.opengl.GL31");
    loadClass("org.lwjgl.opengl.GL32");
    loadClass("org.lwjgl.opengl.GL33");
    loadClass("org.lwjgl.opengl.GL40");
    loadClass("org.lwjgl.opengl.GL41");
    loadClass("org.lwjgl.opengl.GL42");
    loadClass("org.lwjgl.opengl.GL43");
    loadClass("org.lwjgl.opengl.GL44");
    loadClass("org.lwjgl.opengl.GL45");

    global.cancel = event => {
        if (event instanceof CancellableEvent) {
            event.setCanceled(true);
        } else if (event instanceof org.spongepowered.asm.mixin.injection.callback.CallbackInfo) {
            event.cancel();
        } else {
            throw new TypeError("event must be a CancellableEvent, CallbackInfo, or CallbackInfoReturnable")
        }
    };

    global.register = (type, method) => TriggerRegister.register(type, method);
    global.createCustomTrigger = name => TriggerRegister.createCustomTrigger(name);

    // String prototypes
    String.prototype.addFormatting = function () {
        return ChatLib.addColor(this);
    };

    String.prototype.addColor = String.prototype.addFormatting;

    String.prototype.removeFormatting = function () {
        return ChatLib.removeFormatting(this);
    };

    String.prototype.replaceFormatting = function () {
        return ChatLib.replaceFormatting(this);
    };

    // animation
    global.easeOut = (start, finish, speed, jump = 1) => {
        if (Math.floor(Math.abs(finish - start) / jump) > 0)
            return start + (finish - start) / speed;
        return finish;
    };

    Number.prototype.easeOut = function (to, speed, jump) {
        return easeOut(this, to, speed, jump);
    };

    global.easeColor = (start, finish, speed, jump) => RenderUtils.getColor(
        easeOut((start >> 16) & 0xFF, (finish >> 16) & 0xFF, speed, jump),
        easeOut((start >> 8) & 0xFF, (finish >> 8) & 0xFF, speed, jump),
        easeOut(start & 0xFF, finish & 0xFF, speed, jump),
        easeOut((start >> 24) & 0xFF, (finish >> 24) & 0xFF, speed, jump)
    );

    Number.prototype.easeColor = function (to, speed, jump) {
        return easeColor(this, to, speed, jump);
    };

    const LogType = com.zephy.zjs.engine.LogType;

    global.print = function (toPrint, color = null) {
        println(toPrint, color, "");
    }

    global.println = function (toPrint, color = null, end = "\n") {
        if (toPrint === null) {
            toPrint = "null";
        } else if (toPrint === undefined) {
            toPrint = "undefined";
        }

        Console.println(toPrint, LogType.INFO, end, color);
    };

    global.getModulePath = function getModulePath() {
        return com.zephy.zjs.internal.engine.JSLoader.getModulePath();
    };

    /**
     * @fileoverview console.js
     * Implementation of the whatwg/console namespace for the Nashorn script engine.
     * Ported to CT/Rhino
     * See https://console.spec.whatwg.org
     *
     * @author https://github.com/fmartin5
     *
     * @license AGPL-3.0
     *
     * @environment Nashorn on JDK 9
     *
     * @globals es5
     *
     * @syntax es5 +arrow-functions +const +for-of +let
     *
     * @members
     * config (non-standard)
     * assert
     * clear
     * count
     * debug
     * dir
     * dirxml
     * error
     * group
     * groupCollapsed
     * groupEnd
     * info
     * log
     * table
     * time
     * timeEnd
     * trace
     * warn
     */

    (function (globalObject, factory) {
        Object.defineProperty(globalObject, "console", {
            "writable": true,
            "configurable": true,
            "enumerable": false,
            "value": factory()
        });
    }(global, function factory() {
        const console = {};

        console.config = {
            "indent": " | ",
            "showMilliseconds": false,
            "showMessageType": false,
            "showTimeStamp": false,
            "useColors": false,
            "colorsByLogLevel": {
                "error": "",
                "log": "",
                "info": "",
                "warn": ""
            }
        };

        // An object holding local data and functions.
        const _ = {};

        // The following line can be commented out in development for debugging purposes.
        // console._ = _;

        _.counters = {};

        _.defaultStringifier = function (anyValue) {
            // noinspection FallThroughInSwitchStatementJS
            switch (typeof anyValue) {
                case "function":
                    return "[object Function(" + anyValue.length + ")]";
                case "object": {
                    if (Array.isArray(anyValue)) return "[object Array(" + anyValue.length + ")]";
                }
            }
            return String(anyValue);
        };

        _.formats = {
            "%d": (x) => typeof x === "symbol" ? NaN : parseInt(x),
            "%f": (x) => typeof x === "symbol" ? NaN : parseFloat(x),
            "%i": (x) => typeof x === "symbol" ? NaN : parseInt(x),
            "%s": (x) => String(x),
            "%%": (x) => "%",
            // @todo Implement less trivial behaviors for the following format specifiers.
            "%c": (x) => String(x),
            "%o": (x) => String(x),
            "%O": (x) => String(x)
        };

        _.indentLevel = 0;
        _.lineSep = java.lang.System.getProperty("line.separator");
        _.timers = {};


        // Formatter
        _.formatArguments = function (args) {
            const rv = [];
            for (let i = 0; i < args.length; i++) {
                const arg = args[i];
                if (typeof arg === "string") {
                    rv.push(arg.replace(/%[cdfiosO%]/g, (match) => {
                        if (match === "%%") return "%";
                        return ++i in args ? _.formats[match](args[i]) : match;
                    }));
                } else {
                    rv.push(String(arg));
                }
            }
            return rv.join(" ");
        };

        _.formatObject = function (object) {
            const sep = _.lineSep;
            return _.defaultStringifier(object) + (" {" + sep + " ") + Object.keys(object).map(key =>
                _.defaultStringifier(key) + ": " + _.defaultStringifier(object[key])).join("," + sep + " ") + (sep + "}");
        };

        _.makeTimeStamp = function () {
            if (console.config.showMilliseconds) {
                const date = new Date();
                return date.toLocaleTimeString() + "," + date.getMilliseconds();
            }
            return new Date().toLocaleTimeString();
        };


        // Printer
        _.printlnWarn = function (s) {
            Console.println(s, LogType.WARN);
        };

        _.printLineToStdErr = function (s) {
            Console.println(s, LogType.ERROR);
        };

        _.printLineToStdOut = function (s) {
            Console.println(s);
        };


        _.repeat = (s, n) => new Array(n + 1).join(s);


        // Logger
        _.writeln = function (msgType, msg) {
            if (arguments.length < 2) return;
            const showMessageType = console.config.showMessageType;
            const showTimeStamp = console.config.showTimeStamp;
            const msgTypePart = showMessageType ? msgType : "";
            const timeStampPart = showTimeStamp ? _.makeTimeStamp() : "";
            const prefix = (showMessageType || showTimeStamp
                ? "[" + msgTypePart + (msgTypePart && timeStampPart ? " - " : "") + timeStampPart + "] "
                : "");
            const indent = (_.indentLevel > 0
                ? _.repeat(console.config.indent, _.indentLevel)
                : "");
            switch (msgType) {
                case "assert":
                case "error": {
                    _.printLineToStdErr(prefix + indent + msg);
                    break;
                }
                case "warn": {
                    _.printlnWarn(prefix + indent + msg);
                    break;
                }
                default: {
                    _.printLineToStdOut(prefix + indent + msg);
                }
            }
        };


        /**
         * Tests whether the given expression is true. If not, logs a message with the visual "error" representation.
         */
        console.assert = function assert(booleanValue, arg) {
            if (!!booleanValue) return;
            const defaultMessage = "assertion failed";
            if (arguments.length < 2) return _.writeln("assert", defaultMessage);
            if (typeof arg !== "string") return _.writeln("assert", _.formatArguments([defaultMessage, arg]));
            _.writeln("assert", (defaultMessage + ": " + arg));
        };


        /**
         * Clears the console.
         * Works by invoking `cmd /c cls` on Windows and `clear` on other OSes.
         */
        console.clear = function clear() {
            try {
                Console.clearConsole();
            } catch (_) {
                // Pass
            }
        };


        /**
         * Prints the number of times that 'console.count()' was called with the same label.
         */
        console.count = function count(label = "default") {
            label = String(label);
            if (!(label in _.counters)) _.counters[label] = 0;
            _.counters[label]++;
            _.writeln("count", label + ": " + _.counters[label]);
        };


        /**
         * Logs a message, with a visual "debug" representation.
         * @todo Optionally include some information for debugging, like the file path or line number where the call occurred from.
         */
        console.debug = function debug(...args) {
            const s = _.formatArguments(args);
            _.writeln("debug", s);
        };

        /**
         * Logs a listing of the properties of the given object.
         * @todo Use the `options` argument.
         */
        console.dir = function dir(arg, options) {
            if (Object(arg) === arg) {
                _.writeln("dir", _.formatObject(arg));
                return;
            }
            _.writeln("dir", _.defaultStringifier(arg));
        };


        /**
         * Logs a space-separated list of formatted representations of the given arguments,
         * using DOM tree representation whenever possible.
         */
        console.dirxml = function dirxml(...args) {
            const list = [];
            args.forEach((arg) => {
                if (Object(arg) === arg) list.push(_.formatObject(arg));
                else list.push(_.defaultStringifier(arg));
            });
            _.writeln("dirxml", list.join(" "));
        };


        /**
         * Logs a message with the visual "error" representation.
         * @todo Optionally include some information for debugging, like the file path or line number where the call occurred from.
         */
        console.error = function error(...args) {
            const s = _.formatArguments(args);
            _.writeln("error", s);
        };


        /**
         * Logs a message as a label for and opens a nested block to indent future messages sent.
         * Call console.groupEnd() to close the block.
         * Representation of block is up to the platform,
         * it can be an interactive block or just a set of indented sub messages.
         */
        console.group = function group(...args) {
            if (args.length) {
                const s = _.formatArguments(args);
                _.writeln("group", s);
            }
            _.indentLevel++;
        };


        console.groupCollapsed = function groupCollapsed(...args) {
            console.group([]);
        };


        /**
         * Closes the most recently opened block created by a call
         * to 'console.group()' or 'console.groupCollapsed()'.
         */
        console.groupEnd = function groupEnd() {
            if (_.indentLevel < 1) return;
            _.indentLevel--;
        };


        /**
         * Logs a message with the visual "info" representation.
         */
        console.info = function info(...args) {
            const s = _.formatArguments(args);
            _.writeln("info", s);
        };


        /**
         * Logs a message with the visual "log" representation.
         */
        console.log = function log(...args) {
            const s = _.formatArguments(args);
            _.writeln("log", s);
        };


        console.time = function time(label = "default") {
            label = String(label);
            if (label in _.timers) return;
            _.timers[label] = Date.now();
        };


        /**
         * Stops a timer created by a call to `console.time(label)` and logs the elapsed time.
         */
        console.timeEnd = function timeEnd(label = "default") {
            label = String(label);
            const milliseconds = Date.now() - _.timers[label];
            delete _.timers[label];

            _.writeln("timeEnd", label + ": " + milliseconds + " ms");
        };


        /**
         * Logs a stack trace for where the call occurred from, using the given arguments as a label.
         */
        console.trace = function trace(...args) {
            const label = "Trace" + (args.length > 0 ? ": " + _.formatArguments(args) : "");
            const e = new Error();
            Error.captureStackTrace(e, trace);
            // Replaces the first line by our label.
            const s = label + "\n" + e.stack;
            _.writeln("trace", s);
        };


        /**
         * @todo Logs a tabular representation of the given data.
         * Fall back to just logging the argument if it can’t be parsed as tabular.
         */
        console.table = function table(tabularData, properties) {
            console.log(tabularData);
        };


        /**
         * Logs a message with the visual "warning" representation.
         */
        console.warn = function warn(...args) {
            const s = _.formatArguments(args);
            _.writeln("warn", s);
        };

        return console;
    }));
})(this);
