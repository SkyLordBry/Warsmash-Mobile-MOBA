package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import java.util.List;
import java.util.function.IntSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

public final class GameCameraManager extends CameraManager {
	private Vector2 quickPosition;
	private static final float TWO_PI = (float) Math.PI * 2;
	// Reforged map cameras may set near Z to 0, which makes the projection matrix non-invertible.
	private static final float MIN_NEAR_Z = 16f;
	// Measured on 1.29: the game camera keeps far Z at 100 or more, the field of view between 20 and 120 degrees and
	// the target distance at 100 or more, whatever a script sets; camera setups keep the values as set.
	private static final float MIN_FAR_Z = 100f;
	private static final float MIN_FOV = 20f;
	private static final float MAX_FOV = 120f;
	private static final float MIN_DISTANCE = 100f;
	private static final float ZOFFSET_APPLY_SECONDS = 0.001f;
	private static final float PAN_SPEED = 3000f;
	// CameraSetSmoothingFactor: seconds the player's own camera movement takes to follow the keys per unit of the
	// factor. Not measured.
	private static final float SMOOTHING_SECONDS = 0.1f;
	// SetCameraOrientController: how high above the unit's ground the eye stands. Not measured.
	private static final float ORIENT_EYE_HEIGHT = 100f;
	private final CameraPreset[] presets;
	private final CameraSetup[] presetCameras;
	private final CameraSetup[] presetCamerasInsert;
	private final CameraSetup[] presetCamerasDelete;
	private final CameraRates cameraRates;
	public final CameraPanControls cameraPanControls;
	private Rectangle cameraBounds;
	private int currentPreset = 0;
	private float fov;
	/**
	 * The far clipping distance the view has now. Measured on 1.29: a setup or field applied over a time brings it to
	 * the new value over that time, like the other fields; at once, the far edge cut the ground the camera still
	 * looked at from afar. Negative before the first step.
	 */
	private float farZ = -1;
	private float farZRate = Float.POSITIVE_INFINITY;
	private float projectionHeightScale = 1;
	private boolean started;
	private float targetZOffset = 0.0f;
	private RenderUnit targetControllerUnit;
	private float targetControllerXOffset;
	private float targetControllerYOffset;
	private boolean targetControllerInheritOrientation;
	private CustomCameraSetup customSetup;
	private final boolean[] fieldBlockedFromInput = new boolean[CCameraField.VALUES.length];
	private final float[] blockedFieldValue = new float[CCameraField.VALUES.length];
	private boolean anyFieldBlockedFromInput;
	private final CameraSetup inputBlockedSetup = new CameraSetup(0, 0, 0, 0, 0, 0, 0, 0);
	private int cameraType;
	private CameraRates customCameraRates;
	private Vector2 panDestination;
	private Vector2 panRate;
	private Float zOffsetDestination;
	private float zOffsetRate;
	private final CameraNoise sourceNoise = new CameraNoise(1.7f);
	private final CameraNoise targetNoise = new CameraNoise(0.9f);
	private final Vector3 noisyEye = new Vector3();
	private final Vector3 noisyTarget = new Vector3();
	private final MovingState renderState = new MovingState();
	private IntSupplier stepClock;
	private GroundHeight groundHeight;
	private int steppedTick;
	private float renderLead;
	private float roll;
	private float localPitch;
	private float localYaw;
	private float localRoll;
	private float smoothingFactor;
	private float smoothVelocityX;
	private float smoothVelocityY;
	private RenderUnit orientUnit;
	private float orientXOffset;
	private float orientYOffset;
	private boolean rotateModeActive;
	private float rotatePivotX;
	private float rotatePivotY;
	private float rotateFrom;
	private float rotateTo;
	private float rotateDuration;
	private float rotateElapsed;
	private final Vector3 viewEye = new Vector3();
	private final Vector3 viewTarget = new Vector3();
	private final Vector3 viewForward = new Vector3();
	private final Vector3 viewUp = new Vector3();
	private final Vector3 viewRight = new Vector3();
	private final Vector3 viewTemp = new Vector3();
	private final Vector3 viewLookAt = new Vector3();
	private com.etheller.warsmash.viewer5.handlers.mdx.Camera cinematicCamera;
	private MdxModel cinematicModel;
	private float cinematicTime;
	private float cinematicYaw;
	private boolean cinematicOnTarget;
	private float cinematicRoll;
	private final float[] cinematicTemp = new float[3];

	public GameCameraManager(final CameraPreset[] presets, final CameraRates cameraRates) {
		this.presets = presets;
		this.cameraRates = new CameraRates(cameraRates.aoa, cameraRates.fov, cameraRates.rotation * 3,
				cameraRates.distance, cameraRates.forward, cameraRates.strafe);
		this.cameraPanControls = new CameraPanControls();

		this.presetCameras = new CameraSetup[presets.length];
		this.presetCamerasInsert = new CameraSetup[presets.length];
		this.presetCamerasDelete = new CameraSetup[presets.length];
		for (int i = 0; i < presets.length; i++) {
			this.presetCameras[i] = getSetup(presets[i], false, false);
			this.presetCamerasInsert[i] = getSetup(presets[i], true, false);
			this.presetCamerasDelete[i] = getSetup(presets[i], false, true);
		}
	}

	private CameraSetup getSetup(final CameraPreset preset, final boolean insert, final boolean delete) {
		return new CameraSetup(preset.getAoa(), preset.getFov(), preset.getRotation(insert, delete), 0,
				Math.max(1200, preset.getDistance()), preset.getFarZ(), preset.getNearZ(), preset.getHeight());
	}

	public void setCameraBounds(final Rectangle cameraBounds) {
		this.cameraBounds = cameraBounds;
	}

	@Override
	public void updateCamera() {
		if (this.stepClock == null) {
			advance(Gdx.graphics.getDeltaTime());
			placeCamera(this.noisyEye, this.noisyTarget);
			return;
		}
		syncToGameStep();
		// The game moves the camera a step at a time; the frame shows it part of the way into the next step, so it
		// moves smoothly between steps.
		this.renderState.save(this);
		advance(Math.min(WarsmashConstants.SIMULATION_STEP_TIME, this.renderLead));
		placeCamera(this.noisyEye, this.noisyTarget);
		this.renderState.restore(this);
	}

	/**
	 * Re-syncs a unit-followed camera right before rendering using this frame's updated RenderUnit coordinates so
	 * fast-moving units never jitter against the camera or projected health bars by one frame.
	 */
	public void syncTargetControllerToFrame() {
		if ((this.targetControllerUnit == null) || (this.cinematicCamera != null)) {
			return;
		}
		this.renderState.save(this);
		this.target.x = this.targetControllerUnit.getX() + this.targetControllerXOffset;
		this.target.y = this.targetControllerUnit.getY() + this.targetControllerYOffset;
		clampTargetToBounds();
		updateView();
		placeCamera(this.noisyEye, this.noisyTarget);
		this.renderState.restore(this);
	}

