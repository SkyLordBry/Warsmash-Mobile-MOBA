package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.OffHeapBlock;

/** A file under a DX10 header holds what the same format holds under its own four character code. */
class DdsDx10Test {
	private static final int DX10 = 'D' | ('X' << 8) | ('1' << 16) | ('0' << 24);

	@Test
	void blockFormatsDecodeAsTheirLegacyCodes() throws IOException {
		final int[] dxgi = { 71, 72, 74, 75, 77, 78 };
		final String[] legacy = { "DXT1", "DXT1", "DXT3", "DXT3", "DXT5", "DXT5" };
		for (int f = 0; f < dxgi.length; f++) {
			for (final int[] size : new int[][] { { 64, 32 }, { 13, 7 }, { 1, 1 } }) {
				final byte[] payload = payload(size[0], size[1], legacy[f].equals("DXT1") ? 8 : 16, 7 + f);
				final MipLevels expected = DdsDecoder.decode(ByteBuffer.wrap(file(0, legacy[f], size, payload)), 0, true)
						.getLevels();
				final MipLevels actual = DdsDecoder.decode(ByteBuffer.wrap(file(dxgi[f], null, size, payload)), 0, true)
						.getLevels();
				assertEquals(expected.count(), actual.count());
				for (int level = 0; level < expected.count(); level++) {
					assertArrayEquals(bytes(expected.getRgba(level)), bytes(actual.getRgba(level)));
				}
			}
		}
	}

	@Test
	void blocksOfADx10FileAreTheFilesBytes() {
		final int[] size = { 32, 16 };
		final byte[] payload = payload(size[0], size[1], 8, 3);
		final byte[] file = file(72, null, size, payload);
		final CompressedMips blocks = DdsDecoder.blocks(OffHeapBlock.copyOf(file), 0);
		assertNotNull(blocks);
		assertEquals(CompressedMips.FORMAT_RGBA_S3TC_DXT1, blocks.getFormat());
		final ByteBuffer top = blocks.getView(0);
		for (int i = 0; i < top.remaining(); i++) {
			assertEquals(file[148 + i], top.get(i));
		}
		blocks.free();
	}

	@Test
	void fourBytePixelsKeepOrSwapTheirChannels() throws IOException {
		final int[] size = { 5, 3 };
		final byte[] payload = new byte[5 * 3 * 4 * 2];
		new Random(5).nextBytes(payload);
		final ByteBuffer rgba = DdsDecoder.decode(ByteBuffer.wrap(file(28, null, new int[] { 5, 3 }, payload)), 0, false)
				.getRgba();
		final ByteBuffer bgra = DdsDecoder.decode(ByteBuffer.wrap(file(87, null, size, payload)), 0, false).getRgba();
		final byte[] kept = bytes(rgba);
		final byte[] swapped = bytes(bgra);
		for (int at = 0; at < 5 * 3 * 4; at += 4) {
			assertEquals(payload[at], kept[at]);
			assertEquals(payload[at + 3], kept[at + 3]);
			assertEquals(payload[at], swapped[at + 2]);
			assertEquals(payload[at + 2], swapped[at]);
			assertEquals(payload[at + 3], swapped[at + 3]);
		}
	}

	@Test
	void fourBytePixelsDecodeOffHeapToo() throws IOException {
		final byte[] payload = new byte[8 * 4 * 4 * 2];
		new Random(9).nextBytes(payload);
		final byte[] file = file(28, null, new int[] { 8, 4 }, payload);
		final OffHeapBlock block = OffHeapBlock.copyOf(file);
		final DdsDecoder image = DdsDecoder.decode(block.buffer(), 0, true, true);
		assertArrayEquals(Arrays.copyOf(payload, 8 * 4 * 4), bytes(image.getRgba()));
		image.getLevels().free();
		block.free();
	}

	@Test
	void formatsWithoutADecoderAreRefused() {
		assertThrows(IOException.class,
				() -> DdsDecoder.decode(ByteBuffer.wrap(file(10, null, new int[] { 4, 4 }, new byte[16])), 0, false));
	}

	/** One block of each BC7 mode and the pixels a reference decoder gives for it. */
	private static final String[][] BC7_BLOCKS = {
		{ "73dd8fdbecc7777382da96302fcd8379",
				"c565aeffd768a7ffb563b5ffe76aa0ffa78821ff733110ffccc52dffccc52dffbba828ffa78821ff733110ffefff39ffd7d2a0ffd0e85fffdebddeffd0e85fff" },
		{ "a29dcb2f18724d241789cfe3b1a20a98",
				"934785ff81556effa05763ffd75c50ffb12b77ff934785ff81556eff655378ffbc5a59ff81556eff89508affa8347bfff35e46fff35e46ff4a5081ff9e3d80ff" },
		{ "fc65f673a7bd9da6289f03d487100f09",
				"94decefff77339ffbab613fff77339ffdea552ffbbde6afff77339ffbab613ffad858bff4a42ffff94decefff77339ffad858bff7b62c6ffdea552ff94deceff" },
		{ "38e13d9907c776537097d732843ba34b",
				"b549adff326eaeff326eaeff2532c1ff3c6c96ff775ba1ff1e14caff326eaeff3c6c96fff038b8ff775ba1ff2532c1ff3c6c96ff775ba1fff038b8ffb549adff" },
		{ "7001a91575a74768ff8dfeeed715b541",
				"1b55a7a40852eb8c2f57a7be0852eb8c0852da8c1b55eba4425acad62f57dabe425acad6425a96d6425ab9d6425a96d62f57a7be1b55a7a40852758c1b5596a4" },
		{ "60c23a8349071190c41b661bd84a6211",
				"0442b2a61a18e9850f6f77ca249940eb1a42b2a61a9940eb0418e9850f18e9851a9940eb0418e9851a9940eb0f6f77ca0f42b2a6049940eb0f18e9850418e985" },
		{ "c004d8af003635ede90d7860fab5656b",
				"41bf8861b62499d1a93697c413fd81356f828f8d65908d8313fd81355a9f8c78886192a5c1159bdb4cb18a6b935394af4cb18a6b5a9f8c78935394af5a9f8c78" },
		{ "8090a132c7ac4556164f5503f668c2ec",
				"559fa3827db67969a2cb5151559fa38292d3b2aa559fa382a2cb5151308acb9aa694b97692d3b2aabb53c040559fa382bb53c040a694b976cf14c70ca694b976" },
	};

