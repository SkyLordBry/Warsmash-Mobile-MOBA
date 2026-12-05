package com.etheller.warsmash.android;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.launcher.CrashReport;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.ProblemReport;

/**
 * The crash log, written when the program crashes while the session logs are on, and the problem report made with
 * them: both are kept in the app's private files; a report is also copied to Download/Warsmash, where the player finds
 * it to attach to a GitHub issue. Nothing is sent anywhere by the app.
 */
final class CrashLogs {
	private static final String TAG = "Warsmash";
	/** The folder under Download the reports are copied to. */
	static final String FOLDER = "Warsmash";
	private static final String SHARED_FOLDER = "crash-logs";
	private static final String KEY_STARTUP_INCOMPLETE = "startupIncomplete";
	private static final String KEY_LAST_PROCESS_CRASH = "lastProcessCrash";
	private static final String KEY_PENDING_EXIT_REPORT = "pendingExitReport";
	private static final long LOGCAT_MILLIS = 5000;

	interface ReportCallback {
		void done(ProblemReport.Result result, String publishedPath);
	}
	/** In a debuggable build, this file in the app's files folder makes the next game crash after a few seconds. */
	private static final String CRASH_TEST_FILE = "crash-test";
	private static final long CRASH_TEST_MILLIS = 8000;
	/** Freed when the log is written, so that writing it after an OutOfMemoryError has room. */
	private static volatile byte[] reserve;

	private CrashLogs() {
	}

	/** Called once the crash handler is installed. */
	static void prepare() {
		reserve = new byte[256 << 10];
	}

