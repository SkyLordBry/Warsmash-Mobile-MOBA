package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;

/**
 * A TOC file names one interface file per line; a file it names that is not there is passed over and the rest are
 * read.
 */
class TocFileTest {
	@Test
	void missingFilesArePassedOver() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf\r\nMissing.fdf\r\n\r\nB.fdf\r\nC.fdf");
		files.put("A.fdf", "Frame \"FRAME\" \"AFrame\" {\n}\n");
		files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
		files.put("C.fdf", "Frame \"FRAME\" \"CFrame\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
		assertNotNull(templates.getFrame("CFrame"));
		assertNull(templates.getFrame("Missing"));
	}

	private static final class Files implements DataSource {
		private final Map<String, byte[]> files = new HashMap<>();

		private void put(final String path, final String text) {
			this.files.put(path, text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final byte[] bytes = this.files.get(filepath);
			return bytes == null ? null : new ByteArrayInputStream(bytes);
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
			final byte[] bytes = this.files.get(path);
			return bytes == null ? null : ByteBuffer.wrap(bytes);
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(filepath);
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
