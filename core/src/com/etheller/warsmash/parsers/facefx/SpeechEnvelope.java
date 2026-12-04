package com.etheller.warsmash.parsers.facefx;

import java.io.IOException;
import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.WavPcm;

/**
 * How loud a spoken line is over its length, in steps of a few hundredths of a second: what opens the mouth of a face
 * whose line has no FaceFX animation. The level is relative to the line's own loud parts, so a quiet recording opens
 * the mouth as far as a loud one, and it rises faster than it falls, as a jaw does.
 */
public final class SpeechEnvelope {
	/** The length of a step in seconds. */
	public static final float STEP = 0.025f;
	/** Below this part of the line's loudness the mouth is closed. */
	private static final float GATE = 0.08f;
	private static final float RISE = 0.6f;
	private static final float FALL = 0.3f;

	private final float[] levels;

	private SpeechEnvelope(final float[] levels) {
		this.levels = levels;
	}

	/**
	 * @param pcm      16 bit little endian samples, the channels interleaved
	 * @param length   the number of bytes of pcm that hold samples
	 * @return the envelope, null when there is nothing to measure
	 */
	public static SpeechEnvelope ofPcm16(final byte[] pcm, final int length, final int channels, final int sampleRate) {
		if ((pcm == null) || (channels < 1) || (sampleRate < 1)) {
			return null;
		}
		final int frames = Math.min(length, pcm.length) / (2 * channels);
		final int perStep = Math.max(1, Math.round(sampleRate * STEP));
		final int steps = frames / perStep;
		if (steps < 2) {
			return null;
		}
		final float[] rms = new float[steps];
		for (int step = 0; step < steps; step++) {
			double sum = 0;
			for (int frame = step * perStep; frame < ((step + 1) * perStep); frame++) {
				double mixed = 0;
				for (int channel = 0; channel < channels; channel++) {
					final int at = ((frame * channels) + channel) * 2;
					mixed += (short) ((pcm[at] & 0xFF) | (pcm[at + 1] << 8));
				}
				mixed /= channels * 32768.0;
				sum += mixed * mixed;
			}
			rms[step] = (float) Math.sqrt(sum / perStep);
		}
		final float[] sorted = rms.clone();
		Arrays.sort(sorted);
		final float loud = sorted[Math.min(steps - 1, (int) (steps * 0.92f))];
		if (loud <= 1e-4f) {
			return null;
		}
		final float[] levels = new float[steps];
		float level = 0;
		for (int step = 0; step < steps; step++) {
			float target = Math.min(1f, rms[step] / loud);
			target = (target < GATE) ? 0f : (float) Math.pow(target, 0.8);
			level += (target - level) * ((target > level) ? RISE : FALL);
			levels[step] = level;
		}
		return new SpeechEnvelope(levels);
	}

	/** @return the envelope of a WAV file of 16 bit samples, null when it is not one or holds no sound */
	public static SpeechEnvelope ofWav(final byte[] wav) {
		try {
			final byte[] pcm16 = WavPcm.toPcm16(wav);
			int channels = 0;
			int rate = 0;
			int at = 12;
			while ((at + 8) <= pcm16.length) {
				final int size = (pcm16[at + 4] & 0xFF) | ((pcm16[at + 5] & 0xFF) << 8) | ((pcm16[at + 6] & 0xFF) << 16)
						| ((pcm16[at + 7] & 0xFF) << 24);
				if ((pcm16[at] == 'f') && (pcm16[at + 1] == 'm') && (pcm16[at + 2] == 't')) {
					channels = (pcm16[at + 10] & 0xFF) | ((pcm16[at + 11] & 0xFF) << 8);
					rate = (pcm16[at + 12] & 0xFF) | ((pcm16[at + 13] & 0xFF) << 8) | ((pcm16[at + 14] & 0xFF) << 16)
							| ((pcm16[at + 15] & 0xFF) << 24);
				}
				else if ((pcm16[at] == 'd') && (pcm16[at + 1] == 'a') && (pcm16[at + 2] == 't')) {
					final byte[] samples = Arrays.copyOfRange(pcm16, at + 8,
							(int) Math.min(pcm16.length, (long) at + 8 + Math.max(0, size)));
					return ofPcm16(samples, samples.length, channels, rate);
				}
				at += 8 + size + (size & 1);
			}
		}
		catch (final IOException | RuntimeException e) {
			// Not a file this can read.
		}
		return null;
	}

	/** @return the length of the line in seconds */
	public float duration() {
		return this.levels.length * STEP;
	}

	/** @return how far open the mouth is at the time, from 0 to 1 */
	public float level(final float time) {
		final float position = (time / STEP) - 0.5f;
		if (position <= 0) {
			return this.levels[0] * Math.max(0f, 1f + position);
		}
		final int index = (int) position;
		if (index >= (this.levels.length - 1)) {
			return this.levels[this.levels.length - 1];
		}
		final float fraction = position - index;
		return this.levels[index] + ((this.levels[index + 1] - this.levels[index]) * fraction);
	}
}
