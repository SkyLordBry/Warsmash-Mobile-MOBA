package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class SlkFileTest {
	@Test
	void emptyCellHoldsNothing() {
		final SlkFile file = new SlkFile("ID;P\nC;X1;Y1;K\"a\"\nC;X2;K\nC;X3;K2.5\n");
		assertEquals("a", file.rows.get(0).get(0));
		assertNull(file.rows.get(0).get(1));
		assertEquals(2.5f, file.rows.get(0).get(2));
	}
}
