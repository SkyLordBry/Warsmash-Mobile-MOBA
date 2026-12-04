package com.etheller.warsmash.parsers.facefx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpeechEnvelopeTest {
	private static final int RATE = 16000;

	/** A mono 16 bit sound of a sine tone per half second: the amplitudes given in turn, 0 for silence. */
	private static byte[] tones(final double... amplitudes) {
		final int half = RATE / 2;
		final byte[] pcm = new byte[amplitudes.length * half * 2];
		for (int part = 0; part < amplitudes.length; part++) {
			for (int i = 0; i < half; i++) {
				final short sample = (short) (amplitudes[part] * 32767 * Math.sin(2 * Math.PI * 220 * i / RATE));
				final int at = ((part * half) + i) * 2;
				pcm[at] = (byte) sample;
				pcm[at + 1] = (byte) (sample >> 8);
			}
		}
		return pcm;
	}

	@Test
	void opensWhereTheLineIsLoudAndClosesInSilence() {
		final byte[] pcm = tones(0.5, 0, 0.5, 0);
		final SpeechEnvelope envelope = SpeechEnvelope.ofPcm16(pcm, pcm.length, 1, RATE);
		assertNotNull(envelope);
		assertEquals(2.0f, envelope.duration(), 0.05f);
		assertTrue(envelope.level(0.4f) > 0.8f);
		assertEquals(0f, envelope.level(0.95f), 0.05f);
		assertTrue(envelope.level(1.4f) > 0.8f);
		assertEquals(0f, envelope.level(1.95f), 0.05f);
	}

	@Test
	void aQuietRecordingOpensAsFarAsALoudOne() {
		final byte[] quiet = tones(0.02, 0, 0.02, 0);
		final byte[] loud = tones(0.8, 0, 0.8, 0);
		final float a = SpeechEnvelope.ofPcm16(quiet, quiet.length, 1, RATE).level(0.4f);
		final float b = SpeechEnvelope.ofPcm16(loud, loud.length, 1, RATE).level(0.4f);
		assertEquals(b, a, 0.05f);
	}

	@Test
	void theMouthOpensFasterThanItCloses() {
		final byte[] pcm = tones(0, 0.5, 0, 0);
		final SpeechEnvelope envelope = SpeechEnvelope.ofPcm16(pcm, pcm.length, 1, RATE);
		final float opening = envelope.level(0.5f + (2 * SpeechEnvelope.STEP));
		final float closing = 1f - envelope.level(1.0f + (2 * SpeechEnvelope.STEP));
		assertTrue(opening > closing);
	}

	@Test
	void mixesTheChannelsDown() {
		final byte[] mono = tones(0.5, 0, 0.5, 0);
		final byte[] stereo = new byte[mono.length * 2];
		for (int i = 0; i < mono.length / 2; i++) {
			System.arraycopy(mono, i * 2, stereo, i * 4, 2);
			System.arraycopy(mono, i * 2, stereo, (i * 4) + 2, 2);
		}
		final SpeechEnvelope envelope = SpeechEnvelope.ofPcm16(stereo, stereo.length, 2, RATE);
		assertEquals(2.0f, envelope.duration(), 0.05f);
		assertTrue(envelope.level(0.4f) > 0.8f);
	}

	@Test
	void silenceAndTinyFilesGiveNothing() {
		final byte[] silence = new byte[RATE * 2];
		assertNull(SpeechEnvelope.ofPcm16(silence, silence.length, 1, RATE));
		assertNull(SpeechEnvelope.ofPcm16(new byte[10], 10, 1, RATE));
		assertNull(SpeechEnvelope.ofPcm16(null, 0, 1, RATE));
	}

	@Test
	void readsAWavFile() {
		final byte[] pcm = tones(0.5, 0, 0.5, 0);
		final byte[] wav = new byte[44 + pcm.length];
		put(wav, 0, "RIFF");
		putInt(wav, 4, 36 + pcm.length);
		put(wav, 8, "WAVE");
		put(wav, 12, "fmt ");
		putInt(wav, 16, 16);
		wav[20] = 1;
		wav[22] = 1;
		putInt(wav, 24, RATE);
		putInt(wav, 28, RATE * 2);
		wav[32] = 2;
		wav[34] = 16;
		put(wav, 36, "data");
		putInt(wav, 40, pcm.length);
		System.arraycopy(pcm, 0, wav, 44, pcm.length);
		final SpeechEnvelope envelope = SpeechEnvelope.ofWav(wav);
		assertNotNull(envelope);
		assertEquals(2.0f, envelope.duration(), 0.05f);
		assertTrue(envelope.level(0.4f) > 0.8f);
		assertNull(SpeechEnvelope.ofWav(new byte[] { 1, 2, 3 }));
	}

	private static void put(final byte[] bytes, final int at, final String text) {
		for (int i = 0; i < text.length(); i++) {
			bytes[at + i] = (byte) text.charAt(i);
		}
	}

	private static void putInt(final byte[] bytes, final int at, final int value) {
		for (int i = 0; i < 4; i++) {
			bytes[at + i] = (byte) (value >> (8 * i));
		}
	}
}
