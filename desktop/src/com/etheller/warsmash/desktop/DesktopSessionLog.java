package com.etheller.warsmash.desktop;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.time.ZoneId;
import java.util.List;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.SessionLog;

/**
 * The session log on a computer: what the program prints, kept beside the per-run logs in Logs/session-logs under the
 * same rules as on a phone (the newest sessions, each of limited size), for Report a Bug. On by default; the launcher's
 * Options › Debugging turns it off, which deletes what was kept.
 */
public final class DesktopSessionLog {
	private static volatile SessionLog log;

	private DesktopSessionLog() {
	}

	public static File folder() {
		return new File("Logs", SessionLog.FOLDER);
	}

	public static boolean enabled() {
		return SessionLog.isOn(folder());
	}

	/** The kept session logs, newest first. */
	public static List<File> sessions() {
		final SessionLog current = log;
		if (current != null) {
			try {
				current.flush();
			}
			catch (final IOException e) {
				// The file keeps what reached it.
			}
		}
		return SessionLog.sessions(folder());
	}

	/** Turned off, the log stops and what was kept is deleted; turned on, a session's log starts now. */
	public static synchronized void setEnabled(final boolean on) throws IOException {
		if (!on) {
			final SessionLog current = log;
			log = null;
			if (current != null) {
				current.close();
			}
		}
		SessionLog.setOn(folder(), on);
		if (on) {
			start();
		}
	}

	/**
	 * Once the standard streams go where they go for this run: from now on they are copied into the session log while
	 * it is on (it may be turned on later in this run).
	 */
	static synchronized void startCopying() {
		start();
		System.setOut(new PrintStream(new Copy(System.out), true));
		System.setErr(new PrintStream(new Copy(System.err), true));
	}

	private static boolean start() {
		if ((log != null) || !enabled()) {
			return log != null;
		}
		final BuildInfo build = BuildInfo.current();
		final Runtime runtime = Runtime.getRuntime();
		final String header = "Warsmash session log\nApp version: " + build.getVersionName() + "\nCommit: "
				+ build.getBuildId() + "\nDevice: " + System.getProperty("os.name") + " "
				+ System.getProperty("os.version") + " (" + System.getProperty("os.arch") + "), Java "
				+ System.getProperty("java.version") + "\nMemory: " + (runtime.maxMemory() >> 20) + " MB heap limit, "
				+ runtime.availableProcessors() + " processors\n";
		try {
			log = SessionLog.begin(folder(), System.currentTimeMillis(), ZoneId.systemDefault(), header);
			return true;
		}
		catch (final IOException e) {
			e.printStackTrace();
			return false;
		}
	}

	/** A stream that also goes into the session log, there at once, as the per-run log files have it. */
	private static final class Copy extends OutputStream {
		private final OutputStream out;

		Copy(final OutputStream out) {
			this.out = out;
		}

		@Override
		public void write(final int b) throws IOException {
			write(new byte[] { (byte) b }, 0, 1);
		}

		@Override
		public void write(final byte[] b, final int off, final int len) throws IOException {
			this.out.write(b, off, len);
			final SessionLog current = log;
			if (current != null) {
				current.write(b, off, len);
				current.flush();
			}
		}

		@Override
		public void flush() throws IOException {
			this.out.flush();
		}
	}

	/** Capture a Bug's screenshot. */
	static byte[] jpeg(final int[] argb, final int width, final int height, final int quality) throws IOException {
		final java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, height,
				java.awt.image.BufferedImage.TYPE_INT_RGB);
		image.setRGB(0, 0, width, height, argb, 0, width);
		final ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream(256 << 10);
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			final ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality / 100f);
			writer.write(null, new IIOImage(image, null, null), param);
		}
		finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}
}
