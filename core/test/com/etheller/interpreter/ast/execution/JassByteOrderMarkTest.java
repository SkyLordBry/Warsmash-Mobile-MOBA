package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Map scripts with UTF-8 byte order marks (EF BB BF), as 1.29 takes them: in front of the script, at the start of a
 * line and between the tokens of a statement it is a space; in a string it stays; in a comment it is part of it.
 */
class JassByteOrderMarkTest {
	private static final String MARK = "\uFEFF";

	private static JassProgram run(final String source) throws Exception {
		final JassProgram program = new JassProgram();
		final byte[] bytes = source.getBytes(StandardCharsets.UTF_8);
		new SmashJassParser(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))
				.scanAndParse("war3map.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("Run", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		return program;
	}

	private static int integer(final JassProgram program, final String name) {
		return program.getGlobalScope().getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void aMarkOutsideStringsAndCommentsIsASpace() throws Exception {
		final JassProgram program = run(MARK + "globals\n" //
				+ "    integer a = 0\n" //
				+ "    integer b = 0\n" //
				+ "endglobals\n" //
				+ "function Run takes nothing returns nothing\n" //
				+ "    local integer x = 3" + MARK + "\n" //
				+ MARK + "    set a = x" + MARK + " + 1\n" //
				+ "    // a comment with a mark " + MARK + " in it\n" //
				+ "    set" + MARK + "b = 7\n" //
				+ "endfunction\n");
		assertEquals(4, integer(program, "a"));
		assertEquals(7, integer(program, "b"));
	}

	@Test
	void aMarkInAStringStays() throws Exception {
		final JassProgram program = run("globals\n" //
				+ "    string s = null\n" //
				+ "endglobals\n" //
				+ "function Run takes nothing returns nothing\n" //
				+ "    set s = \"a" + MARK + "b\"\n" //
				+ "endfunction\n");
		assertEquals("a" + MARK + "b",
				program.getGlobalScope().getGlobal("s").visit(StringJassValueVisitor.getInstance()));
	}

	/** The characters the lexer refused before are refused as before. */
	@Test
	void otherUnknownCharactersAreRefused() {
		assertThrows(IllegalStateException.class, () -> run("\u00A0globals\nendglobals\n"
				+ "function Run takes nothing returns nothing\nendfunction\n"));
	}
}
