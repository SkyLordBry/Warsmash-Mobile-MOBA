package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Measured in the original game (1.29): a buff field holding 'Bslo11' acts as 'Bslo'.
 */
class War3IDFieldValueTest {
	@Test
	void longerValueKeepsItsFirstFourCharacters() {
		assertEquals(War3ID.fromString("Bslo"), War3ID.fromFieldValue("Bslo11"));
		assertEquals(War3ID.fromString("Bslo"), War3ID.fromFieldValue("Bslo"));
	}
}