	/**
	 * Moves the camera with the game: once per game step, by the step's time, whatever the frame rate. What a script
	 * reads from the camera natives is then the same on every machine and in a replay.
	 */
	public void setStepClock(final IntSupplier stepClock, final GroundHeight groundHeight) {
		this.stepClock = stepClock;
		this.groundHeight = groundHeight;
		this.steppedTick = stepClock.getAsInt();
		updateView();
	}

	/**
	 * Brings the camera up to the current game step. The camera natives call it before they read.
	 */
	public void syncToGameStep() {
		if (this.stepClock == null) {
			return;
		}
		final int tick = this.stepClock.getAsInt();
		while (this.steppedTick < tick) {
			advance(WarsmashConstants.SIMULATION_STEP_TIME);
			this.steppedTick++;
			this.renderLead = Math.max(0, this.renderLead - WarsmashConstants.SIMULATION_STEP_TIME);
		}
		this.steppedTick = tick;
	}

	/**
	 * Time of the frame: how far into the next game step the frame shows the camera, or, while the game is paused
	 * (no steps), the camera moving on its own time as in the original.
	 */
	public void frameTime(final float deltaTime, final boolean gamePaused) {
		if (gamePaused) {
			syncToGameStep();
			this.renderLead = 0;
			advance(deltaTime);
		}
		else {
			this.renderLead = Math.min(2 * WarsmashConstants.SIMULATION_STEP_TIME, this.renderLead + deltaTime);
		}
	}

	private void advance(final float deltaTime) {
		final CameraSetup setup = getCurrentSetup();
		// The game starts with the camera already at its preset, not moving towards it.
		final CameraRates cameraRate = this.started ? getCurrentRates() : CameraRates.INFINITY;
		this.started = true;
		if (this.panDestination != null) {
			this.target.x = applyAtRate(this.target.x, this.panDestination.x, this.panRate.x, deltaTime);
			this.target.y = applyAtRate(this.target.y, this.panDestination.y, this.panRate.y, deltaTime);
			// A pan left running would keep pulling the camera back after the player moves it some other way.
			if ((this.target.x == this.panDestination.x) && (this.target.y == this.panDestination.y)) {
				clearPan();
			}
		}
		if (this.zOffsetDestination != null) {
			this.targetZOffset = applyAtRate(this.targetZOffset, this.zOffsetDestination, this.zOffsetRate,
					deltaTime);
			if (this.targetZOffset == this.zOffsetDestination) {
				this.zOffsetDestination = null;
			}
		}
		followTargetController();
		clampTargetToBounds();
		moveFields(setup, cameraRate, deltaTime);
		this.sourceNoise.advance(deltaTime);
		this.targetNoise.advance(deltaTime);
		if (this.cinematicCamera != null) {
			this.cinematicTime += deltaTime;
		}
		if (this.rotateModeActive) {
			this.rotateElapsed += deltaTime;
		}
		updateView();
	}

	private void followTargetController() {
		if (this.targetControllerUnit == null) {
			return;
		}
		final boolean drawn = this.renderState.saved;
		// The game follows the unit where the game has it; a frame follows the unit where it is drawn.
		this.target.x = (drawn ? this.targetControllerUnit.getX()
				: this.targetControllerUnit.getSimulationUnit().getX()) + this.targetControllerXOffset;
		this.target.y = (drawn ? this.targetControllerUnit.getY()
				: this.targetControllerUnit.getSimulationUnit().getY()) + this.targetControllerYOffset;
	}

	private void moveFields(final CameraSetup cameraPreset, final CameraRates cameraRate, final float deltaTime) {
		final float newHorizontalAngle;
		if (this.targetControllerInheritOrientation && (this.targetControllerUnit != null)) {
			newHorizontalAngle = (float) Math.toRadians(this.targetControllerUnit.getSimulationUnit().getFacing() - 90);
		}
		else {
			newHorizontalAngle = (float) Math.toRadians(cameraPreset.getRotation() - 90);
		}
		this.horizontalAngle = applyAtRateAngle(this.horizontalAngle, newHorizontalAngle,
				(float) Math.toRadians(cameraRate.rotation), deltaTime);
		this.distance = applyAtRate(this.distance, Math.max(MIN_DISTANCE, cameraPreset.getDistance()),
				cameraRate.distance, deltaTime);
		this.verticalAngle = applyAtRateAngle(this.verticalAngle, (float) Math.toRadians(cameraPreset.getAoa() - 270),
				(float) Math.toRadians(cameraRate.aoa), deltaTime);
		final float farZTarget = Math.max(MIN_FAR_Z, cameraPreset.getFarZ());
		this.farZ = (this.farZ < 0) || (cameraRate == CameraRates.INFINITY) ? farZTarget
				: applyAtRate(this.farZ, farZTarget, this.farZRate, deltaTime);
		final float fovDegrees = Math.min(MAX_FOV, Math.max(MIN_FOV, cameraPreset.getFov()));
		this.fov = applyAtRate(this.fov, (float) Math.toRadians(fovDegrees / 2),
				(float) Math.toRadians(cameraRate.fov / 2), deltaTime);
		this.roll = applyAtRateAngle(this.roll, localRadians(cameraPreset.getRoll()),
				(float) Math.toRadians(cameraRate.roll), deltaTime);
		this.localPitch = applyAtRateAngle(this.localPitch, localRadians(cameraPreset.getLocalPitch()),
				(float) Math.toRadians(cameraRate.localPitch), deltaTime);
		this.localYaw = applyAtRateAngle(this.localYaw, localRadians(cameraPreset.getLocalYaw()),
				(float) Math.toRadians(cameraRate.localYaw), deltaTime);
		this.localRoll = applyAtRateAngle(this.localRoll, localRadians(cameraPreset.getLocalRoll()),
				(float) Math.toRadians(cameraRate.localRoll), deltaTime);
	}

	private static float localRadians(final float degrees) {
		return (float) Math.toRadians(normalizeDegrees(degrees));
	}

	/**
	 * Eye and target where the camera natives report them, from the camera's current values.
	 */
	private void updateView() {
		if (this.groundHeight != null) {
			this.target.z = this.groundHeight.at(this.target.x, this.target.y)
					+ this.presets[this.currentPreset].getHeight() + this.targetZOffset;
		}
		// Scripts read the eye position, so it is worked out the same on every platform rather than by the
		// platform's own sine in a quaternion: (0, 0, 1) turned about x by the vertical angle, then about z.
		final double sinVertical = StrictMath.sin(this.verticalAngle);
		final double cosVertical = StrictMath.cos(this.verticalAngle);
		final double sinHorizontal = StrictMath.sin(this.horizontalAngle);
		final double cosHorizontal = StrictMath.cos(this.horizontalAngle);
		this.position.set(this.target.x + (float) (this.distance * sinVertical * sinHorizontal),
				this.target.y - (float) (this.distance * sinVertical * cosHorizontal),
				this.target.z + (float) (this.distance * cosVertical));
		this.noisyEye.set(this.position);
		this.noisyTarget.set(this.target);
		this.sourceNoise.apply(this.noisyEye);
		this.targetNoise.apply(this.noisyTarget);
		if (this.cinematicCamera != null) {
			placeCinematicCamera();
		}
	}

