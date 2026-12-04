package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

public abstract class GenericNode {

	public Vector3 pivot;
	public Vector3 localLocation;
	public Quaternion localRotation;
	public Vector3 localScale;
	public GenericNode parent;
	public List<Node> children;
	public boolean dontInheritTranslation;
	public boolean dontInheritRotation;
	public boolean dontInheritScaling;
	public boolean visible;
	public boolean wasDirty;
	public boolean dirty;


	public abstract float worldRotationX();

	public abstract float worldRotationY();

	public abstract float worldRotationZ();

	public abstract float worldRotationW();

	public abstract float worldScaleX();

	public abstract float worldScaleY();

	public abstract float worldScaleZ();

	public abstract float worldLocationX();

	public abstract float worldLocationY();

	public abstract float worldLocationZ();

	public abstract Matrix4 getWorldMatrix(Matrix4 out);

	/**
	 * The world transform into out as a skeletal node keeps it: the matrix, the rotation and the scale from
	 * {@link SkeletalNode#WORLD_MATRIX}, {@link SkeletalNode#WORLD_ROTATION} and {@link SkeletalNode#WORLD_SCALE}.
	 */
	public abstract void getWorld(float[] out);

	public final Quaternion getWorldRotation(final Quaternion out) {
		out.x = worldRotationX();
		out.y = worldRotationY();
		out.z = worldRotationZ();
		out.w = worldRotationW();
		return out;
	}

	public final Vector3 getWorldScale(final Vector3 out) {
		out.x = worldScaleX();
		out.y = worldScaleY();
		out.z = worldScaleZ();
		return out;
	}

	public final Vector3 getWorldLocation(final Vector3 out) {
		out.x = worldLocationX();
		out.y = worldLocationY();
		out.z = worldLocationZ();
		return out;
	}

	/** The inverse of the world rotation, worked out when asked for rather than kept for every node. */
	public final Quaternion getInverseWorldRotation(final Quaternion out) {
		out.x = -worldRotationX();
		out.y = -worldRotationY();
		out.z = -worldRotationZ();
		out.w = worldRotationW();
		return out;
	}

	public final Vector3 getInverseWorldScale(final Vector3 out) {
		out.x = 1 / worldScaleX();
		out.y = 1 / worldScaleY();
		out.z = 1 / worldScaleZ();
		return out;
	}

	/** Null until the first child; the nodes of most model instances never get one. */
	public void addChild(final Node child) {
		if (this.children == null) {
			this.children = new ArrayList<>(2);
		}
		this.children.add(child);
	}

	public void removeChild(final Node child) {
		if (this.children != null) {
			this.children.remove(child);
		}
	}

	protected abstract void update(float dt, Scene scene);
}
