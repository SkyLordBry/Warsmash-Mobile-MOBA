package com.etheller.warsmash.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;

/**
 * A read-only view of a channel that other threads read too, with a position of its own. A channel with one position
 * for everybody would let a thread's seek land between another's seek and read; here a read is positional on a
 * {@link FileChannel}, and for any other channel the seek and the read happen under its lock.
 */
public final class SharedChannelView implements SeekableByteChannel {
	private final SeekableByteChannel shared;
	private long position;
	private boolean open = true;

	public SharedChannelView(final SeekableByteChannel shared) {
		this.shared = shared;
	}

	@Override
	public int read(final ByteBuffer dst) throws IOException {
		final int read;
		if (this.shared instanceof FileChannel) {
			read = ((FileChannel) this.shared).read(dst, this.position);
		}
		else {
			synchronized (this.shared) {
				this.shared.position(this.position);
				read = this.shared.read(dst);
			}
		}
		if (read > 0) {
			this.position += read;
		}
		return read;
	}

	@Override
	public long position() {
		return this.position;
	}

	@Override
	public SeekableByteChannel position(final long newPosition) {
		if (newPosition < 0) {
			throw new IllegalArgumentException("negative position");
		}
		this.position = newPosition;
		return this;
	}

	@Override
	public long size() throws IOException {
		return this.shared.size();
	}

	@Override
	public int write(final ByteBuffer src) {
		throw new NonWritableChannelException();
	}

	@Override
	public SeekableByteChannel truncate(final long size) {
		throw new NonWritableChannelException();
	}

	@Override
	public boolean isOpen() {
		return this.open && this.shared.isOpen();
	}

	/** The channel itself stays open for the others; only the data source closes it. */
	@Override
	public void close() {
		this.open = false;
	}
}
