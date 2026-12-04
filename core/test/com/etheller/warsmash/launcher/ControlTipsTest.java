package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchStyle;

class ControlTipsTest {
	@Test
	void theTouchTipNamesTheGestureThatGivesOrdersNow() {
		final String held = ControlTips.tip(ControlScheme.TOUCH, TouchStyle.TAP_HOLD, name -> "[" + name + "]");
		final String doubled = ControlTips.tip(ControlScheme.TOUCH, TouchStyle.DOUBLE_TAP, name -> "[" + name + "]");
		assertTrue(held.contains("[options_style_hold] – [options_tip_order_line]"), held);
		assertTrue(doubled.contains("[options_style_double] – [options_tip_order_line]"), doubled);
		assertEquals("[options_touch_note]", held.split("\n")[0]);
		assertEquals(9, held.split("\n").length);
	}

	@Test
	void theMouseTipTellsTheClicksAndTheKeyboard() {
		final String tip = ControlTips.tip(ControlScheme.MOUSE_KEYBOARD, TouchStyle.DOUBLE_TAP, name -> name);
		assertEquals("options_mouse_note\noptions_tip_left_click – options_tip_tap_line\n"
				+ "options_touch_style – options_tip_order_line\noptions_tip_keyboard – options_tip_keyboard_line", tip);
	}
}
