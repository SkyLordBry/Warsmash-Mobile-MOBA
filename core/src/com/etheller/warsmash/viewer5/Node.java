package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;

public abstract class Node extends GenericNode {
	protected static final Vector3 locationHeap = new Vector3();
	protected static final Quaternion rotationHeap = new Quaternion();
	protected static final Vector3 scalingHeap = new Vector3();
	protected static final Quaternion inverseRotationHeap = new Quaternion();
	protected static final Vector3 inverseScaleHeap = new Vector3();
	private static final float[] previousWorldHeap = new float[16 + 4 + 3];
	// The local matrix is only a step to the world matrix, made and used in one call: tens of thousands of model
	// instances kept one each.
	private static final Matrix4 localMatrixHeap = new Matrix4();

	public Vector3 worldLocation;
	public Quaternion worldRotation;
	public Vector3 worldScale;
	public Matrix4 worldMatrix;

	public Node() {
		this.pivot = new Vector3();
		this.localLocation = new Vector3();
		this.localRotation = new Quaternion();
		this.localScale = new Vector3(1, 1, 1);
		this.worldLocation = new Vector3();
		this.worldRotation = new Quaternion();
		this.worldScale = new Vector3(1, 1, 1);
		this.worldMatrix = new Matrix4();
		this.parent = null;
		this.dontInheritTranslation = false;
		this.dontInheritRotation = false;
		this.dontInheritScaling = false;

		this.visible = true;
		this.wasDirty = false;
		this.dirty = true;
	}

	@Override
	public final Matrix4 getWorldMatrix(final Matrix4 out) {
		System.arraycopy(this.worldMatrix.val, 0, out.val, 0, 16);
		return out;
	}

	@Override
	public final void getWorld(final float[] out) {
		System.arraycopy(this.worldMatrix.val, 0, out, SkeletalNode.WORLD_MATRIX, 16);
		out[SkeletalNode.WORLD_ROTATION] = this.worldRotation.x;
		out[SkeletalNode.WORLD_ROTATION + 1] = this.worldRotation.y;
		out[SkeletalNode.WORLD_ROTATION + 2] = this.worldRotation.z;
		out[SkeletalNode.WORLD_ROTATION + 3] = this.worldRotation.w;
		out[SkeletalNode.WORLD_SCALE] = this.worldScale.x;
		out[SkeletalNode.WORLD_SCALE + 1] = this.worldScale.y;
		out[SkeletalNode.WORLD_SCALE + 2] = this.worldScale.z;
	}

	@Override
	public final float worldRotationX() {
		return this.worldRotation.x;
	}

	@Override
	public final float worldRotationY() {
		return this.worldRotation.y;
	}

	@Override
	public final float worldRotationZ() {
		return this.worldRotation.z;
	}

	@Override
	public final float worldRotationW() {
		return this.worldRotation.w;
	}

	@Override
	public final float worldScaleX() {
		return this.worldScale.x;
	}

	@Override
	public final float worldScaleY() {
		return this.worldScale.y;
	}

	@Override
	public final float worldScaleZ() {
		return this.worldScale.z;
	}

	@Override
	public final float worldLocationX() {
		return this.worldLocation.x;
	}

	@Override
	public final float worldLocationY() {
		return this.worldLocation.y;
	}

	@Override
	public final float worldLocationZ() {
		return this.worldLocation.z;
	}

	public Node setLocation(final float x, final float y, final float z) {
		this.localLocation.set(x, y, z);
		this.dirty = true;
		return this;
	}

	public Node setLocation(final float[] location) {
		this.localLocation.set(location);
		this.dirty = true;
		return this;
	}

	public Node setLocation(final Vector3 location) {
		this.localLocation.set(location);
		this.dirty = true;
		return this;
	}

	public Node setRotation(final float[] rotation) {
		this.localRotation.set(rotation[0], rotation[1], rotation[2], rotation[3]);
		this.dirty = true;
		return this;
	}

	public Node setScale(final float[] varying) {
		this.localScale.set(varying);
		this.dirty = true;
		return this;
	}

	public Node setUniformScale(final float uniform) {
		this.localScale.set(uniform, uniform, uniform);
		this.dirty = true;
		return this;
	}

	public Node setTransformation(final Vector3 location, final Quaternion rotation, final Vector3 scale) {
		// TODO for performance, Ghostwolf did a direct field write on everything here.
		// I'm hoping we can get Java's JIT to just figure it out and do it on its own
		this.localLocation.set(location);
		this.localRotation.set(rotation);
		this.localScale.set(scale);
		this.dirty = true;
		return this;
	}

	public Node move(final float[] offset) {
		this.localLocation.add(offset[0], offset[1], offset[2]);

		this.dirty = true;

		return this;
	}

	public Node moveTo(final float[] offset) {
		this.localLocation.set(offset[0], offset[1], offset[2]);

		this.dirty = true;

		return this;
	}

	public Node rotate(final Quaternion rotation) {
		RenderMathUtils.mul(this.localRotation, this.localRotation, rotation);

		this.dirty = true;

		return this;
	}

	public Node setLocalRotation(final Quaternion rotation) {
		this.localRotation.set(rotation);

		this.dirty = true;

		return this;
	}