	/**
	 * SetCinematicCamera: the first camera of the model, playing its first sequence from the call on. Measured on
	 * 1.29: the model's camera stands on the game camera's target, which it follows, turned about the vertical by the
	 * sum of the game camera's rotations at every call so far (the turns add up from call to call, also across a
	 * reset); a call while a model camera already runs puts it at height 0 instead of the target's height. In the
	 * call itself the camera natives read the model's own coordinates. The camera fields keep reading the game
	 * camera's.
	 */
	public void setCinematicCamera(final com.etheller.warsmash.viewer5.handlers.mdx.Camera modelCamera,
			final MdxModel model) {
		syncToGameStep();
		this.cinematicOnTarget = this.cinematicCamera == null;
		this.cinematicCamera = modelCamera;
		this.cinematicModel = model;
		this.cinematicYaw = normalizeDegrees(this.cinematicYaw + currentRotationDegrees());
		this.cinematicTime = 0;
		this.noisyEye.set(modelCamera.position[0], modelCamera.position[1], modelCamera.position[2]);
		this.noisyTarget.set(modelCamera.targetPosition[0], modelCamera.targetPosition[1],
				modelCamera.targetPosition[2]);
	}

	public boolean isCinematicCamera() {
		return this.cinematicCamera != null;
	}

	private void placeCinematicCamera() {
		final com.etheller.warsmash.viewer5.handlers.mdx.Camera modelCamera = this.cinematicCamera;
		final int counter = (int) (this.cinematicTime * 1000);
		final List<Sequence> sequences = this.cinematicModel.getSequences();
		int sequence = -1;
		int frame = 0;
		if (!sequences.isEmpty()) {
			sequence = 0;
			final long[] interval = sequences.get(0).getInterval();
			final long length = interval[1] - interval[0];
			if (length <= 0) {
				frame = (int) interval[0];
			}
			else if (sequences.get(0).getFlags() == 0) {
				frame = (int) (interval[0] + (counter % length));
			}
			else {
				frame = (int) Math.min(interval[1], interval[0] + counter);
			}
		}
		modelCamera.getPositionTranslation(this.cinematicTemp, sequence, frame, counter);
		cinematicToWorld(this.noisyEye, modelCamera.position);
		modelCamera.getTargetTranslation(this.cinematicTemp, sequence, frame, counter);
		cinematicToWorld(this.noisyTarget, modelCamera.targetPosition);
		modelCamera.getRotation(this.cinematicTemp, sequence, frame, counter);
		this.cinematicRoll = this.cinematicTemp[0];
	}

	private void cinematicToWorld(final Vector3 out, final float[] modelPoint) {
		final double x = modelPoint[0] + this.cinematicTemp[0];
		final double y = modelPoint[1] + this.cinematicTemp[1];
		final double yaw = Math.toRadians(this.cinematicYaw);
		final double cos = StrictMath.cos(yaw);
		final double sin = StrictMath.sin(yaw);
		out.set(this.target.x + (float) ((x * cos) - (y * sin)), this.target.y + (float) ((x * sin) + (y * cos)),
				(this.cinematicOnTarget ? this.target.z : 0) + modelPoint[2] + this.cinematicTemp[2]);
	}

	/**
	 * The picture's camera. SetCameraOrientController and SetCameraRotateMode move only what is drawn: measured, the
	 * rotation, eye and target the camera natives report stay those of the game camera.
	 */
	private void placeCamera(final Vector3 eye, final Vector3 lookAt) {
		if ((this.cinematicCamera == null) && ((this.orientUnit != null) || this.rotateModeActive)) {
			this.viewEye.set(eye);
			this.viewTarget.set(lookAt);
			if (this.orientUnit != null) {
				orientView(this.viewEye, this.viewTarget);
			}
			if (this.rotateModeActive) {
				rotateView(this.viewEye, this.viewTarget);
			}
			placeCameraView(this.viewEye, this.viewTarget);
			return;
		}
		placeCameraView(eye, lookAt);
	}

	/** The eye on the unit, looking the way the unit faces, with the game camera's angle of attack. */
	private void orientView(final Vector3 eye, final Vector3 lookAt) {
		final boolean drawn = this.renderState.saved;
		final float unitX = drawn ? this.orientUnit.getX() : this.orientUnit.getSimulationUnit().getX();
		final float unitY = drawn ? this.orientUnit.getY() : this.orientUnit.getSimulationUnit().getY();
		final double facing = Math.toRadians(this.orientUnit.getSimulationUnit().getFacing());
		final double cosFacing = StrictMath.cos(facing);
		final double sinFacing = StrictMath.sin(facing);
		final float x = unitX + (float) ((this.orientXOffset * cosFacing) - (this.orientYOffset * sinFacing));
		final float y = unitY + (float) ((this.orientXOffset * sinFacing) + (this.orientYOffset * cosFacing));
		final float ground = this.groundHeight == null ? this.target.z : this.groundHeight.at(unitX, unitY);
		eye.set(x, y, ground + this.targetZOffset + ORIENT_EYE_HEIGHT);
		final double sinVertical = StrictMath.sin(this.verticalAngle);
		final double cosVertical = StrictMath.cos(this.verticalAngle);
		final double horizontal = facing - (Math.PI / 2);
		lookAt.set(eye.x + (float) (-sinVertical * StrictMath.sin(horizontal) * 100),
				eye.y + (float) (sinVertical * StrictMath.cos(horizontal) * 100),
				eye.z + (float) (-cosVertical * 100));
	}

	/** The picture turned about the point, as far into the sweep as the time has come. */
	private void rotateView(final Vector3 eye, final Vector3 lookAt) {
		final double angle = currentRotateAngle();
		final double cos = StrictMath.cos(angle);
		final double sin = StrictMath.sin(angle);
		turnAbout(eye, cos, sin);
		turnAbout(lookAt, cos, sin);
	}

	private float currentRotateAngle() {
		final float progress = this.rotateDuration > 0 ? Math.min(1f, this.rotateElapsed / this.rotateDuration) : 1f;
		return this.rotateFrom + ((this.rotateTo - this.rotateFrom) * progress);
	}

	private void turnAbout(final Vector3 point, final double cos, final double sin) {
		final double dx = point.x - this.rotatePivotX;
		final double dy = point.y - this.rotatePivotY;
		point.x = this.rotatePivotX + (float) ((dx * cos) - (dy * sin));
		point.y = this.rotatePivotY + (float) ((dx * sin) + (dy * cos));
	}

