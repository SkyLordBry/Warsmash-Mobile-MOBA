package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;

/** A model whose vertex group list is shorter than its vertex list is still loaded, the rest being group 0. */
class SetupGeosetsShortGroupsTest {
	@Test
	void verticesBeyondTheGroupListJoinGroupZero() throws Exception {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.vertices = new float[6 * 3];
		geoset.normals = new float[6 * 3];
		geoset.faces = new short[] { 0, 1, 2 };
		geoset.uvSets = new float[0][];
		geoset.selectionFlags = 4;
		geoset.matrixGroups = new long[] { 1, 1 };
		geoset.matrixIndices = new long[] { 3, 5 };
		geoset.vertexGroups = new short[] { 1, 1 };
		final SetupGeosets.Prepared prepared = SetupGeosets.prepare(Arrays.asList(geoset),
				Arrays.asList(new MdlxMaterial()), false);
		final Field geosets = SetupGeosets.Prepared.class.getDeclaredField("geosets");
		geosets.setAccessible(true);
		final Object out = ((Object[]) geosets.get(prepared))[0];
		final Field skinField = out.getClass().getDeclaredField("skin");
		skinField.setAccessible(true);
		final byte[] skin = (byte[]) skinField.get(out);
		// Five bytes a vertex: the first bone plus one, then three empty bones and the bone count.
		assertEquals(6 * 5, skin.length);
		assertEquals(6, skin[0]);
		assertEquals(6, skin[5]);
		for (int vertex = 2; vertex < 6; vertex++) {
			assertEquals(4, skin[vertex * 5]);
		}
	}
}
