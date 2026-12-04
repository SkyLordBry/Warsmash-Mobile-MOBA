package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.GenericNode;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RenderBatch;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.UpdatableObject;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;

public class MdxComplexInstance extends ModelInstance {
	private static final float[] visibilityHeap = new float[1];
	private static final float[] translationHeap = new float[3];
	private static final float[] rotationHeap = new float[4];
	private static final float[] scaleHeap = new float[3];
	private static final float[] colorHeap = new float[3];
	private static final float[] alphaHeap = new float[1];
	private static final long[] textureIdHeap = new long[1];
	private static final Vector3 intersectionHeap = new Vector3();
	private static final Quaternion inverseRotationHeap = new Quaternion();

	public List<LightInstance> lights = Collections.emptyList();
	public List<AttachmentInstance> attachments = Collections.emptyList();
	public List<ParticleEmitter> particleEmitters = Collections.emptyList();
	public List<ParticleEmitter2> particleEmitters2 = Collections.emptyList();
	public List<RibbonEmitter> ribbonEmitters = Collections.emptyList();
	public List<EventObjectEmitter<?, ?>> eventObjectEmitters = Collections.emptyList();
	/** Null until the instance is loaded and its nodes are first needed, see {@link #ensureSkeleton()}. */
	public MdxNode[] nodes;
	public SkeletalNode[] sortedNodes;
	/** Loaded, with the nodes not made yet. */
	private boolean skeletonPending;
	/** The models whose attachments were being made when this instance loaded (see attachingModels), or null. */
	private MdxModel[] attachingContext;
	public int frame = 0;
	public float floatingFrame = 0;
	// Global sequences
	public int counter = 0;
	public int sequence = -1;
	public SequenceLoopMode sequenceLoopMode = SequenceLoopMode.NEVER_LOOP;
	public boolean sequenceEnded = false;
	/** Called when the sequence reaches its end, so an owner that only reacts to the end need not poll every frame. */
	public Runnable sequenceEndObserver;
	/** Called when the model of an instance made before its file was read is built, see {@link #isWaiting()}. */
	public Runnable modelLoadedObserver;
	private int teamColor = -1;
	public float[] vertexColor = { 1, 1, 1, 1 };
	/** Whether this model casts its shape as a shadow onto the ground below it. */
	public boolean groundShadow;
	/** Trees and other scenery whose shadow is drawn after those of the units, when there is room for it. */
	public boolean sceneryShadow;
	// Particles do not spawn when the sequence is -1, or when the sequence finished
	// and it's not repeating
	public boolean allowParticleSpawn = false;
	// If forced is true, everything will update regardless of variancy.
	// Any later non-forced update can then use variancy to skip updating things.
	// It is set to true every time the sequence is set with setSequence().
	public boolean forced = true;
	/** The spoken line whose face bones replace the sequence's while it plays; null for every instance but a talking HD portrait. */
	private FaceFxPlayback facePlayback;
	public float[][] geosetColors;
	public float[] layerAlphas;
	public int[] layerTextures;
	/** What a layer without a texture animation shows, shared by all of them as nothing writes to it. */
	private static final float[] UV_NOT_ANIMATED = { 0, 0, 0, 1, 1 };
	public float[][] uvAnims;
	/** The world transforms of the nodes, {@link SkeletalNode#WORLD_STRIDE} values each in the order of nodes. */
	private float[] nodeWorlds;
	// Filled first and copied in one call: one put per float into a direct buffer is slow on Android.
	private float[] worldMatricesCopyArray;
	// Only for frames in which the instance was not packed into its scene's bone atlas.
	private DataTexture boneTexture;
	private boolean boneTextureStale = true;
	private boolean hasBones;
	private BoneAtlas packedAtlas;
	private int packedStamp;
	private int packedBase;
	/** Nothing is replaced in most instances: they read this one array, which nothing writes to. */
	private static final Texture[] NO_REPLACEABLE_TEXTURES = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
	public Texture[] replaceableTextures = NO_REPLACEABLE_TEXTURES;
	/** Layers of the team glow (replaceable texture 2) are left out of the drawing. */
	public boolean teamGlowHidden;
	/** The ground this instance is drawn as part of, or null for one drawn on its own. */
	public GroundShading groundShading;
	/** The ground whose fog of war darkens this instance where it stands, or null for one the fog leaves alone. */
	public GroundFog groundFog;
	// Only instances of a team colored or skinned HD model have these.
	public Texture[] replaceableTextures_diffuse;
	public Texture[] replaceableTextures_normal;
	public Texture[] replaceableTextures_orm;
	private float animationSpeed = 1.0f;
	private float blendTime;
	private float blendTimeRemaining;
	private boolean blendedLastUpdate;
	public boolean additiveOverrideMeshMode = false;
	/** A still copy of a model (a fog ghost) shows no particles, ribbons or event effects of its own. */
	public boolean emittersSuppressed = false;
	private boolean hasAnyUnselectableMesh = false;
	/** Only the particles and ribbons made before it was taken out of the world are drawn, until they are gone. */
	private boolean afterlife;

	/** Most instances have none of a kind of these, so they share the empty list until the first one is added. */
	private static <T> List<T> growable(final List<T> list) {
		return list == Collections.EMPTY_LIST ? new ArrayList<>(2) : list;
	}

	// Models whose instances are attaching their attachment models right now (the instances load on one thread).
	private static final List<MdxModel> attachingModels = new ArrayList<>();

	public MdxComplexInstance(final MdxModel model) {
		super(model);
	}

	@Override
	public void load() {
		final MdxModel model = (MdxModel) this.model;

		this.geosetColors = new float[model.geosets.size()][];
		for (int i = 0, l = model.geosets.size(); i < l; i++) {
			this.geosetColors[i] = new float[4];
			if (model.geosets.get(i).unselectable) {
				this.hasAnyUnselectableMesh = true;
			}
		}

		this.layerAlphas = new float[model.layers.size()];
		this.layerTextures = new int[model.layers.size()];
		this.uvAnims = new float[model.layers.size()][];
		for (int i = 0, l = model.layers.size(); i < l; i++) {
			this.layerAlphas[i] = 0;
			this.layerTextures[i] = 0;
			this.uvAnims[i] = model.layers.get(i).textureAnimation == null ? UV_NOT_ANIMATED : new float[5];
		}

		// only the bones are drawn with, and they come first among the nodes
		this.worldMatricesCopyArray = null;
		this.attachingContext = attachingModels.isEmpty() ? null : attachingModels.toArray(new MdxModel[0]);
		this.skeletonPending = true;

		// If the sequence was changed before the model was loaded, reset it now that
		// the model loaded.
		setSequence(this.sequence);

		this.hasBones = model.bones.size() != 0;
	}

