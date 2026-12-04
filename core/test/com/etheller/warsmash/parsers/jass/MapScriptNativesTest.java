package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassNativeDefinitionBlock;

/**
 * A map script may declare the natives common.ai has; a native common.j has, or one nobody has, is refused.
 */
class MapScriptNativesTest {
	private static List<JassDefinitionBlock> natives(final String... names) {
		final List<JassDefinitionBlock> blocks = new ArrayList<>();
		for (final String name : names) {
			blocks.add(new JassNativeDefinitionBlock(1, "x.j", name, Collections.emptyList(), null));
		}
		return blocks;
	}

	@Test
	void aiNativesAreFoundInTheScriptText() {
		final Set<String> names = MapScriptNatives
				.declaredIn("native UnitAlive takes unit id returns boolean\r\nconstant native Foo takes nothing returns nothing\n"
						+ "  // native Commented takes nothing returns nothing\nfunction Bar takes nothing returns nothing\n");
		assertEquals(2, names.size());
		assertTrue(names.contains("UnitAlive"));
		assertTrue(names.contains("Foo"));
	}

	@Test
	void declaringAnAiNativeIsAccepted() {
		final Set<String> ai = MapScriptNatives.declaredIn("native UnitAlive takes unit id returns boolean\n");
		assertNull(MapScriptNatives.refusal(natives("GetUnitName"), natives("UnitAlive"), ai));
	}

	@Test
	void declaringACommonJNativeAgainIsRefused() {
		final Set<String> ai = MapScriptNatives.declaredIn("native UnitAlive takes unit id returns boolean\n");
		assertEquals("Native GetUnitName is declared twice",
				MapScriptNatives.refusal(natives("GetUnitName"), natives("GetUnitName"), ai));
	}

	@Test
	void declaringAnUnknownNativeIsRefused() {
		assertEquals("Native Nope does not exist",
				MapScriptNatives.refusal(natives("GetUnitName"), natives("Nope"), Collections.emptySet()));
	}
}
