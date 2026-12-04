package com.etheller.warsmash.corpus;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;

/** Pushes one map through every reader of the engine that does not need a running game. */
final class MapProbe {
	/** Names the editor writes that the reader does not look for in the listfile of a protected map. */
	private static final String[] CANONICAL = { "war3map.w3i", "war3map.w3e", "war3map.wpm", "war3map.doo",
			"war3mapUnits.doo", "war3map.w3r", "war3map.w3c", "war3map.w3s", "war3map.wts", "war3map.j",
			"Scripts\\war3map.j", "war3map.lua", "Scripts\\war3map.lua", "war3map.shd", "war3map.mmp", "war3map.imp",
			"war3mapMisc.txt", "war3mapSkin.txt", "war3mapExtra.txt", "war3map.w3u", "war3map.w3t", "war3map.w3a",
			"war3map.w3b", "war3map.w3d", "war3map.w3q", "war3map.w3h", "war3mapSkin.w3u", "war3mapSkin.w3t",
			"war3mapSkin.w3a", "war3mapSkin.w3b", "war3mapSkin.w3d", "war3mapSkin.w3q", "war3mapSkin.w3h",
			"war3campaign.w3u", "war3campaign.w3t", "war3campaign.w3a", "war3campaign.w3b", "war3campaign.w3d",
			"war3campaign.w3q", "war3campaign.w3h", "war3campaign.wts", "war3mapMap.blp", "war3mapMap.tga",
			"war3mapPreview.tga" };
	/** Files that have no reader in the engine, listed so that a map using them is known to. */
	private static final Set<String> UNREAD = new HashSet<>(List.of("war3map.w3c", "war3map.w3s", "war3map.mmp",
			"war3map.imp", "war3map.w3f", "war3mapmap.blp", "war3mappreview.tga"));
	private static final String[] OBJECT_STEPS = { "standard units", "standard items/doodads/destructibles",
			"standard abilities", "standard buffs/upgrades", "standard meta tables", "map changes", "apply units",
			"apply items", "apply doodads", "apply destructibles", "apply abilities", "apply buffs", "apply upgrades",
			"result" };

	private final Env env;
	private final List<Finding> findings = new ArrayList<>();
	private final Readers.Context context = new Readers.Context();
	private int files;
	private long bytes;
	private int refsChecked;
	private final Set<String> missing = new LinkedHashSet<>();
	private final Set<String> seenInMap = new HashSet<>();
	private DataSource combined;
	private DataSource mapContents;

	MapProbe(final Env env) {
		this.env = env;
		this.context.engineScriptNames.addAll(env.engineScriptNames);
		this.context.engineScripts.addAll(env.engineScripts);
		this.context.commonAi = env.commonAi;
	}

	static final class Report {
		String path;
		long size;
		int files;
		long fileBytes;
		long millis;
		long peakHeapMb;
		int refsChecked;
		int refsMissing;
		List<Finding> findings;

		String status() {
			boolean warn = false;
			for (final Finding finding : this.findings) {
				if ((finding.status == Finding.Status.FAIL) || (finding.status == Finding.Status.TIMEOUT)) {
					return "FAIL";
				}
				warn |= finding.status == Finding.Status.WARN;
			}
			return warn ? "WARN" : "OK";
		}
	}

	private static List<MemoryPoolMXBean> heapPools() {
		final List<MemoryPoolMXBean> pools = new ArrayList<>();
		for (final MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
			if (pool.getType() == MemoryType.HEAP) {
				pools.add(pool);
			}
		}
		return pools;
	}

	Report probe(final File file) {
		final List<MemoryPoolMXBean> pools = heapPools();
		for (final MemoryPoolMXBean pool : pools) {
			pool.resetPeakUsage();
		}
		final long start = System.nanoTime();
		War3Map map = null;
		try {
			map = open(file);
			if (map != null) {
				this.combined = map;
				this.mapContents = map.getMapContentsDataSource();
				scan(map);
				objectData(map);
			}
		}
		finally {
			if (map != null) {
				try {
					map.close();
				}
				catch (final Exception e) {
					this.findings.add(Finding.failure("mpq.close", file.getName(), e, 0));
				}
			}
		}
		long peak = 0;
		for (final MemoryPoolMXBean pool : pools) {
			peak += pool.getPeakUsage().getUsed();
		}
		final Report report = new Report();
		report.path = file.getPath();
		report.size = file.isFile() ? file.length() : 0;
		report.files = this.files;
		report.fileBytes = this.bytes;
		report.millis = (System.nanoTime() - start) / 1_000_000;
		report.peakHeapMb = peak >> 20;
		report.refsChecked = this.refsChecked;
		report.refsMissing = this.missing.size();
		report.findings = this.findings;
		return report;
	}