	private void placeCameraView(final Vector3 eye, final Vector3 lookAt) {
		if (this.cinematicCamera != null) {
			// The model's own view, as the unit portraits show a model's camera.
			this.camera.perspective(this.cinematicCamera.fieldOfView * 0.75f, this.camera.getAspect(),
					Math.max(1f, this.cinematicCamera.nearClippingPlane),
					Math.max(this.cinematicCamera.nearClippingPlane + 1f, this.cinematicCamera.farClippingPlane));
			if (this.cinematicRoll == 0) {
				this.camera.moveToAndFace(eye, lookAt, this.worldUp);
				return;
			}
			final Vector3 forward = this.viewForward.set(lookAt).sub(eye).nor();
			final Vector3 right = this.viewRight.set(forward).crs(this.worldUp);
			if (right.len2() < 1e-8f) {
				right.set(1, 0, 0);
			}
			right.nor();
			final Vector3 up = this.viewUp.set(right).crs(forward).nor();
			rotateTowards(up, right, this.cinematicRoll);
			this.camera.moveToAndFace(eye, lookAt, up);
			return;
		}
		final CameraSetup setup = getCurrentSetup();
		this.camera.perspective(this.projectionHeightScale == 1 ? this.fov
				: 2 * (float) StrictMath.atan(StrictMath.tan(this.fov / 2) * this.projectionHeightScale), this.camera.getAspect(), Math.max(MIN_NEAR_Z, setup.getNearZ()),
				this.farZ < 0 ? Math.max(MIN_FAR_Z, setup.getFarZ()) : this.farZ);
		if ((this.roll == 0) && (this.localPitch == 0) && (this.localYaw == 0) && (this.localRoll == 0)) {
			this.camera.moveToAndFace(eye, lookAt, this.worldUp);
			return;
		}
		// The roll turns the camera about the line from the eye to the target; measured on 1.29, a positive roll turns
		// the picture anticlockwise. Reforged local angles then turn the view about the eye, in the camera's own frame:
		// yaw about the camera's up, then pitch about its right, then roll about the view. The eye and the target the
		// natives report stay where they are.
		final Vector3 forward = this.viewForward.set(lookAt).sub(eye).nor();
		final Vector3 right = this.viewRight.set(forward).crs(this.worldUp);
		if (right.len2() < 1e-8f) {
			right.set((float) StrictMath.cos(this.horizontalAngle), (float) StrictMath.sin(this.horizontalAngle), 0);
		}
		right.nor();
		final Vector3 up = this.viewUp.set(right).crs(forward).nor();
		rotateTowards(up, right, this.roll);
		right.set(forward).crs(up).nor();
		rotateTowards(forward, right, -this.localYaw);
		right.set(forward).crs(up).nor();
		rotateTowards(forward, up, this.localPitch);
		up.set(right).crs(forward).nor();
		rotateTowards(up, right, this.localRoll);
		this.viewLookAt.set(eye).add(forward);
		this.camera.moveToAndFace(eye, this.viewLookAt, up);
	}

	/**
	 * Turns a unit vector by the angle towards a unit vector perpendicular to it.
	 */
	private void rotateTowards(final Vector3 vector, final Vector3 towards, final float angle) {
		final float cos = (float) StrictMath.cos(angle);
		final float sin = (float) StrictMath.sin(angle);
		this.viewTemp.set(towards).scl(sin);
		vector.scl(cos).add(this.viewTemp).nor();
	}

	private CameraRates getCurrentRates() {
		if (this.customCameraRates != null) {
			return this.customCameraRates;
		}
		return this.cameraRates;
	}

	private CameraSetup getCurrentSetup() {
		final CameraSetup setup = getInputSetup();
		if (!this.anyFieldBlockedFromInput) {
			return setup;
		}
		if (this.customSetup != null) {
			// What a script set is what the player's input has to leave in place afterwards.
			for (final CCameraField field : CCameraField.VALUES) {
				if (this.fieldBlockedFromInput[field.ordinal()]) {
					this.blockedFieldValue[field.ordinal()] = setup.getField(field);
				}
			}
			return setup;
		}
		for (final CCameraField field : CCameraField.VALUES) {
			this.inputBlockedSetup.setField(field, this.fieldBlockedFromInput[field.ordinal()]
					? this.blockedFieldValue[field.ordinal()]
					: setup.getField(field));
		}
		return this.inputBlockedSetup;
	}

	private CameraSetup getInputSetup() {
		if (this.customSetup != null) {
			return this.customSetup;
		}
		if (this.cameraPanControls.insertDown && !this.cameraPanControls.deleteDown) {
			return this.presetCamerasInsert[this.currentPreset];
		}
		if (!this.cameraPanControls.insertDown && this.cameraPanControls.deleteDown) {
			return this.presetCamerasDelete[this.currentPreset];
		}
		return this.presetCameras[this.currentPreset];
	}

	/**
	 * SetCameraFieldControlledByInput: while a field is not controlled by input, the zoom wheel and the rotate keys
	 * leave it at the value it has (a script still sets it).
	 */
	public void setFieldControlledByInput(final CCameraField field, final boolean controlled) {
		final int index = field.ordinal();
		if (controlled == !this.fieldBlockedFromInput[index]) {
			return;
		}
		if (!controlled) {
			this.blockedFieldValue[index] = getCurrentSetup().getField(field);
		}
		this.fieldBlockedFromInput[index] = !controlled;
		boolean any = false;
		for (final boolean blocked : this.fieldBlockedFromInput) {
			any |= blocked;
		}
		this.anyFieldBlockedFromInput = any;
	}

	public boolean isFieldControlledByInput(final CCameraField field) {
		return !this.fieldBlockedFromInput[field.ordinal()];
	}

	public int getCameraType() {
		return this.cameraType;
	}

	public void setCameraType(final int cameraType) {
		this.cameraType = cameraType;
	}

	/**
	 * A setup applied at once: its fields jump to the values without waiting for the next step.
	 */
	private void applyFieldsNow(final CameraSetup cameraPreset, final CameraRates cameraRate) {
		moveFields(cameraPreset, cameraRate, 0);
		updateView();
	}

	public void setSourceNoise(final float magnitude, final float velocity, final boolean verticalOnly) {
		syncToGameStep();
		this.sourceNoise.set(magnitude, velocity, verticalOnly);
	}

	public void setTargetNoise(final float magnitude, final float velocity, final boolean verticalOnly) {
		syncToGameStep();
		this.targetNoise.set(magnitude, velocity, verticalOnly);
	}

	/**
	 * Measured on 1.29: the camera position natives report the shaken camera, not the steady one, and a new position
	 * only once the camera has moved there (not in the same call).
	 */
	public float getNoisyTargetX() {
		syncToGameStep();
		return this.noisyTarget.x;
	}

	public float getNoisyTargetY() {
		syncToGameStep();
		return this.noisyTarget.y;
	}

	public float getNoisyTargetZ() {
		syncToGameStep();
		return this.noisyTarget.z;
	}

	public float getEyeX() {
		syncToGameStep();
		return this.noisyEye.x;
	}

	public float getEyeY() {
		syncToGameStep();
		return this.noisyEye.y;
	}

	public float getEyeZ() {
		syncToGameStep();
		return this.noisyEye.z;
	}

	public interface GroundHeight {
		float at(float x, float y);
	}

	private static final class CameraNoise {
		private final float phaseOffset;
		private float magnitude;
		private float velocity;
		private boolean verticalOnly;
		private float phase;

		private CameraNoise(final float phaseOffset) {
			this.phaseOffset = phaseOffset;
		}

		private void set(final float magnitude, final float velocity, final boolean verticalOnly) {
			this.magnitude = magnitude;
			this.velocity = velocity;
			this.verticalOnly = verticalOnly;
		}

