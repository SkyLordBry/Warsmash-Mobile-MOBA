package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;

/**
 * Map files named .blp that are no texture (a model saved under a texture name, an empty minimap file): the minimap
 * and icon loaders get no texture, as for a missing file, and the terrain texture loader names the file.
 */
class NotATextureTest {
	@TempDir
	Path folder;

	private FolderDataSource data() throws IOException {
		Files.write(this.folder.resolve("war3mapMap.blp"), new byte[0]);
		Files.write(this.folder.resolve("WoodItem.blp"), new byte[] { 'M', 'D', 'L', 'X', 'V', 'E', 'R', 'S', 4, 0, 0, 0 });
		return new FolderDataSource(this.folder);
	}

	@Test
	void aFileThatIsNoTextureGivesNoTexture() throws IOException {
		final FolderDataSource data = data();
		assertNull(ImageUtils.getAnyExtensionTexture(data, "war3mapMap.blp"));
		assertNull(ImageUtils.getAnyExtensionTexture(data, "WoodItem.blp"));
	}

	@Test
	void aTerrainTextureThatIsNoImageIsNamed() throws IOException {
		final FolderDataSource data = data();
		assertThrows(IOException.class,
				() -> ImageUtils.getAnyExtensionRgbaImage(data, "WoodItem.blp", "ground texture", true));
	}
}
