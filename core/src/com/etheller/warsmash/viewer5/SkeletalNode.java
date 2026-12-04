package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;

public abstract class SkeletalNode extends GenericNode {
	protected static final Vector3 cameraRayHeap = new Vector3();
	protected static final Vector3 billboardAxisHeap = new Vector3();
	protected static final Quaternion rotationHeap = new Quaternion();
	protected static final Quaternion rotationHeap2 = new Quaternion();
	protected static final Vector3 scalingHeap = new Vector3();
	protected static final Quaternion inverseRotationHeap = new Quaternion();
	protected static final Vector3 inverseScaleHeap = new Vector3();
	protected static final Matrix4 localMatrixHeap = new Matrix4();
	protected static final Vector3 blendHeap = new Vector3();
	protected static final Vector3 blendScaleHeap = new Vector3();
	private static final Matrix4 worldMatrixHeap = new Matrix4();
	private static final Quaternion worldRotationHeap = new Quaternion();

	// The world transform of a node, kept in one array of its model instance with those of the instance's other nodes.
	// It stays on the heap: every animated node reads and writes it each frame, and on Android each access to a
	// direct buffer costs a call.
	public static final int WORLD_MATRIX = 0;
	public static final int WORLD_ROTATION = 16;
	public static final int WORLD_SCALE = 20;
	public static final int WORLD_STRIDE = 23;
	private static final float[] parentWorldHeap = new float[WORLD_STRIDE];
	private static final float[] ownWorldHeap = new float[WORLD_STRIDE];

	// The local pose of a node that no timeline moves is the same default for all of them: they read these, and a
	// node that is ever driven from outside takes a pose of its own first.
	private static final Vector3 NO_TRANSLATION = new Vector3();
	private static final Quaternion NO_ROTATION = new Quaternion(0, 0, 0, 1);
	private static final Vector3 NO_SCALING = new Vector3(1, 1, 1);

	public UpdatableObject object;

	public boolean billboarded;
	public boolean billboardedX;
	public boolean billboardedY;
	public boolean billboardedZ;

	// A node holds a blend pose only after a sequence change blended into it; most nodes of a map never do.
	public Quaternion localBlendRotation;
	public Vector3 localBlendScale;

	public Quaternion overrideWorldRotation;
	public Quaternion preOverrideLocalRotation;

	private final float[] world;
	private final int worldBase;
	/** The world location is worked out from the world matrix and the pivot once the node has been placed. */
	private boolean placed;

	/** The node keeps its world transform in world, {@link #WORLD_STRIDE} floats from worldBase. */
	public SkeletalNode(final float[] world, final int worldBase) {
		this.world = world;
		this.worldBase = worldBase;
		initWorld(world, worldBase);
		this.pivot = new Vector3();
		this.localLocation = new Vector3();
		this.localRotation = new Quaternion(0, 0, 0, 1);
		this.localScale = new Vector3(1, 1, 1);
		this.dontInheritTranslation = false;
		this.dontInheritRotation = false;
		this.dontInheritScaling = false;

		this.visible = true;
		this.wasDirty = false;

		/**
		 * The object associated with this node, if there is any.
		 *
		 * @member {?}
		 */
		this.object = null;

		this.localRotation.w = 1;

		this.localScale.set(1, 1, 1);

		this.dirty = true;

		this.billboarded = false;
		this.billboardedX = false;
		this.billboardedY = false;
		this.billboardedZ = false;
	}

	/** The world transform a node starts with: identity, at the origin. */
	private static void initWorld(final float[] world, final int base) {
		world[base + WORLD_MATRIX + Matrix4.M00] = 1;
		world[base + WORLD_MATRIX + Matrix4.M11] = 1;
		world[base + WORLD_MATRIX + Matrix4.M22] = 1;
		world[base + WORLD_MATRIX + Matrix4.M33] = 1;
		world[base + WORLD_ROTATION + 3] = 1;
		world[base + WORLD_SCALE] = 1;
		world[base + WORLD_SCALE + 1] = 1;
		world[base + WORLD_SCALE + 2] = 1;
	}