		private void advance(final float deltaTime) {
			if (this.magnitude == 0) {
				return;
			}
			// Velocity is how many world units a second the point sweeps, so the phase advances relative to the size.
			this.phase += (deltaTime * this.velocity) / Math.max(this.magnitude, 1f);
		}

		private void apply(final Vector3 point) {
			if (this.magnitude == 0) {
				return;
			}
			// StrictMath: the same shake on every machine, as scripts can read it.
			final float t = this.phase + this.phaseOffset;
			point.z += this.magnitude * (float) StrictMath.sin(t * 1.3f);
			if (!this.verticalOnly) {
				point.x += this.magnitude * (float) StrictMath.sin(t);
				point.y += this.magnitude * (float) StrictMath.cos(t * 0.7f);
			}
		}
	}

	/**
	 * What moves between game steps, kept aside while a frame shows the camera part of the way into the next step.
	 */
	private static final class MovingState {
		private boolean saved;
		private float horizontalAngle;
		private float verticalAngle;
		private float distance;
		private float fov;
		private float farZ;
		private float roll;
		private float localPitch;
		private float localYaw;
		private float localRoll;
		private final Vector3 target = new Vector3();
		private float targetZOffset;
		private Float zOffsetDestination;
		private Vector2 panDestination;
		private Vector2 panRate;
		private float sourcePhase;
		private float targetPhase;
		private final Vector3 position = new Vector3();
		private final Vector3 noisyEye = new Vector3();
		private final Vector3 noisyTarget = new Vector3();
		private boolean started;
		private float cinematicTime;
		private float cinematicRoll;
		private float rotateElapsed;

		private void save(final GameCameraManager camera) {
			this.saved = true;
			this.horizontalAngle = camera.horizontalAngle;
			this.verticalAngle = camera.verticalAngle;
			this.distance = camera.distance;
			this.fov = camera.fov;
			this.farZ = camera.farZ;
			this.roll = camera.roll;
			this.localPitch = camera.localPitch;
			this.localYaw = camera.localYaw;
			this.localRoll = camera.localRoll;
			this.target.set(camera.target);
			this.targetZOffset = camera.targetZOffset;
			this.zOffsetDestination = camera.zOffsetDestination;
			this.panDestination = camera.panDestination;
			this.panRate = camera.panRate;
			this.sourcePhase = camera.sourceNoise.phase;
			this.targetPhase = camera.targetNoise.phase;
			this.position.set(camera.position);
			this.noisyEye.set(camera.noisyEye);
			this.noisyTarget.set(camera.noisyTarget);
			this.started = camera.started;
			this.cinematicTime = camera.cinematicTime;
			this.cinematicRoll = camera.cinematicRoll;
			this.rotateElapsed = camera.rotateElapsed;
		}

		private void restore(final GameCameraManager camera) {
			camera.horizontalAngle = this.horizontalAngle;
			camera.verticalAngle = this.verticalAngle;
			camera.distance = this.distance;
			camera.fov = this.fov;
			camera.farZ = this.farZ;
			camera.roll = this.roll;
			camera.localPitch = this.localPitch;
			camera.localYaw = this.localYaw;
			camera.localRoll = this.localRoll;
			camera.target.set(this.target);
			camera.targetZOffset = this.targetZOffset;
			camera.zOffsetDestination = this.zOffsetDestination;
			camera.panDestination = this.panDestination;
			camera.panRate = this.panRate;
			camera.sourceNoise.phase = this.sourcePhase;
			camera.targetNoise.phase = this.targetPhase;
			camera.position.set(this.position);
			camera.noisyEye.set(this.noisyEye);
			camera.noisyTarget.set(this.noisyTarget);
			camera.started = this.started;
			camera.cinematicTime = this.cinematicTime;
			camera.cinematicRoll = this.cinematicRoll;
			camera.rotateElapsed = this.rotateElapsed;
			this.saved = false;
		}
	}

	public static float applyAtRate(final float oldValue, final float newValue, final float rate) {
		return applyAtRate(oldValue, newValue, rate, Gdx.graphics.getDeltaTime());
	}

	private static float applyAtRate(final float oldValue, final float newValue, float rate, final float deltaTime) {
		if (Float.isInfinite(rate)) {
			return newValue;
		}
		rate *= deltaTime;
		final float deltaDistance = newValue - oldValue;
		if (Math.abs(deltaDistance) < rate) {
			return newValue;
		}
		else {
			return oldValue + (Math.signum(deltaDistance) * rate);
		}
	}

	private static float applyAtRateAngle(final float oldValue, final float newValue, float rate,
			final float deltaTime) {
		if (Float.isInfinite(rate)) {
			return newValue;
		}
		rate *= deltaTime;
		final float deltaDistance = newValue - oldValue;
		final float absDistance = Math.abs(deltaDistance);
		if ((absDistance <= rate) || ((TWO_PI - absDistance) <= rate)) {
			return newValue;
		}
		else {
			float signum = Math.signum(deltaDistance);
			if (absDistance > Math.PI) {
				signum *= -1;
			}
			return (oldValue + (signum * rate)) % TWO_PI;
		}
	}

	public void resize(final Rectangle viewport) {
		this.camera.viewport(viewport);
	}

	/**
	 * The picture's centre and scale come from a smaller area than the viewport that is drawn into (the classic top
	 * bar shows the world in its corners): the field of view spans this much less than the viewport's height.
	 */
	public void setProjectionHeightScale(final float scale) {
		this.projectionHeightScale = scale;
	}

	/** See {@link com.etheller.warsmash.viewer5.Camera#setProjectionOffsetY(float)}. */
	public void setProjectionOffsetY(final float offset) {
		this.camera.setProjectionOffsetY(offset);
	}

	public void applyVelocity(final float deltaTime, boolean up, boolean down, boolean left, boolean right) {
		if (this.targetControllerUnit == null) {
			final float velocityX;
			final float velocityY;
			final float scrollFactor = this.cameraPanControls.up || this.cameraPanControls.down
					|| this.cameraPanControls.left || this.cameraPanControls.right
							? GameOptions.get().getKeyboardScrollFactor()
							: GameOptions.get().getMouseScrollFactor();
			up |= this.cameraPanControls.up;
			down |= this.cameraPanControls.down;
			left |= this.cameraPanControls.left;
			right |= this.cameraPanControls.right;
			if (up) {
				if (down) {
					velocityY = 0;
				}
				else {
					velocityY = this.cameraRates.forward;
					clearPan();
				}
			}
			else if (down) {
				velocityY = -this.cameraRates.forward;
				clearPan();
			}
			else {
				velocityY = 0;
			}
			if (right) {
				if (left) {
					velocityX = 0;
				}
				else {
					velocityX = this.cameraRates.strafe;
					clearPan();
				}
			}
			else if (left) {
				velocityX = -this.cameraRates.strafe;
				clearPan();
			}
			else {
				velocityX = 0;
			}
			float moveX = velocityX;
			float moveY = velocityY;
			if (this.smoothingFactor > 0) {
				final float follow = 1f
						- (float) StrictMath.exp(-deltaTime / (SMOOTHING_SECONDS * this.smoothingFactor));
				this.smoothVelocityX += (velocityX - this.smoothVelocityX) * follow;
				this.smoothVelocityY += (velocityY - this.smoothVelocityY) * follow;
				moveX = this.smoothVelocityX;
				moveY = this.smoothVelocityY;
			}
			else {
				this.smoothVelocityX = velocityX;
				this.smoothVelocityY = velocityY;
			}
			this.target.add(moveX * scrollFactor * deltaTime, moveY * scrollFactor * deltaTime, 0);
		}
		clampTargetToBounds();
	}

