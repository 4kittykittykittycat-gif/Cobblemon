package com.cobblemon.mod.common.battles.runner.graal;

import chromium.fabric.FabricStart;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.battles.BagItems;
import com.cobblemon.mod.common.battles.ShowdownInterpreter;
import com.cobblemon.mod.common.battles.runner.ShowdownService;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.Map;
import java.util.UUID;
import net.lax1dude.eaglercraft.v1_8.minecraft.EaglerHosted;

/**
 * Cobblemon runs Pokemon Showdown inside GraalJS, a JavaScript engine written in Java. A browser has JavaScript already, so
 * here the same Showdown (mod/showdown/bundle.js) runs next to the game. Battles only run in the world's worker.
 */
public final class GraalShowdownService implements ShowdownService {
	private static final String FILE = "mod-cobblemon/showdown.js";
	private final Gson gson = new Gson();
	private boolean loaded;

	static java.io.BufferedReader in; static java.io.Writer out; static final Gson G = new Gson();
	private static String load() { try { Process p = new ProcessBuilder("node", "/home/claude/port/desk/node/bridge.js", "/home/claude/port/desk/assets/assets/mod-cobblemon/showdown.js").redirectError(new java.io.File("/home/claude/port/desk/node/err.txt")).start(); in = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), "UTF-8")); out = new java.io.OutputStreamWriter(p.getOutputStream(), "UTF-8"); return ""; } catch (Exception e) { return e.toString(); } }

	/** Calls one of the bundle's functions. The answer starts with "+", an error with "-". */
	private static synchronized String call(String name, String a, String b) { try { out.write(G.toJson(new String[] {name, a, b}) + (char) 10); out.flush(); return G.fromJson(in.readLine(), String.class); } catch (java.io.IOException e) { return "-" + e; } }

	private String ask(String name, String a, String b) {
		if (!this.loaded) {
			this.loaded = true;
			byte[] code = EaglerHosted.webAssetMapSupplier.get().get(FILE);
			if (code == null) {
				throw new IllegalStateException(FILE + " is missing");
			}
			String error = load();
			if (!error.isEmpty()) {
				throw new IllegalStateException("Showdown did not start: " + error);
			}
		}
		String r = call(name, a, b);
		if (r.charAt(0) == '-') {
			throw new IllegalStateException("Showdown, " + name + ": " + r.substring(1));
		}
		return r.substring(1);
	}

	/** Showdown answers before the call returns, just like in GraalJS. */
	private void battle(String name, UUID id, String[] messages) {
		JsonArray out = this.gson.fromJson(this.ask(name, id.toString(), this.gson.toJson(messages)), JsonArray.class);
		for (JsonElement e : out) {
			String s = e.getAsString();
			if (s.startsWith("!")) {
				Cobblemon.INSTANCE.getLOGGER().error("Showdown: {}", s.substring(1));
			} else {
				ShowdownInterpreter.INSTANCE.interpretMessage(id, s.substring(1));
			}
		}
	}

	@Override
	public void openConnection() {
		if (FabricStart.worker) {
			this.ask("ready", "", "");
		}
	}

	@Override
	public void closeConnection() {
	}

	@Override
	public void startBattle(PokemonBattle battle, String[] messages) {
		this.battle("start", battle.getBattleId(), messages);
	}

	@Override
	public void send(UUID battleId, String[] messages) {
		this.battle("send", battleId, messages);
	}

	private JsonArray list(String name) {
		return this.gson.fromJson(this.ask(name, "", ""), JsonArray.class);
	}

	@Override
	public JsonArray getAbilityIds() {
		return this.list("getCobbledAbilityIds");
	}

	@Override
	public JsonArray getMoves() {
		return this.list("getCobbledMoves");
	}

	@Override
	public JsonArray getItemIds() {
		return this.list("getCobbledItemIds");
	}

	@Override
	public void registerSpecies() {
		if (!FabricStart.worker) {
			return;
		}
		JsonArray all = new JsonArray();
		for (Species species : PokemonSpecies.INSTANCE.getSpecies()) {
			all.add(this.gson.toJson(new PokemonSpecies.ShowdownSpecies(species, null)));
			for (FormData form : species.getForms()) {
				if (!form.equals(species.getStandardForm())) {
					all.add(this.gson.toJson(new PokemonSpecies.ShowdownSpecies(species, form)));
				}
			}
		}
		this.ask("species", this.gson.toJson(all), "");
	}

	@Override
	public void indicateSpeciesInitialized() {
		if (FabricStart.worker) {
			this.ask("afterCobbledSpeciesInit", "", "");
		}
	}

	@Override
	public void registerBagItems() {
		if (FabricStart.worker) {
			for (Map.Entry<String, String> e : BagItems.INSTANCE.getBagItemsScripts$common().entrySet()) {
				this.ask("receiveBagItemData", e.getKey(), e.getValue().replace("\n", " "));
			}
		}
	}
}
