package com.etheller.warsmash.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import com.etheller.warsmash.parsers.facefx.SpeechEnvelope;

/** Decodes a sound file with the device's codecs to measure how loud it is over its length. */
final class SpeechDecoder {
	private static final long TIMEOUT_US = 10_000;
	/** A line is a few seconds; a file longer than this is not one and is left alone. */
	private static final long MAX_BYTES = 24L << 20;

	private SpeechDecoder() {
	}

	/** @return the envelope of the file at the path, null when the device cannot decode it */
	static SpeechEnvelope envelope(final String path) {
		final MediaExtractor extractor = new MediaExtractor();
		MediaCodec codec = null;
		try {
			extractor.setDataSource(path);
			MediaFormat format = null;
			for (int i = 0; (i < extractor.getTrackCount()) && (format == null); i++) {
				final MediaFormat candidate = extractor.getTrackFormat(i);
				final String mime = candidate.getString(MediaFormat.KEY_MIME);
				if ((mime != null) && mime.startsWith("audio/")) {
					extractor.selectTrack(i);
					format = candidate;
				}
			}
			if (format == null) {
				return null;
			}
			codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
			codec.configure(format, null, null, 0);
			codec.start();
			final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
			final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
			boolean inputDone = false;
			boolean outputDone = false;
			int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
			int rate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
			int idle = 0;
			while (!outputDone && (pcm.size() < MAX_BYTES) && (idle < 500)) {
				if (!inputDone) {
					final int index = codec.dequeueInputBuffer(TIMEOUT_US);
					if (index >= 0) {
						final ByteBuffer buffer = codec.getInputBuffer(index);
						final int size = extractor.readSampleData(buffer, 0);
						if (size < 0) {
							codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
							inputDone = true;
						}
						else {
							codec.queueInputBuffer(index, 0, size, extractor.getSampleTime(), 0);
							extractor.advance();
						}
					}
				}
				final int out = codec.dequeueOutputBuffer(info, TIMEOUT_US);
				if (out >= 0) {
					idle = 0;
					final ByteBuffer buffer = codec.getOutputBuffer(out);
					if ((buffer != null) && (info.size > 0)) {
						final byte[] chunk = new byte[info.size];
						buffer.position(info.offset);
						buffer.get(chunk);
						pcm.write(chunk, 0, chunk.length);
					}
					codec.releaseOutputBuffer(out, false);
					outputDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
				}
				else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
					final MediaFormat changed = codec.getOutputFormat();
					channels = changed.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
					rate = changed.getInteger(MediaFormat.KEY_SAMPLE_RATE);
					// Only 16 bit output is read; a float decoder's output is skipped.
					if (changed.containsKey(MediaFormat.KEY_PCM_ENCODING)
							&& (changed.getInteger(MediaFormat.KEY_PCM_ENCODING) != android.media.AudioFormat.ENCODING_PCM_16BIT)) {
						return null;
					}
				}
				else {
					idle++;
				}
			}
			final byte[] bytes = pcm.toByteArray();
			return SpeechEnvelope.ofPcm16(bytes, bytes.length, channels, rate);
		}
		catch (final IOException | RuntimeException e) {
			return null;
		}
		finally {
			if (codec != null) {
				try {
					codec.stop();
				}
				catch (final RuntimeException e) {
					// Already stopped.
				}
				codec.release();
			}
			extractor.release();
		}
	}
}
