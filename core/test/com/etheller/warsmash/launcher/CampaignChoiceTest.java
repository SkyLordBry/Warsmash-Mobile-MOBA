package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** The Forsaken Kingdom section of the campaign list comes only with data that has its campaigns. */
class CampaignChoiceTest {
	@TempDir
	File temp;

	private static final String COMBINED_LIST = "[Index]\r\nCampaignList=\"\",\"Tutorial\",\"Human\",\"\",\"NightElfEx\"\r\n"
			+ "[Tutorial]\r\nHeader=\"Prologue\"\r\nName=\"Exodus of the Horde\"\r\nDefaultOpen=1\r\n"
			+ "[Human]\r\nHeader=\"Human\"\r\nName=\"The Scourge of Lordaeron\"\r\nDefaultOpen=1\r\n"
			+ "[NightElfEx]\r\nHeader=\"Sentinels\"\r\nName=\"Terror of the Tides\"\r\nDefaultOpen=1\r\n";

	private CampaignCatalog catalog(final String name, final String... extraFiles) throws IOException {
		final File root = new File(this.temp, name);
		write(new File(root, "UI/CampaignInfoClassic.txt"), COMBINED_LIST);
		for (final String extra : extraFiles) {
			write(new File(root, extra), "map");
		}
		return CampaignCatalog.load(new FolderDataSource(root.toPath()), "UI\\CampaignInfo.txt");
	}

	private static void write(final File file, final String text) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static long count(final List<CampaignChoice.ListLine> lines, final int kind) {
		return lines.stream().filter(line -> line.kind == kind).count();
	}

	@Test
	void combinedListWithoutForsakenKingdomEndsWithTheExpansion() throws IOException {
		final CampaignCatalog catalog = catalog("reforged2");
		assertTrue(catalog.isUnified());
		assertFalse(catalog.hasForsakenKingdom());
		final List<CampaignChoice.ListLine> lines = CampaignChoice.campaignList(catalog,
				CCampaignProgress.emptySnapshot());
		assertEquals(0, count(lines, CampaignChoice.ListLine.COMING));
		assertEquals(2, count(lines, CampaignChoice.ListLine.SECTION));
		assertEquals(CampaignChoice.ListLine.CAMPAIGN, lines.get(lines.size() - 1).kind);
	}

	@Test
	void forsakenKingdomMapsAddTheComingSection() throws IOException {
		final CampaignCatalog catalog = catalog("reforged3", "Campaign/ForsakenKingdom/HumanRe01.w3xd",
				"Campaign/ForsakenKingdom/UndeadRe01.w3xd");
		assertTrue(catalog.hasForsakenKingdom());
		final List<CampaignChoice.ListLine> lines = CampaignChoice.campaignList(catalog,
				CCampaignProgress.emptySnapshot());
		assertEquals(CampaignChoice.FORSAKEN_CAMPAIGNS, count(lines, CampaignChoice.ListLine.COMING));
		final CampaignChoice.ListLine header = lines.get(lines.size() - 1 - CampaignChoice.FORSAKEN_CAMPAIGNS);
		assertEquals(CampaignChoice.ListLine.SECTION, header.kind);
		assertEquals(CampaignChoice.SECTION_FORSAKEN, header.index);
	}

	@Test
	void campaignVersionPlayedIsClassicWithoutTheReforgedMaps() throws IOException {
		final CampaignCatalog classicOnly = catalog("classic-only");
		assertFalse(classicOnly.hasReforgedMaps());
		assertEquals(LaunchRequest.CAMPAIGN_MAPS_CLASSIC,
				LaunchRequest.playedMaps(classicOnly, LaunchRequest.CAMPAIGN_MAPS_REFORGED));
		final CampaignCatalog.Entry entry = classicOnly.getEntries().get(0);
		final LaunchRequest request = LaunchRequest.mission(classicOnly, entry, 0, LaunchRequest.CAMPAIGN_MAPS_REFORGED,
				"normal");
		assertEquals(LaunchRequest.CAMPAIGN_MAPS_CLASSIC, request.campaignMaps);
	}

