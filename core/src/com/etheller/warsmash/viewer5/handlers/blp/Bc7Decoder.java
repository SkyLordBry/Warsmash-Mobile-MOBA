package com.etheller.warsmash.viewer5.handlers.blp;

import java.util.Arrays;

/** The BC7 block decoder: eight modes of one to three subsets, with an optional channel rotation. */
final class Bc7Decoder {
	/** Which subset each pixel of a block is in, two bits a pixel, for the 64 partitions of two subsets. */
	private static final int[] PARTITIONS_2 = {
		0x50505050, 0x40404040, 0x54545454, 0x54505040,
		0x50404000, 0x55545450, 0x55545040, 0x54504000,
		0x50400000, 0x55555450, 0x55544000, 0x54400000,
		0x55555440, 0x55550000, 0x55555500, 0x55000000,
		0x55150100, 0x00004054, 0x15010000, 0x00405054,
		0x00004050, 0x15050100, 0x05010000, 0x40505054,
		0x00404050, 0x05010100, 0x14141414, 0x05141450,
		0x01155440, 0x00555500, 0x15014054, 0x05414150,
		0x44444444, 0x55005500, 0x11441144, 0x05055050,
		0x05500550, 0x11114444, 0x41144114, 0x44111144,
		0x15055054, 0x01055040, 0x05041050, 0x05455150,
		0x14414114, 0x50050550, 0x41411414, 0x00141400,
		0x00041504, 0x00105410, 0x10541000, 0x04150400,
		0x50410514, 0x41051450, 0x05415014, 0x14054150,
		0x41050514, 0x41505014, 0x40011554, 0x54150140,
		0x50505500, 0x00555050, 0x15151010, 0x54540404,
	};
	/** The same for the 64 partitions of three subsets. */
	private static final int[] PARTITIONS_3 = {
		0xAA685050, 0x6A5A5040, 0x5A5A4200, 0x5450A0A8,
		0xA5A50000, 0xA0A05050, 0x5555A0A0, 0x5A5A5050,
		0xAA550000, 0xAA555500, 0xAAAA5500, 0x90909090,
		0x94949494, 0xA4A4A4A4, 0xA9A59450, 0x2A0A4250,
		0xA5945040, 0x0A425054, 0xA5A5A500, 0x55A0A0A0,
		0xA8A85454, 0x6A6A4040, 0xA4A45000, 0x1A1A0500,
		0x0050A4A4, 0xAAA59090, 0x14696914, 0x69691400,
		0xA08585A0, 0xAA821414, 0x50A4A450, 0x6A5A0200,
		0xA9A58000, 0x5090A0A8, 0xA8A09050, 0x24242424,
		0x00AA5500, 0x24924924, 0x24499224, 0x50A50A50,
		0x500AA550, 0xAAAA4444, 0x66660000, 0xA5A0A5A0,
		0x50A050A0, 0x69286928, 0x44AAAA44, 0x66666600,
		0xAA444444, 0x54A854A8, 0x95809580, 0x96969600,
		0xA85454A8, 0x80959580, 0xAA141414, 0x96960000,
		0xAAAA1414, 0xA05050A0, 0xA0A5A5A0, 0x96000000,
		0x40804080, 0xA9A8A9A8, 0xAAAAAA44, 0x2A4A5254,
	};
	/** The pixel whose index drops its top bit, for the second subset of two, and the second and third of three. */
	private static final int[] ANCHOR_2 = { 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 2, 8, 2,
			2, 8, 8, 15, 2, 8, 2, 2, 8, 8, 2, 2, 15, 15, 6, 8, 2, 8, 15, 15, 2, 8, 2, 2, 2, 15, 15, 6, 6, 2, 6, 8,
			15, 15, 2, 2, 15, 15, 15, 15, 15, 2, 2, 15 };
	private static final int[] ANCHOR_3_A = { 3, 3, 15, 15, 8, 3, 15, 15, 8, 8, 6, 6, 6, 5, 3, 3, 3, 3, 8, 15, 3, 3, 6,
			10, 5, 8, 8, 6, 8, 5, 15, 15, 8, 15, 3, 5, 6, 10, 8, 15, 15, 3, 15, 5, 15, 15, 15, 15, 3, 15, 5, 5, 5,
			8, 5, 10, 5, 10, 8, 13, 15, 12, 3, 3 };
	private static final int[] ANCHOR_3_B = { 15, 8, 8, 3, 15, 15, 3, 8, 15, 15, 15, 15, 15, 15, 15, 8, 15, 8, 15, 3,
			15, 8, 15, 8, 3, 15, 6, 10, 15, 15, 10, 8, 15, 3, 15, 10, 10, 8, 9, 10, 6, 15, 8, 15, 3, 6, 6, 8, 15, 3,
			15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 3, 15, 15, 8 };
	private static final int[] WEIGHTS_2 = { 0, 21, 43, 64 };
	private static final int[] WEIGHTS_3 = { 0, 9, 18, 27, 37, 46, 55, 64 };
	private static final int[] WEIGHTS_4 = { 0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64 };
	private static final int[] SUBSETS = { 3, 2, 3, 2, 1, 1, 1, 2 };
	private static final int[] PARTITION_BITS = { 4, 6, 6, 6, 0, 0, 0, 6 };
	private static final int[] ROTATION_BITS = { 0, 0, 0, 0, 2, 2, 0, 0 };
	private static final int[] COLOR_BITS = { 4, 6, 5, 7, 5, 7, 7, 5 };
	private static final int[] ALPHA_BITS = { 0, 0, 0, 0, 6, 8, 7, 5 };
	/** One p-bit for each endpoint. */
	private static final boolean[] ENDPOINT_PBITS = { true, false, false, true, false, false, true, true };
	/** One p-bit for each subset, shared by its two endpoints. */
	private static final boolean[] SHARED_PBITS = { false, true, false, false, false, false, false, false };
	private static final int[] INDEX_BITS = { 3, 3, 2, 2, 2, 2, 4, 2 };
	/** The separate alpha indices of the modes that have them. */
	private static final int[] ALPHA_INDEX_BITS = { 0, 0, 0, 0, 3, 2, 0, 0 };

