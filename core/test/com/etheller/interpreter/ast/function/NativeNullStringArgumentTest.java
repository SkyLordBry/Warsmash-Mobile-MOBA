package com.etheller.interpreter.ast.function;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;

/** A script that passes the null literal where a native takes a string gives the native a null string to read. */
class NativeNullStringArgumentTest {
	@Test
	void nullStringArgumentReadsAsNullString() {
		final String[] read = { "unset" };
		final NativeJassFunction function = new NativeJassFunction(
				Arrays.asList(new JassParameter(JassType.INTEGER, "a"), new JassParameter(JassType.STRING, "label")),
				JassType.INTEGER, "Probe", (arguments, globals, trigger) -> {
					read[0] = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					return IntegerJassValue.of(7);
				});
		final List<JassValue> arguments = new ArrayList<>(Arrays.asList(IntegerJassValue.of(1), null));
		assertEquals(7, ((IntegerJassValue) function.call(arguments, null, null)).getValue());
		assertNull(read[0]);
	}
}
