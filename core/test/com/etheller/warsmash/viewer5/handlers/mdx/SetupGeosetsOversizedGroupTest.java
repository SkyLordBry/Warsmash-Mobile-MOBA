package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;

/**
 * Exported effects that store 0xFFFFFFFF as the size of their one matrix group (zBerserk_Green.mdx of a popular map)
 * are loaded with the matrix indices the geoset has.
 */
class SetupGeosetsOversizedGroupTest {
	private static MdlxGeoset geoset(final long[] groups, final long[] indices) {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.vertices = new float[4 * 3];
		geoset.normals = new float[4 * 3];
		geoset.faces = new short[] { 0, 1, 2 };
		geoset.uvSets = new float[0][];
		geoset.selectionFlags = 4;
		geoset.matrixGroups = groups;
		geoset.matrixIndices = indices;
		geoset.vertexGroups = new short[] { 0, 0, 0, 0 };
		return geoset;
	}

	@Test
	void aGroupLargerThanTheIndicesTakesTheIndicesLeft() throws Exception {
		assertArrayEquals(new int[] { 0, 1 },
				SetupGeosets.matrixGroupStarts(geoset(new long[] { 0xFFFFFFFFL }, new long[] { 7 })));
		assertArrayEquals(new int[] { 0, 2, 3, 3 },
				SetupGeosets.matrixGroupStarts(geoset(new long[] { 2, 5, 1 }, new long[] { 1, 2, 3 })));

		final SetupGeosets.Prepared prepared = SetupGeosets.prepare(
				Arrays.asList(geoset(new long[] { 0xFFFFFFFFL }, new long[] { 7 })), Arrays.asList(new MdlxMaterial()),
				false);
		final Field geosets = SetupGeosets.Prepared.class.getDeclaredField("geosets");
		geosets.setAccessible(true);
		final Object out = ((Object[]) geosets.get(prepared))[0];
		final Field skinField = out.getClass().getDeclaredField("skin");
		skinField.setAccessible(true);
		final byte[] skin = (byte[]) skinField.get(out);
		// Five bytes a vertex (four bones and the count): bone 7 plus one, one bone.
		assertEquals(4 * 5, skin.length);
		for (int vertex = 0; vertex < 4; vertex++) {
			assertEquals(8, skin[vertex * 5]);
			assertEquals(1, skin[(vertex * 5) + 4]);
		}
		ModelTop.prepare(geoset(new long[] { 0xFFFFFFFFL }, new long[] { 7 }));
	}
}
