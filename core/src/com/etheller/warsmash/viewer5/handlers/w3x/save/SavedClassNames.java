package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Saves, replays and shared saves are read from files other people make: the class names in them name only the
 * engine's own classes and the few library types the game graph holds, never any other class on the class path.
 */
final class SavedClassNames {
	private static final String[] PACKAGES = { "com.etheller.", "com.badlogic.gdx.", "net.warsmash.", "java.util.",
			"java.math.", "java.time." };
	private static final Set<String> LANG = new HashSet<>(Arrays.asList("java.lang.Object", "java.lang.String", "java.lang.Boolean",
			"java.lang.Byte", "java.lang.Short", "java.lang.Integer", "java.lang.Long", "java.lang.Float",
			"java.lang.Double", "java.lang.Character", "java.lang.Number", "java.lang.Enum", "java.lang.Class",
			"java.lang.CharSequence", "java.lang.Comparable", "java.lang.Iterable", "java.lang.Runnable",
			"java.lang.StringBuilder", "java.lang.StringBuffer", "java.nio.ByteBuffer",
			// the maps the ability builder's data is read into
			"com.google.gson.internal.LinkedTreeMap"));

	private SavedClassNames() {
	}

	static boolean allowed(final String className) {
		int start = 0;
		while ((start < className.length()) && (className.charAt(start) == '[')) {
			start++;
		}
		if (start > 0) {
			if ((start == className.length()) || (start > 255)) {
				return false;
			}
			if (className.charAt(start) != 'L') {
				return (className.length() == (start + 1)) && ("ZBCSIJFD".indexOf(className.charAt(start)) >= 0);
			}
			if (!className.endsWith(";")) {
				return false;
			}
			return allowed(className.substring(start + 1, className.length() - 1));
		}
		if (LANG.contains(className)) {
			return true;
		}
		for (final String prefix : PACKAGES) {
			if (className.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	static void require(final String className) throws IOException {
		if (!allowed(className)) {
			throw new IOException("The class " + className + " is not one a save may name");
		}
	}

	/** An object stream that resolves only the allowed classes. */
	static final class Stream extends ObjectInputStream {
		Stream(final InputStream in) throws IOException {
			super(in);
		}

		@Override
		protected Class<?> resolveClass(final ObjectStreamClass desc) throws IOException, ClassNotFoundException {
			require(desc.getName());
			return super.resolveClass(desc);
		}
	}
}
