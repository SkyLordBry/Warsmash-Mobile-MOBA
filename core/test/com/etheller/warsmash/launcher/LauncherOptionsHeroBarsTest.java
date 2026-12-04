package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherOptionsHeroBarsTest {
	@TempDir
	File temp;

	private static LauncherOptions.Row heroBars() {
		for (final LauncherOptions.Row row : LauncherOptions.GAMEPLAY) {
			if ("newHeroBars".equals(row.key)) {
				return row;
			}
		}
		throw new AssertionError("no hero bars row");
	}

	@Test
	void newHeroBarsAreOnUntilTurnedOff() {
		final EngineSettings engine = new EngineSettings(new File(this.temp, "Save"), "p",
				new File(this.temp, "warsmash.ini"));
		assertEquals(1, heroBars().value(engine));
		heroBars().set(engine, 0);
		assertEquals(0, heroBars().value(engine));
		assertEquals(false, engine.flag("newHeroBars", true));
	}
}
