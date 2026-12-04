package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;

/**
 * Tests tavern and shop patron resolution for Circle of Power / building patrons vs non-building shops.
 */
public class CAbilityNeutralBuildingPatronTest {
	private static final int INTERACTION_NON_BUILDING = 2;
	private static final int INTERACTION_ANY = 4;

	private static CSimulation simulation(final CWorldCollision collision) {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "worldCollision", collision);
		return game;
	}

	private static CUnit unit(final CWorldCollision collision, final int playerIndex, final float x, final float y,
			final boolean building, final boolean hero, final boolean hasInventory) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final CUnitType unitType = TestObjects.allocate(CUnitType.class);
		TestObjects.set(unitType, "collisionSize", 32f);
		TestObjects.set(unitType, "hero", hero);
		TestObjects.set(unitType, "movementType", building ? MovementType.DISABLED : MovementType.FOOT);
		TestObjects.set(unit, "unitType", unitType);
		TestObjects.set(unit, "playerIndex", playerIndex);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "structure", building);
		TestObjects.set(unit, "death", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitDeathState")));
		TestObjects.set(unit, "visibility", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitVisibilityState")));
		TestObjects.set(unit, "placement", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitPlacementState")));
		final List<CAbility> abilities = new ArrayList<>();
		if (hasInventory) {
			abilities.add(TestObjects.allocate(CAbilityInventory.class));
		}
		TestObjects.set(unit, "abilities", abilities);
		collision.addUnit(unit);
		return unit;
	}

	private static Class<?> classNamed(final String name) {
		try {
			return Class.forName(name);
		}
		catch (final ClassNotFoundException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static void addNeutralBuilding(final CUnit shop, final float radius, final int interactionType) {
		final CAbilityNeutralBuilding neutral = new CAbilityNeutralBuilding(1, War3ID.fromString("Aneu"),
				War3ID.fromString("Aneu"), radius, interactionType, true, false, false);
		@SuppressWarnings("unchecked")
		final List<CAbility> abilities = (List<CAbility>) TestObjects.get(shop, "abilities");
		abilities.add(neutral);
	}

	@Test
	public void tavernWithAnyInteractionAcceptsNearbyCircleOfPowerForHeroSelection() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(-2048, -2048, 4096, 4096), 64f);
		final CSimulation game = simulation(collision);
		final CUnit tavern = unit(collision, 15, 0f, 0f, true, false, false);
		addNeutralBuilding(tavern, 450f, INTERACTION_ANY);
		final CUnit circleOfPower = unit(collision, 0, 200f, 0f, true, false, false);

		assertSame(circleOfPower, CAbilityNeutralBuilding.patronAt(game, tavern, 0, false));
		assertNull(CAbilityNeutralBuilding.patronAt(game, tavern, 0, true));
		assertNull(CAbilityNeutralBuilding.patronAt(game, tavern, 1, false));
	}

	@Test
	public void tavernPrefersHeroOverBuildingAndNonBuildingShopRejectsBuildings() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(-2048, -2048, 4096, 4096), 64f);
		final CSimulation game = simulation(collision);
		final CUnit tavern = unit(collision, 15, 0f, 0f, true, false, false);
		addNeutralBuilding(tavern, 450f, INTERACTION_ANY);
		unit(collision, 0, 150f, 0f, true, false, false);
		final CUnit hero = unit(collision, 0, 250f, 0f, false, true, true);
		assertSame(hero, CAbilityNeutralBuilding.patronAt(game, tavern, 0, false));

		final CUnit mercCamp = unit(collision, 15, 800f, 0f, true, false, false);
		addNeutralBuilding(mercCamp, 450f, INTERACTION_NON_BUILDING);
		unit(collision, 0, 900f, 0f, true, false, false);
		assertNull(CAbilityNeutralBuilding.patronAt(game, mercCamp, 0, false));
		final CUnit footman = unit(collision, 0, 950f, 0f, false, false, false);
		assertSame(footman, CAbilityNeutralBuilding.patronAt(game, mercCamp, 0, false));
		assertEquals(450f, CAbilityNeutralBuilding.shopReach(mercCamp));
	}
}