	private War3Map open(final File file) {
		final long start = System.nanoTime();
		try {
			final War3Map map = this.env.guard.call(() -> new War3Map(this.env.base, file), this.env.readerMillis);
			this.findings.add(Finding.ok("mpq.open", file.getName(), (System.nanoTime() - start) / 1_000_000));
			return map;
		}
		catch (final Throwable e) {
			this.findings.add(Finding.failure("mpq.open", file.getName(), e, (System.nanoTime() - start) / 1_000_000));
			return null;
		}
	}

	/** Runs a reader under the time limit and notes how it ended. */
	private Finding stage(final String reader, final String file, final Callable<String> body, final long limit) {
		final long start = System.nanoTime();
		Finding finding;
		try {
			final String note = this.env.guard.call(body, limit);
			final long millis = (System.nanoTime() - start) / 1_000_000;
			finding = note == null ? Finding.ok(reader, file, millis)
					: new Finding(reader, file, Finding.Status.WARN, "", note, "", millis);
		}
		catch (final Throwable e) {
			finding = Finding.failure(reader, file, e, (System.nanoTime() - start) / 1_000_000);
		}
		this.findings.add(finding);
		return finding;
	}

	private static int priority(final String path) {
		final Readers.Kind kind = Readers.kindOf(path);
		switch (kind) {
		case W3I:
			return 0;
		case W3E:
			return 1;
		case WTS:
		case WPM:
			return 2;
		case DOO:
		case UNITS_DOO:
		case W3R:
		case CHANGESET:
			return 3;
		case JASS:
		case LUA:
		case SHD:
			return 4;
		default:
			return 5;
		}
	}

	private void scan(final War3Map map) {
		final DataSource contents = map.getMapContentsDataSource();
		final Map<String, String> names = new LinkedHashMap<>();
		Collection<String> listed = null;
		final Finding listing = stage("mpq.listfile", "(listfile)", () -> {
			final Collection<String> list = contents.getListfile();
			return list == null ? "the archive has no (listfile)" : null;
		}, this.env.readerMillis);
		if (listing.status != Finding.Status.FAIL) {
			try {
				listed = this.env.guard.call(contents::getListfile, this.env.readerMillis);
			}
			catch (final Throwable e) {
				listed = null;
			}
		}
		if (listed != null) {
			for (final String line : listed) {
				final String name = line.trim();
				if (!name.isEmpty()) {
					names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
				}
			}
		}
		final int listedCount = names.size();
		for (final String name : CANONICAL) {
			if (!names.containsKey(name.toLowerCase(Locale.ROOT)) && contents.has(name)) {
				names.put(name.toLowerCase(Locale.ROOT), name);
			}
		}
		if (listed != null) {
			this.findings.add(Finding.note(Finding.Status.INFO, "mpq.listfile", "(listfile)",
					listedCount + " names listed, " + (names.size() - listedCount) + " more found by name"));
		}
		final List<String> ordered = new ArrayList<>(names.values());
		ordered.sort((a, b) -> Integer.compare(priority(a), priority(b)));
		int unreadable = 0;
		for (final String path : ordered) {
			if (!contents.has(path)) {
				unreadable++;
				if (unreadable <= 5) {
					this.findings.add(Finding.note(Finding.Status.INFO, "mpq.listfile", path,
							"the listfile names a file the archive does not hold"));
				}
				continue;
			}
			processFile(contents, path);
		}
		if (unreadable > 5) {
			this.findings.add(Finding.note(Finding.Status.INFO, "mpq.listfile", "(listfile)",
					unreadable + " listed names in all are not in the archive"));
		}
		if (!map.hasJassScript() && !map.hasLuaScript()) {
			this.findings.add(Finding.note(Finding.Status.INFO, "script", "war3map.j",
					"the map has neither a JASS nor a Lua script"));
		}
	}

	private static final class Blob {
		byte[] data;
		long size;
	}

