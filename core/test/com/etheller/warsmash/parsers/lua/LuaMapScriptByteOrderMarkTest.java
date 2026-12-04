package com.etheller.warsmash.parsers.lua;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/** A war3map.lua saved with a UTF-8 byte order mark in front compiles like one without it. */
class LuaMapScriptByteOrderMarkTest {
	@Test
	void aMarkInFrontIsLeftOut() {
		final byte[] marked = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'x', '=', '1' };
		assertArrayEquals(new byte[] { 'x', '=', '1' }, LuaMapScript.withoutByteOrderMark(marked));
		final byte[] plain = { 'x', '=', '1' };
		assertSame(plain, LuaMapScript.withoutByteOrderMark(plain));
		final byte[] markOnly = { (byte) 0xEF, (byte) 0xBB };
		assertSame(markOnly, LuaMapScript.withoutByteOrderMark(markOnly));
	}
}