	private float world(final int index) {
		return this.world[this.worldBase + index];
	}

	@Override
	public final Matrix4 getWorldMatrix(final Matrix4 out) {
		copyWorldMatrix(out.val, 0);
		return out;
	}

	/** The 16 values of the world matrix into out from offset. */
	public final void copyWorldMatrix(final float[] out, final int offset) {
		System.arraycopy(this.world, this.worldBase + WORLD_MATRIX, out, offset, 16);
	}

	@Override
	public final void getWorld(final float[] out) {
		System.arraycopy(this.world, this.worldBase, out, 0, WORLD_STRIDE);
	}

	@Override
	public final float worldRotationX() {
		return world(WORLD_ROTATION);
	}

	@Override
	public final float worldRotationY() {
		return world(WORLD_ROTATION + 1);
	}

	@Override
	public final float worldRotationZ() {
		return world(WORLD_ROTATION + 2);
	}

	@Override
	public final float worldRotationW() {
		return world(WORLD_ROTATION + 3);
	}

	@Override
	public final float worldScaleX() {
		return world(WORLD_SCALE);
	}

	@Override
	public final float worldScaleY() {
		return world(WORLD_SCALE + 1);
	}

	@Override
	public final float worldScaleZ() {
		return world(WORLD_SCALE + 2);
	}

