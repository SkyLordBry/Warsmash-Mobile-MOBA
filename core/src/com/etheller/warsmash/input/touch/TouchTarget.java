package com.etheller.warsmash.input.touch;

/**
 * What the touch adapter needs to know about a screen beyond plain mouse input, so that gestures which mean different
 * things in different places do the right thing. Screens that do not implement it get plain mouse synthesis.
 */
public interface TouchTarget {
	/** Whether a button or other clickable interface frame is under the point, in screen pixels. */
	boolean isOverClickableUi(int screenX, int screenY);

	boolean isOverInventorySlot(int screenX, int screenY);

	/** @return the inventory slot under the point that can hold an item, or -1 */
	default int inventorySlotAt(final int screenX, final int screenY) {
		return -1;
	}

	/** Whether an item is held on the cursor, picked up from the inventory and waiting for where it goes. */
	default boolean isCarryingItem() {
		return false;
	}

	/** Puts a carried item back where it was, giving no order. */
	default void cancelCarriedItem() {
	}

	/** Whether the point is on the interface rather than the world, also where the interface takes no clicks. */
	default boolean isOverInterface(final int screenX, final int screenY) {
		return isOverClickableUi(screenX, screenY);
	}

	/** Whether a command button with autocast is under the point, in screen pixels. */
	boolean isOverAutocastButton(int screenX, int screenY);

	boolean hasActiveCommand();

	/** Whether the active command shows a building ghost to place. */
	boolean isPlacingBuilding();

	/** Writes the map point under the screen point (x, y, z) to out. */
	void screenToWorld(int screenX, int screenY, float[] out);

	/** Writes the screen point of the map point to out (x, y); it may lie outside the screen. */
	void worldToScreen(float[] world, float[] out);

	/**
	 * @return the touch overlay slot under the point: 0 to 9 for control groups, 10 for Shift, 11 for the plus button, -1 for none
	 */
	int touchOverlaySlotAt(int screenX, int screenY);

	void selectControlGroupSlot(int slot);

	void assignControlGroupSlot(int slot, boolean add);

	/** Abandon a press in progress without performing it, for example a selection box. */
	void cancelPointerDrag();

	/**
	 * The finger has left the screen: a pointer no longer rests over the interface, so hover state and its tooltip
	 * end. A tooltip is shown only while a finger is held on a button.
	 */
	void endTouchHover();

	/**
	 * A one finger long press skips a cinematic on a touch screen, as Escape does on desktop.
	 *
	 * @return true if cinematic mode is on and the skip was sent
	 */
	boolean skipCinematic();

	/** What lies under the point, for orders given by double tap. Screens that cannot tell take no part in them. */
	default PointKind pointKindAt(final int screenX, final int screenY) {
		return PointKind.INTERFACE;
	}

	int POINTER_DOWN = 0;
	int POINTER_MOVE = 1;
	int POINTER_UP = 2;
	int POINTER_CANCEL = 3;

	/**
	 * A finger for the on-screen game controls (the mobile joystick and buttons), at screen pixels with y down.
	 *
	 * @param action {@link #POINTER_DOWN}, {@link #POINTER_MOVE}, {@link #POINTER_UP} or {@link #POINTER_CANCEL}
	 * @return whether the controls took it; a finger they took down is theirs until it lifts
	 */
	default boolean mobileControlPointer(final int pointerId, final int action, final float x, final float y) {
		return false;
	}

	/** Whether the selection holds a unit of the player's that can take an order. */
	default boolean hasOrderableSelection() {
		return false;
	}
}
