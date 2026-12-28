package chromium.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** The list of what is in this version: each mod and library, who made it and its licence. */
public final class ModsScreen extends Screen {
	private record Mod(String name, String version, String by, String licence, String about, ResourceLocation icon) {
	}

	private static final List<Mod> MODS = List.of(
			new Mod("Cobblemon", "1.5.2", "The Cobblemon Team", "MPL-2.0. The Pokémon models have Creative Commons licences of their own, which don't allow commercial use.",
					"Adds Pokémon to the world, letting you find, battle, capture, and evolve them.\n\ncobblemon.com\n\nPokémon belongs to Nintendo, Game Freak and Creatures. This is an unofficial version and not connected to them.",
					new ResourceLocation("cobblemon", "icon_cobblemon.png")),
			new Mod("Fabric API", "0.89.0", "FabricMC", "Apache-2.0", "What Fabric mods use to change the game.\n\nfabricmc.net", new ResourceLocation("fabric", "icon.png")),
			new Mod("Pokémon Showdown", "", "Guangcong Luo and contributors", "MIT", "Works out every battle. Cobblemon has its own version of it.\n\npokemonshowdown.com", null),
			new Mod("Kotlin", "1.9", "JetBrains", "Apache-2.0", "The language Cobblemon is written in.", null),
			new Mod("TeaVM", "0.13", "Alexey Andreev and contributors", "Apache-2.0", "Turns Java into something a browser can run.", null),
			new Mod("Eaglercraft Online", "", "maz_35", "", "The browser version of the game, and the port of Cobblemon to it.", null));

	private final Screen last;
	private Names names;
	private Mod shown = MODS.get(0);

	public ModsScreen(Screen last) {
		super(Component.literal("Mods"));
		this.last = last;
	}

	@Override
	protected void init() {
		this.names = this.addRenderableWidget(new Names());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).bounds(this.width / 2 - 100, this.height - 27, 200, 20).build());
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.last);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		this.renderBackground(g);
		super.render(g, mouseX, mouseY, delta);
		g.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
		int x = this.names.right() + 14, y = 40, w = this.width - x - 12;
		if (this.shown.icon != null) {
			g.blit(this.shown.icon, x, y - 4, 0, 0, 32, 32, 32, 32);
			g.drawString(this.font, Component.literal(this.shown.name).withStyle(ChatFormatting.BOLD), x + 40, y, 0xFFFFFF);
			g.drawString(this.font, this.shown.version, x + 40, y + 12, 0xAAAAAA);
			y += 36;
		} else {
			g.drawString(this.font, Component.literal(this.shown.name).withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFF);
			g.drawString(this.font, this.shown.version, x, y + 12, 0xAAAAAA);
			y += 26;
		}
		String text = "By " + this.shown.by + (this.shown.licence.isEmpty() ? "" : "\nLicence: " + this.shown.licence) + "\n\n" + this.shown.about;
		for (FormattedCharSequence line : this.font.split(Component.literal(text), w)) {
			if (y > this.height - 46) {
				break;
			}
			g.drawString(this.font, line, x, y, 0xD0D0D0);
			y += 10;
		}
	}

	private final class Names extends ObjectSelectionList<Names.Row> {
		Names() {
			super(ModsScreen.this.minecraft, Math.max(110, ModsScreen.this.width / 3), ModsScreen.this.height, 32, ModsScreen.this.height - 36, 20);
			List<Row> rows = new ArrayList<>();
			for (Mod m : MODS) {
				Row r = new Row(m);
				rows.add(r);
				this.addEntry(r);
				if (m == ModsScreen.this.shown) {
					this.setSelected(r);
				}
			}
		}

		int right() {
			return this.x1;
		}

		@Override
		public int getRowWidth() {
			return this.width - 16;
		}

		@Override
		protected int getScrollbarPosition() {
			return this.x1 - 6;
		}

		@Override
		public void setSelected(Row r) {
			super.setSelected(r);
			if (r != null) {
				ModsScreen.this.shown = r.mod;
			}
		}

		final class Row extends ObjectSelectionList.Entry<Row> {
			final Mod mod;

			Row(Mod mod) {
				this.mod = mod;
			}

			@Override
			public Component getNarration() {
				return Component.literal(this.mod.name);
			}

			@Override
			public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean over, float delta) {
				g.drawString(ModsScreen.this.font, this.mod.name, left + 4, top + 4, 0xFFFFFF);
			}

			@Override
			public boolean mouseClicked(double x, double y, int button) {
				Names.this.setSelected(this);
				return true;
			}
		}
	}
}
