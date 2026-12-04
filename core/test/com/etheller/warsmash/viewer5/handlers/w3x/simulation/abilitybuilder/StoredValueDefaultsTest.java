package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.internalCallbacks.ABCallbackGetTotalDamageDealt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABCallbackGetProjectileUnitTargets;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.ability.ABConditionWasCastingInterrupted;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/**
 * A value an ability has not stored yet reads as 0 or false, as the JASS getters of the local store do; an action
 * that adds to it must not fail on the unboxing of a missing value.
 */
class StoredValueDefaultsTest {
	@Test
	void missingValuesReadAsZeroAndFalse() {
		final Map<String, Object> store = new HashMap<>();
		assertEquals(0f, new ABCallbackGetTotalDamageDealt().callback(null, null, store, 3));
		assertEquals(0, new ABCallbackGetProjectileUnitTargets().callback(null, null, store, 3));
		assertFalse(new ABConditionWasCastingInterrupted().callback(null, null, store, 3));
	}

	@Test
	void storedValuesOfAnotherNumberTypeAreConverted() {
		final Map<String, Object> store = new HashMap<>();
		store.put(ABLocalStoreKeys.TOTALDAMAGEDEALT + 3, 12);
		store.put(ABLocalStoreKeys.PROJECTILEUNITTARGETS + 3, 7f);
		store.put(ABLocalStoreKeys.INTERRUPTED, Boolean.TRUE);
		assertEquals(12f, new ABCallbackGetTotalDamageDealt().callback(null, null, store, 3));
		assertEquals(7, new ABCallbackGetProjectileUnitTargets().callback(null, null, store, 3));
		assertTrue(new ABConditionWasCastingInterrupted().callback(null, null, store, 3));
	}
}