	public Node scale(final float[] scale) {
		this.localScale.x *= scale[0];
		this.localScale.y *= scale[1];
		this.localScale.z *= scale[2];

		this.dirty = true;

		return this;
	}

	public Node uniformScale(final float scale) {
		this.localScale.x *= scale;
		this.localScale.y *= scale;
		this.localScale.z *= scale;

		this.dirty = true;

		return this;
	}

	public Node setParent(final GenericNode parent) {
		if (this.parent != null) {
			this.parent.removeChild(this);
		}

		this.parent = parent;

		if (parent != null) {
			parent.addChild(this);
		}

		this.dirty = true;

		return this;
	}

	public void recalculateTransformation() {
		boolean dirty = this.dirty;
		final GenericNode parent = this.parent;

		this.wasDirty = this.dirty;

		if (parent != null) {
			dirty = dirty || parent.wasDirty;
		}

		this.wasDirty = dirty;

		if (dirty) {
			this.dirty = false;
			final float[] previous = previousWorldHeap;
			System.arraycopy(this.worldMatrix.val, 0, previous, 0, 16);
			previous[16] = this.worldRotation.x;
			previous[17] = this.worldRotation.y;
			previous[18] = this.worldRotation.z;
			previous[19] = this.worldRotation.w;
			previous[20] = this.worldScale.x;
			previous[21] = this.worldScale.y;
			previous[22] = this.worldScale.z;

			if (parent != null) {
				Vector3 computedLocation;
				Quaternion computedRotation;
				Vector3 computedScaling;

				final Vector3 parentPivot = parent.pivot;

				computedLocation = locationHeap;
				computedLocation.x = this.localLocation.x + parentPivot.x;
				computedLocation.y = this.localLocation.y + parentPivot.y;
				computedLocation.z = this.localLocation.z + parentPivot.z;

				if (this.dontInheritRotation) {
					computedRotation = rotationHeap;

					computedRotation.set(this.localRotation);
					computedRotation.mul(parent.getInverseWorldRotation(inverseRotationHeap));
				}
				else {
					computedRotation = this.localRotation;
				}

				if (this.dontInheritScaling) {
					computedScaling = scalingHeap;

					final Vector3 parentInverseScale = parent.getInverseWorldScale(inverseScaleHeap);
					computedScaling.x = parentInverseScale.x * this.localScale.x;
					computedScaling.y = parentInverseScale.y * this.localScale.y;
					computedScaling.z = parentInverseScale.z * this.localScale.z;

					this.worldScale.x = this.localScale.x;
					this.worldScale.y = this.localScale.y;
					this.worldScale.z = this.localScale.z;
				}
				else {
					computedScaling = this.localScale;

					this.worldScale.x = parent.worldScaleX() * this.localScale.x;
					this.worldScale.y = parent.worldScaleY() * this.localScale.y;
					this.worldScale.z = parent.worldScaleZ() * this.localScale.z;
				}

				RenderMathUtils.fromRotationTranslationScale(computedRotation, computedLocation, computedScaling,
						localMatrixHeap);

				parent.getWorldMatrix(this.worldMatrix).mul(localMatrixHeap);

				parent.getWorldRotation(this.worldRotation).mul(computedRotation);
			}
			else {
				RenderMathUtils.fromRotationTranslationScale(this.localRotation, this.localLocation, this.localScale,
						localMatrixHeap);

				this.worldMatrix.set(localMatrixHeap);

				this.worldRotation.set(this.localRotation);

				this.worldScale.set(this.localScale);
			}

			// Units are placed and turned every frame even while they stand still; a transform that came out the same
			// leaves the nodes below it as they are, so a standing unit's skeleton is not worked out again.
			if (sameWorldTransform(previous)) {
				this.wasDirty = false;
			}
		}

		// World location
		this.worldLocation.x = this.worldMatrix.val[Matrix4.M03];
		this.worldLocation.y = this.worldMatrix.val[Matrix4.M13];
		this.worldLocation.z = this.worldMatrix.val[Matrix4.M23];

	}

	private boolean sameWorldTransform(final float[] previous) {
		final float[] val = this.worldMatrix.val;
		for (int i = 0; i < 16; i++) {
			if (val[i] != previous[i]) {
				return false;
			}
		}
		return (this.worldRotation.x == previous[16]) && (this.worldRotation.y == previous[17])
				&& (this.worldRotation.z == previous[18]) && (this.worldRotation.w == previous[19])
				&& (this.worldScale.x == previous[20]) && (this.worldScale.y == previous[21])
				&& (this.worldScale.z == previous[22]);
	}

	@Override
	public void update(final float dt, final Scene scene) {
		if (this.dirty || ((this.parent != null) && this.parent.wasDirty)) {
			this.dirty = true; // in case this node isn't dirty, but the parent was
			this.wasDirty = true;
			recalculateTransformation();
		}
		else {
			this.wasDirty = false;
		}

		updateObject(dt, scene);
		updateChildren(dt, scene);
	}

	protected abstract void updateObject(float dt, Scene scene);

	private void updateChildren(final float dt, final Scene scene) {
		if (this.children == null) {
			return;
		}
		final int childrenSize = this.children.size();
		for (int i = 0; i < childrenSize; i++) {
			this.children.get(i).update(dt, scene);
		}
	}
}
