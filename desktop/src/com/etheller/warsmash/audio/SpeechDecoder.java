package com.etheller.warsmash.audio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.function.Supplier;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.parsers.facefx.SpeechEnvelope;

/** Measures how loud a sound file is over its length, for the portrait of a line that has no facial animation. */
public final class SpeechDecoder {
	private SpeechDecoder() {
	}

	/**
	 * Reads the file now, on the thread the data source belongs to.
	 *
	 * @return what decodes it on any thread, null when the file is not read; that gives null when it cannot be decoded
	 */
	public static Supplier<SpeechEnvelope> prepare(final FileHandle file) {
		final byte[] bytes;
		try {
			bytes = file.readBytes();
		}
		catch (final RuntimeException e) {
			return null;
		}
		final String extension = file.extension().toLowerCase(Locale.ROOT);
		return () -> {
			try {
				if ("wav".equals(extension)) {
					return SpeechEnvelope.ofWav(bytes);
				}
				final OggPcm pcm;
				if ("flac".equals(extension)) {
					pcm = Flac.decode(bytes);
				}
				else if ("mp3".equals(extension)) {
					pcm = Mp3.decode(new ByteArrayInputStream(bytes));
				}
				else if ("ogg".equals(extension)) {
					pcm = Ogg.decode(new ByteArrayInputStream(bytes));
				}
				else {
					return null;
				}
				return pcm.speechEnvelope();
			}
			catch (final IOException | RuntimeException e) {
				return null;
			}
		};
	}
}
