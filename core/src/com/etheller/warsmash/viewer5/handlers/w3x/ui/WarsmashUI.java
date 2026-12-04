package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.List;

import com.badlogic.gdx.audio.Music;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

public interface WarsmashUI extends CommandErrorListener, WarsmashBaseUI {

	CScriptDialog createScriptDialog(GlobalScope globalScope);

	void clearDialog(CScriptDialog dialog);

	void destroyDialog(CScriptDialog dialog);

	/** DialogDisplay: shows or hides the dialog; one shown now is the dialog shown last. */
	void displayScriptDialog(CScriptDialog dialog, boolean flag);

	CScriptDialogButton createScriptDialogButton(CScriptDialog dialog, String buttonText, char hotkeyInt);

	void quitMission();

	void endGame(boolean showScoreScreen);

	GameCameraManager getCameraManager();

	Music playMusic(String musicField, boolean random, int index);

	Music setMapMusic(String musicField, boolean random, int index);

	void playMapMusic();

	Music playMusicEx(String musicField, boolean random, int index, int fromMSecs, int fadeInMSecs);

	void stopMusic(boolean fadeOut);

	void resumeMusic();

	void setMusicVolume(int volume);

	void setMusicPlayPosition(int millisecs);

	Scene getUiScene();

	CTimerDialog createTimerDialog(CTimer timer);

	void scriptSelectUnit(CUnit unit, boolean select);

	void scriptClearSelection();

	boolean isOverClickableUi(int screenX, int screenY);

	boolean isOverSlider(int screenX, int screenY);

	boolean isOverInventorySlot(int screenX, int screenY);

	boolean isOverAutocastButton(int screenX, int screenY);

	boolean hasActiveCommand();

	boolean isPlacingBuilding();

	void screenToWorld(int screenX, int screenY, float[] out);

	void worldToScreen(float[] world, float[] out);

	void cancelPointerDrag();

	void endTouchHover();

	boolean skipCinematic();

	/** What lies under the screen point, for orders given by double tap. */
	PointKind pointKindAt(int screenX, int screenY);

	boolean hasOrderableSelection();

	int touchOverlaySlotAt(int screenX, int screenY);

	/** See {@link com.etheller.warsmash.input.touch.TouchTarget#mobileControlPointer}. */
	default boolean mobileControlPointer(final int pointerId, final int action, final float x, final float y) {
		return false;
	}

	void selectControlGroupSlot(int slot);

	void assignControlGroupSlot(int slot, boolean add);

	void removedUnit(CUnit whichUnit);

	void removedItem(CItem whichItem);

	void displayTimedText(float x, float y, float duration, String message);

	void clearTextMessages();

	void showInterface(boolean show, float fadeDuration);

	void setCinematicScene(int portraitUnitId, CPlayerColor color, String speakerTitle, String text,
			float sceneDuration, float voiceoverDuration);

	void enableUserControl(boolean value);

	void enableUserUI(boolean enable);

	CineFilter getCineFilter();

	void endCinematicScene();

	void forceCinematicSubtitles(boolean value);

	void hideCinematicPanels(boolean hide);

	void flashQuestDialogButton();

	void forceQuestDialogUpdate();

	void pingMinimap(float x, float y, float duration);

	void pingMinimap(float x, float y, float duration, int red, int green, int blue, boolean extraEffects);

	void setLeaderboard(CLeaderboard leaderboard);

	void removeTimerDialog(CTimerDialog dialog);

}
