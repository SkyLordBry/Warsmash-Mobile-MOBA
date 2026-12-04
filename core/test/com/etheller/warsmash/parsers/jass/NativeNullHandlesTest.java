package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.JassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * A script that hands a native a null handle (a unit that was removed, a player that was never set) gets the default
 * value of the native back; the native must not fail on the dereference and take the whole trigger thread with it.
 * Every registered native is called with every mix of a null handle and plain values.
 */
class NativeNullHandlesTest {
	private static final String[] NATIVE_CLASSES = { "AbilityBehaviorNatives", "AbilityDataNatives", "AbilityNatives",
			"AINatives", "CameraNatives", "DestructableNatives", "EffectNatives", "GroupNatives", "HashtableNatives",
			"HeroNatives", "InterfaceNatives", "ItemNatives", "OrderNatives", "PlayerNatives",
			"ProjectileBuffNatives", "QuestNatives", "RegionNatives", "ScriptNatives", "SoundNatives",
			"TimerNatives", "TriggerNatives", "UnitNatives", "WorldNatives" };

	private static final String[] VIEWER_NATIVE_CLASSES = { "BlzNatives", "CustomMapNatives", "ObjectFieldNatives",
			"ReforgedEffectNatives", "AbilityFieldNatives", "WeaponFieldNatives", "ReforgedMiscNatives",
			"ReforgedDoodadNatives", "ScriptObjectNatives" };

	private static JassValue[] palette(final HandleJassType handle) {
		return new JassValue[] { handle.getNullValue(), IntegerJassValue.of(0), RealJassValue.of(0),
				StringJassValue.of(""), BooleanJassValue.of(false) };
	}

	/** The test simulation has no data, allocators or pathing of its own; those are not handles a script passed. */
	private static boolean isMissingSimulationPart(final String message) {
		return message.startsWith("(inside ") || message.contains("\"this.") || message.contains("simulation.CSimulation.get") || message.contains("w3x.War3MapViewer.get") || message.contains("\"handleIds\"")
				|| message.contains("\"pathingGrid\"") || message.contains("\"war3MapViewer\"");
	}

	private static final int ARGUMENTS = 6;

	/** One argument as the natives read it: a number or string of 0, or the object a handle holds. */
	private static final class ProbeValue implements JassValue {
		private final ProbeArguments owner;
		private final int index;

		ProbeValue(final ProbeArguments owner, final int index) {
			this.owner = owner;
			this.index = index;
		}

