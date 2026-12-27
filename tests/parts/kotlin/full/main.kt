package cobbletest
import kotlin.reflect.*
import kotlin.reflect.javaType
import kotlin.reflect.full.*
import kotlin.reflect.jvm.*
@OptIn(ExperimentalStdlibApi::class)
fun main() { language(); gson()
  check("K1 memberProperties names") { Config::class.memberProperties.map { it.name }.toSet() == setOf("maxLevel", "shinyRate", "name", "hidden") }
  check("K2 javaField and annotation") { val c = Config(); Config::class.memberProperties.forEach { p -> val f = p.javaField!!; p.isAccessible = true; f.annotations.forEach { a -> if (a is IntConstraint) f.set(c, (f.get(c) as Int).coerceIn(a.min, a.max)) } }; c.maxLevel == 100 }
  check("K3 getter.call/setter.call") { val d = PlayerData().also { it.starter = null }; val def = PlayerData(); d::class.memberProperties.filterIsInstance<KMutableProperty<*>>().filter { it.getter.call(d) == null }.forEach { it.setter.call(d, it.getter.call(def)) }; d.starter == "none" }
  check("K4 returnType.javaType") { val p = Species::class.declaredMemberProperties.first { it.name == "drops" }; val v = com.google.gson.Gson().fromJson<Any>("""[{"item":"k"}]""", p.returnType.javaType); (v as List<*>)[0] == Drop("k", 100F) }
  check("K5 createInstance") { Info::class.createInstance().weight == 7F }
  println("END failures=$failures") }
