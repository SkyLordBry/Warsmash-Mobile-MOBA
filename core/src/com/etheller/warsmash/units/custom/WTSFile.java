package com.etheller.warsmash.units.custom;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Hashtable;
import java.util.Map;

/**
 *
 * @author Deaod
 *
 */
public class WTSFile implements WTS {
	private final InputStream source;
	private static final String HEADER = "STRING";
	private final Map<Integer, String> trigStrings = new Hashtable<>();

	private static enum ParseState {
		NEXT_TRIGSTR,
		START_OF_DATA,
		END_OF_DATA;
	}

	private void parse() throws IOException {
		final BufferedReader sourceReader = new BufferedReader(
				new InputStreamReader(this.source, Charset.forName("utf-8")));
		ParseState state = ParseState.NEXT_TRIGSTR;

		// WTS files may start with a Byte Order Mark, which we will have to skip.
		sourceReader.mark(4);
		if (sourceReader.read() != 0xFEFF) {
			// first character not a BOM, unread the character.
			sourceReader.reset();
		}

		String currentLine = sourceReader.readLine();
		int id = 0;
		final StringBuilder data = new StringBuilder();

		while (currentLine != null) {
			switch (state) {
			case NEXT_TRIGSTR:
				final int key = headerKey(currentLine);
				if (key >= 0) {
					id = key;
					state = ParseState.START_OF_DATA;
				}
				break;

			case START_OF_DATA:
				if (currentLine.startsWith("{")) {
					state = ParseState.END_OF_DATA;
				}
				break;

			case END_OF_DATA:
				if (currentLine.startsWith("}")) {
					// the first entry of a key stays, as in the game
					this.trigStrings.putIfAbsent(id, data.toString());
					data.setLength(0);
					state = ParseState.NEXT_TRIGSTR;
				}
				else {
					if (data.length() > 0) {
						data.append('\n');
					}
					data.append(currentLine);
				}
				break;
			}
			currentLine = sourceReader.readLine();
		}
		sourceReader.close();
	}

	/**
	 * The key of a header line, or -1 when the line is none. Like the game: "STRING" anywhere on the line (files whose
	 * byte order mark was encoded twice have it after those bytes), then a space or tab, then the first digits after
	 * it, whatever comes before or after them ("STRING x22y33" is 22, "STRING -190" is 190).
	 */
	static int headerKey(final String line) {
		int at = line.indexOf(HEADER);
		while (at != -1) {
			int i = at + HEADER.length();
			if ((i < line.length()) && ((line.charAt(i) == ' ') || (line.charAt(i) == '\t'))) {
				while ((i < line.length()) && !isDigit(line.charAt(i))) {
					i++;
				}
				if (i == line.length()) {
					return -1;
				}
				long key = 0;
				while ((i < line.length()) && isDigit(line.charAt(i))) {
					key = (key * 10) + (line.charAt(i) - '0');
					if (key > Integer.MAX_VALUE) {
						return -1;
					}
					i++;
				}
				return (int) key;
			}
			at = line.indexOf(HEADER, at + 1);
		}
		return -1;
	}

	private static boolean isDigit(final char c) {
		return (c >= '0') && (c <= '9');
	}

	public WTSFile(final InputStream inputStream) throws IOException {
		this.source = inputStream;
		parse();
	}

	public WTSFile(final Path source) throws IOException {
		this(Files.newInputStream(source));
	}

	public WTSFile(final String sourcePath) throws IOException {
		this(Paths.get(sourcePath));
	}

	@Override
	public String get(final int index) {
		return this.trigStrings.get(index);
	}

}
