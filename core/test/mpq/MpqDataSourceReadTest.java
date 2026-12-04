package mpq;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.MpqDataSource;

/** What the data source of an archive gives its callers, the same as a data folder gives them. */
class MpqDataSourceReadTest {
	private static MpqDataSource source(final byte[] archive) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive);
		return new MpqDataSource(new MPQArchive(channel), channel);
	}

	@Test
	void aReadFileStartsAtPositionZero() throws Exception {
		final byte[] content = "function main takes nothing returns nothing\nendfunction\n"
				.getBytes(StandardCharsets.UTF_8);
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("war3map.j", 0, builder.file(content));
		final ByteBuffer read = source(builder.build(new byte[0])).read("war3map.j");
		assertEquals(0, read.position());
		assertEquals(content.length, read.remaining());
		final byte[] bytes = new byte[read.remaining()];
		read.get(bytes);
		assertArrayEquals(content, bytes);
	}

	/**
	 * A protected map whose (listfile) is stored PKWARE compressed with a dictionary size the decompressor refuses is
	 * an archive with no listfile: every file is still found by its name.
	 */
	@Test
	void aListfileThatDoesNotUnpackIsNone() throws Exception {
		final byte[] sector = { 0x08, 0x00, 0x09, 0x11, 0x22, 0x33, 0x44, 0x55 };
		final ByteBuffer stored = ByteBuffer.allocate(8 + sector.length).order(ByteOrder.LITTLE_ENDIAN);
		stored.putInt(8).putInt(8 + sector.length).put(sector);
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("(listfile)", 0,
				builder.block(stored.array(), 100, BlockTable.FLAG_EXISTS | BlockTable.FLAG_COMPRESS));
		final byte[] info = { 1, 2, 3 };
		builder.chain("war3map.w3i", 0, builder.file(info));
		final MpqDataSource source = source(builder.build(new byte[0]));
		final Collection<String> listfile = source.getListfile();
		assertNull(listfile);
		assertTrue(source.has("war3map.w3i"));
		final ByteBuffer read = source.read("war3map.w3i");
		assertEquals(3, read.remaining());
	}
}