	private Blob extract(final DataSource contents, final String path) throws Throwable {
		return this.env.guard.call(() -> {
			final Blob blob = new Blob();
			try (InputStream stream = contents.getResourceAsStream(path)) {
				final ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
				final byte[] buffer = new byte[1 << 16];
				boolean keep = true;
				for (int read; (read = stream.read(buffer)) != -1;) {
					blob.size += read;
					if (keep) {
						if (blob.size > this.env.maxReaderBytes) {
							keep = false;
							out.reset();
						}
						else {
							out.write(buffer, 0, read);
						}
					}
				}
				blob.data = keep ? out.toByteArray() : null;
			}
			return blob;
		}, this.env.readerMillis);
	}

	private void processFile(final DataSource contents, final String path) {
		final String lower = path.toLowerCase(Locale.ROOT);
		if (!this.seenInMap.add(lower)) {
			return;
		}
		final long start = System.nanoTime();
		final Blob blob;
		try {
			blob = extract(contents, path);
		}
		catch (final Throwable e) {
			this.findings.add(Finding.failure("mpq.extract", path, e, (System.nanoTime() - start) / 1_000_000));
			return;
		}
		this.files++;
		this.bytes += blob.size;
		final Readers.Kind kind = Readers.kindOf(path);
		if (kind == Readers.Kind.NONE) {
			if (UNREAD.contains(Readers.baseName(path))) {
				this.findings.add(Finding.note(Finding.Status.INFO, "noreader", path,
						"the engine has no reader for this file"));
			}
			return;
		}
		if (blob.data == null) {
			this.findings.add(Finding.note(Finding.Status.SKIP, Readers.readerId(kind, path), path,
					"file of " + blob.size + " bytes is over the limit of " + this.env.maxReaderBytes));
			return;
		}
		this.context.references.clear();
		final long limit = kind == Readers.Kind.JASS ? this.env.readerMillis * 2 : this.env.readerMillis;
		final Finding result = stage(Readers.readerId(kind, path), path,
				() -> Readers.read(kind, path, blob.data, this.context), limit);
		if (result.status == Finding.Status.OK) {
			for (final String reference : new ArrayList<>(this.context.references)) {
				checkReference(reference, 1);
			}
		}
	}

	private void objectData(final War3Map map) {
		if (!this.env.hasObjectData || this.context.changedIds.isEmpty()) {
			return;
		}
		final Warcraft3MapRuntimeObjectData.Loading[] loading = new Warcraft3MapRuntimeObjectData.Loading[1];
		final Finding setup = stage("objdata.setup", "(object data)", () -> {
			loading[0] = map.readModificationsInSteps(null);
			return null;
		}, this.env.objectDataMillis);
		if (setup.status != Finding.Status.OK) {
			return;
		}
		final List<Warcraft3MapRuntimeObjectData.Step> steps = loading[0].getSteps();
		for (int i = 0; i < steps.size(); i++) {
			final Warcraft3MapRuntimeObjectData.Step step = steps.get(i);
			final String name = i < OBJECT_STEPS.length ? OBJECT_STEPS[i] : "step " + i;
			final Finding result = stage("objdata.step", name, () -> {
				step.run();
				return null;
			}, this.env.objectDataMillis);
			if (result.status != Finding.Status.OK) {
				this.findings.add(Finding.note(Finding.Status.SKIP, "objdata.step", "(rest)",
						"steps after \"" + name + "\" need its result"));
				return;
			}
		}
		final Warcraft3MapRuntimeObjectData data = loading[0].getResult();
		if ((data != null) && this.env.gameAssets) {
			// not under the time limit as a whole: each file it reads is
			try {
				referencesOf(map, data);
			}
			catch (final RuntimeException e) {
				this.findings.add(Finding.failure("objdata.references", "(files the changed objects name)", e, 0));
			}
		}
	}