	@Test
	void bc7BlocksOfEveryModeDecodeToTheReferencePixels() throws IOException {
		for (final String[] block : BC7_BLOCKS) {
			final ByteBuffer rgba = DdsDecoder
					.decode(ByteBuffer.wrap(file(98, null, new int[] { 4, 4 }, hex(block[0]))), 0, false).getRgba();
			assertArrayEquals(hex(block[1]), bytes(rgba));
		}
	}

	@Test
	void bc7DecodesOnlyOnTheCpu() {
		assertEquals(null, DdsDecoder.blocks(OffHeapBlock.copyOf(file(98, null, new int[] { 4, 4 }, new byte[16])), 0));
	}

	@Test
	void twoChannelBlocksKeepTheirOrder() throws IOException {
		final byte[] first = payload(8, 8, 16, 21);
		final byte[] swapped = first.clone();
		for (int at = 0; at < swapped.length; at += 16) {
			System.arraycopy(first, at, swapped, at + 8, 8);
			System.arraycopy(first, at + 8, swapped, at, 8);
		}
		final byte[] legacy = bytes(
				DdsDecoder.decode(ByteBuffer.wrap(file(0, "ATI2", new int[] { 8, 8 }, swapped)), 0, false).getRgba());
		final byte[] bc5 = bytes(
				DdsDecoder.decode(ByteBuffer.wrap(file(83, null, new int[] { 8, 8 }, first)), 0, false).getRgba());
		assertArrayEquals(legacy, bc5);
	}

	@Test
	void oneChannelBlocksFillAllThree() throws IOException {
		final byte[] payload = payload(4, 4, 8, 4);
		final byte[] pixels = bytes(
				DdsDecoder.decode(ByteBuffer.wrap(file(80, null, new int[] { 4, 4 }, payload)), 0, false).getRgba());
		for (int at = 0; at < pixels.length; at += 4) {
			assertEquals(pixels[at], pixels[at + 1]);
			assertEquals(pixels[at], pixels[at + 2]);
			assertEquals((byte) 0xFF, pixels[at + 3]);
		}
	}

	private static byte[] hex(final String text) {
		final byte[] bytes = new byte[text.length() / 2];
		for (int i = 0; i < bytes.length; i++) {
			bytes[i] = (byte) Integer.parseInt(text.substring(i * 2, (i * 2) + 2), 16);
		}
		return bytes;
	}

	/** Header, extra header for dxgi other than 0, then the levels of a chain of payload bytes. */
	private static byte[] file(final int dxgi, final String legacy, final int[] size, final byte[] payload) {
		final int start = dxgi == 0 ? 128 : 148;
		final byte[] file = new byte[start + payload.length];
		System.arraycopy(payload, 0, file, start, payload.length);
		final ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		header.putInt(0, 0x20534444);
		header.putInt(8, 0x20000);
		header.putInt(12, size[1]);
		header.putInt(16, size[0]);
		int levels = 1;
		for (int edge = Math.max(size[0], size[1]); edge > 1; edge >>= 1) {
			levels++;
		}
		header.putInt(28, dxgi == 28 || dxgi == 87 ? 1 : levels);
		header.putInt(80, 0x4);
		header.putInt(84, dxgi == 0 ? legacy.charAt(0) | (legacy.charAt(1) << 8) | (legacy.charAt(2) << 16)
				| (legacy.charAt(3) << 24) : DX10);
		if (dxgi != 0) {
			header.putInt(128, dxgi);
		}
		return file;
	}

	/** Random blocks for every level of a chain. */
	private static byte[] payload(final int width, final int height, final int blockSize, final int seed) {
		int total = 0;
		int levels = 1;
		for (int edge = Math.max(width, height); edge > 1; edge >>= 1) {
			levels++;
		}
		for (int level = 0; level < levels; level++) {
			total += Math.max(1, (Math.max(1, width >> level) + 3) / 4)
					* Math.max(1, (Math.max(1, height >> level) + 3) / 4) * blockSize;
		}
		final byte[] bytes = new byte[total];
		new Random(seed).nextBytes(bytes);
		return bytes;
	}

	private static byte[] bytes(final ByteBuffer buffer) {
		final ByteBuffer view = buffer.duplicate();
		view.clear();
		final byte[] bytes = new byte[view.remaining()];
		view.get(bytes);
		return bytes;
	}
}
