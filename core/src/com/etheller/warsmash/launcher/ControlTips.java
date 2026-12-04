package com.etheller.warsmash.launcher;

import java.util.function.Function;

import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchStyle;

/** The tip of a control scheme choice in the options: what each hand movement does with it, one line each. */
public final class ControlTips {
	private static final String[][] MOUSE = { { "options_tip_left_click", "options_tip_tap_line" },
		{ "options_touch_style", "options_tip_order_line" }, { "options_tip_keyboard", "options_tip_keyboard_line" } };
	private static final String[][] TOUCH = { { "options_tip_tap", "options_tip_tap_line" },
		{ "options_tip_drag", "options_tip_drag_line" }, { null, "options_tip_order_line" },
		{ "options_tip_shift", "options_tip_shift_line" }, { "options_tip_two", "options_tip_two_line" },
		{ "options_tip_pinch", "options_tip_pinch_line" }, { "options_tip_minimap", "options_tip_minimap_line" },
		{ "options_tip_skip", "options_tip_skip_line" } };

	private ControlTips() {
	}

	/**
	 * @param style   how touches give orders now: the order line of the touch scheme names that gesture
	 * @param strings the launcher text of a string name
	 */
	public static String tip(final ControlScheme scheme, final TouchStyle style, final Function<String, String> strings) {
		final boolean mouse = scheme == ControlScheme.MOUSE_KEYBOARD;
		final StringBuilder tip = new StringBuilder(strings.apply(mouse ? "options_mouse_note" : "options_touch_note"));
		for (final String[] line : mouse ? MOUSE : TOUCH) {
			final String gesture = line[0] != null ? line[0]
					: style == TouchStyle.DOUBLE_TAP ? "options_style_double" : "options_style_hold";
			tip.append('\n').append(strings.apply(gesture)).append(" – ").append(strings.apply(line[1]));
		}
		return tip.toString();
	}
}
