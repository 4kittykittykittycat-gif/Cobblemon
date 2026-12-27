package cobbletest
import com.google.gson.*
import com.google.gson.reflect.TypeToken
@Retention(AnnotationRetention.RUNTIME) @Target(AnnotationTarget.FIELD) annotation class IntConstraint(val min: Int, val max: Int)
class Config { @IntConstraint(1, 100) var maxLevel = 500; var shinyRate = 8192F; var name = "cfg"; private var hidden: String? = null; fun hidden() = hidden }
enum class Stat { HP, ATTACK }
data class Drop(val item: String = "", val percentage: Float = 100F)
data class Form(val name: String = "Normal", val types: List<String> = emptyList())
class Species { var name: String = "x"; val baseStats = hashMapOf<Stat, Int>(); var labels: HashSet<String> = hashSetOf(); var drops: MutableList<Drop> = mutableListOf(); var forms: MutableList<Form> = mutableListOf()
  var moves: Map<String, List<Int>> = mapOf(); var baseScale = 1F; val pokedex = mutableListOf<String>(); @Transient lateinit var later: String; private var secret: Boolean = false; fun secret() = secret }
class PlayerData { var starter: String? = "none"; var keyItems: MutableSet<String>? = mutableSetOf("default"); var advancement: Drop? = Drop("a", 1F) }
open class Info { var weight = 7F }
class Info2 : Info()
sealed class Action { data class Move(val n: Int) : Action(); object Pass : Action() }
var failures = 0
fun check(name: String, f: () -> Any?) { val r = try { f() } catch (e: Throwable) { "THREW ${e::class.java.name}: ${e.message}" }
  val ok = r == true; if (!ok) failures++; println((if (ok) "PASS " else "FAIL ") + name + (if (ok) "" else "  -> $r")) }
val JSON = """{"name":"Pikachu","baseStats":{"HP":35,"ATTACK":55},"labels":["gen1","electric"],"drops":[{"item":"minecraft:glowstone","percentage":50.0}],"forms":[{"name":"Alola","types":["electric","psychic"]}],"moves":{"level":[1,5,9]},"baseScale":0.75,"pokedex":["a","b"],"secret":true}"""
inline fun <reified T> Gson.fromJsonT(s: String): T = fromJson(s, object : TypeToken<T>() {}.type)
val late by lazy { "lazy" }
fun language() {
  check("data class copy/equals/toString") { val a = Drop("x", 2F).copy(percentage = 3F); a == Drop("x", 3F) && a.toString() == "Drop(item=x, percentage=3.0)" }
  check("sealed when, smart cast") { val a: Action = Action.Move(3); when (a) { is Action.Move -> a.n == 3; Action.Pass -> false } }
  check("lazy delegate") { late == "lazy" }
  check("sequence (coroutine machine)") { sequence { var a = 1; while (true) { yield(a); a *= 2 } }.take(10).toList() == listOf(1,2,4,8,16,32,64,128,256,512) }
  check("collections and strings") { (1..5).map { it * it }.groupBy { it % 2 == 0 }.mapValues { it.value.sum() } == mapOf(false to 35, true to 20) && "a_b".replace("_", "").replaceFirstChar(Char::uppercase) == "Ab" }
  check("Regex groups") { Regex("(\\w+)=(\\d+)").find("lvl=50")!!.destructured.let { (a, b) -> a == "lvl" && b == "50" } }
  check("kotlin.random, UUID") { kotlin.random.Random(5).nextInt(10) in 0..9 && java.util.UUID.fromString("7c6c2fd7-34f2-699b-687c-0e4206e82efb").toString().startsWith("7c6c") }
  check("::class as map key") { val m = mapOf(Action.Move::class to "m", Action.Pass::class to "p"); val a: Action = Action.Move(1); m[a::class] == "m" }
  check("::class.simpleName") { Drop()::class.simpleName == "Drop" }
  check("::class.qualifiedName") { Drop()::class.qualifiedName == "cobbletest.Drop" }
  check("property reference get/set") { val s = Species(); val p = Species::name; p.set(s, "n"); p.get(s) == "n" && p.name == "name" }
  check("constructor reference") { val f: (String, Float) -> Drop = ::Drop; f("q", 1F).item == "q" }
}
fun gson() {
  val g = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().registerTypeAdapter(Stat::class.java, JsonDeserializer<Stat> { j, _, _ -> Stat.valueOf(j.asString) }).create()
  check("Gson species: simple fields") { val s = g.fromJson(JSON, Species::class.java); s.name == "Pikachu" && s.baseScale == 0.75F && s.secret() }
  check("Gson species: lists of classes") { val s = g.fromJson(JSON, Species::class.java); s.drops[0].item == "minecraft:glowstone" && s.forms[0].types[1] == "psychic" }
  check("Gson species: enum map") { g.fromJson(JSON, Species::class.java).baseStats[Stat.ATTACK] == 55 }
  check("Gson species: map of lists, set") { val s = g.fromJson(JSON, Species::class.java); s.moves["level"]!![2] == 9 && "gen1" in s.labels && s.pokedex.size == 2 }
  check("Gson TypeToken list") { g.fromJsonT<List<Drop>>("""[{"item":"z","percentage":3}]""")[0].item == "z" }
  check("Gson write and read back") { val s = g.fromJson(JSON, Species::class.java); val t = g.fromJson(g.toJson(s), Species::class.java); t.name == s.name && t.drops == s.drops && t.baseStats == s.baseStats }
  check("Gson keeps defaults") { g.fromJson("{}", Config::class.java).name == "cfg" }
}
fun fieldProbe() { val s = Species(); for (f in Species::class.java.declaredFields) { f.isAccessible = true; val r = try { val v = f.get(s); try { f.set(s, v); "ok" } catch (e: Throwable) { "set ${e::class.java.name}" } } catch (e: Throwable) { "get ${e::class.java.name}" }; println("FIELD ${f.name} mod=${f.modifiers} $r") } }
