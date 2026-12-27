package chromium.fabric;

/** The baker can make mods that a player switches off. Here the mod is what the build is for, so it is always on. */
public final class ModGate {
	private ModGate() {
	}

	public static boolean on(String id) {
		return true;
	}

	public static String[] filter(String[] all, String[] optional) {
		return all;
	}

	public static boolean quitToLauncher() {
		return false;
	}
}
