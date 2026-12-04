package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class SavedClassNamesTest {
	@Test
	void engineAndCollectionClassesAreAllowed() {
		assertTrue(SavedClassNames.allowed("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit"));
		assertTrue(SavedClassNames.allowed("java.util.ArrayList"));
		assertTrue(SavedClassNames.allowed("java.lang.Integer"));
		assertTrue(SavedClassNames.allowed("[I"));
		assertTrue(SavedClassNames.allowed("[[Lcom.etheller.warsmash.util.War3ID;"));
	}

	@Test
	void libraryTypesTheGameGraphHoldsAreAllowed() {
		assertTrue(SavedClassNames.allowed("java.lang.StringBuilder"));
		assertTrue(SavedClassNames.allowed("java.lang.Runnable"));
		assertTrue(SavedClassNames.allowed("java.nio.ByteBuffer"));
		assertTrue(SavedClassNames.allowed("com.google.gson.internal.LinkedTreeMap"));
		assertFalse(SavedClassNames.allowed("com.google.gson.Gson"));
	}

	@Test
	void otherClassesOnTheClassPathAreNot() {
		assertFalse(SavedClassNames.allowed("java.lang.Runtime"));
		assertFalse(SavedClassNames.allowed("java.lang.ProcessBuilder"));
		assertFalse(SavedClassNames.allowed("sun.misc.Unsafe"));
		assertFalse(SavedClassNames.allowed("org.junit.jupiter.api.Test"));
		assertFalse(SavedClassNames.allowed("[Ljava.lang.Runtime;"));
		assertFalse(SavedClassNames.allowed("["));
		assertFalse(SavedClassNames.allowed("[Q"));
	}

	@Test
	void anObjectStreamResolvesOnlyAllowedClasses() throws Exception {
		final ByteArrayOutputStream allowed = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(allowed)) {
			final EnumMap<TimeUnit, Integer> map = new EnumMap<>(TimeUnit.class);
			map.put(TimeUnit.SECONDS, 3);
			final ArrayList<Object> list = new ArrayList<>();
			list.add(map);
			// The game graph holds text still being built, which goes through Java's own form.
			list.add(new StringBuilder("chunk"));
			out.writeObject(list);
		}
		try (SavedClassNames.Stream in = new SavedClassNames.Stream(new ByteArrayInputStream(allowed.toByteArray()))) {
			assertTrue(in.readObject() instanceof ArrayList);
		}

		final ByteArrayOutputStream forbidden = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(forbidden)) {
			out.writeObject(new java.io.File("x"));
		}
		assertThrows(IOException.class, () -> {
			try (SavedClassNames.Stream in = new SavedClassNames.Stream(
					new ByteArrayInputStream(forbidden.toByteArray()))) {
				in.readObject();
			}
		});
	}
}
