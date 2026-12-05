package com.etheller.warsmash.android;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.CrashReport;
import com.etheller.warsmash.launcher.SessionLog;

/**
 * The session log on the phone: the app's own log, read from the system log as it is written and kept in the app's
 * private files, so that the log of a game the system killed is there for the next bug report. On by default; the
 * player turns it off in Options › Debugging, which deletes what was kept.
 */
final class AndroidSessionLog {
	private static final String TAG = "Warsmash";
	private static SessionLog log;
	private static volatile Context appContext;
	/** The session before this one, which an exit the system recorded belongs to. */
	private static File previous;
	private static boolean handlerSet;

	private AndroidSessionLog() {
	}

	static File folder(final Context context) {
		return new File(context.getFilesDir(), SessionLog.FOLDER);
	}

	static boolean enabled(final Context context) {
		return SessionLog.isOn(folder(context));
	}

	/** The kept session logs, newest first, with what this one logged so far written out. */
	static List<File> sessions(final Context context) {
		flush();
		return SessionLog.sessions(folder(context));
	}

	/** Turned off, the log stops and what was kept is deleted; turned on, this session's log starts. */
	static void setEnabled(final Context context, final boolean on) {
		if (!on) {
			stop();
		}
		try {
			SessionLog.setOn(folder(context), on);
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to switch the session log", e);
		}
		if (on) {
			start(context);
		}
	}

	/** Once per process, when the app starts. */
	static synchronized void start(final Context context) {
		appContext = context.getApplicationContext();
		if ((log != null) || !enabled(context)) {
			watchCrashes();
			return;
		}
		final File folder = folder(context);
		final List<File> earlier = SessionLog.sessions(folder);
		previous = earlier.isEmpty() ? null : earlier.get(0);
		final SessionLog started;
		try {
			started = SessionLog.begin(folder, System.currentTimeMillis(), ZoneId.systemDefault(), header(context));
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to start the session log", e);
			return;
		}
		log = started;
		watchCrashes();
		final Thread reader = new Thread(() -> follow(started), "session-log");
		reader.setDaemon(true);
		reader.setPriority(Thread.MIN_PRIORITY);
		reader.start();
	}

	private static synchronized void stop() {
		if (log == null) {
			return;
		}
		try {
			log.close();
		}
		catch (final IOException e) {
			Log.w(TAG, "Unable to close the session log", e);
		}
		log = null;
	}

	static synchronized File previousSession() {
		return previous;
	}

	/** A line of this session's log, in the file at once (a crash, an exit the system recorded). */
	static void line(final String text) {
		final SessionLog current;
		synchronized (AndroidSessionLog.class) {
			current = log;
		}
		if (current == null) {
			return;
		}
		try {
			current.line(text);
			current.flush();
		}
		catch (final IOException e) {
			Log.w(TAG, "Unable to write the session log", e);
		}
	}

	static void flush() {
		final SessionLog current;
		synchronized (AndroidSessionLog.class) {
			current = log;
		}
		if (current == null) {
			return;
		}
		try {
			current.flush();
		}
		catch (final IOException e) {
			Log.w(TAG, "Unable to write the session log", e);
		}
	}

	/**
	 * The app may read its own lines of the system log without a permission. What is read is in the file whenever the
	 * reader has caught up, so little is lost when the process is killed.
	 */
	private static void follow(final SessionLog session) {
		Process process = null;
		try {
			process = new ProcessBuilder("logcat", "-v", "threadtime", "--pid=" + android.os.Process.myPid())
					.redirectErrorStream(true).start();
			try (BufferedReader in = new BufferedReader(
					new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				String text;
				while ((text = in.readLine()) != null) {
					synchronized (AndroidSessionLog.class) {
						if (log != session) {
							return;
						}
					}
					session.line(text);
					if (!in.ready()) {
						session.flush();
					}
				}
			}
		}
		catch (final IOException e) {
			Log.w(TAG, "The session log stopped reading the app log", e);
		}
		finally {
			if (process != null) {
				process.destroy();
			}
		}
	}

	/** An exception that ends the process goes into the log before the process does. */
	private static void watchCrashes() {
		if (handlerSet) {
			return;
		}
		handlerSet = true;
		final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
			try {
				line("CRASH on thread " + (thread == null ? "?" : thread.getName()) + "\n"
						+ CrashReport.trace(error));
				CrashLogs.recordUncaughtProcessCrash(appContext, thread, error);
			}
			catch (final Throwable e) {
				Log.e(TAG, "Unable to log the crash", e);
			}
			if (next != null) {
				next.uncaughtException(thread, error);
			}
		});
	}

	private static String header(final Context context) {
		final BuildInfo build = BuildInfo.current();
		final StringBuilder out = new StringBuilder(512);
		out.append("Warsmash session log\n");
		out.append("App version: ").append(build.getVersionName()).append('\n');
		out.append("Commit: ").append(build.getBuildId()).append('\n');
		out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
		out.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
				.append(")\n");
		final ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
		if (manager != null) {
			final ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
			manager.getMemoryInfo(memory);
			out.append("Memory: ").append(memory.availMem >> 20).append(" MB free of ").append(memory.totalMem >> 20)
					.append(" MB, app limit ").append(manager.getLargeMemoryClass()).append(" MB\n");
		}
		out.append('\n');
		return out.toString();
	}
}
