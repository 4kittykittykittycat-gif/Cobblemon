package chromium.fabric;

import com.mojang.blaze3d.platform.GlUtil;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** Some browsers draw without the graphics card, often on Linux, and then any computer is slow. The game says so once, with what to do. */
public final class SlowGraphics {
	private static boolean told;

	private SlowGraphics() {
	}

	public static void tell(Minecraft mc) {
		if (told || mc.getOverlay() != null || !(mc.screen instanceof TitleScreen)) { // not before there are letters
			return;
		}
		told = true;
		String by = String.valueOf(GlUtil.getRenderer()).toLowerCase(Locale.ROOT);
		if (by.contains("swiftshader") || by.contains("llvmpipe") || by.contains("softpipe") || by.contains("basic render") || by.contains("software")) {
			mc.getToasts().addToast(SystemToast.multiline(mc, SystemToast.SystemToastIds.PERIODIC_NOTIFICATION, Component.literal("Your graphics card isn't used"),
				Component.literal("The game will be slow. Turn on graphics acceleration in your browser's settings, then restart the browser.")));
		}
	}
}
