package chromium.fabric;

import java.io.File;

/** Starts the mods. The page is a client, the world's worker is a second program and starts them like a dedicated server does. */
public final class FabricStart {
	/** True in the world's worker. */
	public static boolean worker;

	private FabricStart() {
	}

	public static void client(File dir, Object minecraft) {
		ChromiumFabric.startClient(dir, minecraft);
		FabricFreeze.client();
	}

	public static void world() {
		worker = true;
		ChromiumFabric.startWorld(new File("."));
		FabricFreeze.run();
	}
}
