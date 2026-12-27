package chromium.fabric;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.gui.screens.Screen;

/** The baker sends these calls here. 1.20.1 needs nothing special. */
public final class ScreenCompat {
	private ScreenCompat() {
	}

	public static Event<ScreenEvents.Remove> ev_remove(Screen s) {
		return ScreenEvents.remove(s);
	}

	public static Event<ScreenEvents.BeforeTick> ev_beforeTick(Screen s) {
		return ScreenEvents.beforeTick(s);
	}

	public static Event<ScreenEvents.AfterTick> ev_afterTick(Screen s) {
		return ScreenEvents.afterTick(s);
	}
}
