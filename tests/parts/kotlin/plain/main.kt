package cobbletest
import java.lang.reflect.*
fun fieldsOf(c: Class<*>): List<Field> = generateSequence<Class<*>>(c) { it.superclass }.takeWhile { it != Any::class.java }.flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.toList()
fun main() { fieldProbe(); language(); gson()
  check("R1 config limits by annotation") { val c = Config(); for (f in fieldsOf(Config::class.java)) { val a = f.getAnnotation(IntConstraint::class.java) ?: continue; f.set(c, (f.get(c) as Int).coerceIn(a.min, a.max)) }; c.maxLevel == 100 }
  check("R2 player data: fill missing") { val d = PlayerData().also { it.keyItems = null; it.starter = null }; val def = PlayerData(); fieldsOf(PlayerData::class.java).filter { it.get(d) == null }.forEach { it.set(d, it.get(def)) }; d.starter == "none" && d.keyItems == mutableSetOf("default") }
  check("R3 species additions: type of a field") { val f = fieldsOf(Species::class.java).first { it.name == "drops" }; val v = com.google.gson.Gson().fromJson<Any>("""[{"item":"k"}]""", f.genericType); val s = Species(); f.set(s, v); s.drops[0].item == "k" }
  check("R4 make an instance") { val f = ::Info; f().weight == 7F }
  println("END failures=$failures") }
