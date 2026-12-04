package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CommandCardHotkeyLabelTest {
	@Test
	void lettersShowInCapitals() {
		assertEquals("M", CommandCardIcon.hotkeyLabel('m'));
		assertEquals("M", CommandCardIcon.hotkeyLabel('M'));
	}

	@Test
	void cancelShowsEsc() {
		assertEquals("Esc", CommandCardIcon.hotkeyLabel((char) 0x7E));
	}

	@Test
	void noKeyShowsNothing() {
		assertNull(CommandCardIcon.hotkeyLabel('\0'));
		assertNull(CommandCardIcon.hotkeyLabel(' '));
	}
}
