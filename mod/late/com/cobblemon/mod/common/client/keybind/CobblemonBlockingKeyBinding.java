package com.cobblemon.mod.common.client.keybind;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.keybind.keybinds.PartySendBinding;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Cobblemon's class only looks whether the key is down when a tick comes. A tap that is over before the next tick was lost, and with a
 * slow picture that is most of them. So taps count too. And R says why it can't do anything. */
public abstract class CobblemonBlockingKeyBinding extends CobblemonKeyBinding {
	private boolean wasDown;
	private float timeDown;

	public CobblemonBlockingKeyBinding(String name, InputConstants.Type type, int key, String category) {
		super(name, type, key, category);
	}

	public CobblemonBlockingKeyBinding(String name, InputConstants.Type type, int key, String category, int defaults, kotlin.jvm.internal.DefaultConstructorMarker marker) {
		this(name, (defaults & 2) != 0 ? InputConstants.Type.KEYSYM : type, key, category);
	}

	public final boolean getWasDown() {
		return this.wasDown;
	}

	public final void setWasDown(boolean wasDown) {
		this.wasDown = wasDown;
	}

	public final float getTimeDown() {
		return this.timeDown;
	}

	public final void setTimeDown(float timeDown) {
		this.timeDown = timeDown;
	}

	public void onRelease() {
	}

	@Override
	public void onTick() {
		boolean tapped = false;
		while (this.consumeClick()) {
			tapped = true;
		}
		if (tapped && !this.wasDown && this instanceof PartySendBinding r) {
			r.setCanApplyChange(true); // a new tap, not the one that closed the battle's screen
		}
		if (this.isDown()) {
			if (!this.wasDown) {
				this.wasDown = true;
				this.timeDown = 0.0F;
				this.onPress();
			} else {
				this.timeDown += Minecraft.getInstance().getDeltaFrameTime();
			}
		} else if (this.wasDown || tapped) {
			if (!this.wasDown) {
				this.onPress();
			}
			this.explain();
			this.onRelease();
			this.wasDown = false;
		}
	}

	private void explain() {
		Minecraft mc = Minecraft.getInstance();
		if (!this.getName().equals("key.cobblemon.throwpartypokemon") || mc.player == null || mc.screen != null || mc.player.isSpectator() || CobblemonClient.INSTANCE.getBattle() != null) {
			return;
		}
		int slot = CobblemonClient.INSTANCE.getStorage().getSelectedSlot();
		Pokemon p = slot < 0 ? null : CobblemonClient.INSTANCE.getStorage().getMyParty().get(slot);
		if (p == null) {
			boolean none = CobblemonClient.INSTANCE.getStorage().getMyParty().getSlots().stream().allMatch(x -> x == null);
			mc.player.displayClientMessage(Component.literal(none ? "You have no Pokémon yet. Press M to pick your starter." : "No Pokémon is selected. Choose one with the arrow keys."), true);
		} else if (p.getCurrentHealth() <= 0) {
			mc.player.displayClientMessage(Component.literal("This Pokémon has fainted. Heal it, or choose another one with the arrow keys."), true);
		}
	}
}
