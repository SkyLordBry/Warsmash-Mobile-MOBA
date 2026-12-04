package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.OffHeapBlock;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;

/**
 * The top of a model's posed mesh, for what floats over it (health bars). Of the vertices that the same bones move,
 * only the few furthest out in some direction are kept, so that a pose moves only those. Over a sequence, the posed
 * points furthest out in each upward direction are kept, once per model and sequence: the camera looks at a model from
 * above and from the front, so the top on the screen can be the back of a head rather than its highest point.
 */
public final class ModelTop {
	private static final float[][] DIRECTIONS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 },
			{ 0, 0, -1 }, { 1, 1, 1 }, { 1, 1, -1 }, { 1, -1, 1 }, { 1, -1, -1 }, { -1, 1, 1 }, { -1, 1, -1 },
			{ -1, -1, 1 }, { -1, -1, -1 } };
	private static final int SAMPLES = 12;
	private static final float[][] UPWARD = upward();
	private static final SecondaryTag[] FORM_TAGS = { SecondaryTag.ALTERNATE, SecondaryTag.ALTERNATEEX,
			SecondaryTag.GOLD, SecondaryTag.LUMBER, SecondaryTag.DEFEND, SecondaryTag.SWIM, SecondaryTag.UPGRADE };
	private static final SecondaryTag[] UPGRADE_LEVELS = { SecondaryTag.FIRST, SecondaryTag.SECOND,
			SecondaryTag.THIRD, SecondaryTag.FOURTH, SecondaryTag.FIFTH };

	private static final float[] heap = new float[4];
	private static final Vector3 location = new Vector3();
	private static final Quaternion rotation = new Quaternion();
	private static final Vector3 scale = new Vector3();
	private static Matrix4[] worlds = new Matrix4[0];
	private static final Matrix4 local = new Matrix4();
	private static final float[] blend = new float[16];

	private ModelTop() {
	}

	/**
	 * Glows and other light effects are drawn additively over the model and are not part of its body; only a geoset
	 * with a layer that covers what is behind it counts.
	 */
	static boolean drawsSurface(final Material material) {
		for (final Layer layer : material.layers) {
			if (layer.filterMode < MdlxLayer.FilterMode.ADDITIVE.ordinal()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A geoset's points. Its vertices are grouped by the bones that move them and how much; each group keeps those
	 * bones and weights and the bind-pose points of its vertices that are furthest out in some direction.
	 */
	static final class Points {
		// Bones (four a group, -1 where it has fewer), weights, starts of the groups' points and the points, outside
		// the Java heap: the geosets of a big map's HD models have some MB of them, read only when a top is made.
		private final OffHeapBlock block;
		private final ByteBuffer data;
		private final int entries;
		private final int weightsAt;
		private final int startsAt;
		private final int pointsAt;

		private Points(final int[] bones, final float[] weights, final int[] starts, final float[] points) {
			this.entries = starts.length - 1;
			this.weightsAt = bones.length << 2;
			this.startsAt = this.weightsAt + (weights.length << 2);
			this.pointsAt = this.startsAt + (starts.length << 2);
			this.block = OffHeapBlock.allocate(Math.max(4, this.pointsAt + (points.length << 2)));
			this.data = this.block.buffer();
			for (int i = 0; i < bones.length; i++) {
				this.data.putInt(i << 2, bones[i]);
			}
			for (int i = 0; i < weights.length; i++) {
				this.data.putFloat(this.weightsAt + (i << 2), weights[i]);
			}
			for (int i = 0; i < starts.length; i++) {
				this.data.putInt(this.startsAt + (i << 2), starts[i]);
			}
			for (int i = 0; i < points.length; i++) {
				this.data.putFloat(this.pointsAt + (i << 2), points[i]);
			}
		}

		int entries() {
			return this.entries;
		}

		int bone(final int index) {
			return this.data.getInt(index << 2);
		}

		float weight(final int index) {
			return this.data.getFloat(this.weightsAt + (index << 2));
		}

		int start(final int entry) {
			return this.data.getInt(this.startsAt + (entry << 2));
		}

		float point(final int index) {
			return this.data.getFloat(this.pointsAt + (index << 2));
		}
	}

	static Points prepare(final MdlxGeoset geoset) {
		final float[] vertices = geoset.getVertices();
		final int count = vertices.length / 3;
		final short[] skin = geoset.skin;
		final short[] vertexGroups = geoset.getVertexGroups();
		final long[] matrixIndices = geoset.getMatrixIndices();
		final long[] groupSizes = geoset.getMatrixGroups();
		if ((count == 0) || ((skin == null) && ((matrixIndices == null) || (matrixIndices.length == 0)))) {
			return null;
		}
		final int[] groupStarts = SetupGeosets.matrixGroupStarts(geoset);
		final int directions = DIRECTIONS.length;
		final HashMap<Long, Integer> groups = new HashMap<>();
		final ArrayList<int[]> groupBones = new ArrayList<>();
		final ArrayList<float[]> groupWeights = new ArrayList<>();
		final ArrayList<float[]> groupBest = new ArrayList<>();
		final ArrayList<int[]> groupBestVertex = new ArrayList<>();
		final int[] bones = new int[4];
		final float[] weights = new float[4];
		for (int v = 0; v < count; v++) {
			Arrays.fill(bones, -1);
			Arrays.fill(weights, 0);
			long key;
			if (skin != null) {
				final int in = v * 8;
				int total = 0;
				for (int j = 0; j < 4; j++) {
					total += skin[in + 4 + j] & 0xFF;
				}
				key = 0;
				for (int j = 0; j < 4; j++) {
					final int weight = skin[in + 4 + j] & 0xFF;
					if ((total == 0) ? (j == 0) : (weight > 0)) {
						bones[j] = skin[in + j] & 0xFFFF;
						weights[j] = (total == 0) ? 1 : ((float) weight / total);
					}
					// Weights a few hundredths apart move a point alike, so such vertices share a group.
					key = (key << 16) | ((bones[j] & 0xFFF) << 4) | ((weight * 15) / 255);
				}
			}
			else {
				final int group = (v < vertexGroups.length) ? vertexGroups[v] : 0;
				if (group >= groupSizes.length) {
					continue;
				}
				final int size = Math.min(groupStarts[group + 1] - groupStarts[group], 4);
				for (int j = 0; j < size; j++) {
					bones[j] = (int) matrixIndices[groupStarts[group] + j];
					weights[j] = 1f / size;
				}
				key = group;
			}
			Integer index = groups.get(key);
			if (index == null) {
				index = groupBones.size();
				groups.put(key, index);
				groupBones.add(bones.clone());
				groupWeights.add(weights.clone());
				final float[] best = new float[directions];
				Arrays.fill(best, Float.NEGATIVE_INFINITY);
				groupBest.add(best);
				groupBestVertex.add(new int[directions]);
			}
			final float[] best = groupBest.get(index);
			final int[] bestVertex = groupBestVertex.get(index);
			final float x = vertices[v * 3];
			final float y = vertices[(v * 3) + 1];
			final float z = vertices[(v * 3) + 2];
			for (int d = 0; d < directions; d++) {
				final float[] direction = DIRECTIONS[d];
				final float dot = (x * direction[0]) + (y * direction[1]) + (z * direction[2]);
				if (dot > best[d]) {
					best[d] = dot;
					bestVertex[d] = v;
				}
			}
		}
		final int entries = groupBones.size();
		if (entries == 0) {
			return null;
		}
		final int[] unique = new int[directions];
		int points = 0;
		for (int i = 0; i < entries; i++) {
			points += distinct(groupBestVertex.get(i), unique);
		}
		final int[] entryBones = new int[entries * 4];
		final float[] entryWeights = new float[entries * 4];
		final int[] starts = new int[entries + 1];
		final float[] entryPoints = new float[points * 3];
		int point = 0;
		for (int i = 0; i < entries; i++) {
			System.arraycopy(groupBones.get(i), 0, entryBones, i * 4, 4);
			System.arraycopy(groupWeights.get(i), 0, entryWeights, i * 4, 4);
			starts[i] = point;
			final int distinct = distinct(groupBestVertex.get(i), unique);
			for (int j = 0; j < distinct; j++) {
				System.arraycopy(vertices, unique[j] * 3, entryPoints, point * 3, 3);
				point++;
			}
		}
		starts[entries] = point;
		return new Points(entryBones, entryWeights, starts, entryPoints);
	}

	private static int distinct(final int[] vertices, final int[] out) {
		int count = 0;
		outer: for (final int vertex : vertices) {
			for (int i = 0; i < count; i++) {
				if (out[i] == vertex) {
					continue outer;
				}
			}
			out[count++] = vertex;
		}
		return count;
	}

	/**
	 * The posed points that bound the top of the model, in model space, while it plays a sequence; null when the model
	 * has no skinned mesh or the sequence is not one of its own. They bound what all plain stands of the sequence's form
	 * (an alternate form, a worker's load, a building's upgrade) have in common: in each upward direction, the point of
	 * the stand that reaches least far. That is the standing unit's head, kept while it walks or fights, so that what
	 * floats over it does not jump with every swing or idle variant that raises a weapon.
	 */
	public static float[] standingPoints(final MdxModel model, final int sequence) {
		final List<Sequence> sequences = model.getSequences();
		if ((sequence < 0) || (sequence >= sequences.size()) || !model.ok) {
			return null;
		}
		float[][] cache = model.standingPoints;
		if ((cache == null) || (cache.length != sequences.size())) {
			cache = new float[sequences.size()][];
			model.standingPoints = cache;
		}
		if (cache[sequence] == null) {
			final EnumSet<SecondaryTag> form = form(sequences.get(sequence));
			final float[] common = new float[UPWARD.length * 4];
			for (int d = 0; d < UPWARD.length; d++) {
				common[(d * 4) + 3] = Float.POSITIVE_INFINITY;
			}
			boolean stands = false;
			for (int i = 0; i < sequences.size(); i++) {
				final Sequence stand = sequences.get(i);
				if ((stand.getPrimaryTags().size() == 1) && stand.getPrimaryTags().contains(PrimaryTag.STAND)
						&& stand.getSecondaryTags().equals(form)) {
					stands = true;
					keepLeast(common, reach(model, i));
				}
			}
			if (!stands) {
				keepLeast(common, reach(model, sequence));
			}
			cache[sequence] = distinctPoints(common);
		}
		return cache[sequence].length == 0 ? null : cache[sequence];
	}

	private static void keepLeast(final float[] common, final float[] reach) {
		for (int d = 0; d < UPWARD.length; d++) {
			final float distance = reach[(d * 4) + 3];
			if ((distance != Float.NEGATIVE_INFINITY) && (distance < common[(d * 4) + 3])) {
				System.arraycopy(reach, d * 4, common, d * 4, 4);
			}
		}
	}

	private static EnumSet<SecondaryTag> form(final Sequence sequence) {
		final EnumSet<SecondaryTag> tags = sequence.getSecondaryTags();
		final EnumSet<SecondaryTag> form = EnumSet.noneOf(SecondaryTag.class);
		for (final SecondaryTag tag : FORM_TAGS) {
			if (tags.contains(tag)) {
				form.add(tag);
			}
		}
		if (tags.contains(SecondaryTag.UPGRADE)) {
			for (final SecondaryTag tag : UPGRADE_LEVELS) {
				if (tags.contains(tag)) {
					form.add(tag);
				}
			}
		}
		return form;
	}

	private static float[][] upward() {
		final int azimuths = 12;
		final float[] elevations = { 15, 30, 45, 60 };
		final float[][] directions = new float[(azimuths * elevations.length) + 1][];
		int i = 0;
		for (final float elevation : elevations) {
			final double up = Math.toRadians(elevation);
			for (int a = 0; a < azimuths; a++) {
				final double around = (2 * Math.PI * a) / azimuths;
				directions[i++] = new float[] { (float) (Math.cos(up) * Math.cos(around)),
						(float) (Math.cos(up) * Math.sin(around)), (float) Math.sin(up) };
			}
		}
		directions[i] = new float[] { 0, 0, 1 };
		return directions;
	}

	/** For each upward direction, the posed point furthest that way over a sequence, as x, y, z and its distance. */
	private static float[] reach(final MdxModel model, final int sequence) {
		final long[] interval = model.getSequences().get(sequence).getInterval();
		final long length = Math.max(0, interval[1] - interval[0] - 1);
		final float[] best = new float[UPWARD.length * 4];
		for (int d = 0; d < UPWARD.length; d++) {
			best[(d * 4) + 3] = Float.NEGATIVE_INFINITY;
		}
		for (int sample = 0; sample < SAMPLES; sample++) {
			pose(model, sequence, (int) (interval[0] + ((length * sample) / (SAMPLES - 1))), best);
		}
		return best;
	}

	private static float[] distinctPoints(final float[] best) {
		final float[] points = new float[UPWARD.length * 3];
		int count = 0;
		outer: for (int d = 0; d < UPWARD.length; d++) {
			if (best[(d * 4) + 3] == Float.POSITIVE_INFINITY) {
				continue;
			}
			for (int i = 0; i < count; i++) {
				if ((points[i * 3] == best[d * 4]) && (points[(i * 3) + 1] == best[(d * 4) + 1])
						&& (points[(i * 3) + 2] == best[(d * 4) + 2])) {
					continue outer;
				}
			}
			System.arraycopy(best, d * 4, points, count * 3, 3);
			count++;
		}
		return Arrays.copyOf(points, count * 3);
	}

	/** Poses the model at a frame; the furthest point so far in each upward direction is kept in {@code best}. */
	private static void pose(final MdxModel model, final int sequence, final int frame, final float[] best) {
		final List<GenericObject> objects = model.genericObjects;
		final int count = objects.size();
		if (worlds.length < count) {
			final Matrix4[] grown = Arrays.copyOf(worlds, count);
			for (int i = worlds.length; i < count; i++) {
				grown[i] = new Matrix4();
			}
			worlds = grown;
		}
		final Matrix4[] worlds = ModelTop.worlds;
		final List<Integer> hierarchy = model.hierarchy;
		for (int h = 0, l = Math.min(hierarchy.size(), count); h < l; h++) {
			final int index = hierarchy.get(h);
			final GenericObject object = objects.get(index);
			object.getTranslation(heap, sequence, frame, 0);
			location.set(heap[0], heap[1], heap[2]);
			object.getRotation(heap, sequence, frame, 0);
			rotation.set(heap[0], heap[1], heap[2], heap[3]);
			object.getScale(heap, sequence, frame, 0);
			scale.set(heap[0], heap[1], heap[2]);
			RenderMathUtils.fromRotationTranslationScaleOrigin(rotation, location, scale, local, object.pivotVector());
			final int parent = (object.parentId == -1) ? -1 : model.nodeIndexOf(object.parentId);
			if ((parent >= 0) && (parent < count)) {
				worlds[index].set(worlds[parent]).mul(local);
			}
			else {
				worlds[index].set(local);
			}
		}
		for (final Geoset geoset : model.geosets) {
			final Points points = geoset.topPoints;
			if (points == null) {
				continue;
			}
			geoset.getAlpha(heap, sequence, frame, 0);
			if (heap[0] <= 0) {
				continue;
			}
			for (int entry = 0, entries = points.entries(); entry < entries; entry++) {
				final float[] m = blend;
				Arrays.fill(m, 0);
				for (int j = 0; j < 4; j++) {
					final int bone = points.bone((entry * 4) + j);
					if ((bone >= 0) && (bone < count)) {
						final float weight = points.weight((entry * 4) + j);
						final float[] boneMatrix = worlds[bone].val;
						for (int k = 0; k < 16; k++) {
							m[k] += weight * boneMatrix[k];
						}
					}
				}
				for (int p = points.start(entry), end = points.start(entry + 1); p < end; p++) {
					final float vx = points.point(p * 3);
					final float vy = points.point((p * 3) + 1);
					final float vz = points.point((p * 3) + 2);
					final float x = (m[Matrix4.M00] * vx) + (m[Matrix4.M01] * vy) + (m[Matrix4.M02] * vz)
							+ m[Matrix4.M03];
					final float y = (m[Matrix4.M10] * vx) + (m[Matrix4.M11] * vy) + (m[Matrix4.M12] * vz)
							+ m[Matrix4.M13];
					final float z = (m[Matrix4.M20] * vx) + (m[Matrix4.M21] * vy) + (m[Matrix4.M22] * vz)
							+ m[Matrix4.M23];
					for (int d = 0; d < UPWARD.length; d++) {
						final float[] direction = UPWARD[d];
						final float distance = (x * direction[0]) + (y * direction[1]) + (z * direction[2]);
						if (distance > best[(d * 4) + 3]) {
							best[d * 4] = x;
							best[(d * 4) + 1] = y;
							best[(d * 4) + 2] = z;
							best[(d * 4) + 3] = distance;
						}
					}
				}
			}
		}
	}
}
