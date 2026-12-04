package com.etheller.warsmash.datasources;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import com.etheller.warsmash.util.FileReadChannel;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SharedChannelView;

import mpq.ArchivedFile;
import mpq.ArchivedFileExtractor;
import mpq.ArchivedFileStream;
import mpq.HashLookup;
import mpq.MPQArchive;
import mpq.MPQException;

public class MpqDataSource implements DataSource {

	private final MPQArchive archive;
	private final SeekableByteChannel inputChannel;

	public MpqDataSource(final MPQArchive archive, final SeekableByteChannel inputChannel) {
		this.archive = archive;
		this.inputChannel = inputChannel;
	}

	public MPQArchive getArchive() {
		return this.archive;
	}

	public SeekableByteChannel getInputChannel() {
		return this.inputChannel;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(archivePath(filepath)));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final ArchivedFileStream stream = stream(file);
		final InputStream newInputStream = Channels.newInputStream(stream);
		return newInputStream;
	}

	/**
	 * Every stream has an extractor of its own, whose buffers and decoders keep state, and a channel whose position is
	 * its own: threads read streams of this data source at the same time. A {@link FileReadChannel} keeps its position
	 * per thread, and a held archive is given to each stream as another channel over the same bytes.
	 */
	private ArchivedFileStream stream(final ArchivedFile file) {
		return new ArchivedFileStream(channel(), new ArchivedFileExtractor(), file);
	}

	private SeekableByteChannel channel() {
		if (this.inputChannel instanceof FileReadChannel) {
			return this.inputChannel;
		}
		if (this.inputChannel instanceof SeekableInMemoryByteChannel) {
			return new SeekableInMemoryByteChannel(((SeekableInMemoryByteChannel) this.inputChannel).array());
		}
		return new SharedChannelView(this.inputChannel);
	}

	/**
	 * A helper thread can read what this opens while the game thread reads others. The file is looked up again when
	 * opened: a sector table is loaded into the file the first time it is read.
	 */
	@Override
	public IndependentStream.Opener opener(final String filepath) {
		final String path = archivePath(filepath);
		try {
			this.archive.lookupHash2(new HashLookup(path));
		}
		catch (final MPQException exc) {
			return null;
		}
		return () -> {
			final ArchivedFile file;
			try {
				file = this.archive.lookupHash2(new HashLookup(path));
			}
			catch (final MPQException exc) {
				throw new IOException(exc);
			}
			return new IndependentStream.Buffered(Channels.newInputStream(stream(file)), 65536);
		};
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(archivePath(path)));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		try (final ArchivedFileStream stream = stream(file)) {
			final long size = stream.size();
			final ByteBuffer buffer = ByteBuffer.allocate((int) size);
			stream.read(buffer);
			buffer.flip();
			return buffer;
		}
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		// TODO Auto-generated method stub
		// System.out.println("getting it from the outside: " +
		// filepath);
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(archivePath(filepath)));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final File tempDir = new File(System.getProperty("java.io.tmpdir"), "RMSExtract");
		final File tempProduct = new File(tempDir, filepath.replace('\\', '/'));
		// Archive names come from the map: one with ".." must not write beside the extraction folder.
		if (!tempProduct.getCanonicalPath().startsWith(tempDir.getCanonicalPath() + File.separator)) {
			throw new IOException("Archive path outside the extraction folder: " + filepath);
		}
		tempProduct.delete();
		tempProduct.getParentFile().mkdirs();
		try (InputStream newInputStream = Channels
				.newInputStream(stream(file))) {
			Files.copy(newInputStream, tempProduct.toPath());
		}
		tempProduct.deleteOnExit();
		return tempProduct;
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return null;
	}

	@Override
	public boolean has(final String filepath) {
		try {
			this.archive.lookupPath(archivePath(filepath));
			return true;
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return false;
			}
			else {
				throw new RuntimeException(exc);
			}
		}
	}

	@Override
	public Collection<String> getListfile() {
		final ArchivedFile listfileContents;
		try {
			listfileContents = this.archive.lookupHash2(new HashLookup("(listfile)"));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			throw new RuntimeException(exc);
		}
		final Set<String> listfile = new HashSet<>();
		final InputStream newInputStream = Channels.newInputStream(stream(listfileContents));
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(newInputStream))) {
			String line;
			while ((line = reader.readLine()) != null) {
				listfile.add(line);
			}
		}
		catch (final IOException exc) {
			// The game finds every file by its name and never reads the listfile; protected maps store one that does
			// not unpack. Without it the archive is one with no listfile.
			Log.warn("The (listfile) of an archive does not read: " + exc.getMessage());
			return null;
		}
		return listfile;
	}

	/** Like the original's archives, a path names the same file with / as with \. */
	private static String archivePath(final String filepath) {
		return filepath.replace('/', '\\');
	}

	@Override
	public void close() throws IOException {
		this.inputChannel.close();
	}

}
