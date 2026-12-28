package chromium.fabric;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Drawing the Pokemon at the side and the notes in the corner takes as long as half the world: a call to the browser for every
 * letter's shadow, every bar, every icon. They hardly change, so they are drawn 5 or 20 times a second, to the side, and one picture of
 * them goes on the screen every time. */
public final class HudCache {
	private static final HudCache TOASTS = new HudCache(200L), PARTY = new HudCache(50L);
	/** While nothing slides. The portraits at the side are alive, a note isn't. */
	private final long every;
	private TextureTarget target;
	private long drawn;
	private double scale;

	private HudCache(long every) {
		this.every = every;
	}

	public static void toasts(ToastComponent t, GuiGraphics g) {
		SlowGraphics.tell(Minecraft.getInstance());
		if (t.nothingToShow()) {
			TOASTS.drawn = 0L;
			t.render(g); // it still has to know the time
			return;
		}
		int w = g.guiWidth();
		TOASTS.draw(g, Math.max(0, w - 260), 0, w, Math.min(g.guiHeight(), 164), 800.0F, t.moving(), () -> t.render(g));
	}

	public static void party(GuiGraphics g, Runnable draw) {
		PARTY.draw(g, 0, 0, Math.min(g.guiWidth(), 90), g.guiHeight(), 0.0F, false, draw);
	}

	private void draw(GuiGraphics g, int x0, int y0, int x1, int y1, float z, boolean now, Runnable draw) {
		Minecraft mc = Minecraft.getInstance();
		Window window = mc.getWindow();
		int w = Math.max(1, window.getWidth()), h = Math.max(1, window.getHeight());
		boolean fresh = false;
		if (this.target == null) {
			this.target = new TextureTarget(w, h, true, false);
			this.target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
			fresh = true;
		} else if (this.target.width != w || this.target.height != h) {
			this.target.resize(w, h, false);
			fresh = true;
		}
		long time = Util.getMillis();
		g.flush();
		if (fresh || now || time - this.drawn >= this.every || this.scale != window.getGuiScale()) {
			this.drawn = time;
			this.scale = window.getGuiScale();
			this.target.clear(false);
			this.target.bindWrite(true);
			GlStateManager.toPicture = true;
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			try {
				draw.run();
				g.flush();
			} finally {
				GlStateManager.toPicture = false;
				RenderSystem.defaultBlendFunc();
				mc.getMainRenderTarget().bindWrite(true);
			}
		}
		// the picture's colours already have their transparency in them
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderTexture(0, this.target.getColorTextureId());
		Matrix4f m = g.pose().last().pose();
		float gw = (float) (w / this.scale), gh = (float) (h / this.scale);
		float u0 = x0 / gw, u1 = x1 / gw, v0 = 1.0F - y0 / gh, v1 = 1.0F - y1 / gh;
		BufferBuilder b = Tesselator.getInstance().getBuilder();
		b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		b.vertex(m, x0, y0, z).uv(u0, v0).endVertex();
		b.vertex(m, x0, y1, z).uv(u0, v1).endVertex();
		b.vertex(m, x1, y1, z).uv(u1, v1).endVertex();
		b.vertex(m, x1, y0, z).uv(u1, v0).endVertex();
		BufferUploader.drawWithShader(b.end());
		RenderSystem.defaultBlendFunc();
	}
}
