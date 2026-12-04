package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

class LauncherLanguageTest {
	private static final Pattern STRING = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>",
			Pattern.DOTALL);
	private static final Pattern PLACE = Pattern.compile("%(\\d+\\$)?[sd]|%%|\\|c[0-9a-fA-F]{8}|\\|r");
	private static final String[] FILES = { "strings.xml", "strings_lan_host.xml" };

	@AfterEach
	void englishAgain() {
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		LauncherLanguage.useData(null);
	}

	@Test
	void theLauncherSpeaksEnglishUntilALanguageIsChosen() {
		assertEquals("enUS", LauncherLanguage.supported(null));
		assertEquals("enUS", LauncherLanguage.supported(""));
		assertEquals("enUS", LauncherLanguage.supported("jaJP"));
		assertEquals("enUS", LauncherLanguage.supported("enGB"));
		assertEquals("zhTW", LauncherLanguage.supported("zhtw"));
	}

	@Test
	void everyLanguageHasItsOwnFolderAndLocale() {
		assertEquals(12, LauncherLanguage.codes().length);
		assertEquals("values", LauncherLanguage.folder("enUS"));
		assertEquals("values-es-rMX", LauncherLanguage.folder("esMX"));
		assertEquals("values-zh-rTW", LauncherLanguage.folder("zhTW"));
		assertEquals(new Locale("pt", "BR"), LauncherLanguage.locale("ptBR"));
		assertEquals(new Locale("en", "US"), LauncherLanguage.locale("lt"));
	}

	@Test
	void theLauncherWordsItsOwnButtonsWhenTheDataSpeaksAnotherLanguage() {
		final DataTable german = new DataTable(null);
		final Element language = new Element(GameLanguage.SECTION, german);
		language.setField(GameLanguage.KEY_LOCALE, "deDE");
		german.put(GameLanguage.SECTION, language);
		LauncherLanguage.useData(german);
		LauncherLanguage.use("deDE");
		assertTrue(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("Zurück", GlueText.shown("BACK", "Zurück", "Back"));
		LauncherLanguage.use("ruRU");
		assertFalse(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("Назад", GlueText.shown("BACK", "Zurück", "Назад"));
		// A campaign's text has no launcher translation; it stays the data's.
		assertEquals("Kapitel", GlueText.shown("CAMP_CHAPTER", "Kapitel", "CAMP_CHAPTER"));
		assertEquals("Назад", GlueText.shown("BACK", null, "Назад"));
	}

	@Test
	void everyTranslationHasEveryTextWithItsPlaces() throws IOException {
		final File res = new File("../android/res");
		for (final String code : LauncherLanguage.codes()) {
			for (final String file : FILES) {
				final Map<String, String> english = read(new File(new File(res, "values"), file));
				final Map<String, String> translated = read(new File(new File(res, LauncherLanguage.folder(code)), file));
				assertEquals(new ArrayList<>(english.keySet()), new ArrayList<>(translated.keySet()), code + " " + file);
				for (final Map.Entry<String, String> entry : english.entrySet()) {
					assertEquals(places(entry.getValue()), places(translated.get(entry.getKey())),
							code + " " + entry.getKey());
				}
			}
		}
	}

	private static Map<String, String> read(final File file) throws IOException {
		final Map<String, String> strings = new LinkedHashMap<>();
		final Matcher matcher = STRING.matcher(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		while (matcher.find()) {
			strings.put(matcher.group(1), matcher.group(2));
		}
		return strings;
	}

	private static List<String> places(final String text) {
		final List<String> found = new ArrayList<>();
		final Matcher matcher = PLACE.matcher(text);
		while (matcher.find()) {
			found.add(matcher.group());
		}
		found.sort(null);
		return found;
	}
}
