package com.etheller.warsmash.units;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StringBundle;

public class DataTable implements ObjectData {
	public static final boolean DEBUG = false;

	Map<StringKey, Element> dataTable = new LinkedHashMap<>();

	private final StringBundle worldEditStrings;

	public DataTable(final StringBundle worldEditStrings) {
		this.worldEditStrings = worldEditStrings;
	}

	@Override
	public String getLocalizedString(final String key) {
		return this.worldEditStrings.getString(key);
	}

	@Override
	public Set<String> keySet() {
		final Set<String> outputKeySet = new HashSet<>();
		final Set<StringKey> internalKeySet = this.dataTable.keySet();
		for (final StringKey key : internalKeySet) {
			outputKeySet.add(key.getString());
		}
		return outputKeySet;
	}

	public void readTXT(final InputStream inputStream) {
		try {
			readTXT(inputStream, false);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	public void readTXT(final File f) {
		readTXT(f, false);
	}

	public void readTXT(final File f, final boolean canProduce) {
		try {
			readTXT(new FileInputStream(f), canProduce);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	public void readSLK(final File f) {
		try {
			readSLK(new FileInputStream(f));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	public void readTXT(final InputStream txt, final boolean canProduce) throws IOException {
		if (txt == null) {
			return;
		}
		final BufferedReader reader = new BufferedReader(new InputStreamReader(txt, "utf-8"));
		// BOM marker will only appear on the very beginning
		reader.mark(4);
		if ('\ufeff' != reader.read()) {
			reader.reset(); // not the BOM marker
		}

		String input = "";
		Element currentUnit = null;
		final boolean first = true;
		while ((input = reader.readLine()) != null) {
			if (DEBUG) {
				Log.info(input);
			}
			if (input.startsWith("//")) {
				continue;
			}
			if (input.startsWith("[") && input.contains("]")) {
				final int start = input.indexOf("[") + 1;
				final int end = input.indexOf("]");
				final String newKey = input.substring(start, end);
				final String newKeyBase = newKey;
				currentUnit = this.dataTable.get(new StringKey(newKey));
				if (currentUnit == null) {
					currentUnit = new Element(newKey, this);
					if (canProduce) {
						currentUnit = new LMUnit(newKey, this);
						this.dataTable.put(new StringKey(newKey), currentUnit);
					}
				}
			}
			else if (input.contains("=")) {
				final int eIndex = input.indexOf("=");
				final String fieldValue = input.substring(eIndex + 1);
				final StringBuilder builder = new StringBuilder();
				boolean withinQuotedString = false;
				final String fieldName = input.substring(0, eIndex);
				boolean wasSlash = false;
				final List<String> values = new ArrayList<>();
				for (int i = 0; i < fieldValue.length(); i++) {
					final char c = fieldValue.charAt(i);
					final boolean isSlash = c == '/';
					if (isSlash && wasSlash && !withinQuotedString) {
						builder.setLength(builder.length() - 1);
						break; // comment starts here
					}
					if (c == '\"') {
						withinQuotedString = !withinQuotedString;
					}
					else if (!withinQuotedString && (c == ',')) {
						values.add(builder.toString().trim());
						builder.setLength(0); // empty buffer
					}
					else {
						builder.append(c);
					}
					wasSlash = isSlash;
				}
				if (builder.length() > 0) {
					if (currentUnit == null) {
						Log.info("null for " + input);
					}
					values.add(builder.toString().trim());
				}
				currentUnit.setField(fieldName, values);
			}
		}

		reader.close();
	}

	/**
	 * Reads a SYLK table: row 1 names the columns, column 1 of every other row is the row's key. Cells are placed by
	 * the SYLK position rules: a record's X and Y set the current column and row, and a record without one keeps the
	 * previous value. Map optimizers rely on this to drop most coordinates, for example writing every other row from
	 * its last column back to column 1 so the next row needs neither X nor Y but its own Y.
	 */
	public void readSLK(final InputStream txt) throws IOException {
		if (txt == null) {
			return;
		}
		final Map<Integer, Map<Integer, String>> rows = new java.util.TreeMap<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(txt, "utf-8"))) {
			int x = 1;
			int y = 1;
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty()) {
					continue;
				}
				if (line.charAt(0) == '﻿') {
					line = line.substring(1);
				}
				final char recordType = line.charAt(0);
				if (recordType == 'E') {
					break;
				}
				if (((recordType != 'C') && (recordType != 'F')) || (line.length() < 2) || (line.charAt(1) != ';')) {
					continue;
				}
				String value = null;
				int pos = 2;
				while (pos < line.length()) {
					final char fieldType = line.charAt(pos);
					int end;
					if ((fieldType == 'K') && (recordType == 'C')) {
						if ((pos + 1 < line.length()) && (line.charAt(pos + 1) == '"')) {
							final int closingQuote = line.indexOf('"', pos + 2);
							end = closingQuote == -1 ? line.length() : line.indexOf(';', closingQuote);
						}
						else {
							end = line.indexOf(';', pos);
						}
						if (end == -1) {
							end = line.length();
						}
						value = line.substring(pos + 1, end);
					}
					else {
						end = line.indexOf(';', pos);
						if (end == -1) {
							end = line.length();
						}
						if ((fieldType == 'X') || (fieldType == 'Y')) {
							try {
								final int coordinate = Integer.parseInt(line.substring(pos + 1, end).trim());
								if (fieldType == 'X') {
									x = coordinate;
								}
								else {
									y = coordinate;
								}
							}
							catch (final NumberFormatException e) {
								// not a coordinate; ignore the field
							}
						}
					}
					pos = end + 1;
				}
				if (value != null) {
					rows.computeIfAbsent(y, k -> new java.util.TreeMap<>()).put(x, value);
				}
			}
		}
		if (rows.isEmpty()) {
			return;
		}
		final Iterator<Map.Entry<Integer, Map<Integer, String>>> rowIterator = rows.entrySet().iterator();
		final Map<Integer, String> header = rowIterator.next().getValue();
		final Map<Integer, String> dataNames = new java.util.HashMap<>();
		for (final Map.Entry<Integer, String> cell : header.entrySet()) {
			dataNames.put(cell.getKey(), unquoteSlk(cell.getValue()));
		}
		while (rowIterator.hasNext()) {
			final Map<Integer, String> row = rowIterator.next().getValue();
			final String keyCell = row.get(1);
			if (keyCell == null) {
				continue;
			}
			final String key = unquoteSlk(keyCell);
			if (key.isEmpty()) {
				continue;
			}
			Element currentUnit = this.dataTable.get(new StringKey(key));
			if (currentUnit == null) {
				currentUnit = new Element(key, this);
				this.dataTable.put(new StringKey(key), currentUnit);
			}
			for (final Map.Entry<Integer, String> cell : row.entrySet()) {
				final int column = cell.getKey();
				final String fieldName = dataNames.get(column);
				if ((column == 1) || (fieldName == null)) {
					continue;
				}
				String fieldValue = cell.getValue();
				if ((fieldValue.length() > 1) && fieldValue.startsWith("\"") && fieldValue.endsWith("\"")) {
					fieldValue = fieldValue.substring(1, fieldValue.length() - 1);
				}
				if (fieldValue.indexOf(',') != -1) {
					final String[] splitLine = fieldValue.split(",");
					for (int splitChunkId = 0; splitChunkId < splitLine.length; splitChunkId++) {
						currentUnit.setField(fieldName, splitLine[splitChunkId], splitChunkId);
					}
				}
				else {
					currentUnit.setField(fieldName, fieldValue);
				}
			}
		}
	}

	private static String unquoteSlk(final String value) {
		final int start = value.indexOf('"');
		final int end = value.lastIndexOf('"');
		if ((start != -1) && (end > start)) {
			return value.substring(start + 1, end);
		}
		return value;
	}

	@Override
	public Element get(final String id) {
		return this.dataTable.get(new StringKey(id));
	}

	public void applyQualitySuffixes(final String[] preferred, final String[] fallbacks) {
		for (final Element element : this.dataTable.values()) {
			element.applyQualitySuffixes(preferred, fallbacks);
		}
	}

	public void applyQualityOverrides(final String[] qualities, final Set<String> baseNames) {
		for (final Element element : this.dataTable.values()) {
			element.applyQualityOverrides(qualities, baseNames);
		}
	}

	@Override
	public void cloneUnit(final String parentId, final String cloneId) {
		final Element parentEntry = get(parentId);
		if (parentEntry != null) {
			final LMUnit cloneUnit = new LMUnit(cloneId, this);
			for (final String key : parentEntry.keySet()) {
				final List<String> fieldList = parentEntry.getFieldAsList(key);
				for (int i = 0; i < fieldList.size(); i++) {
					cloneUnit.setField(key, fieldList.get(i), i);
				}
			}
			put(cloneId, cloneUnit);
		}
	}

	@Override
	public void inheritFrom(String childKey, String parentKey) {
		final Element childEntry = get(childKey);
		final Element parentEntry = get(parentKey);
		if (parentEntry != null) {
			if (childEntry != null) {
				for (final String key : parentEntry.keySet()) {
					if (!childEntry.hasField(key)) {
						final List<String> fieldList = parentEntry.getFieldAsList(key);
						for (int i = 0; i < fieldList.size(); i++) {
							childEntry.setField(key, fieldList.get(i), i);
						}
					}
				}
			}
			else {
				cloneUnit(parentKey, childKey);
			}
		}
	}

	@Override
	public void setValue(final String slk, final String id, final String field, final String value) {
		get(id).setField(field, value);
	}

	public void put(final String id, final Element e) {
		this.dataTable.put(new StringKey(id), e);
	}
}