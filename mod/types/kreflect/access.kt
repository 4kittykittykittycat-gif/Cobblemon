@file:JvmName("KCallablesJvm")
package kotlin.reflect.jvm
import kotlin.reflect.*
var KCallable<*>.isAccessible: Boolean
    @JvmName("isAccessible") get() = false
    @JvmName("setAccessible") set(value) { (this as? kotlin.reflect.full.Prop<*, *>)?.f?.isAccessible = value }
