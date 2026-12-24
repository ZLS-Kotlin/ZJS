package com.zephy.zjs.internal.launch.generation

import codes.som.koffee.MethodAssembly
import codes.som.koffee.insns.jvm.aconst_null
import com.zephy.zjs.internal.launch.Descriptor
import com.zephy.zjs.internal.launch.ModifyArgs
import com.zephy.zjs.internal.utils.descriptor
import com.zephy.zjs.internal.utils.descriptorString
import org.objectweb.asm.tree.MethodNode
import org.spongepowered.asm.mixin.injection.invoke.arg.Args
import org.spongepowered.asm.mixin.injection.ModifyArgs as SPModifyArgs

internal class ModifyArgsGenerator(
    ctx: GenerationContext,
    id: Int,
    private val modifyArgs: ModifyArgs,
) : InjectorGenerator(ctx, id) {
    override val type = "modifyArgs"

    override fun getInjectionSignature(): InjectionSignature {
        val (mappedMethod, method) = ctx.findMethod(modifyArgs.method)

        val parameters = mutableListOf<Parameter>()
        parameters.add(Parameter(Args::class.descriptor()))
        modifyArgs.locals?.forEach {
            parameters.add(Utils.getParameterFromLocal(it))
        }

        return InjectionSignature(
            mappedMethod,
            parameters,
            Descriptor.Primitive.VOID,
            method.isStatic,
        )
    }

    override fun attachAnnotation(node: MethodNode, signature: InjectionSignature) {
        node.visitAnnotation(SPModifyArgs::class.descriptorString(), true).apply {
            visit("method", listOf(signature.targetMethod.toFullDescriptor()))
            if (modifyArgs.slice != null) {
                visit("slice", Utils.createSliceAnnotation(modifyArgs.slice))
            }
            visit("at", Utils.createAtAnnotation(modifyArgs.at))
            if (modifyArgs.require != null) {
                visit("require", modifyArgs.require)
            }
            if (modifyArgs.expect != null) {
                visit("expect", modifyArgs.expect)
            }
            if (modifyArgs.allow != null) {
                visit("allow", modifyArgs.allow)
            }
            if (modifyArgs.constraints != null) {
                visit("constraints", modifyArgs.constraints)
            }
            visitEnd()
        }
    }

    override fun MethodAssembly.generateNotAttachedBehavior() {
        // This method is expected to leave something on the stack
        aconst_null
    }
}
