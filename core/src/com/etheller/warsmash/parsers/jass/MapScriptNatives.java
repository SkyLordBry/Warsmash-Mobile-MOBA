package com.etheller.warsmash.parsers.jass;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassNativeDefinitionBlock;

/**
 * Which natives a map's script may declare itself. The original game refuses the whole script when it declares a
 * native twice (one common.j already has) or one the game does not know; the natives common.ai declares are known to
 * every script, so a map may declare those.
 */
final class MapScriptNatives {
	private static final Pattern NATIVE_DECLARATION = Pattern.compile("(?m)^\\s*(?:constant\\s+)?native\\s+(\\w+)");

	private MapScriptNatives() {
	}

	/** The natives a script text (common.ai) declares. */
	static Set<String> declaredIn(final String scriptText) {
		final Set<String> names = new HashSet<>();
		final Matcher matcher = NATIVE_DECLARATION.matcher(scriptText);
		while (matcher.find()) {
			names.add(matcher.group(1));
		}
		return names;
	}

	/**
	 * @param engineBlocks what common.j and blizzard.j defined before the map script
	 * @param mapBlocks what the map script defines
	 * @param sharedWithAI the natives common.ai declares
	 * @return why the map script is refused, or null
	 */
	static String refusal(final List<JassDefinitionBlock> engineBlocks, final List<JassDefinitionBlock> mapBlocks,
			final Set<String> sharedWithAI) {
		final Set<String> known = new HashSet<>();
		for (final JassDefinitionBlock block : engineBlocks) {
			if (block instanceof JassNativeDefinitionBlock) {
				known.add(((JassNativeDefinitionBlock) block).getName());
			}
		}
		for (final JassDefinitionBlock block : mapBlocks) {
			if (!(block instanceof JassNativeDefinitionBlock)) {
				continue;
			}
			final String name = ((JassNativeDefinitionBlock) block).getName();
			if (known.contains(name)) {
				return "Native " + name + " is declared twice";
			}
			if (!sharedWithAI.contains(name)) {
				return "Native " + name + " does not exist";
			}
		}
		return null;
	}
}
