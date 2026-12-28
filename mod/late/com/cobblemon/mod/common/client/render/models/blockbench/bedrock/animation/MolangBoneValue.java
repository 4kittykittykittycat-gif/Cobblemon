package com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation;

import chromium.fabric.Formula;
import com.bedrockk.molang.Expression;
import com.bedrockk.molang.runtime.MoLangEnvironment;
import com.bedrockk.molang.runtime.MoLangRuntime;
import com.bedrockk.molang.runtime.value.DoubleValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Cobblemon's class, with its three formulas made ready once (see Formula). */
public final class MolangBoneValue implements BedrockBoneValue {
	private final Expression x, y, z;
	private final int yMul;
	private Formula fx, fy, fz;
	private boolean library;
	private Vec3 always;

	public MolangBoneValue(Expression x, Expression y, Expression z, Transformation transformation) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.yMul = transformation == Transformation.POSITION ? -1 : 1;
	}

	public Expression getX() {
		return this.x;
	}

	public Expression getY() {
		return this.y;
	}

	public Expression getZ() {
		return this.z;
	}

	public int getYMul() {
		return this.yMul;
	}

	@Override
	public boolean isEmpty() {
		return false;
	}

	@Override
	public Vec3 resolve(double time, MoLangRuntime runtime) {
		if (this.always != null) {
			return this.always;
		}
		if (this.fx == null) {
			this.fx = Formula.of(this.x);
			this.fy = Formula.of(this.y);
			this.fz = Formula.of(this.z);
			this.library = this.fx.needsLibrary() || this.fy.needsLibrary() || this.fz.needsLibrary();
			if (this.fx.fixed() && this.fy.fixed() && this.fz.fixed()) {
				return this.always = new Vec3(this.fx.get(null), this.fy.get(null) * this.yMul, this.fz.get(null));
			}
		}
		if (this.library) { // only it can ask for these
			MoLangEnvironment e = runtime.getEnvironment();
			e.setSimpleVariable("anim_time", new DoubleValue(time));
			Quaternionf look = Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
			e.setSimpleVariable("camera_rotation_x", new DoubleValue((double) look.x));
			e.setSimpleVariable("camera_rotation_y", new DoubleValue((double) look.y));
		}
		return new Vec3(this.fx.get(runtime), this.fy.get(runtime) * this.yMul, this.fz.get(runtime));
	}
}
