package chromium.fabric;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.fabric.impl.networking.ChannelInfoHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;

/** A realm asks a player who joins for the mod. A game without it answers that it doesn't know the question, and is told what it needs. */
public final class RealmGate {
	private static final ResourceLocation ASK = new ResourceLocation("cobblemon", "realm");

	private RealmGate() {
	}

	/** The world. */
	static void world() {
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> CobbleFast.tagsLoaded());
		ServerLoginNetworking.registerGlobalReceiver(ASK, (server, login, understood, answer, wait, sender) -> {
			if (!understood && !hasMod(login)) {
				login.disconnect(Component.literal("This realm needs the Cobblemon mod. Join it with Eaglercraft Online 1.20.1 Cobblemon."));
			}
		});
		ServerLoginConnectionEvents.QUERY_START.register((login, server, sender, wait) -> sender.sendPacket(ASK, PacketByteBufs.create()));
	}

	/** Cobblemon on Java doesn't know our question, but Fabric has told us by now what its mods listen to. */
	private static boolean hasMod(ServerLoginPacketListenerImpl login) {
		for (ResourceLocation l : ((ChannelInfoHolder) (Object) login.connection).getPendingChannelsNames()) {
			if (l.getNamespace().equals("cobblemon")) {
				return true;
			}
		}
		return false;
	}

	/** The page. */
	static void client() {
		ClientLoginNetworking.registerGlobalReceiver(ASK, (game, login, question, listeners) -> CompletableFuture.completedFuture(PacketByteBufs.create()));
	}
}
