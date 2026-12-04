package com.hiveworkshop.blizzard.casc.vfs;

import java.util.List;

/**
 * Represents a path node. Path nodes can either be prefix nodes or file nodes.
 */
public abstract class PathNode {
	private static final byte[] EMPTY_FRAGMENT = new byte[0];
	private static final byte[][] NO_FRAGMENTS = new byte[0][];

	/**
	 * The path fragments: a byte[] for the usual node of one fragment, else a byte[][]. Each fragment represents part
	 * of a path string. Due to the potential for multi byte encoding, one cannot assume that each fragment can be
	 * assembled into a valid string.
	 */
	private final Object pathFragments;

	protected PathNode(final List<byte[]> pathFragments) {
		// A storage holds some hundred thousand nodes; most have one fragment, and many an empty one.
		final int count = pathFragments.size();
		if (count == 1) {
			this.pathFragments = shared(pathFragments.get(0));
		}
		else if (count == 0) {
			this.pathFragments = NO_FRAGMENTS;
		}
		else {
			final byte[][] fragments = new byte[count][];
			for (int i = 0; i < count; i++) {
				fragments[i] = shared(pathFragments.get(i));
			}
			this.pathFragments = fragments;
		}
	}

	private static byte[] shared(final byte[] fragment) {
		return fragment.length == 0 ? EMPTY_FRAGMENT : fragment;
	}

	public int getPathFragmentCount() {
		return this.pathFragments instanceof byte[] ? 1 : ((byte[][]) this.pathFragments).length;
	}

	public byte[] getFragment(final int index) {
		if (this.pathFragments instanceof byte[]) {
			if (index != 0) {
				throw new ArrayIndexOutOfBoundsException(index);
			}
			return (byte[]) this.pathFragments;
		}
		return ((byte[][]) this.pathFragments)[index];
	}
}
