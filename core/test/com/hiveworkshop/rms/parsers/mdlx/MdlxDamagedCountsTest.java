package com.hiveworkshop.rms.parsers.mdlx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.hiveworkshop.rms.util.BinaryReader;

/** Counts read from a cut or damaged model are checked against the bytes that are left before anything is made. */
class MdlxDamagedCountsTest {
	private static void putTag(final ByteBuffer buffer, final String tag) {
		buffer.put(tag.getBytes(StandardCharsets.US_ASCII));
	}

	private static ByteBuffer header(final int capacity) {
		final ByteBuffer buffer = ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN);
		putTag(buffer, "MDLX");
		putTag(buffer, "VERS");
		buffer.putInt(4);
		buffer.putInt(800);
		return buffer;
	}

	@Test
	void aModelOfFewerThanFourBytesIsRefusedWithItsSize() {
		final IllegalStateException error = assertThrows(IllegalStateException.class,
				() -> new MdlxModel(ByteBuffer.wrap(new byte[] { 'M', 'D' })));
		assertTrue(error.getMessage().contains("2 bytes"), error.getMessage());
	}

	/** Junk after the last chunk reads as a chunk of a huge size: the model keeps its chunks before it. */
	@Test
	void junkAfterTheLastChunkKeepsTheModel() {
		for (final int size : new int[] { 0x7FFFFFF0, -5 }) {
			final ByteBuffer buffer = header(64);
			putTag(buffer, "JUNK");
			buffer.putInt(size);
			buffer.putInt(12345);
			buffer.flip();
			final MdlxModel model = new MdlxModel(buffer);
			assertEquals(800, model.getVersion());
		}
	}

	/** A vertex count of 0x80000000 made a negative array size once multiplied by three. */
	@Test
	void aGeosetCountBeyondTheChunkKeepsTheModelBeforeIt() {
		final ByteBuffer buffer = header(128);
		putTag(buffer, "GEOS");
		buffer.putInt(20);
		buffer.putInt(20);
		putTag(buffer, "VRTX");
		buffer.putInt(0x80000000);
		buffer.putInt(0);
		buffer.flip();
		final MdlxModel model = new MdlxModel(buffer);
		assertEquals(800, model.getVersion());
		assertEquals(0, model.getGeosets().size());
	}

	@Test
	void countsAreCheckedAgainstTheBytesLeft() {
		final ByteBuffer bytes = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
		bytes.putInt(3).putInt(0x7FFFFFFF);
		final BinaryReader reader = new BinaryReader(bytes);
		assertEquals(3, reader.readCount(4));
		final BinaryReader.CountBeyondEndException error = assertThrows(BinaryReader.CountBeyondEndException.class,
				() -> reader.readCount(4));
		assertTrue(error.getMessage().contains("at byte 4"), error.getMessage());
		assertThrows(BinaryReader.CountBeyondEndException.class, () -> reader.readFloat32Array(-3));
		assertThrows(BinaryReader.CountBeyondEndException.class, () -> reader.readUInt8Array(9));
	}

	@Test
	void anUnknownInterpolationTypeIsNamed() {
		final IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> InterpolationType.getType(7));
		assertTrue(error.getMessage().contains("7"), error.getMessage());
		assertEquals(InterpolationType.BEZIER, InterpolationType.getType(3));
	}
}
