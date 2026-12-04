package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/** A stretch of entropy data that holds no valid Huffman code decodes as libjpeg does, instead of failing the image. */
class JpegDecoderCorruptDataTest {
	@Test
	void corruptEntropyDataStillDecodes() throws IOException {
		final BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
		final Random random = new Random(5);
		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				image.setRGB(x, y, random.nextInt(0x1000000));
			}
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(image, "jpg", bytes);
		final byte[] clean = bytes.toByteArray();
		final JpegDecoder reference = JpegDecoder.decode(clean);

		// Overwrite the tail of the scan, before the end marker, with 0xFF 0x00 pairs: all-ones codes no table has.
		final byte[] corrupt = clean.clone();
		for (int i = corrupt.length - 400; i < (corrupt.length - 2); i += 2) {
			corrupt[i] = (byte) 0xFF;
			corrupt[i + 1] = 0;
		}
		final JpegDecoder decoded = JpegDecoder.decode(corrupt);
		assertEquals(reference.getWidth(), decoded.getWidth());
		assertEquals(reference.getHeight(), decoded.getHeight());
		assertEquals(reference.getComponentCount(), decoded.getComponentCount());
		// The first rows are before the damage and read the same.
		final int rowBytes = reference.getWidth() * reference.getComponentCount();
		assertArrayEquals(Arrays.copyOf(reference.getComponents(), rowBytes * 8),
				Arrays.copyOf(decoded.getComponents(), rowBytes * 8));
	}
}