	private Bc7Decoder() {
	}

	private static int bits(final byte[] src, final int offset, final int start, final int count) {
		int value = 0;
		for (int i = 0; i < count; i++) {
			final int at = start + i;
			value |= ((src[offset + (at >> 3)] >> (at & 7)) & 1) << i;
		}
		return value;
	}

	private static int expand(final int value, final int count) {
		final int shifted = value << (8 - count);
		return shifted | (shifted >> count);
	}

	private static int[] weights(final int indexBits) {
		return indexBits == 2 ? WEIGHTS_2 : indexBits == 3 ? WEIGHTS_3 : WEIGHTS_4;
	}

	private static int mix(final int from, final int to, final int weight) {
		return (((64 - weight) * from) + (weight * to) + 32) >> 6;
	}

	/** Decodes the 16 byte block at offset into out, 16 RGBA pixels in rows of four; a reserved mode gives zeros. */
	static void decode(final byte[] src, final int offset, final byte[] out) {
		int mode = 0;
		while ((mode < 8) && (bits(src, offset, mode, 1) == 0)) {
			mode++;
		}
		if (mode == 8) {
			Arrays.fill(out, 0, 64, (byte) 0);
			return;
		}
		int at = mode + 1;
		final int subsets = SUBSETS[mode];
		final int partition = bits(src, offset, at, PARTITION_BITS[mode]);
		at += PARTITION_BITS[mode];
		final int rotation = bits(src, offset, at, ROTATION_BITS[mode]);
		at += ROTATION_BITS[mode];
		int indexSelection = 0;
		if (mode == 4) {
			indexSelection = bits(src, offset, at, 1);
			at += 1;
		}
		final int endpoints = subsets * 2;
		final int colorBits = COLOR_BITS[mode];
		final int alphaBits = ALPHA_BITS[mode];
		final int[][] endpoint = new int[endpoints][4];
		for (int channel = 0; channel < 3; channel++) {
			for (int i = 0; i < endpoints; i++) {
				endpoint[i][channel] = bits(src, offset, at, colorBits);
				at += colorBits;
			}
		}
		if (alphaBits > 0) {
			for (int i = 0; i < endpoints; i++) {
				endpoint[i][3] = bits(src, offset, at, alphaBits);
				at += alphaBits;
			}
		}
		final int[] pbits = new int[endpoints];
		if (ENDPOINT_PBITS[mode]) {
			for (int i = 0; i < endpoints; i++) {
				pbits[i] = bits(src, offset, at++, 1);
			}
		}
		else if (SHARED_PBITS[mode]) {
			for (int i = 0; i < subsets; i++) {
				final int pbit = bits(src, offset, at++, 1);
				pbits[i * 2] = pbit;
				pbits[(i * 2) + 1] = pbit;
			}
		}
		final boolean hasPbits = ENDPOINT_PBITS[mode] || SHARED_PBITS[mode];
		for (int i = 0; i < endpoints; i++) {
			for (int channel = 0; channel < 3; channel++) {
				endpoint[i][channel] = hasPbits ? expand((endpoint[i][channel] << 1) | pbits[i], colorBits + 1)
						: expand(endpoint[i][channel], colorBits);
			}
			if (alphaBits == 0) {
				endpoint[i][3] = 255;
			}
			else {
				endpoint[i][3] = hasPbits ? expand((endpoint[i][3] << 1) | pbits[i], alphaBits + 1)
						: expand(endpoint[i][3], alphaBits);
			}
		}
		final int colorIndexBits;
		final int alphaIndexBits;
		if (mode == 4) {
			colorIndexBits = indexSelection == 0 ? 2 : 3;
			alphaIndexBits = indexSelection == 0 ? 3 : 2;
		}
		else {
			colorIndexBits = INDEX_BITS[mode];
			alphaIndexBits = ALPHA_INDEX_BITS[mode] == 0 ? colorIndexBits : ALPHA_INDEX_BITS[mode];
		}
		final boolean separateAlpha = ALPHA_INDEX_BITS[mode] != 0;
		// Mode 4 stores its two bit index set first whichever set the colour uses.
		final int firstBits = mode == 4 ? 2 : colorIndexBits;
		final int[] firstIndices = readIndices(src, offset, at, firstBits, subsets, partition);
		at += (16 * firstBits) - subsets;
		int[] secondIndices = firstIndices;
		if (separateAlpha) {
			final int secondBits = mode == 4 ? 3 : alphaIndexBits;
			secondIndices = readIndices(src, offset, at, secondBits, subsets, partition);
		}
		final int[] colorIndices;
		final int[] alphaIndices;
		if (mode == 4) {
			colorIndices = indexSelection == 0 ? firstIndices : secondIndices;
			alphaIndices = indexSelection == 0 ? secondIndices : firstIndices;
		}
		else {
			colorIndices = firstIndices;
			alphaIndices = secondIndices;
		}
		final int[] colorWeights = weights(colorIndexBits);
		final int[] alphaWeights = weights(alphaIndexBits);
		for (int pixel = 0; pixel < 16; pixel++) {
			final int subset = subsetOf(mode, partition, pixel);
			final int[] low = endpoint[subset * 2];
			final int[] high = endpoint[(subset * 2) + 1];
			final int colorWeight = colorWeights[colorIndices[pixel]];
			final int alphaWeight = alphaWeights[alphaIndices[pixel]];
			int red = mix(low[0], high[0], colorWeight);
			int green = mix(low[1], high[1], colorWeight);
			int blue = mix(low[2], high[2], colorWeight);
			int alpha = mix(low[3], high[3], alphaWeight);
			final int swap;
			switch (rotation) {
			case 1:
				swap = red;
				red = alpha;
				alpha = swap;
				break;
			case 2:
				swap = green;
				green = alpha;
				alpha = swap;
				break;
			case 3:
				swap = blue;
				blue = alpha;
				alpha = swap;
				break;
			default:
				break;
			}
			out[pixel * 4] = (byte) red;
			out[(pixel * 4) + 1] = (byte) green;
			out[(pixel * 4) + 2] = (byte) blue;
			out[(pixel * 4) + 3] = (byte) alpha;
		}
	}

	private static int subsetOf(final int mode, final int partition, final int pixel) {
		if (SUBSETS[mode] == 1) {
			return 0;
		}
		final int[] table = SUBSETS[mode] == 2 ? PARTITIONS_2 : PARTITIONS_3;
		return (table[partition] >>> (2 * pixel)) & 3;
	}

	/** 16 indices of count bits each from bit start; the anchor pixel of each subset has its top bit implied zero. */
	private static int[] readIndices(final byte[] src, final int offset, final int start, final int count,
			final int subsets, final int partition) {
		final int[] indices = new int[16];
		int at = start;
		for (int pixel = 0; pixel < 16; pixel++) {
			final boolean anchor = (pixel == 0) || ((subsets == 2) && (pixel == ANCHOR_2[partition]))
					|| ((subsets == 3) && ((pixel == ANCHOR_3_A[partition]) || (pixel == ANCHOR_3_B[partition])));
			final int width = anchor ? count - 1 : count;
			indices[pixel] = bits(src, offset, at, width);
			at += width;
		}
		return indices;
	}
}
