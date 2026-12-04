package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/**
 * How the mobile controls' buttons feel under the thumb, as Wild Rift and Mobile Legends make theirs feel:
 * <ul>
 * <li>a held button sinks in, and springs back with a small bounce when let go;</li>
 * <li>a skill that comes off cooldown flashes once, a ring that grows and fades;</li>
 * <li>a button pressed when it cannot be used (on cooldown, out of mana) shakes;</li>
 * <li>the attack button sends a ripple out with each press;</li>
 * <li>a light vibration on a press, a stronger one when the press fails or a cast is cancelled (an option).</li>
 * </ul>
 * One state per key (a control or an item slot), stepped once a frame.
 */
final class MobileButtonFeel {
	/** How far a held button sinks. */
	private static final float HELD_SCALE = 0.86f;
	/** The spring: stiff and a little under-damped, so a released button overshoots once and settles. */
	private static final float STIFFNESS = 900f;
	private static final float DAMPING = 26f;
	static final float FLASH_SECONDS = 0.45f;
	static final float SHAKE_SECONDS = 0.32f;
	static final float RIPPLE_SECONDS = 0.35f;

	private final float[] scale;
	private final float[] velocity;
	private final float[] flash;
	private final float[] shake;
	private final float[] ripple;

	MobileButtonFeel(final int keys) {
		this.scale = new float[keys];
		this.velocity = new float[keys];
		this.flash = new float[keys];
		this.shake = new float[keys];
		this.ripple = new float[keys];
		Arrays.fill(this.scale, 1f);
	}

	/** Steps every key's spring and timers; the held key sinks, the others rest at their size. */
	void update(final float deltaSeconds, final int heldKey) {
		// Small steps keep the spring steady at 30 frames a second as at 120.
		float left = Math.min(deltaSeconds, 0.1f);
		while (left > 0) {
			final float step = Math.min(left, 1f / 120f);
			left -= step;
			for (int key = 0; key < this.scale.length; key++) {
				final float target = key == heldKey ? HELD_SCALE : 1f;
				final float acceleration = ((target - this.scale[key]) * STIFFNESS) - (this.velocity[key] * DAMPING);
				this.velocity[key] += acceleration * step;
				this.scale[key] += this.velocity[key] * step;
			}
		}
		for (int key = 0; key < this.scale.length; key++) {
			this.flash[key] = Math.max(0, this.flash[key] - deltaSeconds);
			this.shake[key] = Math.max(0, this.shake[key] - deltaSeconds);
			this.ripple[key] = Math.max(0, this.ripple[key] - deltaSeconds);
		}
	}

	float scale(final int key) {
		return valid(key) ? this.scale[key] : 1f;
	}

	/** The sideways offset of a shaking button, in pixels for a button of that radius. */
	float shakeOffset(final int key, final float radius) {
		if (!valid(key) || (this.shake[key] <= 0)) {
			return 0;
		}
		final float left = this.shake[key] / SHAKE_SECONDS;
		return (float) Math.sin((SHAKE_SECONDS - this.shake[key]) * 70) * radius * 0.16f * left;
	}

	/** How much of a ready flash is left, 1 just begun to 0 over. */
	float flash(final int key) {
		return valid(key) ? this.flash[key] / FLASH_SECONDS : 0;
	}

	/** How much of a press ripple is left, 1 just begun to 0 over. */
	float ripple(final int key) {
		return valid(key) ? this.ripple[key] / RIPPLE_SECONDS : 0;
	}

	void startFlash(final int key) {
		if (valid(key)) {
			this.flash[key] = FLASH_SECONDS;
			// A little pop with it.
			this.velocity[key] += 4f;
		}
	}

	void startShake(final int key) {
		if (valid(key)) {
			this.shake[key] = SHAKE_SECONDS;
		}
	}

	void startRipple(final int key) {
		if (valid(key)) {
			this.ripple[key] = RIPPLE_SECONDS;
		}
	}

	private boolean valid(final int key) {
		return (key >= 0) && (key < this.scale.length);
	}

	/** A light tap: a button taken. */
	static void tap() {
		vibrate(Input.VibrationType.LIGHT);
	}

	/** A firmer one: a press that did nothing, or a cast cancelled. */
	static void refuse() {
		vibrate(Input.VibrationType.MEDIUM);
	}

	private static void vibrate(final Input.VibrationType type) {
		if ((Gdx.input == null) || !GameOptions.get().isMobileHaptics()) {
			return;
		}
		try {
			Gdx.input.vibrate(type);
		}
		catch (final RuntimeException e) {
			// A device without a vibrator, or the permission missing: the buttons still work.
		}
	}
}