	private void clampTargetToBounds() {
		if (this.cameraBounds != null) {
			final float margin = widescreenMarginX();
			if (this.target.x < (this.cameraBounds.x + margin)) {
				this.target.x = this.cameraBounds.x + margin;
			}
			if (this.target.y < this.cameraBounds.y) {
				this.target.y = this.cameraBounds.y;
			}
			if (this.target.x > ((this.cameraBounds.x + this.cameraBounds.width) - margin)) {
				this.target.x = (this.cameraBounds.x + this.cameraBounds.width) - margin;
			}
			if (this.target.y > (this.cameraBounds.y + this.cameraBounds.height)) {
				this.target.y = this.cameraBounds.y + this.cameraBounds.height;
			}
		}
	}

	private void clearPan() {
		this.panDestination = null;
		this.panRate = null;
	}

	public void scrolled(final int amount) {
		this.currentPreset -= amount;
		if (this.currentPreset < 0) {
			this.currentPreset = 0;
		}
		if (this.currentPreset >= this.presets.length) {
			this.currentPreset = this.presets.length - 1;
		}
		clearCustomSetup();
	}

	public boolean keyDown(final int keycode) {
		if (keycode == Input.Keys.LEFT) {
			this.cameraPanControls.left = true;
			return true;
		}
		else if (keycode == Input.Keys.RIGHT) {
			this.cameraPanControls.right = true;
			return true;
		}
		else if (keycode == Input.Keys.DOWN) {
			this.cameraPanControls.down = true;
			return true;
		}
		else if (keycode == Input.Keys.UP) {
			this.cameraPanControls.up = true;
			return true;
		}
		else if (keycode == Input.Keys.INSERT) {
			this.cameraPanControls.insertDown = true;
			clearCustomSetup();
			return true;
		}
		else if (keycode == Input.Keys.FORWARD_DEL) {
			this.cameraPanControls.deleteDown = true;
			clearCustomSetup();
			return true;
		}
		return false;
	}

	public boolean keyUp(final int keycode) {
		if (keycode == Input.Keys.LEFT) {
			this.cameraPanControls.left = false;
			return true;
		}
		else if (keycode == Input.Keys.RIGHT) {
			this.cameraPanControls.right = false;
			return true;
		}
		else if (keycode == Input.Keys.DOWN) {
			this.cameraPanControls.down = false;
			return true;
		}
		else if (keycode == Input.Keys.UP) {
			this.cameraPanControls.up = false;
			return true;
		}
		else if (keycode == Input.Keys.INSERT) {
			this.cameraPanControls.insertDown = false;
			clearCustomSetup();
			return true;
		}
		else if (keycode == Input.Keys.FORWARD_DEL) {
			this.cameraPanControls.deleteDown = false;
			clearCustomSetup();
			return true;
		}
		return false;
	}

	private void clearCustomSetup() {
		this.customSetup = null;
		this.customCameraRates = null;
		this.farZRate = Float.POSITIVE_INFINITY;
		clearPan();
	}

	public Rectangle getCameraBounds() {
		return this.cameraBounds;
	}

	public void setTargetController(final RenderUnit targetControllerUnit, final float xoffset, final float yoffset,
			final boolean inheritOrientation) {
		syncToGameStep();
		this.targetControllerUnit = targetControllerUnit;
		this.targetControllerXOffset = xoffset;
		this.targetControllerYOffset = yoffset;
		this.targetControllerInheritOrientation = inheritOrientation;

	}

	/**
	 * Moves where the camera looks relative to the unit it follows, smoothly from frame to frame (the mobile
	 * controls lean it toward an aimed skill); the following itself is unchanged.
	 */
	public void setTargetControllerOffset(final float xoffset, final float yoffset) {
		this.targetControllerXOffset = xoffset;
		this.targetControllerYOffset = yoffset;
	}

	/**
	 * SetCameraOrientController: the picture is taken from the unit (null ends it). The game camera, which the camera
	 * natives report, does not follow.
	 */
	public void setOrientController(final RenderUnit unit, final float xoffset, final float yoffset) {
		syncToGameStep();
		this.orientUnit = unit;
		this.orientXOffset = xoffset;
		this.orientYOffset = yoffset;
	}

	/**
	 * SetCameraRotateMode: the picture sweeps the angle (radians) about the point over the duration and stays turned
	 * until the game camera is reset. A sweep about the same point adds to the turn so far; about another point it
	 * replaces it.
	 */
	public void setRotateMode(final float x, final float y, final float radians, final float duration) {
		syncToGameStep();
		float current = 0;
		if (this.rotateModeActive && (Math.abs(x - this.rotatePivotX) < 1f)
				&& (Math.abs(y - this.rotatePivotY) < 1f)) {
			current = currentRotateAngle();
		}
		this.rotateModeActive = true;
		this.rotatePivotX = x;
		this.rotatePivotY = y;
		this.rotateFrom = current;
		this.rotateTo = current + radians;
		this.rotateDuration = duration;
		this.rotateElapsed = 0;
	}

	public void setSmoothingFactor(final float factor) {
		this.smoothingFactor = factor;
	}

	public RenderUnit getTargetControllerUnit() {
		return this.targetControllerUnit;
	}

	public void setTargetZOffset(final float targetZOffset) {
		syncToGameStep();
		this.zOffsetDestination = null;
		this.targetZOffset = targetZOffset;
	}

	public void setTargetZOffset(final float targetZOffset, final float duration) {
		syncToGameStep();
		if (duration <= 0) {
			setTargetZOffset(targetZOffset);
			return;
		}
		final float rate = Math.abs((targetZOffset - this.targetZOffset) / duration);
		this.zOffsetDestination = targetZOffset;
		this.zOffsetRate = rate;
	}

	private float currentAoaDegrees() {
		return normalizeDegrees((float) Math.toDegrees(this.verticalAngle) + 270);
	}

	private float currentRotationDegrees() {
		return normalizeDegrees((float) Math.toDegrees(this.horizontalAngle) + 90);
	}

	private float currentRollDegrees() {
		return normalizeDegrees((float) Math.toDegrees(this.roll));
	}

	private static float normalizeDegrees(final float degrees) {
		final float normalized = degrees % 360;
		return normalized < 0 ? normalized + 360 : normalized;
	}

