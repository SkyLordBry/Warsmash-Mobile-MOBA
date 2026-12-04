package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;

public class ABActionDamageAreaTest {
	@Test
	public void nullDamageValueIsIgnoredWithoutNpe() {
		final CSimulation sim = TestObjects.allocate(CSimulation.class);
		final ABFloatCallback nullDamage = new ABFloatCallback() {
			@Override
			public Float callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return null;
			}
		};
		final ABLocationCallback point = new ABLocationCallback() {
			@Override
			public AbilityPointTarget callback(final CSimulation game, final CUnit caster,
					final Map<String, Object> localStore, final int castId) {
				return new AbilityPointTarget(0f, 0f);
			}
		};
		final ABActionDamageArea action = new ABActionDamageArea(nullDamage, point);
		action.runAction(sim, null, new HashMap<String, Object>(), 1);
	}
}
