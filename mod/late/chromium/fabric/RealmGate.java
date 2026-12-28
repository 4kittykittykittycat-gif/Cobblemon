package chromium.fabric;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** A realm asks a player who joins for the mod. A game without it answers that it doesn't know the question, and is told what it needs. */
public final class RealmGate {
	private static final ResourceLocation ASK = new ResourceLocation("cobblemon", "realm");

	private RealmGate() {
	}

	/** The world. */
	static void world() {
		ServerLoginNetworking.registerGlobalReceiver(ASK, (server, login, understood, answer, wait, sender) -> {
			if (!understood) {
				login.disconnect(Component.literal("This realm needs the Cobblemon mod. Join it with Eaglercraft Online 1.20.1 Cobblemon."));
			}
		});
		ServerLoginConnectionEvents.QUERY_START.register((login, server, sender, wait) -> sender.sendPacket(ASK, PacketByteBufs.create()));
	}

	/** The page. */
	static void client() {
		ClientLoginNetworking.registerGlobalReceiver(ASK, (game, login, question, listeners) -> CompletableFuture.completedFuture(PacketByteBufs.create()));
	}
}
