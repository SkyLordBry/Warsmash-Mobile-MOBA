package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

/**
 * A saved game gives its objects back without running their constructors, and a lambda is not saved: a field a
 * constructor or field initializer fills with a lambda or method reference comes back null. Walks the classes a save
 * can reach and finds such fields by their constructor code (an invokedynamic whose result is put straight into a
 * field), so that none is added without being made on first use instead.
 */
class SavedLambdaFieldsTest {
	private static final int OP_INVOKEDYNAMIC = 0xBA;
	private static final int OP_PUTFIELD = 0xB5;

	/** Fields filled with a lambda that a save does not need back: none are known. */
	private static final Set<String> JUDGED = new TreeSet<>(List.of(
			// Made with the map's script environment, which a load starts afresh; the save does not hold it.
			"com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment#aiScriptStarter"));

	@Test
	void noSavedFieldIsFilledWithALambdaByAConstructor() throws Exception {
		final Set<Class<?>> reachable = new HashSet<>();
		SavedFieldAuditTest.audit(new TreeSet<>(), new TreeSet<>(), new TreeSet<>(), reachable);
		final Set<String> found = new TreeSet<>();
		for (final Class<?> type : reachable) {
			final Set<String> names = lambdaFieldNames(type);
			if (names.isEmpty()) {
				continue;
			}
			final Set<String> saved = new HashSet<>();
			for (final Field field : SavedObjectGraph.fieldsOf(type)) {
				if (!Modifier.isStatic(field.getModifiers()) && (field.getDeclaringClass() == type)) {
					saved.add(field.getName());
				}
			}
			for (final String name : names) {
				if (saved.contains(name)) {
					found.add(type.getName() + "#" + name);
				}
			}
		}
		found.removeAll(JUDGED);
		assertTrue(found.isEmpty(), "filled with a lambda by a constructor, and so null after a load: " + found);
	}

	@Test
	void theScannerFindsALambdaField() throws Exception {
		assertEquals(new TreeSet<>(List.of("callback", "reference")), lambdaFieldNames(WithLambdas.class));
	}

	private static final class WithLambdas {
		@SuppressWarnings("unused")
		private final Runnable callback = () -> {
		};
		@SuppressWarnings("unused")
		private final Runnable reference = this::run;
		@SuppressWarnings("unused")
		private Runnable lazy;

		private void run() {
		}

		@SuppressWarnings("unused")
		void use() {
			this.lazy = () -> {
			};
		}
	}

	/** The fields the constructors of a class put an invokedynamic result in. */
	private static Set<String> lambdaFieldNames(final Class<?> type) throws IOException {
		final Set<String> names = new TreeSet<>();
		final String resource = type.getName().replace('.', '/') + ".class";
		try (InputStream in = type.getClassLoader().getResourceAsStream(resource)) {
			if (in == null) {
				return names;
			}
			new ClassScan(new DataInputStream(new java.io.BufferedInputStream(in))).scan(names);
		}
		return names;
	}

	/** Just enough of a class file to see the code of its constructors. */
	private static final class ClassScan {
		private final DataInputStream in;
		private final List<Object> constants = new ArrayList<>();

		ClassScan(final DataInputStream in) {
			this.in = in;
		}

		void scan(final Set<String> names) throws IOException {
			this.in.readInt();
			this.in.readUnsignedShort();
			this.in.readUnsignedShort();
			final int count = this.in.readUnsignedShort();
			this.constants.add(null);
			for (int i = 1; i < count; i++) {
				final int tag = this.in.readUnsignedByte();
				switch (tag) {
				case 1:
					this.constants.add(this.in.readUTF());
					break;
				case 3:
				case 4:
					this.in.readInt();
					this.constants.add(null);
					break;
				case 5:
				case 6:
					this.in.readLong();
					this.constants.add(null);
					this.constants.add(null);
					i++;
					break;
				case 7:
				case 8:
				case 16:
				case 19:
				case 20:
					this.constants.add(this.in.readUnsignedShort());
					break;
				case 9:
				case 10:
				case 11:
				case 12:
				case 17:
				case 18:
					this.constants.add(new int[] { this.in.readUnsignedShort(), this.in.readUnsignedShort() });
					break;
				case 15:
					this.in.readUnsignedByte();
					this.in.readUnsignedShort();
					this.constants.add(null);
					break;
				default:
					throw new IOException("Constant tag " + tag);
				}
			}
			this.in.readUnsignedShort();
			this.in.readUnsignedShort();
			this.in.readUnsignedShort();
			final int interfaces = this.in.readUnsignedShort();
			for (int i = 0; i < interfaces; i++) {
				this.in.readUnsignedShort();
			}
			final int fields = this.in.readUnsignedShort();
			for (int i = 0; i < fields; i++) {
				skipMember();
			}
			final int methods = this.in.readUnsignedShort();
			for (int i = 0; i < methods; i++) {
				this.in.readUnsignedShort();
				final String name = (String) this.constants.get(this.in.readUnsignedShort());
				this.in.readUnsignedShort();
				final int attributes = this.in.readUnsignedShort();
				for (int j = 0; j < attributes; j++) {
					final String attribute = (String) this.constants.get(this.in.readUnsignedShort());
					final int length = this.in.readInt();
					if ("<init>".equals(name) && "Code".equals(attribute)) {
						this.in.readUnsignedShort();
						this.in.readUnsignedShort();
						final byte[] code = new byte[this.in.readInt()];
						this.in.readFully(code);
						findPutAfterDynamic(code, names);
						final int skipped = 8 + code.length;
						skip(length - skipped);
					}
					else {
						skip(length);
					}
				}
			}
		}

		private void skip(final int count) throws IOException {
			this.in.readFully(new byte[count]);
		}

		private void skipMember() throws IOException {
			this.in.readUnsignedShort();
			this.in.readUnsignedShort();
			this.in.readUnsignedShort();
			final int attributes = this.in.readUnsignedShort();
			for (int j = 0; j < attributes; j++) {
				this.in.readUnsignedShort();
				skip(this.in.readInt());
			}
		}

		/** An invokedynamic is 5 bytes; a putfield straight after it stores what the call made. */
		private void findPutAfterDynamic(final byte[] code, final Set<String> names) {
			for (int i = 0; i + 8 < code.length; i++) {
				if (((code[i] & 0xFF) == OP_INVOKEDYNAMIC) && (code[i + 3] == 0) && (code[i + 4] == 0)
						&& ((code[i + 5] & 0xFF) == OP_PUTFIELD)) {
					final int dynamic = ((code[i + 1] & 0xFF) << 8) | (code[i + 2] & 0xFF);
					final int[] dynamicType = (int[]) this.constants.get(((int[]) this.constants.get(dynamic))[1]);
					if (((String) this.constants.get(dynamicType[0])).startsWith("makeConcat")) {
						continue;
					}
					final int ref = ((code[i + 6] & 0xFF) << 8) | (code[i + 7] & 0xFF);
					final int[] fieldRef = (int[]) this.constants.get(ref);
					final int[] nameAndType = (int[]) this.constants.get(fieldRef[1]);
					names.add((String) this.constants.get(nameAndType[0]));
				}
			}
		}
	}
}
