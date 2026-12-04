package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A replay of another simulation version is listed as not supported and is never played, not even tried anyway. */
class ReplayCompatibilityTest {
	@TempDir
	File temp;

	private void write(final String name, final int simulationVersion) throws IOException {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		folder.mkdirs();
		final CReplayHeader header = new CReplayHeader("0.5.67", "abc1234", true, "Maps\\Gone.w3x", 0, 1, 0, 1L, 7,
				0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), null, 0, false,
				simulationVersion);
		try (FileOutputStream out = new FileOutputStream(new File(folder, name + GameReplays.EXTENSION))) {
			new CReplayWriter(out, header).close();
		}
	}

	private List<GameCatalog.ReplayEntry> replays() throws Exception {
		final File data = new File(this.temp, "data");
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
		try {
			final AtomicReference<List<GameCatalog.ReplayEntry>> answer = new AtomicReference<>();
			catalog.replays(answer::set);
			for (int i = 0; (i < 400) && (answer.get() == null); i++) {
				Thread.sleep(25);
			}
			assertNotNull(answer.get());
			return answer.get();
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void aReplayOfAnotherSimulationVersionIsListedAsNotSupported() throws Exception {
		write("Old", CReplayHeader.NO_SIMULATION_VERSION);
		write("Newer", CReplay.SIMULATION_VERSION + 1);
		final List<GameCatalog.ReplayEntry> replays = replays();
		assertEquals(2, replays.size());
		for (final GameCatalog.ReplayEntry entry : replays) {
			assertFalse(entry.damaged, entry.name);
			assertTrue(entry.unsupported, entry.name);
			assertEquals("0.5.67", entry.version);
			assertFalse(entry.playable(), entry.name);
			assertFalse(entry.canTryAnyway(), entry.name);
			assertEquals("recorded with v0.5.67, not supported in this version", entry.unplayable);
		}
	}

	@Test
	void aReplayOfThisSimulationVersionIsNotMarked() throws Exception {
		write("Now", CReplay.SIMULATION_VERSION);
		final GameCatalog.ReplayEntry entry = replays().get(0);
		assertFalse(entry.unsupported);
		// Its map is gone here, which the player may still try anyway, as before.
		assertFalse(entry.playable());
		assertTrue(entry.canTryAnyway());
	}

	@Test
	void aRefusedReplayTellsTheLauncherWhy() {
		final GameResult failed = new GameResult();
		failed.result = "error";
		failed.issue = MapIssue.ofFailure(new MapIssueException(MapIssue.REPLAY_VERSION, "v0.5.67"));
		assertEquals(MapIssue.REPLAY_VERSION, GameResult.fromJson(failed.toJson()).issue);
		assertEquals(MapIssue.REPLAY_VERSION.english + " (v0.5.67)",
				GameResult.describeFailure(new MapIssueException(MapIssue.REPLAY_VERSION, "v0.5.67")));
	}
}
