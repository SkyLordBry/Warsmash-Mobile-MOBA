package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;

import com.etheller.warsmash.util.OffHeapBlock;

/**
 * The float keys and key frames of a model's timelines, kept outside the Java heap: on a phone the keys of the HD
 * models of a big map are a large part of the few hundred MB the heap of an app may have, whatever memory the device
 * has. While the model is built they are packed into a heap buffer that grows; {@link #seal()} moves them into one
 * block of their exact size outside the heap. An array is found by the byte offset {@link #put} gives; offsets stay
 * the same when the keys move. The block goes with the model: it is freed once the model and its keys are
 * unreachable.
 */
final class KeyStore {
	private static final int FIRST_BYTES = 4 << 10;

	private volatile ByteBuffer buffer = ByteBuffer.allocate(FIRST_BYTES).order(ByteOrder.nativeOrder());
	// The blocks of every buffer this store had outside the heap: a reader may still hold a buffer that was replaced.
	private final ArrayList<OffHeapBlock> blocks = new ArrayList<>(1);
	private int used;
	// The arrays copied back onto the heap for the timelines that are played, by offset (see heapInts).
	private HashMap<Integer, Object> heapCopies;

	/** The offset of a copy of the array. */
	synchronized int put(final int[] array) {
		final int offset = reserve(array.length << 2);
		final ByteBuffer buffer = this.buffer;
		int at = offset;
		for (final int value : array) {
			buffer.putInt(at, value);
			at += 4;
		}
		return offset;
	}

	/** The offset of a copy of the array. */
	synchronized int put(final float[] array) {
		final int offset = reserve(array.length << 2);
		final ByteBuffer buffer = this.buffer;
		int at = offset;
		for (final float value : array) {
			buffer.putFloat(at, value);
			at += 4;
		}
		return offset;
	}

	/** The buffer holding the arrays, read at the offsets of {@link #put}. */
	ByteBuffer buffer() {
		return this.buffer;
	}

	/**
	 * A heap copy of count ints at the offset, made once and shared by every timeline that has them. Animating reads
	 * every key around the frame of every moving node each frame, and a read from a buffer outside the heap costs a
	 * call each on Android; only the keys of the models that are played come back, the others stay out of the heap.
	 */
	synchronized int[] heapInts(final int offset, final int count) {
		final Object copied = heapCopies().get(offset);
		if (copied instanceof int[]) {
			return (int[]) copied;
		}
		final int[] array = new int[count];
		for (int i = 0; i < count; i++) {
			array[i] = this.buffer.getInt(offset + (i << 2));
		}
		this.heapCopies.put(offset, array);
		return array;
	}

	/** A heap copy of count floats at the offset, as {@link #heapInts}. */
	synchronized float[] heapFloats(final int offset, final int count) {
		final Object copied = heapCopies().get(offset);
		if (copied instanceof float[]) {
			return (float[]) copied;
		}
		final float[] array = new float[count];
		for (int i = 0; i < count; i++) {
			array[i] = this.buffer.getFloat(offset + (i << 2));
		}
		this.heapCopies.put(offset, array);
		return array;
	}

	private HashMap<Integer, Object> heapCopies() {
		if (this.heapCopies == null) {
			this.heapCopies = new HashMap<>();
		}
		return this.heapCopies;
	}

	/** Moves the keys out of the heap into a block of their size; keys put after go there too. */
	synchronized void seal() {
		if (this.buffer.isDirect() || (this.used == 0)) {
			return;
		}
		moveTo(this.used, true);
	}

	private int reserve(final int bytes) {
		final int offset = this.used;
		final int needed = offset + bytes;
		if (needed > this.buffer.capacity()) {
			final int capacity = (int) Math.min(Integer.MAX_VALUE - 8,
					Math.max((long) needed, (long) this.buffer.capacity() * 2));
			moveTo(this.buffer.isDirect() ? needed : capacity, this.buffer.isDirect());
		}
		this.used = needed;
		return offset;
	}

	private void moveTo(final int capacity, final boolean offHeap) {
		final ByteBuffer moved;
		if (offHeap) {
			final OffHeapBlock block = OffHeapBlock.allocate(capacity);
			this.blocks.add(block);
			moved = block.buffer();
		}
		else {
			moved = ByteBuffer.allocate(capacity).order(ByteOrder.nativeOrder());
		}
		final ByteBuffer old = this.buffer;
		for (int at = 0; at < this.used; at += 4) {
			moved.putInt(at, old.getInt(at));
		}
		this.buffer = moved;
	}
}
