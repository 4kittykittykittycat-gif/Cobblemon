package eaglercraftonline.mods.game;

import eaglercraftonline.mods.Mod;
import eaglercraftonline.mods.Setting;

/** The same switch as Minecraft's own option. */
public final class ToggleSneak extends Mod {
	public final Setting.Key key = this.add(new Setting.Key("key", "On/Off Key", g -> g.keySneakMod));
	private boolean down, was;

	public ToggleSneak() {
		super("sneak", "Toggle Sneak", "Press sneak once to stay down, again to get up", false);
		this.group("Utility");
	}

	@Override
	protected void switched() {
		mc.options.toggleCrouch().set(this.isOn());
	}

	/** What the game should take for the sneak key. */
	public boolean sneak(boolean key) {
		if (!this.isOn() || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator() || mc.player.getAbilities().flying || mc.player.isPassenger()) {
			this.down = false;
			this.was = key;
			return key;
		}
		if (key && !this.was) this.down = !this.down;
		this.was = key;
		return this.down;
	}
}
