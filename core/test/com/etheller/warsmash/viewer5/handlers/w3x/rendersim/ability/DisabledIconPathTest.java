package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DisabledIconPathTest {
	private static final String PREFIX = "ReplaceableTextures\\CommandButtonsDisabled\\";

	@Test
	void anIconGetsTheDisabledArtOfTheSameName() {
		assertEquals(PREFIX + "DISBTNFootman.blp",
				AbilityDataUI.disable("ReplaceableTextures\\CommandButtons\\BTNFootman.blp", PREFIX));
	}

	@Test
	void anAbilityWithoutArtHasNoDisabledArt() {
		assertEquals("", AbilityDataUI.disable("", PREFIX));
	}
}
