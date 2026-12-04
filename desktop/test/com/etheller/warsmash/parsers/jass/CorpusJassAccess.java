package com.etheller.warsmash.parsers.jass;

import java.util.List;
import java.util.Set;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;

/** Gives the corpus tool the checks of a map script that the loader of a game keeps to its own package. */
public final class CorpusJassAccess {
	private CorpusJassAccess() {
	}

	public static Set<String> declaredIn(final String scriptText) {
		return MapScriptNatives.declaredIn(scriptText);
	}

	public static String refusal(final List<JassDefinitionBlock> engineBlocks,
			final List<JassDefinitionBlock> mapBlocks, final Set<String> sharedWithAI) {
		return MapScriptNatives.refusal(engineBlocks, mapBlocks, sharedWithAI);
	}
}