	@Test
	void campaignVersionChoiceIsKeptWithTheReforgedMaps() throws IOException {
		final CampaignCatalog both = catalog("reforged-maps", "UI/CampaignInfoReforged.txt");
		assertTrue(both.hasReforgedMaps());
		assertEquals(LaunchRequest.CAMPAIGN_MAPS_REFORGED,
				LaunchRequest.playedMaps(both, LaunchRequest.CAMPAIGN_MAPS_REFORGED));
		assertEquals(LaunchRequest.CAMPAIGN_MAPS_CLASSIC,
				LaunchRequest.playedMaps(both, LaunchRequest.CAMPAIGN_MAPS_CLASSIC));
	}

	@Test
	void eachCampaignSceneBringsItsSubjectIntoTheFreeAreaAndCoversIt() {
		final float[][] boards = { { 1600, 720, 384 }, { 2960, 1848, 640 }, { 3285, 1848, 640 } };
		for (final String scene : new String[] { "roc_prologue", "roc_human", "roc_undead", "roc_orc", "roc_nightelf",
			"tft_nightelf", "tft_human", "tft_undead", "tft_orc", "roc_human_sd", "tft_undead_sd" }) {
			for (final float[] board : boards) {
				final ScenePlacement placed = ScenePlacement.place(scene, board[2], board[0], board[1], 16f / 9f);
				assertTrue(placed.x <= board[2] + 0.01f, scene);
				assertTrue(placed.x + placed.w >= board[0] - 0.01f, scene);
				assertTrue(placed.y <= 0.01f && placed.y + placed.h >= board[1] - 0.01f, scene);
				assertTrue(placed.w <= Math.max(board[0] - board[2], board[1] * 16f / 9f) * 1.5f + 0.01f, scene);
				final float subject = placed.subjectX(scene);
				// The subject stands in the second third of the free area, or as near as the enlargement allows.
				final float free = board[0] - board[2];
				assertTrue(subject > board[2] + (free * 0.2f) && subject < board[2] + (free * 0.67f), scene + " " + subject);
			}
		}
	}

	@Test
	void aCampaignSubjectStandsClearOfTheListBesideIt() {
		for (final LauncherBoard board : new LauncherBoard[] { LauncherBoard.device(1600, 720),
			LauncherBoard.device(2960, 1848) }) {
			final float list = board.contentX + board.campaignListX();
			for (final String scene : new String[] { "roc_human", "roc_orc", "tft_undead" }) {
				final ScenePlacement placed = ScenePlacement.onBoard(scene, board, 16f / 9f);
				final float subject = placed.subjectX(scene);
				assertTrue(subject < list - (board.height * 0.05f), scene + " " + subject + " " + list);
				assertTrue(subject > board.railW, scene);
			}
		}
	}

	@Test
	void theReignOfChaosBannerStandsWholeBesideTheRailOnTheLeft() {
		for (final LauncherBoard board : new LauncherBoard[] { LauncherBoard.device(1600, 720),
			LauncherBoard.device(2960, 1848) }) {
			for (final String scene : new String[] { "mainmenu", "mainmenu_sd" }) {
				final ScenePlacement placed = ScenePlacement.onBoard(scene, board, 1440f / 810f);
				final float free = board.width - board.railW;
				assertTrue(placed.leftEndX(scene) >= board.railW + (board.height * 0.03f), scene);
				assertTrue(placed.subjectX(scene) < board.railW + (free / 3), scene);
				assertTrue(placed.x <= board.railW + 0.01f && placed.x + placed.w >= board.width - 0.01f, scene);
			}
		}
		final ScenePlacement spire = ScenePlacement.place("mainmenu_tft", 384, 1600, 720, 1920f / 1012f);
		assertTrue(spire.subjectX("mainmenu_tft") > 384 + 200);
	}
}
