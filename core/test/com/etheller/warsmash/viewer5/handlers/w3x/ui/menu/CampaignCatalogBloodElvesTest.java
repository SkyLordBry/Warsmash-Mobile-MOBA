package com.etheller.warsmash.viewer5.handlers.w3x.ui.menu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CampaignCatalogBloodElvesTest {
	@Test
	void aCampaignTellingOfTheBloodElvesIsKnownByItsText() {
		for (final String text : new String[] { "Rise of the Blood Elves v3.0", "A BLOOD ELF prince returns",
			"blood-elven rangers", "The sin'dorei of old", "The Sin\u2019dorei", "Return to Quel'Thalas",
			"the fall of Silvermoon", "Chapter 1\nThe bloodelves march" }) {
			assertTrue(CampaignCatalog.tellsOfBloodElves(text), text);
		}
	}

	@Test
	void anotherCampaignIsNot() {
		for (final String text : new String[] { "Curse of the Forsaken Classic v4.0.1", "Probe Campaign",
			"The elves of the night", "Bloodlust and elven arrows", null, "" }) {
			assertFalse(CampaignCatalog.tellsOfBloodElves(text), String.valueOf(text));
		}
	}
}
