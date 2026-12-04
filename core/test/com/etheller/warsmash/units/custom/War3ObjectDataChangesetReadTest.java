package com.etheller.warsmash.units.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataInputStream;

/** Object editor files (war3map.w3u and the like) as the game reads them, also when tools leave junk in them. */
class War3ObjectDataChangesetReadTest {
	private static final byte[] NONE = { 0, 0, 0, 0 };
	private static final byte[] FF = { -1, -1, -1, -1 };
	private static final byte[] CONTROL = { 1, 0x7F, (byte) 0x80, 0x1F };

	private static final class Writer {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		Writer i(final int value) {
			final byte[] bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
			this.out.write(bytes, 0, 4);
			return this;
		}

		Writer id(final String id) {
			return bytes(id.getBytes(StandardCharsets.US_ASCII));
		}

		Writer bytes(final byte[] bytes) {
			this.out.write(bytes, 0, bytes.length);
			return this;
		}

		Writer string(final String value) {
			bytes(value.getBytes(StandardCharsets.UTF_8));
			this.out.write(0);
			return this;
		}

		Writer intChange(final String field, final int value, final byte[] extra) {
			return id(field).i(0).i(value).bytes(extra);
		}

		Writer stringChange(final String field, final String value, final byte[] extra) {
			return id(field).i(3).string(value).bytes(extra);
		}

		byte[] build() {
			return this.out.toByteArray();
		}
	}

	private static War3ObjectDataChangeset load(final byte[] file) throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('u');
		changeset.load(new LittleEndianDataInputStream(new ByteArrayInputStream(file)), null, false);
		return changeset;
	}

	private static Change change(final ObjectMap map, final String object, final String field) {
		return map.get(War3ID.fromString(object)).getChanges().get(War3ID.fromString(field)).get(0);
	}

	/** Protector tools write FF FF FF FF (or other bytes) as the id that closes each change; 1.29 reads past it. */
	@Test
	void theIdClosingAChangeIsNotLookedAt() throws Exception {
		final byte[] file = new Writer().i(2) //
				.i(1).id("hfoo").bytes(NONE).i(2) //
				.stringChange("unam", "Probe Footman", FF).intChange("uhpm", 321, FF) //
				.i(2) //
				.id("hfoo").id("h000").i(2).stringChange("unam", "Probe A", FF).intChange("uhpm", 456, CONTROL) //
				.id("hfoo").id("h001").i(2).stringChange("unam", "Probe B", NONE).intChange("uhpm", 789, NONE) //
				.build();
		final War3ObjectDataChangeset changeset = load(file);
		assertEquals("Probe Footman", change(changeset.getOriginal(), "hfoo", "unam").getStrval());
		assertEquals(321, change(changeset.getOriginal(), "hfoo", "uhpm").getLongval());
		assertEquals("Probe A", change(changeset.getCustom(), "h000", "unam").getStrval());
		assertEquals(456, change(changeset.getCustom(), "h000", "uhpm").getLongval());
		assertEquals("Probe B", change(changeset.getCustom(), "h001", "unam").getStrval());
		assertEquals(789, change(changeset.getCustom(), "h001", "uhpm").getLongval());
	}

	@Test
	void stringsAreUtf8() throws Exception {
		final byte[] file = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "H\u00E9ros \u82F1\u96C4", NONE).build();
		assertEquals("H\u00E9ros \u82F1\u96C4", change(load(file).getCustom(), "h000", "unam").getStrval());
	}

	/** A file cut inside a string ends with an error instead of reading the end of the file forever. */
	@Test
	void aFileCutInsideAStringEnds() throws Exception {
		final byte[] whole = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "A long unit name", NONE).build();
		final byte[] cut = Arrays.copyOf(whole, whole.length - 10);
		final EOFException error = assertThrows(EOFException.class, () -> load(cut));
		assertTrue(error.getMessage().contains("unam"), error.getMessage());
	}

	/** A file that does not read leaves the changes of the files read before it. */
	@Test
	void aFailedFileKeepsTheChangesBeforeIt() throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('u');
		final byte[] first = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "First", NONE).build();
		changeset.load(new LittleEndianDataInputStream(new ByteArrayInputStream(first)), null, false);
		final byte[] whole = new Writer().i(2).i(1).id("hpea").bytes(NONE).i(1).intChange("uhpm", 5, NONE) //
				.i(2) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "Second", NONE) //
				.id("hfoo").id("h002").i(1).stringChange("unam", "Third unit", NONE).build();
		final byte[] cut = Arrays.copyOf(whole, whole.length - 8);
		assertThrows(EOFException.class, () -> changeset.load(
				new LittleEndianDataInputStream(new ByteArrayInputStream(cut)), null, false));
		assertEquals("First", change(changeset.getCustom(), "h000", "unam").getStrval());
		assertNull(changeset.getCustom().get(War3ID.fromString("h002")));
		assertNull(changeset.getOriginal().get(War3ID.fromString("hpea")));
	}
}
