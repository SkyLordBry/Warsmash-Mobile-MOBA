package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

public class ABActionPeriodicExecuteTest {
	private static ABFloatCallback constantFloat(final float value) {
		return new ABFloatCallback() {
			@Override
			public Float callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return value;
			}
		};
	}

	private static ABBooleanCallback constantBoolean(final boolean value) {
		return new ABBooleanCallback() {
			@Override
			public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return value;
			}
		};
	}

	@Test
	public void zeroDelayRunsAtMostOncePerTick() {
		final CSimulation sim = TestObjects.allocate(CSimulation.class);
		TestObjects.set(sim, "gameTurnTick", 10);

		final AtomicInteger calls = new AtomicInteger();
		final ABAction action = new ABAction() {
			@Override
			public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				calls.incrementAndGet();
			}
		};
		final ABActionPeriodicExecute periodic = new ABActionPeriodicExecute(Collections.singletonList(action),
				constantFloat(0f), null);
		final Map<String, Object> store = new HashMap<>();

		periodic.runAction(sim, null, store, 1);
		assertEquals(1, calls.get());

		periodic.runAction(sim, null, store, 1);
		assertEquals(1, calls.get());
	}

	@Test
	public void finishingChannelStopsSubTickRepeatBurst() {
		final CSimulation sim = TestObjects.allocate(CSimulation.class);
		TestObjects.set(sim, "gameTurnTick", 10);

		final AtomicInteger calls = new AtomicInteger();
		final ABAction finishChannel = new ABAction() {
			@Override
			public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				calls.incrementAndGet();
				localStore.put(ABLocalStoreKeys.CHANNELING, false);
			}
		};
		final ABActionPeriodicExecute periodic = new ABActionPeriodicExecute(Collections.singletonList(finishChannel),
				constantFloat(0.01f), constantBoolean(true));
		final Map<String, Object> store = new HashMap<>();
		store.put(ABLocalStoreKeys.CHANNELING, true);

		periodic.runAction(sim, null, store, 1);
		assertEquals(1, calls.get());
	}
}
