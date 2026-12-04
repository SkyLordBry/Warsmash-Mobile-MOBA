package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.EmittedObject;
import com.etheller.warsmash.viewer5.Scene;

public class EventObjectSpn extends EmittedObject<MdxComplexInstance, EventObjectSpnEmitter> {
	private static final Vector3 worldLocationHeap = new Vector3();
	private static final Quaternion worldRotationHeap = new Quaternion();
	private static final Vector3 worldScaleHeap = new Vector3();
	private final MdxComplexInstance internalInstance;

	public EventObjectSpn(final EventObjectSpnEmitter emitter) {
		super(emitter);

		final EventObjectEmitterObject emitterObject = emitter.emitterObject;
		final MdxModel internalModel = emitterObject.internalModel;

		this.internalInstance = (MdxComplexInstance) internalModel.addInstance();
	}

	@Override
	protected void bind(final int flags) {
		final EventObjectSpnEmitter emitter = this.emitter;
		final MdxComplexInstance instance = emitter.instance;
		final Scene scene = instance.scene;
		final MdxNode node = instance.nodes[emitter.emitterObject.index];
		final MdxComplexInstance internalInstance = this.internalInstance;

		internalInstance.setSequence(0);
		internalInstance.setTransformation(node.getWorldLocation(worldLocationHeap),
				node.getWorldRotation(worldRotationHeap), node.getWorldScale(worldScaleHeap));
		internalInstance.show();

		scene.addInstance(internalInstance);

		this.health = 1;
	}

	@Override
	public void update(final float dt) {
		final MdxComplexInstance instance = this.internalInstance;
		final MdxModel model = (MdxModel) instance.model;

		// Once the sequence finishes, this event object dies; a model without sequences has nothing to play
		if (model.getSequences().isEmpty() || (instance.frame >= model.getSequences().get(0).getInterval()[1])) {
			this.health = 0;

			instance.hide();
		}
	}

}