	@Override
	public final float worldLocationX() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M00) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M01) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M02) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M03);
	}

	@Override
	public final float worldLocationY() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M10) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M11) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M12) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M13);
	}

	@Override
	public final float worldLocationZ() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M20) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M21) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M22) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M23);
	}

	public void recalculateTransformation(final Scene scene, final float blendTimeRatio) {
		final float[] parentWorld = parentWorldHeap;
		this.parent.getWorld(parentWorld);
		final float[] world = ownWorldHeap;
		final float inverseBlendRatio = 1 - blendTimeRatio;
		final Quaternion computedRotation;
		Vector3 computedScaling;
		Vector3 computedLocation;

		if (this.dontInheritScaling) {
			computedScaling = scalingHeap;

			final Vector3 parentInverseScale = this.parent.getInverseWorldScale(inverseScaleHeap);
			computedScaling.x = parentInverseScale.x * this.localScale.x;
			computedScaling.y = parentInverseScale.y * this.localScale.y;
			computedScaling.z = parentInverseScale.z * this.localScale.z;

			world[WORLD_SCALE] = this.localScale.x;
			world[WORLD_SCALE + 1] = this.localScale.y;
			world[WORLD_SCALE + 2] = this.localScale.z;
		}
		else {
			if (!Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0)) {
				if (this.localBlendScale == null) {
					this.localBlendScale = new Vector3(1, 1, 1);
				}
				blendScaleHeap.set(this.localScale).scl(inverseBlendRatio)
						.add(blendHeap.set(this.localBlendScale).scl(blendTimeRatio));
				computedScaling = blendScaleHeap;
			}
			else {
				computedScaling = this.localScale;
			}

			world[WORLD_SCALE] = parentWorld[WORLD_SCALE] * this.localScale.x;
			world[WORLD_SCALE + 1] = parentWorld[WORLD_SCALE + 1] * this.localScale.y;
			world[WORLD_SCALE + 2] = parentWorld[WORLD_SCALE + 2] * this.localScale.z;
		}

		if (this.billboarded) {
			computedRotation = rotationHeap;

			this.parent.getInverseWorldRotation(computedRotation);
			if (scene != null) {
				// TODO null scene is stupid, and happens rarely
				computedRotation.mul(scene.camera.inverseRotation);
			}

			convertBasis(computedRotation);
			computedRotation.mul(this.localRotation);
		}
		else {
			computedRotation = rotationHeap.set(this.localRotation);
			if (!Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0)) {
				if (this.localBlendRotation == null) {
					this.localBlendRotation = new Quaternion(0, 0, 0, 1);
				}
				computedRotation.slerp(this.localBlendRotation, blendTimeRatio);
			}

			if (this.billboardedX) {
				if (computedScaling == this.localScale) {
					computedScaling = scalingHeap.set(computedScaling);
				}
				// It took me many hours to deduce from playing around that this negative one
				// multiplier should be here. I suggest a lot of testing before you remove it.
				computedScaling.z *= -1;

				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				rotationHeap2.transform(cameraRayHeap);

				billboardAxisHeap.set(1, 0, 0);
				final float angle = (float) Math.atan2(cameraRayHeap.z, cameraRayHeap.y);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.billboardedY) {
				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				rotationHeap2.transform(cameraRayHeap);

				billboardAxisHeap.set(0, 1, 0);
				final float angle = (float) Math.atan2(-cameraRayHeap.z, cameraRayHeap.x);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.billboardedZ) {
				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				rotationHeap2.transform(cameraRayHeap);

				billboardAxisHeap.set(0, 0, 1);
				final float angle = (float) Math.atan2(cameraRayHeap.y, cameraRayHeap.x);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.dontInheritRotation) {
				computedRotation.mulLeft(this.parent.getInverseWorldRotation(inverseRotationHeap));
			}
		}

		computedLocation = this.localLocation;
		RenderMathUtils.fromRotationTranslationScaleOrigin(computedRotation, computedLocation, computedScaling,
				localMatrixHeap, this.pivot);

		System.arraycopy(parentWorld, WORLD_MATRIX, worldMatrixHeap.val, 0, 16);
		final float[] m = worldMatrixHeap.mul(localMatrixHeap).val;
		System.arraycopy(m, 0, world, WORLD_MATRIX, 16);

		final Quaternion worldRotation = worldRotationHeap.set(parentWorld[WORLD_ROTATION],
				parentWorld[WORLD_ROTATION + 1], parentWorld[WORLD_ROTATION + 2], parentWorld[WORLD_ROTATION + 3])
				.mul(computedRotation);
		world[WORLD_ROTATION] = worldRotation.x;
		world[WORLD_ROTATION + 1] = worldRotation.y;
		world[WORLD_ROTATION + 2] = worldRotation.z;
		world[WORLD_ROTATION + 3] = worldRotation.w;
		System.arraycopy(world, 0, this.world, this.worldBase, WORLD_STRIDE);

		this.placed = true;
	}

	public void beginBlending() {
		if (this.localBlendRotation == null) {
			this.localBlendRotation = new Quaternion(0, 0, 0, 1);
			this.localBlendScale = new Vector3(1, 1, 1);
		}
		if (this.preOverrideLocalRotation != null) {
			this.localBlendRotation.set(this.preOverrideLocalRotation);
			this.preOverrideLocalRotation = null;
		}
		else {
			this.localBlendRotation.set(this.localRotation);
		}
		this.localBlendScale.set(this.localScale);
	}

	public void updateChildren(final float dt, final Scene scene) {
		if (this.children == null) {
			return;
		}
		for (int i = 0, l = this.children.size(); i < l; i++) {
			this.children.get(i).update(dt, scene);
		}
	}

	/** Makes this node hold the default pose of its own where it only shared it (see the constants above). */
	public void shareDefaultPose(final boolean translation, final boolean rotation, final boolean scaling) {
		if (translation) {
			this.localLocation = NO_TRANSLATION;
		}
		if (rotation) {
			this.localRotation = NO_ROTATION;
		}
		if (scaling) {
			this.localScale = NO_SCALING;
		}
	}

	public void ownLocalPose() {
		if (this.localLocation == NO_TRANSLATION) {
			this.localLocation = new Vector3(NO_TRANSLATION);
		}
		if (this.localRotation == NO_ROTATION) {
			this.localRotation = new Quaternion(NO_ROTATION);
		}
		if (this.localScale == NO_SCALING) {
			this.localScale = new Vector3(NO_SCALING);
		}
	}

	public void setOverrideWorldRotation(final Quaternion overrideLocalRotation) {
		ownLocalPose();
		this.overrideWorldRotation = overrideLocalRotation;
		this.preOverrideLocalRotation = new Quaternion();
		this.preOverrideLocalRotation.set(this.localRotation);
	}

	protected abstract void convertBasis(Quaternion computedRotation);
}
