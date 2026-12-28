package net.lax1dude.eaglercraft.v1_8.teavmcompat.replace;

import java.util.Random;

/** TeaVM's own refuses every seed, also the one that Random's constructor sets, so it can't even be made. Kotlin's random numbers come from here. */
public class TThreadLocalRandom extends Random {
	private static final TThreadLocalRandom CURRENT = new TThreadLocalRandom();
	private boolean made;

	private TThreadLocalRandom() {
		this.made = true;
	}

	public static TThreadLocalRandom current() {
		return CURRENT;
	}

	@Override
	public void setSeed(long seed) {
		if (this.made) {
			throw new UnsupportedOperationException();
		}
		super.setSeed(seed);
	}
}
