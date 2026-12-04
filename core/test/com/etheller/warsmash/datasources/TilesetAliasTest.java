package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A file the game data aliases (Cliff0 is Cliff0Legacy) comes from the folder of the map's tileset when that has the
 * aliased file, not from the game's base folder that the data below the folder answers an alias with.
 */
class TilesetAliasTest {
	private static final String ALIASES = "[{\"src\":\"ReplaceableTextures/Cliff/Cliff0.blp\","
			+ "\"dest\":\"ReplaceableTextures/Cliff/Cliff0Legacy.blp\",\"assetType\":\"Texture\"}]";
	private static final String ASKED = "replaceabletextures\\cliff\\cliff0.dds";
	private static final String LEGACY = "replaceabletextures\\cliff\\cliff0legacy.dds";

	@Test
	void tilesetFileWinsOverTheBaseFileOfAnAlias() throws IOException {
		final Map<String, String> files = new HashMap<>();
		files.put("filealiases.json", ALIASES);
		files.put(LEGACY, "base");
		files.put("_tilesets\\n.w3mod\\" + LEGACY, "northrend");
		final CompoundDataSource game = new CompoundDataSource(Arrays.<DataSource>asList(new Files(files)));
		final SubdirDataSource tileset = new SubdirDataSource(game, "_tilesets\\n.w3mod\\", game::aliasOf);
		final CompoundDataSource all = new CompoundDataSource(Arrays.<DataSource>asList(game, tileset));

		assertTrue(all.has(ASKED));
		assertEquals("northrend", text(all.read(ASKED)));
		assertEquals(ASKED, all.findFirst(ASKED));
	}

	@Test
	void withoutTilesetFileTheBaseFileAnswers() throws IOException {
		final Map<String, String> files = new HashMap<>();
		files.put("filealiases.json", ALIASES);
		files.put(LEGACY, "base");
		final CompoundDataSource game = new CompoundDataSource(Arrays.<DataSource>asList(new Files(files)));
		final SubdirDataSource tileset = new SubdirDataSource(game, "_tilesets\\n.w3mod\\", game::aliasOf);
		final CompoundDataSource all = new CompoundDataSource(Arrays.<DataSource>asList(game, tileset));

		assertEquals("base", text(all.read(ASKED)));
	}

	private static String text(final ByteBuffer buffer) {
		final byte[] bytes = new byte[buffer.remaining()];
		buffer.get(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private static final class Files implements DataSource {
		private final Map<String, String> files;

		Files(final Map<String, String> files) {
			this.files = files;
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(filepath);
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final String content = this.files.get(filepath);
			return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final String content = this.files.get(path);
			return content == null ? null : ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
