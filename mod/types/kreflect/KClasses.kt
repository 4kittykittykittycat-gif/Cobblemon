@file:JvmName("KClasses")
@file:Suppress("UNCHECKED_CAST", "INVISIBLE_MEMBER")
package kotlin.reflect.full

import cobble.rt.Generics
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import kotlin.reflect.*

// The part of kotlin-reflect that Cobblemon uses, on top of Java fields. The real one needs Kotlin's metadata reader, which TeaVM can't run.
internal open class Prop<T, V>(val f: Field) : KProperty1<T, V> {
    override val name: String get() = f.name
    override fun get(receiver: T): V = f.get(receiver) as V
    override fun invoke(p1: T): V = get(p1)
    override fun call(vararg args: Any?): V = f.get(args[0]) as V
    override fun getDelegate(receiver: T): Any? = null
    override val getter: KProperty1.Getter<T, V> = object : KProperty1.Getter<T, V>, KCallable<V> by this { override val property: KProperty1<T, V> get() = this@Prop
        override fun invoke(p1: T): V = this@Prop.get(p1)
        override val isInline get() = false; override val isExternal get() = false; override val isOperator get() = false; override val isInfix get() = false; override val isSuspend get() = false }
    override val isConst get() = false
    override val isLateinit get() = Generics.has(f, "l")
    override val annotations: List<Annotation> get() = Generics.annotations(f).toList()
    override val parameters: List<KParameter> get() = emptyList()
    override val typeParameters: List<KTypeParameter> get() = emptyList()
    override val visibility: KVisibility? get() = null
    override val isFinal get() = true; override val isOpen get() = false; override val isAbstract get() = false; override val isSuspend get() = false
    override fun callBy(args: Map<KParameter, Any?>): V = throw UnsupportedOperationException()
    override val returnType: KType get() = FieldType(f)
    override fun equals(other: Any?) = other is Prop<*, *> && other.f.name == f.name && other.f.declaringClass == f.declaringClass
    override fun hashCode() = f.name.hashCode()
    override fun toString() = "val " + f.declaringClass.name + "." + f.name
}
internal class MutableProp<T, V>(f: Field) : Prop<T, V>(f), KMutableProperty1<T, V> {
    override fun set(receiver: T, value: V) = f.set(receiver, value)
    override val setter: KMutableProperty1.Setter<T, V> = object : KMutableProperty1.Setter<T, V> { override val property: KMutableProperty1<T, V> get() = this@MutableProp
        override fun invoke(p1: T, p2: V) = this@MutableProp.set(p1, p2)
        override fun call(vararg args: Any?) = f.set(args[0], args[1])
        override fun callBy(args: Map<KParameter, Any?>): Unit = throw UnsupportedOperationException()
        override val name get() = "<set-" + f.name + ">"; override val annotations get() = emptyList<Annotation>(); override val parameters get() = emptyList<KParameter>(); override val typeParameters get() = emptyList<KTypeParameter>()
        override val returnType: KType get() = throw UnsupportedOperationException(); override val visibility: KVisibility? get() = null
        override val isFinal get() = true; override val isOpen get() = false; override val isAbstract get() = false
        override val isInline get() = false; override val isExternal get() = false; override val isOperator get() = false; override val isInfix get() = false; override val isSuspend get() = false }
}
// javaType on a KType asks for this interface
internal class FieldType(val f: Field) : kotlin.jvm.internal.KTypeBase {
    override val javaType: java.lang.reflect.Type get() = Generics.field(f)
    override val classifier: KClassifier? get() = f.type.kotlin
    override val arguments: List<KTypeProjection> get() = emptyList()
    override val isMarkedNullable get() = false
    override val annotations: List<Annotation> get() = emptyList()
}
private fun <T : Any> own(c: Class<*>): List<KProperty1<T, *>> = c.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.name.contains('$') }.onEach { it.isAccessible = true }
    .map { if (Generics.has(it, "f")) Prop<T, Any?>(it) else MutableProp<T, Any?>(it) }

@get:JvmName("getDeclaredMemberProperties") val <T : Any> KClass<T>.declaredMemberProperties: Collection<KProperty1<T, *>> get() = own(java)
@get:JvmName("getMemberProperties") val <T : Any> KClass<T>.memberProperties: Collection<KProperty1<T, *>> get() {
    val out = ArrayList<KProperty1<T, *>>(); var c: Class<*>? = java
    while (c != null && c != Any::class.java) { for (p in own<T>(c)) if (out.none { it.name == p.name }) out.add(p); c = c.superclass }
    return out
}
@JvmName("createInstance") fun <T : Any> KClass<T>.createInstance(): T = java.getDeclaredConstructor().newInstance() as T
