package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlayerSlotLayoutTest {
	private static final int SLOTS = 28;

	@Test
	void mapsOfEditorsBefore129AreNumberedFor12Players() {
		assertTrue(PlayerSlotLayout.isLegacy(25, 6059));
		assertTrue(PlayerSlotLayout.isLegacy(25, 6052));
		assertTrue(PlayerSlotLayout.isLegacy(18, 6034));
		assertFalse(PlayerSlotLayout.isLegacy(25, 6060));
		assertFalse(PlayerSlotLayout.isLegacy(25, 6061));
		assertFalse(PlayerSlotLayout.isLegacy(18, 6060));
		assertTrue(PlayerSlotLayout.isLegacy(26, 6061));
		assertFalse(PlayerSlotLayout.isLegacy(28, 6072));
		assertFalse(PlayerSlotLayout.isLegacy(31, 6114));
	}

	@Test
	void oldNeutralNumbersAreTheGameNeutralSlots() {
		for (int number = 12; number < 16; number++) {
			assertEquals(number + 12, PlayerSlotLayout.toSlot(true, SLOTS, number));
			assertEquals(number, PlayerSlotLayout.toNumber(true, SLOTS, number + 12));
		}
		assertEquals(11, PlayerSlotLayout.toSlot(true, SLOTS, 11));
		assertEquals(16, PlayerSlotLayout.toSlot(true, SLOTS, 16));
		assertEquals(24, PlayerSlotLayout.toSlot(true, SLOTS, 24));
		assertEquals(16, PlayerSlotLayout.toNumber(true, SLOTS, 16));
		assertEquals(12, PlayerSlotLayout.scriptPlayers(true, SLOTS));
		assertEquals(16, PlayerSlotLayout.scriptSlots(true, SLOTS));
	}

	@Test
	void newMapsKeepTheGameNumbers() {
		for (int number = 0; number < SLOTS; number++) {
			assertEquals(number, PlayerSlotLayout.toSlot(false, SLOTS, number));
			assertEquals(number, PlayerSlotLayout.toNumber(false, SLOTS, number));
		}
		assertEquals(24, PlayerSlotLayout.scriptPlayers(false, SLOTS));
		assertEquals(28, PlayerSlotLayout.scriptSlots(false, SLOTS));
	}
}
