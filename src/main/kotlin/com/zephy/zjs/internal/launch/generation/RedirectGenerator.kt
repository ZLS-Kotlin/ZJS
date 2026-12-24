package com.zephy.zjs.internal.launch.generation

import codes.som.koffee.MethodAssembly
import codes.som.koffee.insns.jvm.aconst_null
import codes.som.koffee.insns.jvm.getfield
import codes.som.koffee.insns.jvm.getstatic
import codes.som.koffee.insns.jvm.invokeinterface
import codes.som.koffee.insns.jvm.invokevirtual
import codes.som.koffee.insns.jvm.putfield
import codes.som.koffee.insns.jvm.putstatic
import codes.som.koffee.insns.sugar.construct
import com.zephy.zjs.api.Mappings
import com.zephy.zjs.internal.launch.At
import com.zephy.zjs.internal.launch.Descriptor
import com.zephy.zjs.internal.launch.Redirect
import com.zephy.zjs.internal.utils.descriptorString
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.MethodNode
import org.spongepowered.asm.mixin.transformer.ClassInfo
import org.spongepowered.asm.mixin.injection.Redirect as SPRedirect

internal class RedirectGenerator(
    ctx: GenerationContext,
    id: Int,
    private val redirect: Redirect,
) : InjectorGenerator(ctx, id) {
    override val type = "redirect"

    override fun getInjectionSignature(): InjectionSignature {
        val (mappedMethod, method) = ctx.findMethod(redirect.method)

        val parameters = mutableListOf<Parameter>()
        val returnType: Descriptor

        when (val atTarget = redirect.at.atTarget) {
            is At.InvokeTarget -> {
                val descriptor = atTarget.descriptor

                if (!isTargetStatic(atTarget)) {
                    parameters.add(Parameter(descriptor.owner!!))
                }
                descriptor.parameters!!.forEach { parameters.add(Parameter(it)) }
                returnType = descriptor.returnType!!
            }
            is At.FieldTarget -> {
                require(atTarget.isStatic != null && atTarget.isGet != null) {
                    "Redirect targeting FIELD expects an opcode value"
                }
                returnType = if (atTarget.isGet) {
                    atTarget.descriptor.type!!
                } else {
                    Descriptor.Primitive.VOID
                }

                if (!atTarget.isStatic) {
                    parameters.add(Parameter(atTarget.descriptor.owner!!))
                }

                if (!atTarget.isGet) {
                    parameters.add(Parameter(atTarget.descriptor.type!!))
                }
            }
            is At.NewTarget -> {
                atTarget.descriptor.parameters?.forEach {
                    parameters.add(Parameter(it))
                }
                returnType = atTarget.descriptor.type
            }
            else -> error("Invalid target type ${atTarget.targetName} for Redirect inject")
        }

        redirect.locals?.forEach {
            parameters.add(Utils.getParameterFromLocal(it))
        }

        return InjectionSignature(
            mappedMethod,
            parameters,
            returnType,
            method.isStatic,
        )
    }

    private fun isTargetStatic(target: At.InvokeTarget): Boolean {
        val owner = target.descriptor.owner!!
        val targetClass = Mappings.getMappedClass(owner.descriptor()) ?: error("Unknown class $owner")
        return Utils.findMethod(targetClass, target.descriptor).second.isStatic
    }

    override fun attachAnnotation(node: MethodNode, signature: InjectionSignature) {
        node.visitAnnotation(SPRedirect::class.descriptorString(), true).apply {
            visit("method", signature.targetMethod.toFullDescriptor())
            if (redirect.slice != null) {
                visit("slice", Utils.createSliceAnnotation(redirect.slice))
            }
            visit("at", Utils.createAtAnnotation(redirect.at))
            if (redirect.require != null) {
                visit("require", redirect.require)
            }
            if (redirect.expect != null) {
                visit("expect", redirect.expect)
            }
            if (redirect.allow != null) {
                visit("allow", redirect.allow)
            }
            if (redirect.constraints != null) {
                visit("constraints", redirect.constraints)
            }
            visitEnd()
        }
    }

    override fun MethodAssembly.generateNotAttachedBehavior() {
        val parameters = signature.parameters.filter { it.local == null }

        when (val target = redirect.at.atTarget) {
            is At.FieldTarget -> {
                parameters.indices.forEach { generateParameterLoad(it) }

                val owner = target.descriptor.owner!!.toType()
                val name = target.descriptor.name
                val type = target.descriptor.type!!.toType()

                if (target.isGet!!) {
                    if (target.isStatic!!) {
                        getstatic(owner, name, type)
                    } else {
                        getfield(owner, name, type)
                    }
                } else {
                    if (target.isStatic!!) {
                        putstatic(owner, name, type)
                    } else {
                        putfield(owner, name, type)
                    }

                    // Must leave something on the stack to pop
                    aconst_null
                }
            }
            is At.InvokeTarget -> {
                parameters.indices.forEach { generateParameterLoad(it) }

                val owner = target.descriptor.owner!!.toType()
                val name = target.descriptor.name
                val returnType = target.descriptor.returnType!!.toType()
                val parameterTypes = target.descriptor.parameters!!.map { it.toType() }.toTypedArray()
                val isInterface = ClassInfo.forName(owner.internalName)?.isInterface == true

                if (isTargetStatic(target)) {
                    node.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        owner.internalName,
                        name,
                        Type.getMethodDescriptor(returnType, *parameterTypes),
                        isInterface,
                    )
                } else if (isInterface) {
                    invokeinterface(owner, name, returnType, *parameterTypes)
                } else {
                    invokevirtual(owner, name, returnType, *parameterTypes)
                }

                if (returnType == Type.VOID_TYPE) {
                    // Must leave something on the stack to pop
                    aconst_null
                }
            }
            is At.NewTarget -> {
                construct(
                    target.descriptor.type.toType(),
                    *parameters.map { it.descriptor.toType() }.toTypedArray(),
                ) {
                    parameters.indices.forEach { generateParameterLoad(it) }
                }
            }
            else -> error("unreachable")
        }
    }
}
