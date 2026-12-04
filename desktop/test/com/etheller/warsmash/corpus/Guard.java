package com.etheller.warsmash.corpus;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Runs a reader on a thread of its own so that a reader that never returns costs the run its time limit, not its end. */
final class Guard {
	private ExecutorService pool = newPool();
	private int abandoned;

	private ExecutorService newPool() {
		return Executors.newSingleThreadExecutor(task -> {
			final Thread thread = new Thread(null, task, "corpus-reader", 64L << 20);
			thread.setDaemon(true);
			return thread;
		});
	}

	int abandoned() {
		return this.abandoned;
	}

	/** @throws Throwable what the reader threw, an Error included, or a TimeoutException */
	<T> T call(final Callable<T> reader, final long timeoutMillis) throws Throwable {
		final java.util.concurrent.atomic.AtomicReference<Thread> running = new java.util.concurrent.atomic.AtomicReference<>();
		final Future<T> future = this.pool.submit(() -> {
			running.set(Thread.currentThread());
			return reader.call();
		});
		try {
			return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
		}
		catch (final TimeoutException e) {
			future.cancel(true);
			final Thread stuck = running.get();
			// where the reader is, which is where it is stuck
			final StackTraceElement[] where = stuck != null ? stuck.getStackTrace() : new StackTraceElement[0];
			this.pool.shutdownNow();
			this.abandoned++;
			stop(stuck);
			this.pool = newPool();
			final TimeoutException timeout = new TimeoutException("no result in " + timeoutMillis + " ms");
			timeout.setStackTrace(where);
			throw timeout;
		}
		catch (final ExecutionException e) {
			throw e.getCause();
		}
	}

	@SuppressWarnings("deprecation")
	private static void stop(final Thread thread) {
		if (thread == null) {
			return;
		}
		try {
			// A reader in a loop does not look at the interrupt; the JDK of the build still lets the thread be stopped.
			thread.join(300);
			if (thread.isAlive()) {
				thread.stop();
			}
		}
		catch (final Throwable ignored) {
			// a thread that cannot be stopped stays as a daemon until the run ends
		}
	}

	void close() {
		this.pool.shutdownNow();
	}
}