	/**
	 * Makes the nodes of a loaded instance and the lights, attachments and emitters that hang on them, which wait until
	 * the instance is first updated or drawn or its nodes are asked for: most units, buildings and the models attached
	 * to them on a big map are never in view, and nothing of theirs changes before then.
	 *
	 * @return false while the instance is not loaded
	 */
	private boolean ensureSkeleton() {
		if (this.skeletonPending) {
			buildSkeleton();
		}
		return this.sortedNodes != null;
	}

	/** Whether the instance is loaded, so that it has nodes or makes them when they are asked for. */
	private boolean hasSkeleton() {
		return this.skeletonPending || (this.sortedNodes != null);
	}

	/** Whether a search of the instance's nodes may find one (it is loaded); the search makes the nodes. */
	public boolean hasNodes() {
		return this.model.ok && hasSkeleton();
	}

	private void buildSkeleton() {
		this.skeletonPending = false;
		final MdxModel model = (MdxModel) this.model;
		final MdxModel[] attachingContext = this.attachingContext;
		this.attachingContext = null;

		final int nodeCount = model.genericObjects.size();
		this.nodeWorlds = new float[nodeCount * SkeletalNode.WORLD_STRIDE];
		this.nodes = new MdxNode[nodeCount];
		for (int i = 0; i < nodeCount; i++) {
			this.nodes[i] = new MdxNode(this.nodeWorlds, i * SkeletalNode.WORLD_STRIDE);
		}
		int nodeIndex = 0;

		// And now initialize all of the nodes and objects
		for (final Bone bone : model.bones) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], bone);
		}

		for (final Light light : model.lights) {
			final LightInstance lightInstance = new LightInstance(this, light);
			this.lights = growable(this.lights);
			this.lights.add(lightInstance);
			this.initNode(this.nodes, this.nodes[nodeIndex++], light, lightInstance);
		}

		for (final Helper helper : model.helpers) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], helper);
		}

		for (final Attachment attachment : model.attachments) {
			AttachmentInstance attachmentInstance = null;

			// Attachments may have game models attached to them, such as Undead and
			// Nightelf building animations.
			// A model reached again through its own attachments (A attaches B, B attaches A) is left out there.
			if ((attachment.internalModel != null) && !contains(attachingContext, attachment.internalModel)) {
				attachmentInstance = new AttachmentInstance(this, attachment);

				this.attachments = growable(this.attachments);
				this.attachments.add(attachmentInstance);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], attachment, attachmentInstance);
		}

		for (final ParticleEmitterObject emitterObject : model.particleEmitters) {
			final ParticleEmitter emitter = new ParticleEmitter(this, emitterObject);

			this.particleEmitters = growable(this.particleEmitters);
			this.particleEmitters.add(emitter);

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (final ParticleEmitter2Object emitterObject : model.particleEmitters2) {
			final ParticleEmitter2 emitter = new ParticleEmitter2(this, emitterObject);

			this.particleEmitters2 = growable(this.particleEmitters2);
			this.particleEmitters2.add(emitter);

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (final RibbonEmitterObject emitterObject : model.ribbonEmitters) {
			final RibbonEmitter emitter = new RibbonEmitter(this, emitterObject);

			this.ribbonEmitters = growable(this.ribbonEmitters);
			this.ribbonEmitters.add(emitter);

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (final EventObjectEmitterObject emitterObject : model.eventObjects) {
			final String type = emitterObject.type;
			EventObjectEmitter<?, ?> emitter;

			if ("SPN".equals(type)) {
				emitter = new EventObjectSpnEmitter(this, emitterObject);
			}
			else if ("SPL".equals(type) || "FPT".equals(type)) {
				emitter = new EventObjectSplEmitter(this, emitterObject);
			}
			else if ("UBR".equals(type)) {
				emitter = new EventObjectUbrEmitter(this, emitterObject);
			}
			else {
				emitter = new EventObjectSndEmitter(this, emitterObject);
			}

			this.eventObjectEmitters = growable(this.eventObjectEmitters);
			this.eventObjectEmitters.add(emitter);

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (final CollisionShape collisionShape : model.collisionShapes) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], collisionShape);
		}

		// Save a sorted array of all of the nodes, such that every child node comes
		// after its parent.
		// This allows for flat iteration when updating.
		final List<Integer> hierarchy = model.hierarchy;

		this.sortedNodes = new SkeletalNode[nodeCount];
		for (int i = 0; i < nodeCount; i++) {
			this.sortedNodes[i] = this.nodes[hierarchy.get(i)];
		}

		// Below, we allow attachments to initialize after the node tree
		// is finished building. This allows "internalInstance.setParent(...)"
		// to link the child model instance to the parent
		if (!this.attachments.isEmpty()) {
			// The attached models load as they would have inside this instance's load: with the models whose
			// attachments were being made then, and this one.
			final List<MdxModel> outer = attachingModels.isEmpty() ? null : new ArrayList<>(attachingModels);
			attachingModels.clear();
			if (attachingContext != null) {
				Collections.addAll(attachingModels, attachingContext);
			}
			attachingModels.add(model);
			try {
				for (final AttachmentInstance attachment : this.attachments) {
					attachment.initialize();
				}
			}
			finally {
				attachingModels.clear();
				if (outer != null) {
					attachingModels.addAll(outer);
				}
			}
			// What was given to the attached models while they did not exist yet.
			if (this.teamColor != -1) {
				for (final AttachmentInstance attachment : this.attachments) {
					attachment.internalInstance.setTeamColor(this.teamColor);
				}
			}
		}
	}

	private static boolean contains(final MdxModel[] models, final MdxModel model) {
		if (models != null) {
			for (final MdxModel each : models) {
				if (each == model) {
					return true;
				}
			}
		}
		return false;
	}

	/*
	 * Clear all of the emitted objects that belong to this instance.
	 */
	@Override
	public void clearEmittedObjects() {
		for (final ParticleEmitter emitter : this.particleEmitters) {
			emitter.clear();
		}

		for (final ParticleEmitter2 emitter : this.particleEmitters2) {
			emitter.clear();
		}

		for (final RibbonEmitter emitter : this.ribbonEmitters) {
			emitter.clear();
		}

		for (final EventObjectEmitter<?, ?> emitter : this.eventObjectEmitters) {
			emitter.clear();
		}
	}

	private void initNode(final MdxNode[] nodes, final MdxNode node, final GenericObject genericObject) {
		this.initNode(nodes, node, genericObject, null);
	}

	/**
	 * Initialize a skeletal node.
	 */
	private void initNode(final MdxNode[] nodes, final MdxNode node, final GenericObject genericObject,
			final UpdatableObject object) {
		node.name = genericObject.name;
		node.pivot = genericObject.pivotVector();

		final int parentIndex = genericObject.parentId == -1 ? -1
				: ((MdxModel) this.model).nodeIndexOf(genericObject.parentId);
		if (parentIndex == -1) {
			node.parent = this;
		}
		else {
			node.parent = nodes[parentIndex];
		}

		node.shareDefaultPose(!genericObject.hasTimeline(AnimationMap.KGTR.getWar3id()),
				!genericObject.hasTimeline(AnimationMap.KGRT.getWar3id()),
				!genericObject.hasTimeline(AnimationMap.KGSC.getWar3id()));
		node.dontInheritTranslation = genericObject.dontInheritTranslation > 0;
		node.dontInheritScaling = genericObject.dontInheritScaling > 0;
		node.dontInheritRotation = genericObject.dontInheritRotation > 0;

		if (genericObject.billboarded != 0) {
			node.billboarded = true;
		}
		else if (genericObject.billboardedX != 0) {
			node.billboardedX = true;
		}
		else if (genericObject.billboardedY != 0) {
			node.billboardedY = true;
		}
		else if (genericObject.billboardedZ != 0) {
			node.billboardedZ = true;
		}

		if (object != null) {
			node.object = object;
		}

	}

	/*
	 * Overriden to hide also attachment models.
	 */
	@Override
	public void hide() {
		super.hide();

		for (int i = 0, n = this.attachments.size(); i < n; i++) {
			this.attachments.get(i).internalInstance.hide();
		}
	}

	/**
	 * Updates all of this instance internal nodes and objects. Nodes that are
	 * determined to not be visible will not be updated, nor will any of their
	 * children down the hierarchy.
	 */
	/**
	 * @return whether any node transformation was recalculated, so the bone texture needs an upload
	 */
	public boolean updateNodes(final float dt, final boolean forced) {
		// A model that finishes loading late loads its instances afterwards; until then they have no nodes.
		if (!this.model.ok || !ensureSkeleton()) {
			return false;
		}
		boolean updated = false;
		final int sequence = this.sequence;
		final int frame = this.frame;
		final int counter = this.counter;
		final SkeletalNode[] sortedNodes = this.sortedNodes;
		final MdxModel model = (MdxModel) this.model;
		final List<GenericObject> sortedGenericObjects = model.sortedGenericObjects;
		final Scene scene = this.scene;
		final float blendTimeRatio = this.blendTimeRemaining / this.blendTime;
		final boolean blending = !Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0);
		// A blend changes every node it covers each frame, and its end puts them back on the sequence's own pose.
		final boolean blendChanged = blending || this.blendedLastUpdate;
		this.blendedLastUpdate = blending;

		GeosetAnimation lastVisibilitySource = null;
		float lastVisibility = 0;

		// Update the nodes
		for (int i = 0, l = sortedNodes.length; i < l; i++) {
			final GenericObject genericObject = sortedGenericObjects.get(i);
			final SkeletalNode node = sortedNodes[i];
			final GenericNode parent = node.parent;

			// The bones of a model mostly follow the alpha of a few geoset animations, one after another in the
			// hierarchy, so a bone with the same one as the last takes its value.
			final GeosetAnimation visibilitySource = genericObject instanceof Bone
					? ((Bone) genericObject).getVisibilitySource()
					: null;
			if ((visibilitySource != null) && (visibilitySource == lastVisibilitySource)) {
				visibilityHeap[0] = lastVisibility;
			}
			else {
				genericObject.getVisibility(visibilityHeap, sequence, frame, counter);
				if (visibilitySource != null) {
					lastVisibilitySource = visibilitySource;
					lastVisibility = visibilityHeap[0];
				}
			}

			final boolean objectVisible = visibilityHeap[0] > 0;
			final boolean nodeVisible = forced || (parent.visible && objectVisible);
			// A node was not followed while hidden, so it is worked out again when it shows.
			final boolean shown = nodeVisible && !node.visible;

			node.visible = nodeVisible;

			// Every node only needs to be updated if this is a forced update, or if both
			// the parent node and the generic object corresponding to this node are
			// visible.
			// Incoming messy code for optimizations!
			if (nodeVisible) {
				boolean wasDirty = false;
				final GenericObject.Variants variants = genericObject.variants;
				// A face bone is read from the sequence every frame: its pose is overwritten below and the sequence's is
				// what the line blends in from and out to.
				final boolean faceDriven = (facePlayback != null) && facePlayback.drives(i);
				if (faceDriven) {
					node.ownLocalPose();
				}
				final Vector3 localLocation = node.localLocation;
				final Quaternion localRotation = node.localRotation;
				final Quaternion overrideWorldRotation = node.overrideWorldRotation;
				final Vector3 localScale = node.localScale;

				// Only update the local node data if there is a need to
				if (forced || faceDriven || variants.generic[sequence]) {
					wasDirty = true;

					// Translation
					if (forced || faceDriven || variants.translation[sequence]) {
						genericObject.getTranslation(translationHeap, sequence, frame, counter);

						localLocation.x = translationHeap[0];
						localLocation.y = translationHeap[1];
						localLocation.z = translationHeap[2];
					}

					// Rotation
					if (forced || faceDriven || variants.rotation[sequence]) {
						genericObject.getRotation(rotationHeap, sequence, frame, counter);

						localRotation.x = rotationHeap[0];
						localRotation.y = rotationHeap[1];
						localRotation.z = rotationHeap[2];
						localRotation.w = rotationHeap[3];
					}

					// Scale
					if (forced || faceDriven || variants.scale[sequence]) {
						genericObject.getScale(scaleHeap, sequence, frame, counter);

						localScale.x = scaleHeap[0];
						localScale.y = scaleHeap[1];
						localScale.z = scaleHeap[2];
					}
				}
				if (faceDriven) {
					facePlayback.apply(i, node);
				}
				if (overrideWorldRotation != null) {
					if (node.preOverrideLocalRotation != null) {
						localRotation.set(node.preOverrideLocalRotation);
					}
					else {
						localRotation.set(overrideWorldRotation);
						localRotation.mulLeft(parent.getInverseWorldRotation(inverseRotationHeap));
					}
				}

				final boolean wasReallyDirty = forced || wasDirty || parent.wasDirty || genericObject.anyBillboarding
						|| (overrideWorldRotation != null) || blendChanged || shown;

				node.wasDirty = wasReallyDirty;

				// If this is a forced update, or this node's local data was updated, or the
				// parent node was updated, do a full world update.
				if (wasReallyDirty) {
					node.recalculateTransformation(scene, blendTimeRatio);
					updated = true;
				}

				// If there is an instance object associated with this node, and the node is
				// visible (which might not be the case for a forced update!), update the
				// object.
				// This includes attachments and emitters.
				final UpdatableObject object = node.object;

				if ((object != null) && !(this.emittersSuppressed && (object instanceof MdxEmitter))
						&& !(this.afterlife && (object instanceof AttachmentInstance))) {
					object.update(dt, objectVisible);
				}

				// Update all of the node's non-skeletal children, which will update their
				// children, and so on.
				node.updateChildren(dt, scene);
			}
		}
		return updated;
	}

	/**
	 * Update the batch data.
	 */
	public void updateBatches(final boolean forced) {
		final int sequence = this.sequence;
		final int frame = this.frame;
		final int counter = this.counter;
		final MdxModel model = (MdxModel) this.model;
		if (!model.ok) {
			return;
		}
		final List<Geoset> geosets = model.geosets;
		final List<Layer> layers = model.layers;
		final float[][] geosetColors = this.geosetColors;
		final float[] layerAlphas = this.layerAlphas;
		final int[] layerTextures = this.layerTextures;
		final float[][] uvAnims = this.uvAnims;

		// Geoset
		for (int i = 0, l = geosets.size(); i < l; i++) {
			final Geoset geoset = geosets.get(i);
			final GeosetAnimation geosetAnimation = geoset.geosetAnimation;
			final float[] geosetColor = geosetColors[i];

			if (geosetAnimation != null) {
				// Color
				if (forced || (geosetAnimation.variants.get("color")[sequence] != 0)) {
					geosetAnimation.getColor(colorHeap, sequence, frame, counter);

					geosetColor[0] = colorHeap[0];
					geosetColor[1] = colorHeap[1];
					geosetColor[2] = colorHeap[2];
				}

				// Alpha
				if (forced || (geosetAnimation.variants.get("alpha")[sequence] != 0)) {
					geosetAnimation.getAlpha(alphaHeap, sequence, frame, counter);

					geosetColor[3] = alphaHeap[0];
				}
			}
			else if (forced) {
				geosetColor[0] = 1;
				geosetColor[1] = 1;
				geosetColor[2] = 1;
				geosetColor[3] = 1;
			}
		}

		// Layers
		for (int i = 0, l = layers.size(); i < l; i++) {
			final Layer layer = layers.get(i);
			final TextureAnimation textureAnimation = layer.textureAnimation;
			final float[] uvAnim = uvAnims[i];

			// Alpha
			if (forced || (layer.variants.get("alpha")[sequence] != 0)) {
				layer.getAlpha(alphaHeap, sequence, frame, counter);

				layerAlphas[i] = alphaHeap[0];
			}

			// Sprite animation
			if (forced || (layer.variants.get("textureId")[sequence] != 0)) {
				layer.getTextureId(textureIdHeap, sequence, frame, counter);

				layerTextures[i] = (int) textureIdHeap[0];
			}

			if (textureAnimation != null) {
				// UV translation animation
				if (forced || (textureAnimation.variants.get("translation")[sequence] != 0)) {
					textureAnimation.getTranslation(translationHeap, sequence, frame, counter);

					uvAnim[0] = translationHeap[0];
					uvAnim[1] = translationHeap[1];
				}

				// UV rotation animation
				if (forced || (textureAnimation.variants.get("rotation")[sequence] != 0)) {
					textureAnimation.getRotation(rotationHeap, sequence, frame, counter);

					uvAnim[2] = rotationHeap[2];
					uvAnim[3] = rotationHeap[3];
				}

				// UV scale animation
				if (forced || (textureAnimation.variants.get("scale")[sequence] != 0)) {
					textureAnimation.getScale(scaleHeap, sequence, frame, counter);

					uvAnim[4] = scaleHeap[0];
				}
			}
			else if (forced && (uvAnim != UV_NOT_ANIMATED)) {
				uvAnim[0] = 0;
				uvAnim[1] = 0;
				uvAnim[2] = 0;
				uvAnim[3] = 1;
				uvAnim[4] = 1;
			}
		}
	}

	// Every instance used to hold its own native buffer for this, freed only when a collection got to it; the upload
	// is done on the render thread before the next instance needs the buffer.
	private static FloatBuffer boneUploadScratch;

	private static FloatBuffer boneUploadBuffer(final int floats) {
		if ((boneUploadScratch == null) || (boneUploadScratch.capacity() < floats)) {
			boneUploadScratch = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
		}
		boneUploadScratch.clear();
		boneUploadScratch.limit(floats);
		return boneUploadScratch;
	}

	private static int boneTextureTexels(final int bones) {
		final int texels = bones * 4;
		if (texels <= BoneAtlas.WIDTH) {
			return texels;
		}
		return ((texels + BoneAtlas.WIDTH - 1) / BoneAtlas.WIDTH) * BoneAtlas.WIDTH;
	}

	/** Made when the instance is first drawn: most of a big map's doodads are never in view. */
	private float[] worldMatricesCopy() {
		if (this.worldMatricesCopyArray == null) {
			this.worldMatricesCopyArray = new float[16 * ((MdxModel) this.model).bones.size()];
		}
		return this.worldMatricesCopyArray;
	}

	public void updateBoneTexture() {
		if (this.hasBones) {
			final float[] copy = worldMatricesCopy();
			// Only the bones are drawn with (they come first among the nodes); the textures hold no more of them.
			final int bones = ((MdxModel) this.model).bones.size();
			final float[] worlds = this.nodeWorlds;
			for (int i = 0; i < bones; i++) {
				System.arraycopy(worlds, (i * SkeletalNode.WORLD_STRIDE) + SkeletalNode.WORLD_MATRIX, copy, i * 16, 16);
			}
			this.boneTextureStale = true;
		}
	}

	@Override
	public void packBones(final BoneAtlas atlas) {
		if (this.hasBones) {
			this.packedAtlas = atlas;
			this.packedStamp = atlas.getStamp();
			this.packedBase = atlas.add(worldMatricesCopy(), ((MdxModel) this.model).bones.size() * 16);
		}
	}

	/** The scene's bone atlas this instance's bones are packed in, or null when it has its own bone texture. */
	DataTexture packedBoneTexture() {
		if (this.hasBones && (this.packedAtlas != null) && (this.packedStamp == this.packedAtlas.getStamp())
				&& (this.packedBase != -1)) {
			return this.packedAtlas.getTexture();
		}
		return null;
	}

	int packedBoneBase() {
		return this.packedBase;
	}

	/**
	 * Returns false for a model without bones.
	 */
	public boolean bindBones(final ShaderProgram shader) {
		return bindBones(shader, null);
	}

	/** @param at the shader's locations, or null to find the uniforms by name */
	boolean bindBones(final ShaderProgram shader, final MdxLocations at) {
		if (!this.hasBones) {
			return false;
		}
		final DataTexture texture;
		final int base;
		if ((this.packedAtlas != null) && (this.packedStamp == this.packedAtlas.getStamp())
				&& (this.packedBase != -1)) {
			texture = this.packedAtlas.getTexture();
			base = this.packedBase;
		}
		else {
			if (this.boneTexture == null) {
				// A model with many bones takes several rows: a single row of 4 texels per bone is wider than the
				// largest texture of some phones.
				final int texels = boneTextureTexels(((MdxModel) this.model).bones.size());
				this.boneTexture = new DataTexture(this.model.viewer.gl, 4, Math.min(texels, BoneAtlas.WIDTH),
						texels / Math.min(texels, BoneAtlas.WIDTH));
				this.model.viewer.trackDataTexture(this.boneTexture);
			}
			if (this.boneTextureStale) {
				final int bones = ((MdxModel) this.model).bones.size();
				final FloatBuffer upload = boneUploadBuffer(boneTextureTexels(bones) * 4);
				upload.put(worldMatricesCopy(), 0, bones * 16);
				while (upload.hasRemaining()) {
					upload.put(0f);
				}
				upload.flip();
				this.boneTexture.bindAndUpdate(upload);
				this.boneTextureStale = false;
			}
			texture = this.boneTexture;
			base = 0;
		}
		texture.bind(15);
		if (at != null) {
			shader.setUniformi(at.boneMap, 15);
			shader.setUniformf(at.vectorSize, 1f / texture.getWidth());
			shader.setUniformf(at.rowSize, 1f / texture.getHeight());
			shader.setUniformf(at.boneBase, base);
			return true;
		}
		shader.setUniformi("u_boneMap", 15);
		shader.setUniformf("u_vectorSize", 1f / texture.getWidth());
		shader.setUniformf("u_rowSize", 1f / texture.getHeight());
		shader.setUniformf("u_boneBase", base);
		return true;
	}

	@Override
	public void renderOpaque(final Matrix4 mvp) {
		final MdxModel model = (MdxModel) this.model;
		ensureSkeleton();

		if (!this.additiveOverrideMeshMode) {
			for (int i = 0, n = model.opaqueGroups.size(); i < n; i++) {
				final GenericGroup group = model.opaqueGroups.get(i);
				if (this.afterlife && !(group instanceof EmitterGroup)) {
					continue;
				}
				group.render(this, mvp);
			}
		}

		// glGetError waits for the GPU on phones, so it is only asked while debugging.
		if (WarsmashConstants.ENABLE_DEBUG) {
			final int glGetError = Gdx.gl.glGetError();
			if (glGetError != GL20.GL_NO_ERROR) {
				throw new IllegalStateException("GL ERROR: " + glGetError + " ON " + model.name + " (Opaque)");
			}
		}
	}

	@Override
	public void renderTranslucent() {
		if (DynamicShadowManager.IS_SHADOW_MAPPING) {
			return;
		}
		final MdxModel model = (MdxModel) this.model;
		ensureSkeleton();

		if (this.additiveOverrideMeshMode) {
			for (int i = 0, n = model.opaqueGroups.size(); i < n; i++) {
				final GenericGroup group = model.opaqueGroups.get(i);
				if (this.afterlife && !(group instanceof EmitterGroup)) {
					continue;
				}
				group.render(this, this.scene.camera.viewProjectionMatrix);
			}
		}
		for (int i = 0, n = model.translucentGroups.size(); i < n; i++) {
			final GenericGroup group = model.translucentGroups.get(i);
			if (this.afterlife && !(group instanceof EmitterGroup)) {
				continue;
			}
			group.render(this, this.scene.camera.viewProjectionMatrix);

			if (WarsmashConstants.ENABLE_DEBUG) {
				final int glGetError = Gdx.gl.glGetError();
				if (glGetError != GL20.GL_NO_ERROR) {
					throw new IllegalStateException("GL ERROR: " + glGetError + " ON " + model.name + " (Translucent)");
				}
			}
		}
	}

	@Override
	public void advanceClock(final float dt) {
		if (this.rendered && !this.paused) {
			advanceSequenceClock(dt);
		}
	}

	/**
	 * More sequences than this in one catch-up are not played through one by one: whoever picks them gets a fresh pick
	 * and the rest of the time is dropped, so a doodad seen again after minutes does not stall the frame.
	 */
	private static final int MAX_CATCH_UP_SEQUENCES = 24;

	@Override
	public void catchUpClock(final float seconds) {
		float remaining = seconds;
		for (int i = 0; (i < MAX_CATCH_UP_SEQUENCES) && (remaining > 0) && this.rendered && !this.paused
				&& endsSequence(); i++) {
			final MdxModel model = (MdxModel) this.model;
			final float frameTime = 1000 * this.animationSpeed;
			if (!(frameTime > 0) || (this.sequence >= model.sequences.size())) {
				return;
			}
			final long[] interval = model.sequences.get(this.sequence).getInterval();
			final float untilEnd = (((interval[1] - 1) - this.floatingFrame) / frameTime) + 0.0001f;
			if (untilEnd > remaining) {
				advanceSequenceClock(remaining);
				return;
			}
			advanceSequenceClock(Math.max(untilEnd, 0.0001f));
			remaining -= untilEnd;
		}
	}

	@Override
	public boolean endsSequence() {
		if ((this.sequence == -1) || this.sequenceEnded) {
			return false;
		}
		switch (this.sequenceLoopMode) {
		case ALWAYS_LOOP:
		case LOOP_TO_NEXT_ANIMATION:
			return false;
		case MODEL_LOOP:
			final MdxModel model = (MdxModel) this.model;
			return (this.sequence < model.sequences.size()) && (model.sequences.get(this.sequence).getFlags() != 0);
		default:
			return true;
		}
	}

	private void advanceSequenceClock(final float dt) {
		final MdxModel model = (MdxModel) this.model;
		final int sequenceId = this.sequence;

		if ((sequenceId != -1) && (model.sequences.size() != 0)) {
			final Sequence sequence = model.sequences.get(sequenceId);
			final long[] interval = sequence.getInterval();
			final float frameTime = dt * 1000 * this.animationSpeed;

			final int lastIntegerFrame = this.frame;
			this.floatingFrame += frameTime;
			this.blendTimeRemaining -= frameTime;
			this.frame = (int) this.floatingFrame;
			final int integerFrameTime = this.frame - lastIntegerFrame;
			this.counter += integerFrameTime;
			this.allowParticleSpawn = true;
			if (this.additiveOverrideMeshMode) {
				this.vertexColor[3] = Math.max(0,
						this.vertexColor[3] - (integerFrameTime / (float) (interval[1] - interval[0])));
			}

			final boolean wasEnded = this.sequenceEnded;
			final long animEnd = interval[1] - 1;
			if (this.floatingFrame >= animEnd) {
				boolean sequenceRestarted = false;
				if ((this.sequenceLoopMode == SequenceLoopMode.ALWAYS_LOOP)
						|| ((this.sequenceLoopMode == SequenceLoopMode.MODEL_LOOP) && (sequence.getFlags() == 0))) {
					this.floatingFrame = this.frame = (int) interval[0]; // TODO not cast

					resetEventEmitters();
					sequenceRestarted = true;
				}
				else if (this.sequenceLoopMode == SequenceLoopMode.LOOP_TO_NEXT_ANIMATION) { // faux queued animation
					// mode
					final float framesPast = this.floatingFrame - animEnd;

					final List<Sequence> sequences = model.sequences;
					this.sequence = (this.sequence + 1) % sequences.size();
					this.floatingFrame = sequences.get(this.sequence).getInterval()[0] + framesPast; // TODO not cast
					this.frame = (int) this.floatingFrame;
					this.sequenceEnded = false;
					resetEventEmitters();
					this.forced = true;
					sequenceRestarted = true;
				}
				else {
					this.floatingFrame = this.frame = (int) animEnd; // TODO not cast
					this.counter -= integerFrameTime;
					this.allowParticleSpawn = false;
				}
				if (this.sequenceLoopMode == SequenceLoopMode.NEVER_LOOP_AND_HIDE_WHEN_DONE) {
					hide();
				}

				this.sequenceEnded = !sequenceRestarted;
				if (this.sequenceEnded && !wasEnded && (this.sequenceEndObserver != null)) {
					this.sequenceEndObserver.run();
				}
			}
			else {
				this.sequenceEnded = false;
			}
		}
	}

	/**
	 * Plays a spoken line on the face bones from now on, in place of any line still playing; null stops it.
	 */
	public void setFacePlayback(final FaceFxPlayback playback) {
		if ((this.facePlayback != null) && (playback == null)) {
			this.forced = true;
		}
		this.facePlayback = playback;
	}

	@Override
	public void updateAnimations(final float dt) {
		if (!ensureSkeleton()) {
			// the model is built but this instance is not loaded yet
			return;
		}
		final int sequenceId = this.sequence;

		advanceSequenceClock(dt);

		if ((this.facePlayback != null) && this.facePlayback.advance(dt)) {
			this.facePlayback = null;
			// The face bones were overwritten, and the sequence does not set a bone it does not change.
			this.forced = true;
		}
		final boolean forced = this.forced;

		if (sequenceId == -1) {
			if (forced) {
				// Update the nodes
				if (updateNodes(dt, forced)) {
					updateBoneTexture();
				}

				// Update the batches
				updateBatches(forced);
			}
		}
		else {
			// let variants = model.variants;

			// if (forced || variants.nodes[sequenceId]) {
			// Update the nodes
			if (updateNodes(dt, forced)) {
				updateBoneTexture();
			}
			// }

			// if (forced || variants.batches[sequenceId]) {
			// Update the batches
			updateBatches(forced);
			// }
		}

		this.forced = false;

	}

	@Override
	protected void updateLights(final Scene scene) {
		if (this.afterlife) {
			return;
		}
		// A light shows by its own timeline, even on a hidden instance (an attached model not shown yet).
		if (this.skeletonPending && !((MdxModel) this.model).lights.isEmpty()) {
			buildSkeleton();
		}
		for (int i = 0, n = this.lights.size(); i < n; i++) {
			final LightInstance light = this.lights.get(i);
			light.update(scene);
		}
	}

	/** The lights of the model on this instance; they are made with its nodes. */
	public List<LightInstance> getLights() {
		ensureSkeleton();
		return this.lights;
	}

	@Override
	public boolean hasParticlesAlive() {
		for (int i = 0, n = this.particleEmitters2.size(); i < n; i++) {
			if (this.particleEmitters2.get(i).alive > 0) {
				return true;
			}
		}
		for (int i = 0, n = this.ribbonEmitters.size(); i < n; i++) {
			if (this.ribbonEmitters.get(i).alive > 0) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void beginAfterlife() {
		this.afterlife = true;
		this.emittersSuppressed = true;
		this.groundShadow = false;
		this.sceneryShadow = false;
		if (this.parent != null) {
			// What it hung on may be gone before its particles are; it stays where it was last drawn.
			this.localLocation.set(this.worldLocation);
			this.localRotation.set(this.worldRotation);
			this.localScale.set(this.worldScale);
			setParent(null);
		}
	}

	@Override
	protected void removeLights(final Scene scene2) {
		for (final LightInstance light : this.lights) {
			light.remove(this.scene);
		}
		for (final ParticleEmitter particleEmitter : this.particleEmitters) {
			particleEmitter.onRemove();
		}
	}

	/**
	 * Set the team color of this instance.
	 */
	public MdxComplexInstance setTeamColor(final int id) {
		this.teamColor = id;
		ownReplaceableTextures()[1] = (Texture) this.model.viewer.loadInstanceTexture(
				"ReplaceableTextures\\" + ReplaceableIds.getPathString(1) + ReplaceableIds.getIdString(id) + ".blp",
				PathSolver.DEFAULT, null);
		ownReplaceableTextures()[2] = (Texture) this.model.viewer.loadInstanceTexture(
				"ReplaceableTextures\\" + ReplaceableIds.getPathString(2) + ReplaceableIds.getIdString(id) + ".blp",
				PathSolver.DEFAULT, null);
		for (final AttachmentInstance attachmentInstance : this.attachments) {
			if (attachmentInstance.internalInstance != null) {
				attachmentInstance.internalInstance.setTeamColor(id);
			}
		}
		return this;
	}

	@Override
	protected void modelLoaded() {
		if (this.teamColor != -1) {
			setTeamColor(this.teamColor);
		}
		if (this.modelLoadedObserver != null) {
			final Runnable observer = this.modelLoadedObserver;
			this.modelLoadedObserver = null;
			observer.run();
		}
	}

	@Override
	public void setReplaceableTexture(final int replaceableTextureId, final String replaceableTextureFile) {
		ownReplaceableTextures()[replaceableTextureId] = (Texture) this.model.viewer
				.loadInstanceTexture(replaceableTextureFile, PathSolver.DEFAULT, null);
	}

	private Texture[] ownReplaceableTextures() {
		if (this.replaceableTextures == NO_REPLACEABLE_TEXTURES) {
			this.replaceableTextures = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
		}
		return this.replaceableTextures;
	}

	public void copyReplaceableTexturesFrom(final MdxComplexInstance source) {
		if (source.replaceableTextures != NO_REPLACEABLE_TEXTURES) {
			System.arraycopy(source.replaceableTextures, 0, ownReplaceableTextures(), 0,
					source.replaceableTextures.length);
		}
	}

	@Override
	public void setReplaceableTextureHD(final int replaceableTextureId, final String replaceableTextureFile) {
		if (this.replaceableTextures_diffuse == null) {
			this.replaceableTextures_diffuse = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
			this.replaceableTextures_normal = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
			this.replaceableTextures_orm = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
		}
		this.replaceableTextures_diffuse[replaceableTextureId] = (Texture) this.model.viewer
				.loadInstanceTexture(replaceableTextureFile + "_diffuse.dds", PathSolver.DEFAULT, null);
		this.replaceableTextures_normal[replaceableTextureId] = (Texture) this.model.viewer
				.loadInstanceTexture(replaceableTextureFile + "_normal.dds", PathSolver.DEFAULT, null);
		this.replaceableTextures_orm[replaceableTextureId] = (Texture) this.model.viewer
				.loadInstanceTexture(replaceableTextureFile + "_orm.dds", PathSolver.DEFAULT, null);
	}

	/**
	 * Set the vertex color of this instance.
	 */
	public MdxComplexInstance setVertexColor(final float[] color) {
		System.arraycopy(color, 0, this.vertexColor, 0, color.length);

		return this;
	}

	/**
	 * Set the vertex color of this instance.
	 */
	public MdxComplexInstance setVertexColor(final Color color) {
		this.vertexColor[0] = color.r;
		this.vertexColor[1] = color.g;
		this.vertexColor[2] = color.b;
		this.vertexColor[3] = color.a;
		return this;
	}

	public MdxComplexInstance setVertexColor(final float r, final float g, final float b, final float a) {
		this.vertexColor[0] = r;
		this.vertexColor[1] = g;
		this.vertexColor[2] = b;
		this.vertexColor[3] = a;
		return this;
	}

	public MdxComplexInstance setVertexAlpha(final float alpha) {
		this.vertexColor[3] = alpha;

		return this;
	}

	/**
	 * Set the sequence of this instance.
	 */
	public MdxComplexInstance setSequence(final int id) {
		final MdxModel model = (MdxModel) this.model;

		if (model.ok) {

			final int lastSequence = this.sequence;
			this.sequence = id;

			final List<Sequence> sequences = model.sequences;

			if ((id < 0) || (id > (sequences.size() - 1))) {
				this.sequence = -1;
				this.frame = 0;
				this.floatingFrame = 0;
				this.allowParticleSpawn = false;
			}
			else {
				if ((this.blendTime > 0) && (lastSequence != -1)) {
					if ((this.blendTimeRemaining <= 0) && (this.counter > 0)) {
						this.blendTimeRemaining = this.blendTime;
						for (int i = 0, l = this.sortedNodes == null ? 0 : this.sortedNodes.length; i < l; i++) {
							final SkeletalNode node = this.sortedNodes[i];
							node.beginBlending();
						}
					}
				}

				this.frame = (int) sequences.get(id).getInterval()[0]; // TODO not cast
				this.floatingFrame = this.frame;
				this.sequenceEnded = false;
			}

			resetEventEmitters();

			this.forced = true;
			trackClock();
		}

		return this;
	}

	private void trackClock() {
		if (this.scene instanceof WorldScene) {
			((WorldScene) this.scene).trackClock(this);
		}
	}

	/**
	 * Set the seuqnece loop mode. 0 to never loop, 1 to loop based on the model,
	 * and 2 to always loop. 3 was added by Retera as "hide after done" for gameplay
	 * spawned effects
	 */
	public MdxComplexInstance setSequenceLoopMode(final SequenceLoopMode mode) {
		this.sequenceLoopMode = mode;
		trackClock();

		return this;
	}

	/**
	 * Get an attachment node.
	 */
	public MdxNode getAttachment(final int id) {
		loadNow();
		ensureSkeleton();
		if (this.nodes == null) {
			return null;
		}
		final MdxModel model = (MdxModel) this.model;
		final Attachment attachment = model.attachments.get(id);

		if ((attachment != null) && (attachment.index < this.nodes.length)) {
			return this.nodes[attachment.index];
		}

		return null;
	}

	/**
	 * Event emitters depend on keyframe index changes to emit, rather than only
	 * values. To work, they need to check what the last keyframe was, and only if
	 * it's a different one, do something. When changing sequences, these states
	 * need to be reset, so they can immediately emit things if needed.
	 */
	private void resetEventEmitters() {
		/// TODO: Update this. Said Ghostwolf.
		for (final EventObjectEmitter<?, ?> eventObjectEmitter : this.eventObjectEmitters) {
			eventObjectEmitter.reset();
		}
	}

	@Override
	protected RenderBatch getBatch(final TextureMapper textureMapper2) {
		throw new UnsupportedOperationException("NOT API");
	}

	public Bounds getBounds() {
		if (this.sequence == -1) {
			return this.model.bounds;
		}
		else {
			if (((MdxModel) this.model).sequences.isEmpty()) {
				Log.error("Printing diagnostics for corrupted state MdxComplexInstance (about to crash)");
				Log.warn("Model name: " + ((MdxModel) this.model).name);
			}
			final Bounds sequenceBounds = ((MdxModel) this.model).sequences.get(this.sequence).getBounds();
			if (sequenceBounds.r == 0) {
				return this.model.bounds;
			}
			else {
				return sequenceBounds;
			}
		}
	}

	public boolean intersectRayBounds(final Ray ray, final Vector3 intersection) {
		return CollisionShape.intersectRayBounds(getBounds(), this.worldMatrix, ray, intersection);
	}

	/**
	 * An instance that was never in view is loaded and put in its place before a ray is tried on it, as one that has
	 * been seen would be.
	 */
	private void loadForIntersection() {
		if (loadNow() && (this.scene != null)) {
			update(0f, this.scene);
		}
	}

	/**
	 * Intersects a world ray with the model's CollisionShapes. Only ever call this
	 * function on the Gdx thread because it uses static variables to hold state
	 * while processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithCollisionSimple(final Ray ray, final Vector3 intersection) {
		loadForIntersection();
		// A model that finishes loading late loads its instances afterwards; until then they have no nodes.
		if (!ensureSkeleton()) {
			return false;
		}
		final MdxModel mdxModel = (MdxModel) this.model;
		final List<CollisionShape> collisionShapes = mdxModel.collisionShapes;
		boolean intersected = false;
		ray.getEndPoint(intersection, 99999);
		for (final CollisionShape collisionShape : collisionShapes) {
			final MdxNode mdxNode = this.nodes[collisionShape.index];
			if (collisionShape.checkIntersect(ray, mdxNode, intersectionHeap)) {
				if (intersectionHeap.dst2(ray.origin) < intersection.dst2(ray.origin)) {
					intersection.set(intersectionHeap);
				}
				intersected = true;
			}
		}
		return intersected || (collisionShapes.isEmpty() && intersectRayBounds(ray, intersection));
	}

	/**
	 * Intersects a world ray with the model's geosets. Only ever call this function
	 * on the Gdx thread because it uses static variables to hold state while
	 * processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithMeshSlow(final Ray ray, final Vector3 intersection) {
		final MdxModel mdxModel = (MdxModel) this.model;
		boolean intersected = false;
		ray.getEndPoint(intersection, 99999);
		for (final Geoset geoset : mdxModel.geosets) {
			if (geoset.pickVertices != null) {
				geoset.getAlpha(alphaHeap, this.sequence, this.frame, this.counter);
				if (alphaHeap[0] > 0) {
					if (CollisionShape.intersectRayTriangles(ray, this, geoset.pickVertices, geoset.pickFaces, 3,
							intersectionHeap)) {
						if (intersectionHeap.dst2(ray.origin) < intersection.dst2(ray.origin)) {
							intersection.set(intersectionHeap);
						}
						intersected = true;
					}
				}
			}
		}
		return intersected;
	}

	/**
	 * Intersects a world ray with the model's CollisionShapes. Only ever call this
	 * function on the Gdx thread because it uses static variables to hold state
	 * while processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithCollision(final Ray ray, final Vector3 intersection, final boolean alwaysUseMesh,
			final boolean onlyUseMesh) {
		if (onlyUseMesh && isLazyLoad() && this.model.ok && ((MdxModel) this.model).isMeshAlphaStatic()) {
			// The triangles are tried in the instance's own space and none of them depends on the animation: one that
			// was never in view needs its place, not its nodes.
			if (this.dirty) {
				recalculateTransformation();
			}
		}
		else {
			loadForIntersection();
			if (!hasSkeleton()) {
				return false;
			}
		}
		final MdxModel mdxModel = (MdxModel) this.model;
		final List<CollisionShape> collisionShapes = mdxModel.collisionShapes;
		if (!onlyUseMesh) {
			// the triangles alone are tried in the instance's own space, the shapes on their nodes
			ensureSkeleton();
			for (final CollisionShape collisionShape : collisionShapes) {
				final MdxNode mdxNode = this.nodes[collisionShape.index];
				if (collisionShape.checkIntersect(ray, mdxNode, intersection)) {
					return true;
				}
			}
		}
		if (collisionShapes.isEmpty() || alwaysUseMesh) {
			for (final Geoset geoset : mdxModel.geosets) {
				if (geoset.pickVertices != null) {
					geoset.getAlpha(alphaHeap, this.sequence, this.frame, this.counter);
					if (alphaHeap[0] > 0) {
						if (CollisionShape.intersectRayTriangles(ray, this, geoset, intersection)) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	public void setAnimationSpeed(final float speedRatio) {
		this.animationSpeed = speedRatio;
		for (final AttachmentInstance attachmentInstance : this.attachments) {
			if (attachmentInstance.internalInstance != null) {
				attachmentInstance.internalInstance.setAnimationSpeed(speedRatio);
			}
		}
	}

	public float getAnimationSpeed() {
		return this.animationSpeed;
	}

	public void setBlendTime(final float blendTime) {
		this.blendTime = blendTime;
	}

	public void setFrame(final int frame) {
		this.frame = frame;
		this.floatingFrame = frame;
	}

	public void setFrameByRatio(final float ratioOfAnimationCompleted) {
		if (this.sequence != -1) {
			final Sequence currentlyPlayingSequence = ((MdxModel) this.model).sequences.get(this.sequence);
			final long start = currentlyPlayingSequence.getInterval()[0];
			final int lastIntegerFrame = this.frame;
			final float lastFloatingFrame = this.floatingFrame;
			final long sequenceLength = currentlyPlayingSequence.getInterval()[1] - start;
			final float newFloatingFrame = start + (sequenceLength * ratioOfAnimationCompleted);
			float frameTime = newFloatingFrame - lastFloatingFrame;
			if (frameTime < 0) {
				frameTime += sequenceLength;
			}
			this.floatingFrame = newFloatingFrame;
			this.frame = (int) this.floatingFrame;
			this.blendTimeRemaining -= frameTime;
			int integerFrameTime = this.frame - lastIntegerFrame;
			if (integerFrameTime < 0) {
				integerFrameTime += sequenceLength;
			}
			this.counter += integerFrameTime;
			for (final AttachmentInstance attachmentInstance : this.attachments) {
				if (attachmentInstance.internalInstance != null) {
					attachmentInstance.internalInstance.setFrameByRatio(ratioOfAnimationCompleted);
				}
			}
		}
	}

	public int clampFrame(final int frameToClamp) {
		final MdxModel model = (MdxModel) this.model;
		final int sequenceId = this.sequence;
		if ((sequenceId >= 0) && (sequenceId < model.sequences.size())) {
			final Sequence sequence = model.sequences.get(sequenceId);
			final long[] interval = sequence.getInterval();
			return (int) Math.max(interval[0], Math.min(interval[1], frameToClamp));
		}
		return frameToClamp;
	}

	public MdxNode inefficientlyGetNodeByNameSearch(final String name) {
		if (this.model.ok && ensureSkeleton()) {
			for (final MdxNode node : this.nodes) {
				if ((node.name != null) && node.name.equalsIgnoreCase(name)) {
					return node;
				}
			}
		}
		return null;
	}
}
