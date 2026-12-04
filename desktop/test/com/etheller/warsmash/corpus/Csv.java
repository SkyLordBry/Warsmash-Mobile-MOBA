package com.etheller.warsmash.corpus;

import java.util.ArrayList;
import java.util.List;

/** The small CSV dialect of the reports: fields with a comma, a quote or a line break are quoted, quotes doubled. */
final class Csv {
	private Csv() {
	}

	static String line(final Object... fields) {
		final StringBuilder out = new StringBuilder();
		for (int i = 0; i < fields.length; i++) {
			if (i > 0) {
				out.append(',');
			}
			final String text = String.valueOf(fields[i]).replace('\r', ' ').replace('\n', ' ');
			if ((text.indexOf(',') >= 0) || (text.indexOf('"') >= 0)) {
				out.append('"').append(text.replace("\"", "\"\"")).append('"');
			}
			else {
				out.append(text);
			}
		}
		return out.toString();
	}

	static List<String> parse(final String line) {
		final List<String> fields = new ArrayList<>();
		final StringBuilder field = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			final char c = line.charAt(i);
			if (quoted) {
				if (c == '"') {
					if ((i + 1 < line.length()) && (line.charAt(i + 1) == '"')) {
						field.append('"');
						i++;
					}
					else {
						quoted = false;
					}
				}
				else {
					field.append(c);
				}
			}
			else if (c == '"') {
				quoted = true;
			}
			else if (c == ',') {
				fields.add(field.toString());
				field.setLength(0);
			}
			else {
				field.append(c);
			}
		}
		fields.add(field.toString());
		return fields;
	}
}
