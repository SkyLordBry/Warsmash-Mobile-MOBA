package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;

class CGameStartTimeTest {
	@Test
	void theStartIsTheWallClockAndTheZoneOffsetOfThatMoment() {
		// 2026-07-01 12:00:00.999 UTC: summer time in Vilnius, three hours ahead
		final CGameStartTime summer = CGameStartTime.at(1782907200999L, TimeZone.getTimeZone("Europe/Vilnius"));
		assertEquals(1782907200L, summer.getSeconds());
		assertEquals(3 * 3600, summer.getZoneOffsetSeconds());
		final CGameStartTime winter = CGameStartTime.at(1796130309000L, TimeZone.getTimeZone("Europe/Vilnius"));
		assertEquals(2 * 3600, winter.getZoneOffsetSeconds());
		assertEquals(-1L, CGameStartTime.at(-1L, TimeZone.getTimeZone("UTC")).getSeconds());
		assertEquals(1782907200L + 3725, summer.secondsAfter(3725.9));
	}

	@Test
	void propertiesFixTheStartForRunsThatRepeat() {
		final String start = System.getProperty(CGameStartTime.START_PROPERTY);
		final String zone = System.getProperty(CGameStartTime.ZONE_PROPERTY);
		try {
			System.setProperty(CGameStartTime.START_PROPERTY, "2026-12-01T13:05:09Z");
			System.setProperty(CGameStartTime.ZONE_PROPERTY, "-18000");
			assertEquals(new CGameStartTime(1796130309L, -18000), CGameStartTime.chosen());
			System.setProperty(CGameStartTime.START_PROPERTY, "1700000000");
			assertEquals(1700000000L, CGameStartTime.chosen().getSeconds());
			System.setProperty(CGameStartTime.START_PROPERTY, "yesterday");
			assertThrows(IllegalArgumentException.class, CGameStartTime::chosen);
		}
		finally {
			restore(CGameStartTime.START_PROPERTY, start);
			restore(CGameStartTime.ZONE_PROPERTY, zone);
		}
	}

	private static void restore(final String key, final String value) {
		if (value == null) {
			System.clearProperty(key);
		}
		else {
			System.setProperty(key, value);
		}
	}

	private static final class InPlaceRules implements SavedObjectGraph.Rules {
		private final CSimulation simulation;

		InPlaceRules(final CSimulation simulation) {
			this.simulation = simulation;
		}

		@Override
		public String externalName(final Object object) {
			return object instanceof CSimulation ? "simulation" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return object instanceof CSimulation;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.simulation;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static final class Root {
		CSimulation simulation;
	}

	@Test
	void aLoadedGameGoesOnFromTheSavedStart() throws IOException {
		final CSimulation saved = TestObjects.allocate(CSimulation.class);
		saved.setStartTime(new CGameStartTime(1796130309L, 7200));
		final Root root = new Root();
		root.simulation = saved;
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new InPlaceRules(null), bodies);
			writer.writeRoot(root);
		}
		final byte[] table = writer.finishTable();

		// the game the save is loaded into started now, somewhere else
		final CSimulation loading = TestObjects.allocate(CSimulation.class);
		loading.setStartTime(new CGameStartTime(1800000000L, -18000));
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final Root loaded = (Root) new SavedObjectGraph.Reader(new InPlaceRules(loading), table, bodies)
					.readRoot();
			assertSame(loading, loaded.simulation);
		}
		assertEquals(new CGameStartTime(1796130309L, 7200), loading.getStartTime());
	}
}
