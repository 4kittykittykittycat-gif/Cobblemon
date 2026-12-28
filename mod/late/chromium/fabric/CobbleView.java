package chromium.fabric;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.battle.ClientBattle;
import com.cobblemon.mod.common.client.battle.ClientBattlePokemon;
import com.cobblemon.mod.common.client.storage.ClientPC;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** What the browser tests see of Cobblemon. It only reads, and only while a test asks (see TestView). */
public final class CobbleView {
	private CobbleView() {
	}

	private static String mon(Pokemon p) {
		return p == null ? "null" : "{\"species\":\"" + p.getSpecies().getName() + "\",\"level\":" + p.getLevel() + ",\"hp\":" + p.getCurrentHealth() + ",\"max\":" + p.getHp() + ",\"exp\":" + p.getExperience() + "}";
	}

	public static String json() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return "{}";
		}
		StringBuilder b = new StringBuilder("{\"party\":[");
		String comma = "";
		for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getMyParty().getSlots()) {
			b.append(comma).append(mon(p));
			comma = ",";
		}
		b.append("],\"slot\":").append(CobblemonClient.INSTANCE.getStorage().getSelectedSlot());
		b.append(",\"species\":").append(com.cobblemon.mod.common.api.pokemon.PokemonSpecies.INSTANCE.getSpecies().size());
		int pc = 0;
		for (ClientPC c : CobblemonClient.INSTANCE.getStorage().getPcStores().values()) {
			for (var box : c.getBoxes()) {
				for (Pokemon p : box.getSlots()) {
					pc += p == null ? 0 : 1;
				}
			}
		}
		b.append(",\"pc\":").append(pc).append(",\"world\":[");
		comma = "";
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof PokemonEntity p) {
				b.append(comma).append("{\"species\":\"").append(p.getPokemon().getSpecies().getName()).append("\",\"x\":").append(e.getX()).append(",\"y\":").append(e.getY()).append(",\"z\":").append(e.getZ()).append("}");
				comma = ",";
			}
		}
		b.append("],\"battle\":");
		ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
		if (battle == null) {
			b.append("null");
		} else {
			b.append("{\"choose\":").append(battle.getMustChoose()).append(",\"small\":").append(battle.getMinimised()).append(",\"active\":[");
			comma = "";
			for (var side : battle.getSides()) {
				for (ActiveClientBattlePokemon a : side.getActiveClientBattlePokemon()) {
					ClientBattlePokemon p = a.getBattlePokemon();
					b.append(comma).append(p == null ? "null" : "{\"species\":\"" + p.getSpecies().getName() + "\",\"level\":" + p.getLevel() + ",\"hp\":" + p.getHpValue() + "}");
					comma = ",";
				}
			}
			b.append("]}");
		}
		return b.append("}").toString();
	}
}
