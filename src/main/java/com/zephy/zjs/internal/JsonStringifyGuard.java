package com.zephy.zjs.internal;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.ScriptRuntime;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * Replaces JSON.stringify with a wrapper that turns a StackOverflowError into a JS RangeError.
 * <p>
 * A StackOverflowError deep inside NativeJSON loses every JS frame (the JVM keeps only the newest
 * 1024 frames), so nobody can tell which script called JSON.stringify. Catching it here, back at the
 * call site, lets Rhino build a normal script error that points at the calling file and line, and that
 * JS code can catch.
 * <p>
 * This lives in a .java file on purpose: Rhino finds the JS source position by skipping stack frames
 * whose file ends in ".java", so a Kotlin frame here would be reported as the error location.
 */
public final class JsonStringifyGuard extends BaseFunction {
    private static final String MESSAGE =
        "JSON.stringify ran out of stack space: the value probably contains itself (JSON.stringify can't detect " +
        "cycles that go through Java objects, e.g. Minecraft objects) or is nested too deeply";

    private final Function original;

    private JsonStringifyGuard(Scriptable scope, Function original) {
        super(scope, ScriptableObject.getFunctionPrototype(scope));
        this.original = original;
    }

    public static void install(Scriptable scope) {
        Object json = ScriptableObject.getProperty(scope, "JSON");
        if (!(json instanceof Scriptable jsonObj)) return;
        Object stringify = ScriptableObject.getProperty(jsonObj, "stringify");
        if (!(stringify instanceof Function original) || stringify instanceof JsonStringifyGuard) return;
        ScriptableObject.putProperty(jsonObj, "stringify", new JsonStringifyGuard(scope, original));
    }

    @Override
    public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
        try {
            return original.call(cx, scope, thisObj, args);
        } catch (StackOverflowError e) {
            throw ScriptRuntime.rangeError(MESSAGE);
        }
    }

    @Override
    public String getFunctionName() {
        return "stringify";
    }

    @Override
    public int getArity() {
        return 3;
    }

    @Override
    public int getLength() {
        return 3;
    }
}