	/**
	 * The camera as it is now, the way GetCameraField reports it: angles in radians.
	 */
	public float getField(final CCameraField field) {
		syncToGameStep();
		switch (field) {
		case TARGET_DISTANCE:
			return this.distance;
		case ANGLE_OF_ATTACK:
			return (float) Math.toRadians(currentAoaDegrees());
		case ROTATION:
			return (float) Math.toRadians(currentRotationDegrees());
		case FIELD_OF_VIEW:
			return this.fov * 2;
		case ZOFFSET:
			return this.targetZOffset;
		case ROLL:
			return (float) Math.toRadians(currentRollDegrees());
		case FARZ:
			return Math.max(MIN_FAR_Z, getCurrentSetup().getFarZ());
		case NEARZ:
			return getCurrentSetup().getField(field);
		case LOCAL_PITCH:
			return this.localPitch;
		case LOCAL_YAW:
			return this.localYaw;
		case LOCAL_ROLL:
			return this.localRoll;
		default:
			return 0;
		}
	}

	/**
	 * SetCameraField: one field of the game camera moves linearly to the value over the duration (angles in
	 * degrees), the others keep going where they were going.
	 */
	public void setField(final CCameraField field, final float value, final float duration) {
		syncToGameStep();
		if (field == CCameraField.ZOFFSET) {
			setTargetZOffset(value, duration);
			return;
		}
		final CameraSetup current = getCurrentSetup();
		final CustomCameraSetup setup = new CustomCameraSetup(current.getAoa(), current.getFov(),
				current.getRotation(), current.getRoll(), current.getDistance(), current.getFarZ(),
				current.getNearZ(), current.getHeight());
		if (current instanceof CustomCameraSetup) {
			setup.setDestPositionX(((CustomCameraSetup) current).getDestPositionX());
			setup.setDestPositionY(((CustomCameraSetup) current).getDestPositionY());
		}
		setup.setField(CCameraField.LOCAL_PITCH, current.getLocalPitch());
		setup.setField(CCameraField.LOCAL_YAW, current.getLocalYaw());
		setup.setField(CCameraField.LOCAL_ROLL, current.getLocalRoll());
		setup.setField(field, value);
		final CameraRates rates = getCurrentRates();
		float aoaRate = rates.aoa;
		float fovRate = rates.fov;
		float rotationRate = rates.rotation;
		float distanceRate = rates.distance;
		float rollRate = rates.roll;
		float localPitchRate = rates.localPitch;
		float localYawRate = rates.localYaw;
		float localRollRate = rates.localRoll;
		final boolean instant = duration <= 0;
		switch (field) {
		case ANGLE_OF_ATTACK: {
			float delta = Math.abs(normalizeDegrees(value) - currentAoaDegrees());
			delta = Math.min(delta, 360 - delta);
			aoaRate = instant ? Float.POSITIVE_INFINITY : delta / duration;
			break;
		}
		case ROTATION: {
			float delta = Math.abs(normalizeDegrees(value) - currentRotationDegrees());
			delta = Math.min(delta, 360 - delta);
			rotationRate = instant ? Float.POSITIVE_INFINITY : delta / duration;
			break;
		}
		case FIELD_OF_VIEW:
			fovRate = instant ? Float.POSITIVE_INFINITY
					: Math.abs(value - (float) Math.toDegrees(this.fov * 2)) / duration;
			break;
		case TARGET_DISTANCE:
			distanceRate = instant ? Float.POSITIVE_INFINITY : Math.abs(value - this.distance) / duration;
			break;
		case ROLL:
			rollRate = instant ? Float.POSITIVE_INFINITY : localDegreesTo(value, this.roll) / duration;
			break;
		case LOCAL_PITCH:
			localPitchRate = instant ? Float.POSITIVE_INFINITY : localDegreesTo(value, this.localPitch) / duration;
			break;
		case LOCAL_YAW:
			localYawRate = instant ? Float.POSITIVE_INFINITY : localDegreesTo(value, this.localYaw) / duration;
			break;
		case LOCAL_ROLL:
			localRollRate = instant ? Float.POSITIVE_INFINITY : localDegreesTo(value, this.localRoll) / duration;
			break;
		case FARZ:
			this.farZRate = farZRateTowards(value, duration);
			break;
		default:
			break;
		}
		this.customSetup = setup;
		this.customCameraRates = new CameraRates(aoaRate, fovRate, rotationRate, distanceRate,
				this.cameraRates.forward, this.cameraRates.strafe, rollRate, localPitchRate, localYawRate,
				localRollRate);
		if (instant) {
			applyFieldsNow(setup, this.customCameraRates);
		}
	}

	public void adjustField(final CCameraField field, final float offset, final float duration) {
		syncToGameStep();
		final float current;
		switch (field) {
		case ANGLE_OF_ATTACK:
			current = currentAoaDegrees();
			break;
		case ROTATION:
			current = currentRotationDegrees();
			break;
		case FIELD_OF_VIEW:
			current = (float) Math.toDegrees(this.fov * 2);
			break;
		case ROLL:
			current = currentRollDegrees();
			break;
		case LOCAL_PITCH:
		case LOCAL_YAW:
		case LOCAL_ROLL:
			current = (float) Math.toDegrees(getField(field));
			break;
		default:
			current = getField(field);
			break;
		}
		setField(field, current + offset, duration);
	}

