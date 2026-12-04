package com.etheller.warsmash.corpus;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.lua.JassToLuaTranspiler;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

/** What every map of a run shares: the game data the maps are laid over, the limits, and the files already checked. */
final class Env {
	private static final String[] ENGINE_SCRIPTS = { "Scripts\\common.j", "Scripts\\Blizzard.j" };

	final DataSource base;
	final Guard guard = new Guard();
	final long readerMillis;
	final long objectDataMillis;
	final long maxReaderBytes;
	final int maxObjectsPerMap;
	final boolean gameAssets;
	final boolean hasObjectData;
	final List<String> engineScriptNames = new ArrayList<>();
	final List<byte[]> engineScripts = new ArrayList<>();
	String commonAi = "";
	/** The files of the game already read in this run: a model that many maps name is read once. */
	final Set<String> gameFilesChecked = new HashSet<>();
	/** What the game's own files gave when read once at the start. */
	final List<Finding> setupFindings = new ArrayList<>();

	Env(final DataSource base, final long readerMillis, final long objectDataMillis, final long maxReaderBytes,
			final int maxObjectsPerMap, final boolean gameAssets) {
		this.base = base;
		this.readerMillis = readerMillis;
		this.objectDataMillis = objectDataMillis;
		this.maxReaderBytes = maxReaderBytes;
		this.maxObjectsPerMap = maxObjectsPerMap;
		this.gameAssets = gameAssets;
		boolean objectData = false;
		try {
			objectData = base.has("Units\\UnitData.slk");
			final DataSource scripts = base.graphicsIndependent();
			for (final String name : ENGINE_SCRIPTS) {
				if (scripts.has(name)) {
					this.engineScriptNames.add(name);
					this.engineScripts.add(bytes(scripts, name));
				}
			}
			if (scripts.has("Scripts\\common.ai")) {
				this.commonAi = new String(bytes(scripts, "Scripts\\common.ai"), StandardCharsets.UTF_8);
			}
		}
		catch (final IOException e) {
			this.setupFindings.add(Finding.failure("setup.scripts", "common.j/Blizzard.j", e, 0));
		}
		this.hasObjectData = objectData;
		checkEngineScripts();
	}

	private void checkEngineScripts() {
		if (this.engineScripts.size() == 2) {
			final Readers.Context context = new Readers.Context();
			final long start = System.nanoTime();
			try {
				this.guard.call(() -> {
					Readers.jass("Scripts\\war3map.j", "".getBytes(StandardCharsets.UTF_8), context);
					return null;
				}, this.readerMillis);
				this.setupFindings.add(Finding.ok("setup.jass", "common.j+Blizzard.j", ms(start)));
			}
			catch (final Throwable e) {
				this.setupFindings.add(Finding.failure("setup.jass", "common.j+Blizzard.j", e, ms(start)));
			}
			if (LuaState.isSupported()) {
				final long luaStart = System.nanoTime();
				try {
					final String commonJ = new String(this.engineScripts.get(0), StandardCharsets.UTF_8);
					final String blizzardJ = new String(this.engineScripts.get(1), StandardCharsets.UTF_8);
					this.guard.call(() -> {
						final String lua = JassToLuaTranspiler.transpile(commonJ, blizzardJ);
						try (LuaState state = new LuaState()) {
							state.load(lua, "=blizzard.lua");
						}
						return null;
					}, this.readerMillis * 3);
					this.setupFindings.add(Finding.ok("setup.lua", "common.j+Blizzard.j as Lua", ms(luaStart)));
				}
				catch (final Throwable e) {
					this.setupFindings.add(Finding.failure("setup.lua", "common.j+Blizzard.j as Lua", e, ms(luaStart)));
				}
			}
			else {
				this.setupFindings.add(Finding.note(Finding.Status.SKIP, "lua", "war3map.lua",
						"the native Lua library cannot be loaded here, Lua scripts are not compiled"));
			}
		}
	}

	private static long ms(final long start) {
		return (System.nanoTime() - start) / 1_000_000;
	}

	private static byte[] bytes(final DataSource source, final String name) throws IOException {
		try (InputStream stream = source.getResourceAsStream(name)) {
			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			stream.transferTo(out);
			return out.toByteArray();
		}
	}

	/** The data sources of an ini file, as the game opens them. */
	static DataSource openIni(final File ini) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try (FileInputStream stream = new FileInputStream(ini)) {
			table.readTXT(stream, true);
		}
		return WarsmashGdxMapScreen.parseDataSources(table);
	}
}
