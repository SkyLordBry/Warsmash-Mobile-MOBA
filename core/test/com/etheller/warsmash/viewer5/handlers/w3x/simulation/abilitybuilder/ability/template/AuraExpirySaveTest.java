package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;

/**
 * The units around a carrier taken out of the game keep its aura's buff until the aura's second check; a game saved
 * inside that wait ends the buffs on the same tick after loading as the game that went on.
 */
class AuraExpirySaveTest {
	private static final War3ID ID = War3ID.fromString("AOac");

	static final class RecordingAura extends AbstractCAbilityAbilityBuilderAuraTemplate {
		final List<CUnit> held = new ArrayList<>();

		RecordingAura() {
			super(1, ID, ID, Collections.<CAbilityTypeAbilityBuilderLevelData>emptyList(), new HashMap<>());
		}

		@Override
		public void addUnitToAura(final CSimulation game, final CUnit unit) {
			this.auraGroup.add(unit);
			this.held.add(unit);
		}

		@Override
		public void removeUnitFromAura(final CSimulation game, final CUnit unit) {
			this.auraGroup.remove(unit);
			this.held.remove(unit);
		}
	}

	static final class Holder {
		RecordingAura aura;
		List<CEffect> effects;
		List<CUnit> units;
	}

	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return object instanceof CSimulation;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static Holder saveAndLoad(final Holder saved) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(saved);
		}
		final byte[] table = writer.finishTable();
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			return (Holder) new SavedObjectGraph.Reader(new Rules(), table, bodies).readRoot();
		}
	}

	/** One step of the effects, as the simulation runs them; whether none is left. */
	private static boolean step(final CSimulation game, final List<CEffect> effects) {
		effects.removeIf(effect -> effect.update(game));
		return effects.isEmpty();
	}

	@Test
	void expiryWaitSurvivesSaveAndLoad() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final List<CEffect> registered = new ArrayList<>();
		TestObjects.set(game, "newProjectiles", registered);

		final Holder live = new Holder();
		live.aura = new RecordingAura();
		live.units = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			live.units.add(TestObjects.allocate(CUnit.class));
		}
		final CUnit carrier = live.units.get(0);
		live.aura.onAdd(game, carrier);
		for (final CUnit unit : live.units) {
			live.aura.addUnitToAura(game, unit);
		}

		live.aura.onUnitRemovedFromGame(game, carrier);
		assertEquals(1, registered.size(), "no expiry registered");
		assertEquals(live.units.subList(1, 3), live.aura.held, "the carrier keeps its own buff");
		live.effects = new ArrayList<>(registered);

		for (int tick = 0; tick < 5; tick++) {
			assertTrue(!step(game, live.effects), "expired before the save");
		}
		final Holder loaded = saveAndLoad(live);
		assertEquals(1, loaded.effects.size(), "the expiry was not saved");
		assertEquals(2, loaded.aura.held.size());

		int liveEnd = -1;
		int loadedEnd = -1;
		for (int tick = 0; (tick < 1000) && ((liveEnd < 0) || (loadedEnd < 0)); tick++) {
			if ((liveEnd < 0) && step(game, live.effects)) {
				liveEnd = tick;
			}
			if ((loadedEnd < 0) && step(game, loaded.effects)) {
				loadedEnd = tick;
			}
		}
		assertTrue(liveEnd > 0, "the buffs never ended");
		assertEquals(liveEnd, loadedEnd);
		assertTrue(live.aura.held.isEmpty());
		assertTrue(loaded.aura.held.isEmpty());
	}
}