	public void applyCameraSetupForceDuration(final CustomCameraSetup cameraSetup, final boolean doPan,
			final float forceDuration) {
		syncToGameStep();
		if (cameraSetup == null) {
			return;
		}
		this.customSetup = cameraSetup;
		this.cameraType = cameraSetup.getCameraType();
		setTargetZOffset(cameraSetup.getHeight(), forceDuration);
		this.farZRate = farZRateTowards(cameraSetup.getFarZ(), forceDuration);
		if (forceDuration > 0) {
			this.customCameraRates = ratesTowards(cameraSetup, forceDuration);
			if (doPan) {
				panToTimed(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY(), forceDuration);
			}
		}
		else {
			applyFieldsNow(this.customSetup, CameraRates.INFINITY);
			if (doPan) {
				setTarget(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
		}
	}

	/**
	 * Rates that bring each field from where the camera is now to the setup's value in the duration. Angles go the
	 * short way round, as the camera moves them: from an angle of attack of 335 to one of 10 it tilts 35 degrees over
	 * the whole duration. A rate from the difference of the two numbers (325) got there in a ninth of the time,
	 * while the eye was still close to the target, under the ground.
	 */
	private CameraRates ratesTowards(final CameraSetup setup, final float duration) {
		final float aoaRate = angleBetween(setup.getAoa(), currentAoaDegrees()) / duration;
		final float rotationRate = angleBetween(setup.getRotation(), currentRotationDegrees()) / duration;
		final float fovDegrees = Math.min(MAX_FOV, Math.max(MIN_FOV, setup.getFov()));
		final float fovRate = Math.abs(fovDegrees - (float) Math.toDegrees(this.fov * 2)) / duration;
		final float distanceRate = Math.abs(Math.max(MIN_DISTANCE, setup.getDistance()) - this.distance) / duration;
		return new CameraRates(aoaRate, fovRate, rotationRate, distanceRate, this.cameraRates.forward,
				this.cameraRates.strafe, localDegreesTo(setup.getRoll(), this.roll) / duration,
				localDegreesTo(setup.getLocalPitch(), this.localPitch) / duration,
				localDegreesTo(setup.getLocalYaw(), this.localYaw) / duration,
				localDegreesTo(setup.getLocalRoll(), this.localRoll) / duration);
	}

	private float farZRateTowards(final float farZ, final float duration) {
		if ((duration <= 0) || (this.farZ < 0)) {
			return Float.POSITIVE_INFINITY;
		}
		return Math.abs(Math.max(MIN_FAR_Z, farZ) - this.farZ) / duration;
	}

	private static float localDegreesTo(final float degrees, final float currentRadians) {
		return angleBetween(degrees, (float) Math.toDegrees(currentRadians));
	}

	private static float angleBetween(final float degrees, final float otherDegrees) {
		final float difference = Math.abs(normalizeDegrees(degrees) - normalizeDegrees(otherDegrees));
		return Math.min(difference, 360 - difference);
	}

	public void applyCameraSetup(CustomCameraSetup cameraSetup, boolean doPan, boolean panTimed) {
		syncToGameStep();
		this.rotateModeActive = false;
		this.customSetup = cameraSetup;
		this.farZRate = Float.POSITIVE_INFINITY;
		this.cameraType = cameraSetup.getCameraType();
		// Measured on 1.29: the angles, distance and field of view are the setup's in the same call, the height of the
		// setup's target a step later.
		moveFields(cameraSetup, CameraRates.INFINITY, 0);
		setTargetZOffset(cameraSetup.getHeight(), ZOFFSET_APPLY_SECONDS);
		if (doPan) {
			if (panTimed) {
				panTo(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
			else {
				setTarget(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
		}
	}

	public void resetToGameCamera(final float duration) {
		syncToGameStep();
		releaseTargetController();
		this.orientUnit = null;
		this.rotateModeActive = false;
		if (this.cinematicCamera != null) {
			// Measured on 1.29: the game camera comes back looking at the point the model's camera looked at.
			setTarget(this.noisyTarget.x, this.noisyTarget.y);
			this.cinematicCamera = null;
			this.cinematicModel = null;
		}
		clearCustomSetup();
		setTargetZOffset(0, duration);
		if (duration == 0) {
			this.customCameraRates = new CameraRates(9999, 9999, 9999, 9999, this.cameraRates.forward,
					this.cameraRates.strafe, 9999, 9999, 9999, 9999);
			// Measured on 1.29: the game camera is back in the same call, not at the next step.
			applyFieldsNow(getCurrentSetup(), CameraRates.INFINITY);
		}
		else {
			this.customCameraRates = ratesTowards(getCurrentSetup(), duration);
			this.farZRate = farZRateTowards(getCurrentSetup().getFarZ(), duration);
		}
	}

	/** A camera placed or panned by a call ends the follow that SetCameraTargetController set up. */
	private void releaseTargetController() {
		this.targetControllerUnit = null;
	}

	public void panToTimed(float x, float y, float duration) {
		syncToGameStep();
		releaseTargetController();
		if (duration == 0) {
			setTarget(x, y);
		}
		else {
			this.panDestination = clampToBounds(new Vector2(x, y));
			final float yRate = (y - this.target.y) / duration;
			final float xRate = (x - this.target.x) / duration;
			this.panRate = new Vector2(Math.abs(xRate), Math.abs(yRate));
		}
	}

	// An instant placement replaces any timed pan still running; otherwise that pan keeps moving the camera off the
	// new spot (Human01 ends its intro on a pan's path, far from Arthas).
	private void setTarget(float x, float y) {
		clearPan();
		this.target.x = x;
		this.target.y = y;
	}

	public void panTo(float x, float y) {
		syncToGameStep();
		releaseTargetController();
		clearPan();
		this.panDestination = clampToBounds(new Vector2(x, y));
		// Measured on 1.29: a pan goes straight to the point, 3000 a second along the way, whatever the rates.
		final float dx = Math.abs(this.panDestination.x - this.target.x);
		final float dy = Math.abs(this.panDestination.y - this.target.y);
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length > 0) {
			this.panRate = new Vector2((PAN_SPEED * dx) / length, (PAN_SPEED * dy) / length);
		}
		else {
			this.panRate = new Vector2(PAN_SPEED, PAN_SPEED);
		}
	}

	public void stopPan() {
		syncToGameStep();
		clearPan();
	}

	public void jumpTo(final float x, final float y) {
		syncToGameStep();
		releaseTargetController();
		clearPan();
		final Vector2 destination = clampToBounds(new Vector2(x, y));
		setTarget(destination.x, destination.y);
	}

	public Vector2 clampToBounds(final Vector2 point) {
		if (this.cameraBounds != null) {
			final float margin = widescreenMarginX();
			point.x = Math.max(this.cameraBounds.x + margin,
					Math.min(point.x, (this.cameraBounds.x + this.cameraBounds.width) - margin));
			point.y = Math.max(this.cameraBounds.y, Math.min(point.y, this.cameraBounds.y + this.cameraBounds.height));
		}
		return point;
	}

	/** Width over height of the whole screen; the world viewport leaves the console out, so it is not this. */
	private float screenAspect = 4f / 3f;
	/** Slack for the top of the view, which looks further away than the target and so sees wider ground. */
	private static final float WIDESCREEN_MARGIN_HEADROOM = 1.5f;

	public void setScreenAspect(final float screenAspect) {
		this.screenAspect = screenAspect;
	}

	/**
	 * Camera bounds are made for a 4:3 screen: the camera target stops where a 4:3 view reaches the map edge. A wider
	 * screen sees further to the sides from the same target, past the map's edge into nothing; the target is kept that
	 * much further in, so the view stops at the edge a 4:3 view stops at.
	 */
	private float widescreenMarginX() {
		if ((this.cameraBounds == null) || (this.screenAspect <= ((4f / 3f) + 0.01f))) {
			return 0;
		}
		// Half the view's width at the target: the viewport may be taller than the strip the view is framed for, and
		// projectionHeightScale (viewport height over strip height) brings its aspect back to the strip's.
		final float viewHalfWidth = this.distance * (float) StrictMath.tan(this.fov / 2) * this.camera.getAspect()
				* this.projectionHeightScale;
		final float extraFraction = 1 - ((4f / 3f) / this.screenAspect);
		final float margin = viewHalfWidth * extraFraction * WIDESCREEN_MARGIN_HEADROOM;
		// Never past the middle of the bounds.
		return Math.max(0, Math.min(margin, this.cameraBounds.width / 2));
	}

	public void setQuickPosition(final float x, final float y) {
		if (this.quickPosition == null) {
			this.quickPosition = new Vector2();
		}
		this.quickPosition.set(x, y);
	}

	/**
	 * Measured on 1.29: Space jumps to the place, it does not pan there.
	 *
	 * @return false when nothing has set a quick position yet
	 */
	public boolean jumpToQuickPosition() {
		if (this.quickPosition == null) {
			return false;
		}
		jumpTo(this.quickPosition.x, this.quickPosition.y);
		return true;
	}
}