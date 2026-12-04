package com.hiveworkshop.blizzard.casc.vfs;

import java.util.List;

/**
 * A file system node containing a logical file.
 */
public class FileNode extends PathNode {
	private final TVFSDecoder.References references;
	private final int referencesOffset;

	/**
	 * @param references       the file references of the TVFS file the node is in
	 * @param referencesOffset where this file's references are in them
	 */
	protected FileNode(final List<byte[]> pathFragments, final TVFSDecoder.References references,
			final int referencesOffset) {
		super(pathFragments);
		this.references = references;
		this.referencesOffset = referencesOffset;
	}

	public int getFileReferenceCount() {
		return this.references.count(this.referencesOffset);
	}

	/** Made when asked for: the storage references of all files took more memory than the rest of the tree. */
	public StorageReference getFileReference(final int index) {
		return this.references.get(this.referencesOffset, index);
	}

}
