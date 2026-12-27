@file:JvmName("ReflectJvmMapping")
package kotlin.reflect.jvm
import java.lang.reflect.Field
import kotlin.reflect.*
@get:JvmName("getJavaField") val KProperty<*>.javaField: Field? get() = (this as? kotlin.reflect.full.Prop<*, *>)?.f
@get:JvmName("getJavaType") val KType.javaType: java.lang.reflect.Type get() = (this as kotlin.jvm.internal.KTypeBase).javaType!!