	/** Called as a game starts from the launcher. */
	static void crashIfAsked(final Context context) {
		if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
			return;
		}
		final File trigger = new File(context.getFilesDir(), CRASH_TEST_FILE);
		if (!trigger.isFile()) {
			return;
		}
		final boolean memory = trigger.length() > 0;
		trigger.delete();
		new Thread(() -> {
			try {
				Thread.sleep(CRASH_TEST_MILLIS);
			}
			catch (final InterruptedException e) {
				return;
			}
			if (memory) {
				throw new OutOfMemoryError("Test crash");
			}
			throw new IllegalStateException("Test crash");
		}, "crash-test").start();
	}

	static boolean enabled(final Context context) {
		return AndroidSessionLog.enabled(context);
	}

	/** The folder the share goes from; the provider serves only this one. */
	static File privateFolder(final Context context) {
		return new File(context.getFilesDir(), SHARED_FOLDER);
	}

	/** The newest log the app can share, or null. */
	static File latest(final Context context) {
		final String[] names = privateFolder(context).list();
		final String newest = names == null ? null : CrashReport.newest(Arrays.asList(names));
		return newest == null ? null : new File(privateFolder(context), newest);
	}

	/** The crash logs, newest first. */
	static List<File> all(final Context context) {
		final List<String> names = new ArrayList<>();
		final String[] listed = privateFolder(context).list();
		if (listed != null) {
			for (final String name : listed) {
				if (CrashReport.isCrashLog(name)) {
					names.add(name);
				}
			}
		}
		names.sort((a, b) -> b.compareTo(a));
		final List<File> files = new ArrayList<>();
		for (final String name : names) {
			files.add(new File(privateFolder(context), name));
		}
		return files;
	}

	/** Writes the report of a game crash; never throws, as the program is already going down. */
	static void write(final AndroidLauncher game, final Thread thread, final Throwable error) {
		writeCrash(game, game, thread, error);
	}

	/** Writes an uncaught exception from any process thread and records a startup recovery note. */
	static void recordUncaughtProcessCrash(final Context context, final Thread thread, final Throwable error) {
		if (context == null) {
			return;
		}
		try {
			final String detail = describeError(error);
			context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE).edit()
					.putString(KEY_LAST_PROCESS_CRASH, detail)
					.commit();
		}
		catch (final Throwable ignored) {
		}
		writeCrash(context, null, thread, error);
	}

	private static void writeCrash(final Context context, final AndroidLauncher game, final Thread thread,
			final Throwable error) {
		reserve = null;
		try {
			if (!enabled(context)) {
				return;
			}
			final CrashReport.Details details = new CrashReport.Details();
			details.time = System.currentTimeMillis();
			details.thread = thread == null ? null : thread.getName();
			details.error = error;
			details.lastLogged = com.etheller.warsmash.util.Log.getLastError();
			details.lastLoggedMessage = com.etheller.warsmash.util.Log.getLastErrorMessage();
			if (details.lastLogged == error) {
				// The same exception, already printed above as the crash.
				details.lastLogged = null;
				details.lastLoggedMessage = null;
			}
			final BuildInfo build = BuildInfo.current();
			details.appVersion = build.getVersionName();
			details.commit = build.getCommit();
			details.device = Build.MANUFACTURER + " " + Build.MODEL;
			details.androidVersion = Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
			details.log = ownLog();
			details.renderer = CrashReport.rendererFrom(details.log);
			details.graphics = graphics(context);
			details.map = game == null ? null : map(game);
			details.memory = memoryAtCrash(context);
			final String name = CrashReport.fileName(details.time, ZoneId.systemDefault());
			store(context, name, CrashReport.text(details, ZoneId.systemDefault()).getBytes(StandardCharsets.UTF_8));
		}
		catch (final Throwable e) {
			Log.e(TAG, "Unable to write the crash log", e);
		}
	}

	private static String describeError(final Throwable error) {
		if (error == null) {
			return "Unexpected error";
		}
		final String type = error.getClass().getSimpleName();
		final String message = error.getMessage();
		return (message == null || message.trim().isEmpty()) ? type : (type + ": " + message.trim());
	}

	/** Marks whether the launcher is in the middle of opening with the chosen game data folder. */
	static void setStartupIncomplete(final Context context, final boolean incomplete) {
		if (context == null) {
			return;
		}
		final SharedPreferences.Editor edit = context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE)
				.edit().putBoolean(KEY_STARTUP_INCOMPLETE, incomplete);
		if (incomplete) {
			edit.commit();
		}
		else {
			edit.apply();
		}
	}

	/** Marks an OS-recorded abnormal exit so the next interactive screen can offer log export. */
	static void markExitRecoveryPending(final Context context, final String summary) {
		if ((context == null) || (summary == null)) {
			return;
		}
		context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE).edit()
				.putString(KEY_PENDING_EXIT_REPORT, summary)
				.apply();
	}

	/**
	 * Checks and clears any crash from the previous launcher/import startup attempt so a crash loop is interrupted
	 * and the setup screen can offer to export logs or pick a different folder.
	 */
	static String consumePendingStartupCrash(final Context context) {
		if (context == null) {
			return null;
		}
		final SharedPreferences prefs = context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE);
		final String explicit = prefs.getString(KEY_LAST_PROCESS_CRASH, null);
		final boolean incomplete = prefs.getBoolean(KEY_STARTUP_INCOMPLETE, false);
		final String pendingExit = prefs.getString(KEY_PENDING_EXIT_REPORT, null);
		if ((explicit == null) && !incomplete && (pendingExit == null)) {
			return null;
		}
		prefs.edit()
				.remove(KEY_LAST_PROCESS_CRASH)
				.putBoolean(KEY_STARTUP_INCOMPLETE, false)
				.remove(KEY_PENDING_EXIT_REPORT)
				.commit();
		if (explicit != null) {
			return explicit;
		}
		return pendingExit != null ? pendingExit : "Previous startup closed unexpectedly";
	}

	/** Checks and clears a pending abnormal OS exit summary once the launcher is ready to show dialogs. */
	static String consumePendingExitReport(final Context context) {
		if (context == null) {
			return null;
		}
		final SharedPreferences prefs = context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE);
		final String pendingExit = prefs.getString(KEY_PENDING_EXIT_REPORT, null);
		final String explicit = prefs.getString(KEY_LAST_PROCESS_CRASH, null);
		if ((pendingExit == null) && (explicit == null)) {
			return null;
		}
		prefs.edit().remove(KEY_PENDING_EXIT_REPORT).remove(KEY_LAST_PROCESS_CRASH).apply();
		return explicit != null ? explicit : pendingExit;
	}

	/** Builds and publishes a problem-report zip from logs/device facts without needing the game catalog. */
	static void buildBasicReport(final Context context, final ReportCallback callback) {
		final Context app = context.getApplicationContext();
		final Handler main = new Handler(Looper.getMainLooper());
		new Thread(() -> {
			ProblemReport.Result written = null;
			String published = null;
			try {
				final ProblemReport.Request request = reportRequest(app);
				written = ProblemReport.write(request, privateFolder(app), ZoneId.systemDefault());
				try {
					published = publish(app, written.file);
				}
				catch (final IOException | RuntimeException e) {
					Log.e(TAG, "Unable to copy the report for the player", e);
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.e(TAG, "Unable to create the bug report", e);
			}
			final ProblemReport.Result finalResult = written;
			final String finalPublished = published;
			main.post(() -> callback.done(finalResult, finalPublished));
		}, "basic-problem-report").start();
	}

	static String formatMegabytes(final long bytes) {
		return String.format(Locale.ROOT, "%.1f MB", bytes / (double) (1 << 20));
	}

	/** Keeps a log in the private folder and drops the oldest ones. */
	static void store(final Context context, final String name, final byte[] text) throws IOException {
		final File own = new File(privateFolder(context), name);
		own.getParentFile().mkdirs();
		try (OutputStream out = new java.io.FileOutputStream(own)) {
			out.write(text);
		}
		final String[] kept = privateFolder(context).list();
		if (kept != null) {
			for (final String old : CrashReport.expired(Arrays.asList(kept), CrashReport.KEEP)) {
				new File(privateFolder(context), old).delete();
			}
		}
	}

	/** The app's own log: an app may read it without a permission, and only its own process's lines. */
	static List<String> ownLog() {
		final List<String> lines = new ArrayList<>();
		final Thread reader = new Thread(() -> {
			Process process = null;
			try {
				process = new ProcessBuilder("logcat", "-d", "-t", Integer.toString(CrashReport.LOG_LINES),
						"--pid=" + android.os.Process.myPid()).redirectErrorStream(true).start();
				try (BufferedReader in = new BufferedReader(
						new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
					String line;
					while ((line = in.readLine()) != null) {
						synchronized (lines) {
							lines.add(line);
						}
					}
				}
			}
			catch (final IOException e) {
				synchronized (lines) {
					lines.add("The app log could not be read: " + e.getMessage());
				}
			}
			finally {
				if (process != null) {
					process.destroy();
				}
			}
		}, "crash-log-reader");
		reader.setDaemon(true);
		reader.start();
		try {
			reader.join(LOGCAT_MILLIS);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		synchronized (lines) {
			return new ArrayList<>(lines);
		}
	}

	static String graphics(final Context context) {
		try {
			final EngineSettings engine = new EngineSettings(context);
			return "set=" + engine.graphics(GraphicsSettings.KEY_SET, "")
					+ ", textureSize=" + engine.graphics(GraphicsSettings.KEY_TEXTURE_SIZE, "")
					+ ", textureCompression=" + engine.graphics(GraphicsSettings.KEY_TEXTURE_COMPRESSION, "")
					+ ", renderScale=" + engine.graphics(GraphicsSettings.KEY_RENDER_SCALE, "")
					+ ", frameCap=" + engine.number(LauncherOptions.KEY_FRAME_CAP, 0)
					+ ", particles=" + engine.number("particles", 2)
					+ ", unitShadows=" + engine.flag("unitShadows", true);
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	/** The memory notes of this run with the state now; never fails, a game that ran out of memory has little room. */
	private static String memoryAtCrash(final Context context) {
		try {
			MemoryState.note(context, "crash");
		}
		catch (final Throwable e) {
			Log.w(TAG, "Unable to note the memory at the crash", e);
		}
		return MemoryState.recent(context);
	}

	private static String map(final AndroidLauncher game) {
		try {
			return game.currentMapFile();
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	/**
	 * The part of a problem report the phone knows: the build, the device, the graphics, the session logs and the
	 * crash logs. Blocks while the logs are read, so not for the main thread.
	 */
	static ProblemReport.Request reportRequest(final Context context) {
		final ProblemReport.Request request = new ProblemReport.Request();
		request.time = System.currentTimeMillis();
		final BuildInfo build = BuildInfo.current();
		request.facts.put("App version", build.getVersionName());
		request.facts.put("Commit", build.getBuildId());
		request.facts.put("Device", Build.MANUFACTURER + " " + Build.MODEL);
		request.facts.put("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
		request.sessionLogs.addAll(AndroidSessionLog.sessions(context));
		String renderer = null;
		for (final File session : request.sessionLogs) {
			try {
				renderer = CrashReport.rendererFrom(
						java.nio.file.Files.readAllLines(session.toPath(), StandardCharsets.UTF_8));
			}
			catch (final IOException | RuntimeException e) {
				// An earlier session may name it.
			}
			if (renderer != null) {
				break;
			}
		}
		request.facts.put("GPU", renderer != null ? renderer : "not in the session logs (it is logged once a game runs)");
		request.facts.put("Graphics", graphics(context));
		final String simulationThread = System.getProperty("warsmash.simthread");
		if (simulationThread != null) {
			request.facts.put("Simulation thread", simulationThread);
		}
		request.crashLogs.addAll(all(context));
		final String exit = ExitLogs.lastSummary(context);
		if (exit != null) {
			request.facts.put("Last abnormal process exit", exit);
		}
		return request;
	}

	/**
	 * Where a report is copied for the player, as a file manager shows it: Download/Warsmash, or the app's own folder
	 * before Android 10 when the app may not write to Download.
	 */
	static String reportLocation(final Context context) {
		if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) || publicDownloadsWritable(context)) {
			return Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER;
		}
		return "Android/data/" + context.getPackageName() + "/files/" + Environment.DIRECTORY_DOWNLOADS;
	}

	private static boolean publicDownloadsWritable(final Context context) {
		return context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
				== android.content.pm.PackageManager.PERMISSION_GRANTED;
	}

	/**
	 * Copies a report where the player finds it ({@link #reportLocation}); only the newest {@link ProblemReport#KEEP}
	 * stay there. Blocks while the file is copied, so not for the main thread.
	 *
	 * @return the copy as a file manager shows it
	 */
	static String publish(final Context context, final File report) throws IOException {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			return publishToDownloads(context, report);
		}
		final String name = report.getName();
		final File folder = publicDownloadsWritable(context) ? publicFolder()
				: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
		if ((folder == null) || (!folder.isDirectory() && !folder.mkdirs())) {
			throw new IOException("No folder for the report");
		}
		java.nio.file.Files.copy(report.toPath(), new File(folder, name).toPath(),
				java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		final List<String> reports = new ArrayList<>();
		final String[] listed = folder.list();
		if (listed != null) {
			for (final String other : listed) {
				if (ProblemReport.isReport(other)) {
					reports.add(other);
				}
			}
		}
		reports.sort(null);
		for (int i = 0; i < (reports.size() - ProblemReport.KEEP); i++) {
			new File(folder, reports.get(i)).delete();
		}
		return reportLocation(context) + "/" + name;
	}

	@SuppressWarnings("deprecation")
	private static File publicFolder() {
		return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER);
	}

	/** Android 10 on: through the media store, which needs no permission for the app's own files. */
	private static String publishToDownloads(final Context context, final File report) throws IOException {
		final String name = report.getName();
		final ContentResolver resolver = context.getContentResolver();
		final Uri downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
		final String relative = Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER;
		final ContentValues values = new ContentValues();
		values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
		values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
		values.put(MediaStore.MediaColumns.RELATIVE_PATH, relative);
		values.put(MediaStore.MediaColumns.IS_PENDING, 1);
		final Uri uri = resolver.insert(downloads, values);
		if (uri == null) {
			throw new IOException("MediaStore made no file");
		}
		try (OutputStream out = resolver.openOutputStream(uri)) {
			if (out == null) {
				throw new IOException("MediaStore opened no file");
			}
			java.nio.file.Files.copy(report.toPath(), out);
		}
		catch (final IOException | RuntimeException e) {
			resolver.delete(uri, null, null);
			throw e;
		}
		final ContentValues done = new ContentValues();
		done.put(MediaStore.MediaColumns.IS_PENDING, 0);
		resolver.update(uri, done, null, null);
		// The app sees only the files it made itself, which is exactly the reports to rotate.
		final List<String> names = new ArrayList<>();
		final List<Long> ids = new ArrayList<>();
		try (Cursor cursor = resolver.query(downloads,
				new String[] { MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME },
				MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[] { relative + "%" }, null)) {
			while ((cursor != null) && cursor.moveToNext()) {
				if (ProblemReport.isReport(cursor.getString(1))) {
					ids.add(cursor.getLong(0));
					names.add(cursor.getString(1));
				}
			}
		}
		final List<String> sorted = new ArrayList<>(names);
		sorted.sort(null);
		final List<String> expired = sorted.subList(0, Math.max(0, sorted.size() - ProblemReport.KEEP));
		for (int i = 0; i < names.size(); i++) {
			if (expired.contains(names.get(i))) {
				resolver.delete(android.content.ContentUris.withAppendedId(downloads, ids.get(i)), null, null);
			}
		}
		// The media store renames a file whose name is taken.
		String shown = name;
		try (Cursor cursor = resolver.query(uri, new String[] { MediaStore.MediaColumns.DISPLAY_NAME }, null, null,
				null)) {
			if ((cursor != null) && cursor.moveToFirst() && (cursor.getString(0) != null)) {
				shown = cursor.getString(0);
			}
		}
		return relative + "/" + shown;
	}

	/** The share sheet for a file of the private folder. */
	static boolean share(final Context context, final File log, final String subject) {
		final Uri uri = CrashLogProvider.uri(context, log.getName());
		final Intent send = new Intent(Intent.ACTION_SEND);
		send.setType(CrashLogProvider.type(log.getName()));
		send.putExtra(Intent.EXTRA_STREAM, uri);
		send.putExtra(Intent.EXTRA_SUBJECT, subject);
		send.setClipData(ClipData.newRawUri(log.getName(), uri));
		send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		final Intent chooser = Intent.createChooser(send, null);
		chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		context.startActivity(chooser);
		return true;
	}
}
