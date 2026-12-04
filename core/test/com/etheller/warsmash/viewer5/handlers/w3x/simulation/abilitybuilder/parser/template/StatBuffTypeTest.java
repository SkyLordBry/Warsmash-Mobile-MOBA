package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

class StatBuffTypeTest {
	@Test
	void attackBonusNamingNoAttackerKindGivesNothing() {
		assertNull(StatBuffType.ATK.toAtkNonStackingStatBuffType(false, false, false));
		assertNull(StatBuffType.ATK.toAtkNonStackingStatBuffType(true, false, false));
	}

	@Test
	void attackBonusKindsMapToTheirStackingTypes() {
		assertEquals(NonStackingStatBuffType.ALLATK, StatBuffType.ATK.toAtkNonStackingStatBuffType(false, true, true));
		assertEquals(NonStackingStatBuffType.MELEEATKPCT,
				StatBuffType.ATK.toAtkNonStackingStatBuffType(true, true, false));
		assertEquals(NonStackingStatBuffType.RNGDATK, StatBuffType.ATK.toAtkNonStackingStatBuffType(false, false, true));
	}
}
