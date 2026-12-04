package com.etheller.warsmash.corpus;

/** One result of one reader on one file of one map. */
final class Finding {
	enum Status {
		OK, FAIL, TIMEOUT, WARN, INFO, SKIP
	}

	final String reader;
	final String file;
	final Status status;
	final String exception;
	final String message;
	final String frames;
	final long millis;

	Finding(final String reader, final String file, final Status status, final String exception,
			final String message, final String frames, final long millis) {
		this.reader = reader;
		this.file = file;
		this.status = status;
		this.exception = exception;
		this.message = message;
		this.frames = frames;
		this.millis = millis;
	}

	static Finding ok(final String reader, final String file, final long millis) {
		return new Finding(reader, file, Status.OK, "", "", "", millis);
	}

	static Finding note(final Status status, final String reader, final String file, final String message) {
		return new Finding(reader, file, status, "", message, "", 0);
	}

	static Finding failure(final String reader, final String file, final Throwable error, final long millis) {
		Throwable root = error;
		for (int depth = 0; (root.getCause() != null) && (root.getCause() != root) && (depth < 12); depth++) {
			root = root.getCause();
		}
		final boolean timeout = error instanceof java.util.concurrent.TimeoutException;
		return new Finding(reader, file, timeout ? Status.TIMEOUT : Status.FAIL, root.getClass().getName(),
				clean(String.valueOf(root.getMessage())), frames(error, root), millis);
	}

	/** The first frames of the code of the project in the failure, which are where it is to be looked for. */
	static String frames(final Throwable error, final Throwable root) {
		final StringBuilder out = new StringBuilder();
		int count = 0;
		for (final StackTraceElement element : root.getStackTrace()) {
			final String name = element.getClassName();
			if (name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.")
					|| name.startsWith("sun.") || name.startsWith("com.google.common.io.")) {
				if ((count == 0) && (out.length() == 0)) {
					// where the JDK itself threw is part of the cause
					out.append(shortName(element));
					count++;
				}
				continue;
			}
			if (out.length() > 0) {
				out.append(" < ");
			}
			out.append(shortName(element));
			if (++count >= 4) {
				break;
			}
		}
		return out.toString();
	}

	private static String shortName(final StackTraceElement element) {
		final String name = element.getClassName();
		return name.substring(name.lastIndexOf('.') + 1) + "." + element.getMethodName() + ":"
				+ element.getLineNumber();
	}

	private static String clean(final String message) {
		String text = message.replace('\r', ' ').replace('\n', ' ').replace('"', '\'');
		if (text.length() > 240) {
			text = text.substring(0, 240) + "...";
		}
		return text;
	}

	/** What failures with one cause have in common: the reader, the exception and the message without its numbers. */
	String signature() {
		return this.reader + " | " + this.exception + " | " + this.message.replaceAll("(?<![A-Za-z])[0-9]+", "#")
				.replaceAll("'[^']*'", "'..'");
	}
}
