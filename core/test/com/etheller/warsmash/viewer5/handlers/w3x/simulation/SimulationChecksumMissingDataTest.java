package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffStun;

/** A unit with no type, no order or an ability without an id is hashed and its cooldown asked like any other. */
class SimulationChecksumMissingDataTest {
	private static CUnit bareUnit(final List<CAbility> abilities) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "abilities", abilities);
		for (final java.lang.reflect.Field field : CUnit.class.getDeclaredFields()) {
			final Class<?> type = field.getType();
			if (!field.getName().equals("abilities") && (type.getPackage() == CUnit.class.getPackage())
					&& !type.isInterface() && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())
					&& !type.isEnum()) {
				try {
					final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
					constructor.setAccessible(true);
					TestObjects.set(unit, field.getName(), constructor.newInstance());
				}
				catch (final ReflectiveOperationException noPlainState) {
					// not a state holder the unit starts with
				}
			}
		}
		TestObjects.set(unit, "rawcodeToCooldownExpireTime", new com.badlogic.gdx.utils.IntIntMap());
		TestObjects.set(unit, "rawcodeToCooldownStartTime", new com.badlogic.gdx.utils.IntIntMap());
		return unit;
	}

	@Test
	void aCooldownOfAnAbilityWithoutAnIdIsNone() {
		final CUnit unit = bareUnit(new ArrayList<>());
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		assertEquals(0, unit.getCooldownRemainingTicks(game, (War3ID) null));
		assertEquals(0, unit.getCooldownLengthDisplayTicks(game, (War3ID) null));
		assertDoesNotThrow(() -> unit.beginCooldown(game, null, 5f));
	}

	@Test
	void aUnitWithoutTypeOrderAndAbilityIdsIsHashed() {
		final List<CAbility> abilities = new ArrayList<>();
		final CBuff buff = TestObjects.allocate(ABBuffStun.class);
		TestObjects.set(buff, "expiry", new com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry());
		abilities.add((CAbility) buff);
		final CUnit unit = bareUnit(abilities);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameTurnTick", 10);
		assertDoesNotThrow(() -> new SimulationChecksum().unitRow(game, unit));
	}
}