		@Override
		public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
			if (visitor instanceof ObjectJassValueVisitor) {
				this.owner.lastObjectIndex = this.index;
				this.owner.visited[this.index] = true;
				return visitor.accept(new HandleJassValue(this.owner.handle, this.owner.objects[this.index]));
			}
			if (visitor instanceof IntegerJassValueVisitor) {
				return visitor.accept(IntegerJassValue.of(0));
			}
			if (visitor instanceof RealJassValueVisitor) {
				return visitor.accept(RealJassValue.of(0));
			}
			if (visitor instanceof StringJassValueVisitor) {
				return visitor.accept(StringJassValue.of(""));
			}
			if (visitor instanceof BooleanJassValueVisitor) {
				return visitor.accept(BooleanJassValue.FALSE);
			}
			return visitor.accept(new HandleJassValue(this.owner.handle, null));
		}
	}

	private static final class ProbeArguments {
		final HandleJassType handle;
		final Object[] objects = new Object[ARGUMENTS];
		final boolean[] visited = new boolean[ARGUMENTS];
		final List<JassValue> values = new ArrayList<>();
		int lastObjectIndex = -1;

		ProbeArguments(final HandleJassType handle) {
			this.handle = handle;
			for (int i = 0; i < ARGUMENTS; i++) {
				this.values.add(new ProbeValue(this, i));
			}
		}
	}

	private static Object instanceOf(final Class<?> type) {
		if ((type == java.util.List.class) || (type == java.util.Collection.class)) {
			return new ArrayList<Object>();
		}
		if (type == java.util.Map.class) {
			return new java.util.HashMap<Object, Object>();
		}
		if (type == java.util.Set.class) {
			return new java.util.HashSet<Object>();
		}
		if (type.isEnum()) {
			final Object[] constants = type.getEnumConstants();
			return constants.length == 0 ? null : constants[0];
		}
		if (type.isInterface() || java.lang.reflect.Modifier.isAbstract(type.getModifiers()) || type.isArray()) {
			return null;
		}
		try {
			return TestObjects.allocate(type);
		}
		catch (final RuntimeException exc) {
			return null;
		}
	}

	private static final java.util.regex.Pattern CAST = java.util.regex.Pattern
			.compile("class ([\\w.$]+) cannot be cast to class ([\\w.$]+)");

	/**
	 * Calls a native with every combination of "the object a handle holds" and null for the handles it reads, and
	 * records the null that the native dereferences. The classes the handles hold are learnt from the cast the native
	 * makes on a plain object. A failure that also happens when every handle is set comes from the empty simulation
	 * of the test and is not reported.
	 */
	private static void checkNative(final String nativeName, final JassFunction function, final HandleJassType handle,
			final GlobalScope globals, final TriggerExecutionScope triggerScope, final Set<String> failures) {
		final ProbeArguments arguments = new ProbeArguments(handle);
		for (int i = 0; i < ARGUMENTS; i++) {
			arguments.objects[i] = new Object();
		}
		boolean[] given = new boolean[ARGUMENTS];
		for (int attempt = 0; attempt < 14; attempt++) {
			try {
				function.call(arguments.values, globals, triggerScope);
				break;
			}
			catch (final ClassCastException exc) {
				final java.util.regex.Matcher matcher = CAST.matcher(String.valueOf(exc.getMessage()));
				if (!matcher.find() || !matcher.group(1).equals("java.lang.Object") || (arguments.lastObjectIndex < 0)) {
					break;
				}
				try {
					final Object instance = instanceOf(Class.forName(matcher.group(2)));
					if (instance == null) {
						arguments.objects[arguments.lastObjectIndex] = null;
					}
					else {
						arguments.objects[arguments.lastObjectIndex] = instance;
						given[arguments.lastObjectIndex] = true;
					}
				}
				catch (final ClassNotFoundException cnf) {
					break;
				}
			}
			catch (final Throwable exc) {
				break;
			}
		}
		final Object[] instances = arguments.objects.clone();
		final String baseline = failureLine(function, arguments, globals, triggerScope);
		final List<Integer> positions = new ArrayList<>();
		for (int i = 0; i < ARGUMENTS; i++) {
			if (arguments.visited[i] && (instances[i] != null)) {
				positions.add(i);
			}
		}
		for (int mask = 1; mask < (1 << positions.size()); mask++) {
			System.arraycopy(instances, 0, arguments.objects, 0, ARGUMENTS);
			for (int bit = 0; bit < positions.size(); bit++) {
				if ((mask & (1 << bit)) != 0) {
					arguments.objects[positions.get(bit)] = null;
				}
			}
			final String line = failureLine(function, arguments, globals, triggerScope);
			if ((line != null) && !line.equals(baseline) && !isMissingSimulationPart(line)) {
				failures.add(nativeName + " @ " + line);
			}
		}
	}

	/** Where a native fails on a dereferenced local with the arguments set, or null when it does not. */
	private static String failureLine(final JassFunction function, final ProbeArguments arguments,
			final GlobalScope globals, final TriggerExecutionScope triggerScope) {
		try {
			function.call(arguments.values, globals, triggerScope);
		}
		catch (final NullPointerException exc) {
			final StackTraceElement[] trace = exc.getStackTrace();
			final String message = String.valueOf(exc.getMessage());
			if ((trace.length > 0) && trace[0].getClassName().startsWith("com.etheller.warsmash.parsers.jass.")) {
				return trace[0].getFileName() + ":" + trace[0].getLineNumber() + "  " + message;
			}
			return "(inside " + trace[0].getClassName() + ")";
		}
		catch (final Throwable exc) {
			return null;
		}
		return null;
	}

	@Test
	void nativesTakeNullHandles() throws Exception {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", TestObjects.allocate(CSimulation.class));
		TestObjects.set(environment, "tempRect", new com.badlogic.gdx.math.Rectangle());
		for (final String name : NATIVE_CLASSES) {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass." + name);
			final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor(CommonEnvironment.class);
			constructor.setAccessible(true);
			final CommonNatives natives = (CommonNatives) constructor.newInstance(environment);
			for (int attempt = 0;; attempt++) {
				try {
					natives.register();
					break;
				}
				catch (final RuntimeException exc) {
					final String message = String.valueOf(exc.getMessage());
					if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
						throw exc;
					}
					globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
				}
			}
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", new com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState());
		viewer.doodads = new ArrayList<>();
		for (final String name : VIEWER_NATIVE_CLASSES) {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass." + name);
			for (final java.lang.reflect.Method method : type.getDeclaredMethods()) {
				if (!method.getName().equals("register") || !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
					continue;
				}
				final Class<?>[] parameters = method.getParameterTypes();
				final Object[] values = new Object[parameters.length];
				values[0] = program;
				values[1] = viewer;
				method.setAccessible(true);
				for (int attempt = 0;; attempt++) {
					try {
						method.invoke(null, values);
						break;
					}
					catch (final java.lang.reflect.InvocationTargetException wrapped) {
						final String message = String.valueOf(wrapped.getCause().getMessage());
						if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
							throw wrapped;
						}
						globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
					}
				}
			}
		}
		final HandleJassType handle = globals.getHandleType("handle");
		final TriggerExecutionScope triggerScope = TestObjects.allocate(TriggerExecutionScope.class);
		final Set<String> failures = new TreeSet<>();
		final Set<String> names = program.getJassNativeManager().getUndeclaredNativeNames();
		for (final String nativeName : names) {
			final JassFunction function = program.getJassNativeManager().getUndeclaredNative(nativeName);
			checkNative(nativeName, function, handle, globals, triggerScope, failures);
		}
		final String report = System.getenv("NATIVEFUZZ_REPORT");
		if (report != null) {
			try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get(report)))) {
				out.println(names.size() + " natives");
				failures.forEach(out::println);
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " natives fail on a null handle: " + failures);
	}
}