	private void referencesOf(final War3Map map, final Warcraft3MapRuntimeObjectData data) {
		int visited = 0;
		int unlistable = 0;
		for (final String changed : new ArrayList<>(this.context.changedIds)) {
			final char kind = changed.charAt(0);
			final String id = changed.substring(2);
			final ObjectData table;
			switch (kind) {
			case 'u':
				table = data.getUnits();
				break;
			case 't':
				table = data.getItems();
				break;
			case 'd':
				table = data.getDoodads();
				break;
			case 'b':
				table = data.getDestructibles();
				break;
			case 'a':
				table = data.getAbilities();
				break;
			case 'h':
				table = data.getBuffs();
				break;
			case 'q':
				table = data.getUpgrades();
				break;
			default:
				continue;
			}
			final GameObject object = table.get(id);
			if (object == null) {
				continue;
			}
			if (++visited > this.env.maxObjectsPerMap) {
				break;
			}
			Set<String> fields;
			try {
				fields = object.keySet();
			}
			catch (final RuntimeException e) {
				if (++unlistable <= 5) {
					final Finding failure = Finding.failure("objdata.fields", kind + ":" + id, e, 0);
					this.findings.add(new Finding(failure.reader, failure.file, Finding.Status.WARN,
							failure.exception, failure.message, failure.frames, 0));
				}
				// the fields that name files, which is all that is looked for here
				fields = new LinkedHashSet<>(List.of("file", "Art", "Missileart", "Specialart", "Targetart",
						"Casterart", "Effectart", "Areaeffectart", "BuffArt", "Portrait"));
			}
			for (final String field : fields) {
				final String value = object.getField(field);
				if ((value == null) || (value.length() < 5) || (value.length() > 600)) {
					continue;
				}
				for (final String part : value.split(",")) {
					final String text = part.trim();
					final String low = text.toLowerCase(Locale.ROOT);
					if (low.endsWith(".mdl") || low.endsWith(".mdx") || low.endsWith(".blp") || low.endsWith(".tga")
							|| low.endsWith(".dds")) {
						checkReference(text, 0);
					}
				}
			}
		}
	}

	/** A file that something names: it is read from the map or the game, and a name that finds nothing is counted. */
	private void checkReference(final String name, final int depth) {
		final String path = name.replace('/', '\\');
		final String low = path.toLowerCase(Locale.ROOT);
		final String stem = low.substring(low.lastIndexOf('\\') + 1);
		if (stem.isEmpty() || stem.startsWith(".") || stem.startsWith("_.")) {
			// an empty name or the editor's "_" for no file: nothing is named
			return;
		}
		final List<String> candidates = new ArrayList<>();
		candidates.add(path);
		if (low.endsWith(".tif") || low.endsWith(".tga") || low.endsWith(".blp")) {
			// the model loader reads the .dds of a texture that a Reforged model names
			candidates.add(path.substring(0, path.length() - 4) + ".dds");
		}
		if (low.endsWith(".mdl")) {
			candidates.add(path.substring(0, path.length() - 4) + ".mdx");
		}
		else if (low.endsWith(".mdx")) {
			candidates.add(path.substring(0, path.length() - 4) + ".mdl");
		}
		else if (low.indexOf('.', Math.max(0, low.lastIndexOf('\\'))) < 0) {
			candidates.add(path + ".blp");
			candidates.add(path + ".dds");
			candidates.add(path + ".tga");
		}
		final DataSource all = this.combined;
		for (final String candidate : candidates) {
			if (this.mapContents.has(candidate)) {
				return;
			}
		}
		this.refsChecked++;
		for (final String candidate : candidates) {
			if ((all != null) && all.has(candidate)) {
				checkGameFile(all, candidate, depth);
				return;
			}
		}
		// the engine looks a texture or a model up under its other names and in the HD packages as well
		for (final String candidate : candidates) {
			final String fallback = (all == null) ? null : AssetPathFallback.find(all, candidate);
			if (fallback != null) {
				checkGameFile(all, fallback, depth);
				return;
			}
		}
		if (this.missing.add(path) && (this.missing.size() <= 8)) {
			this.findings.add(Finding.note(Finding.Status.INFO, "ref.missing", path,
					"named by the map or a model, found neither in the map nor in the game data"));
		}
	}

	private void checkGameFile(final DataSource all, final String path, final int depth) {
		final String key = path.toLowerCase(Locale.ROOT);
		if (!this.env.gameFilesChecked.add(key)) {
			return;
		}
		final Readers.Kind kind = Readers.kindOf(path);
		if (kind == Readers.Kind.NONE) {
			return;
		}
		final Readers.Context local = new Readers.Context();
		final Finding result = stage("game." + Readers.readerId(kind, path), path, () -> {
			// as the model and texture loaders read it: a data source's read() leaves its buffer at different positions
			final byte[] data;
			try (InputStream stream = all.getResourceAsStream(path)) {
				data = stream.readAllBytes();
			}
			return Readers.read(kind, path, data, local);
		}, this.env.readerMillis);
		if ((result.status == Finding.Status.OK) && (depth < 2)) {
			for (final String reference : new ArrayList<>(local.references)) {
				checkReference(reference, depth + 1);
			}
		}
	}

	static List<String> sorted(final Collection<String> names) {
		final List<String> list = new ArrayList<>(names);
		Collections.sort(list);
		return list;
	}
}
