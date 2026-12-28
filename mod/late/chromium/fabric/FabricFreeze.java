package chromium.fabric;

import net.fabricmc.fabric.impl.registry.sync.trackers.vanilla.BlockInitTracker;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;

/** What Fabric does in a dedicated server's main(), once all mods have added their blocks and items. */
final class FabricFreeze {
	static void run() {
		BuiltInRegistries.bootStrap();
		BlockInitTracker.postFreeze();
		CreativeModeTabs.validate();
		RealmGate.world();
	}

	static void client() {
		RealmGate.client();
	}
}
