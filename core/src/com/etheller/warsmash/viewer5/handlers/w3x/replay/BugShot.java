package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.IOException;
import java.io.OutputStream;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.ScreenUtils;
import com.etheller.warsmash.util.Log;

/**
 * The screenshot of the moment marked last with Capture a Bug, for a problem report: one small JPEG beside the
 * replays, made from the first frame drawn after the mark (the game menu is closed by then). The platform encodes it,
 * as the game's own libraries write no JPEG.
 */
public final class BugShot {
	public static final String FILE = "BugCapture.jpg";
	/** The largest screenshot; a smaller picture or a lower quality is tried until it fits. */
	public static final int LIMIT = 300 << 10;
	private static final int[] WIDTHS = { 1280, 960, 640, 480 };
	private static final int[] QUALITIES = { 80, 65, 50 };

	/** Writes a picture as JPEG. */
	public interface Encoder {
		byte[] jpeg(int[] argb, int width, int height, int quality) throws IOException;
	}

	private static volatile Encoder encoder;

	private BugShot() {
	}

	public static void setEncoder(final Encoder platformEncoder) {
		encoder = platformEncoder;
	}

	public static FileHandle file() {
		return GameReplays.folder().child(FILE);
	}

	/** A new game's first mark: the screenshot of an earlier game's moment no longer belongs to the report. */
	public static void forget() {
		final FileHandle shot = file();
		if (shot.exists()) {
			shot.delete();
		}
	}

	/** On the render thread, once the frame is drawn: the pixels are read here, the JPEG is made on a thread of its own. */
	public static void capture() {
		final Encoder platform = encoder;
		if (platform == null) {
			return;
		}
		final int width = Gdx.graphics.getBackBufferWidth();
		final int height = Gdx.graphics.getBackBufferHeight();
		final byte[] rgba = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
		final FileHandle target = file();
		final Thread writer = new Thread(() -> {
			try {
				final byte[] jpeg = fit(platform, rgba, width, height);
				if (jpeg == null) {
					Log.warn("The bug screenshot stays above " + (LIMIT >> 10) + " KB and is not kept");
					return;
				}
				target.parent().mkdirs();
				try (OutputStream out = target.write(false)) {
					out.write(jpeg);
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.warn("The bug screenshot could not be saved", e);
			}
		}, "bug-shot");
		writer.setDaemon(true);
		writer.setPriority(Thread.MIN_PRIORITY);
		writer.start();
	}

	/** The largest picture of the best quality that stays within {@link #LIMIT}, or null. */
	static byte[] fit(final Encoder platform, final byte[] rgba, final int width, final int height)
			throws IOException {
		for (final int maxWidth : WIDTHS) {
			final int outWidth = Math.min(width, maxWidth);
			final int outHeight = Math.max(1, (int) (((long) height * outWidth) / Math.max(1, width)));
			final int[] argb = scaled(rgba, width, height, outWidth, outHeight);
			for (final int quality : QUALITIES) {
				final byte[] jpeg = platform.jpeg(argb, outWidth, outHeight, quality);
				if (jpeg.length <= LIMIT) {
					return jpeg;
				}
			}
		}
		return null;
	}

	/** The RGBA rows (top row first) as opaque ARGB pixels of the given size, each the average of the area it covers. */
	static int[] scaled(final byte[] rgba, final int width, final int height, final int outWidth,
			final int outHeight) {
		final int[] argb = new int[outWidth * outHeight];
		for (int y = 0; y < outHeight; y++) {
			final int y0 = (int) (((long) y * height) / outHeight);
			final int y1 = Math.max(y0 + 1, (int) (((long) (y + 1) * height) / outHeight));
			for (int x = 0; x < outWidth; x++) {
				final int x0 = (int) (((long) x * width) / outWidth);
				final int x1 = Math.max(x0 + 1, (int) (((long) (x + 1) * width) / outWidth));
				long r = 0;
				long g = 0;
				long b = 0;
				for (int sy = y0; sy < y1; sy++) {
					int at = ((sy * width) + x0) * 4;
					for (int sx = x0; sx < x1; sx++) {
						r += rgba[at] & 0xFF;
						g += rgba[at + 1] & 0xFF;
						b += rgba[at + 2] & 0xFF;
						at += 4;
					}
				}
				final long n = (long) (y1 - y0) * (x1 - x0);
				argb[(y * outWidth) + x] = 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
			}
		}
		return argb;
	}
}
