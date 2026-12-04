package com.etheller.warsmash.desktop.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.LauncherImages;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.StringBundle;

/**
 * The launcher's art on the desktop: the same files of the game data the Android launcher prepares into its cache,
 * read straight from the data source into textures when first drawn.
 */
final class LauncherArt {
	private static final String CHARACTERS = FreeTypeFontGenerator.DEFAULT_CHARS
			+ "\u00b7\u2026\u2013\u2014\u203a\u2039\u00a9\u00ae\u00b0\u00d7\u2022\u2019\u201c\u201d\u00e9\u00f6\u00fc";

	/** A frame cut into its nine parts; the middle may be absent. */
	static final class Frame {
		final TextureRegion[] parts = new TextureRegion[9];
		final boolean centre;

		Frame(final Texture texture, final int slice, final boolean centre) {
			this.centre = centre;
			final int[] xs = { 0, slice, texture.getWidth() - slice, texture.getWidth() };
			final int[] ys = { 0, slice, texture.getHeight() - slice, texture.getHeight() };
			for (int row = 0; row < 3; row++) {
				for (int column = 0; column < 3; column++) {
					final TextureRegion part = new TextureRegion(texture, xs[column], ys[row],
							xs[column + 1] - xs[column], ys[row + 1] - ys[row]);
					part.flip(false, true);
					this.parts[(row * 3) + column] = part;
				}
			}
		}
	}

	/** Stands for the data's own font among the font generators. */
	private static final String LANGUAGE_FONT = "language";
	/** Fonts of the bold face are kept under their size plus this. */
	private static final int BOLD_KEY = 1 << 16;
	/** Stands for the wide font, which draws the text the skin's Latin fonts have no signs for. */
	private static final String WIDE_FONT = "wide";
	private static final int WIDE_KEY = 1 << 17;
	/** Last resort for the wide font where the game data lacks it: files of the system with Chinese and Korean. */
	private static final String[] SYSTEM_WIDE_FONTS = { "C:/Windows/Fonts/msyh.ttc", "C:/Windows/Fonts/malgun.ttf",
			"C:/Windows/Fonts/msjh.ttc", "/System/Library/Fonts/PingFang.ttc",
			"/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
			"/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc" };

	final boolean reforged;
	private final DataSource data;
	private final Map<String, SkinArt.Item> items = new HashMap<>();
	private final Map<String, TextureRegion> images = new HashMap<>();
	private final Map<String, Frame> frames = new HashMap<>();
	private final Map<Integer, BitmapFont> fonts = new HashMap<>();
	private final Map<String, Texture> owned = new HashMap<>();
	private final Map<String, FreeTypeFontGenerator> generators = new HashMap<>();
	private Map<String, String> missionPictures;
	/** The font file the data's own skin names where it is not Friz Quadrata; empty for none, null until read. */
	private String languageFont;
	/** While set, the pictures made are made without colour and darker. */
	private boolean muting;

	LauncherArt(final DataSource data, final boolean reforged) {
		this.data = data;
		this.reforged = reforged;
		for (final SkinArt.Item item : SkinArt.items(reforged)) {
			this.items.put(item.name, item);
		}
	}

	DataSource data() {
		return this.data;
	}

	boolean has(final String name) {
		return image(name) != null;
	}

	/** A picture of the skin by its launcher name; null when the game data lacks it. */
	TextureRegion image(final String name) {
		if (this.images.containsKey(name)) {
			return this.images.get(name);
		}
		TextureRegion region = null;
		final SkinArt.Item item = this.items.get(name);
		if (item != null) {
			try {
				final Texture texture = load(item);
				if (texture != null) {
					region = new TextureRegion(texture);
					region.flip(false, true);
				}
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("Unable to read " + item.path, e);
			}
		}
		this.images.put(name, region);
		return region;
	}

	/** A picture of the skin without its colours and darkened, for what cannot be chosen yet; null when missing. */
	TextureRegion muted(final String name) {
		final String key = "muted:" + name;
		if (this.images.containsKey(key)) {
			return this.images.get(key);
		}
		TextureRegion region = null;
		final SkinArt.Item item = this.items.get(name);
		if (item != null) {
			this.muting = true;
			try {
				final Texture texture = load(item);
				if (texture != null) {
					region = new TextureRegion(texture);
					region.flip(false, true);
				}
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("Unable to read " + item.path, e);
			}
			finally {
				this.muting = false;
			}
		}
		this.images.put(key, region);
		return region;
	}

	/** A framing picture cut into nine parts: edge files and Reforged frames with their slice. */
	Frame frame(final String name) {
		if (this.frames.containsKey(name)) {
			return this.frames.get(name);
		}
		Frame frame = null;
		final SkinArt.Item item = this.items.get(name);
		final TextureRegion image = image(name);
		if ((item != null) && (image != null)) {
			final Texture texture = image.getTexture();
			if (item.kind == SkinArt.Kind.EDGE) {
				frame = new Frame(texture, texture.getWidth() / 3, true);
			}
			else {
				final int slice = item.slice > 0 ? item.slice : 32;
				frame = new Frame(texture,
						Math.min(slice, Math.min(texture.getWidth(), texture.getHeight()) / 3), item.centre);
			}
		}
		this.frames.put(name, frame);
		return frame;
	}

	private Texture load(final SkinArt.Item item) throws IOException {
		switch (item.kind) {
		case PLAIN:
			return texture(LauncherImages.decode(this.data, item.path));
		case EDGE: {
			final ArgbImage edge = LauncherImages.decode(this.data, item.path);
			return edge == null ? null : texture(LauncherImages.edgeNine(edge));
		}
		case HOLDER: {
			final ArgbImage border = LauncherImages.decode(this.data, item.path);
			return border == null ? null : texture(LauncherImages.holder(border));
		}
		case TILES:
			return texture(LauncherImages.tiles(this.data, item.path));
		case WEB:
			return encoded(item.path);
		default:
			return null;
		}
	}

	/** A PNG or JPEG of the game data. */
	private Texture encoded(final String path) throws IOException {
		if (!this.data.has(path)) {
			return null;
		}
		final byte[] bytes;
		try (InputStream in = this.data.getResourceAsStream(path)) {
			if (in == null) {
				return null;
			}
			bytes = LauncherImages.bytes(in);
		}
		final Pixmap pixmap = new Pixmap(bytes, 0, bytes.length);
		try {
			if (this.muting) {
				mute(pixmap);
			}
			return own(path, new Texture(pixmap, false));
		}
		finally {
			pixmap.dispose();
		}
	}

	private static void mute(final Pixmap pixmap) {
		pixmap.setBlending(Pixmap.Blending.None);
		for (int y = 0; y < pixmap.getHeight(); y++) {
			for (int x = 0; x < pixmap.getWidth(); x++) {
				final int rgba = pixmap.getPixel(x, y);
				final int grey = Math.round(((((rgba >>> 24) & 0xFF) * 0.299f) + (((rgba >> 16) & 0xFF) * 0.587f)
						+ (((rgba >> 8) & 0xFF) * 0.114f)) * 0.8f);
				pixmap.drawPixel(x, y, (grey << 24) | (grey << 16) | (grey << 8) | (rgba & 0xFF));
			}
		}
	}

	private Texture own(final String key, final Texture texture) {
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		final Texture old = this.owned.put(key + "#" + System.identityHashCode(texture), texture);
		if (old != null) {
			old.dispose();
		}
		return texture;
	}

	Texture texture(final ArgbImage image) {
		if (image == null) {
			return null;
		}
		final Pixmap pixmap = new Pixmap(image.getWidth(), image.getHeight(), Pixmap.Format.RGBA8888);
		final int[] pixels = LauncherImages.pixels(image);
		final ByteBuffer rgba = pixmap.getPixels();
		rgba.position(0);
		for (final int argb : pixels) {
			rgba.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
		}
		rgba.position(0);
		try {
			if (this.muting) {
				mute(pixmap);
			}
			return own("image", new Texture(pixmap, false));
		}
		finally {
			pixmap.dispose();
		}
	}

	/** A picture made from pixels, owned until the art goes. */
	TextureRegion region(final ArgbImage image) {
		final Texture texture = texture(image);
		if (texture == null) {
			return null;
		}
		final TextureRegion region = new TextureRegion(texture);
		region.flip(false, true);
		return region;
	}

	/** A Reforged picture by its data path, or a classic one without extension. */
	TextureRegion picture(final String path) {
		final String key = "picture:" + path;
		if (this.images.containsKey(key)) {
			return this.images.get(key);
		}
		TextureRegion region = null;
		try {
			final Texture texture = path.toLowerCase(Locale.ROOT).endsWith(".jpg")
					|| path.toLowerCase(Locale.ROOT).endsWith(".png") ? encoded(path)
							: texture(LauncherImages.decode(this.data, path));
			if (texture != null) {
				region = new TextureRegion(texture);
				region.flip(false, true);
			}
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read " + path, e);
		}
		this.images.put(key, region);
		return region;
	}

	TextureRegion portrait(final int index) {
		return image(SkinArt.portraitFile(index));
	}

	/** The Reforged mission pictures of the game data, keyed by their path below the mission folder. */
	Map<String, String> missionPictures() {
		if (this.missionPictures == null) {
			this.missionPictures = new LinkedHashMap<>();
			final Collection<String> listed = this.data.getListfile();
			if (listed != null) {
				for (final String listedPath : listed) {
					final String path = listedPath.replace('/', '\\');
					final String lower = path.toLowerCase(Locale.ROOT);
					if (CampaignChoice.missionPicture(lower)) {
						this.missionPictures.put(lower.substring(SkinArt.MISSION_FOLDER.length()), path);
					}
				}
			}
		}
		return this.missionPictures;
	}

	/**
	 * The game's font at a size in screen pixels, made once per size: the text font, or MasterFontBold of the Reforged
	 * interface for headings and names (the text font where the data lacks it).
	 */
	BitmapFont font(final int pixels, final boolean bold) {
		return font(pixels, bold, null);
	}

	/**
	 * As {@link #font(int, boolean)}, for a text: one with Chinese, Japanese or Korean signs, or signs the skin's own
	 * font lacks (Cyrillic in the Classic font), is set in the game data's global font (the system's where the data
	 * lacks it) when the skin's own font is a Latin one.
	 */
	BitmapFont font(final int pixels, final boolean bold, final String text) {
		final boolean wide = (text != null) && !fontName(bold).equals(LANGUAGE_FONT)
				&& (needsWide(text) || lacksSigns(generator(bold), text));
		final int size = Math.max(6, Math.min(400, pixels)) + (wide ? WIDE_KEY : bold ? BOLD_KEY : 0);
		BitmapFont font = this.fonts.get(size);
		if (font == null) {
			final FreeTypeFontGenerator generator = wide ? wideGenerator() : generator(bold);
			if (wide && (generator == null)) {
				return font(pixels, bold, null);
			}
			if (generator == null) {
				font = new BitmapFont(true);
			}
			else {
				final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
				parameter.size = size & (BOLD_KEY - 1);
				parameter.flip = true;
				parameter.characters = CHARACTERS;
				// Names and strings of the data may use signs the preset lacks (Chinese, Korean, Cyrillic).
				parameter.incremental = true;
				parameter.minFilter = Texture.TextureFilter.Linear;
				parameter.magFilter = Texture.TextureFilter.Linear;
				font = generator.generateFont(parameter);
				// A sign the font lacks is left out rather than drawn as a box.
				font.getData().missingGlyph = null;
			}
			font.setUseIntegerPositions(false);
			this.fonts.put(size, font);
		}
		return font;
	}

	/** Whether a text has signs of the Han, Hangul or kana scripts, which the skin's Latin fonts lack. */
	static boolean needsWide(final CharSequence text) {
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			if (((c >= 0x1100) && (c <= 0x11FF)) || ((c >= 0x2E80) && (c <= 0xA4CF)) || ((c >= 0xAC00) && (c <= 0xD7FF))
					|| ((c >= 0xF900) && (c <= 0xFAFF)) || ((c >= 0xFE30) && (c <= 0xFE4F))
					|| ((c >= 0xFF00) && (c <= 0xFFEF))) {
				return true;
			}
		}
		return false;
	}

	private static boolean lacksSigns(final FreeTypeFontGenerator generator, final CharSequence text) {
		if (generator == null) {
			return false;
		}
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			if ((c >= 0x80) && !Character.isWhitespace(c) && !generator.hasGlyph(c)) {
				return true;
			}
		}
		return false;
	}

	private FreeTypeFontGenerator wideGenerator() {
		if (!this.generators.containsKey(WIDE_FONT)) {
			FreeTypeFontGenerator generator = null;
			try {
				final String path = pathOf(SkinArt.FONT_GLOBAL);
				if ((path != null) && this.data.has(path)) {
					generator = new FreeTypeFontGenerator(new DataSourceFileHandle(this.data, path));
				}
				for (int i = 0; (generator == null) && (i < SYSTEM_WIDE_FONTS.length); i++) {
					final FileHandle file = Gdx.files.absolute(SYSTEM_WIDE_FONTS[i]);
					if (file.exists()) {
						generator = new FreeTypeFontGenerator(file);
					}
				}
			}
			catch (final RuntimeException e) {
				LauncherLog.w("Unable to read the wide font", e);
			}
			this.generators.put(WIDE_FONT, generator);
		}
		return this.generators.get(WIDE_FONT);
	}

	private FreeTypeFontGenerator generator(final boolean bold) {
		final String name = fontName(bold);
		if (!this.generators.containsKey(name)) {
			FreeTypeFontGenerator generator = null;
			final String path = name.equals(LANGUAGE_FONT) ? this.languageFont : pathOf(name);
			try {
				if ((path != null) && this.data.has(path)) {
					generator = new FreeTypeFontGenerator(new DataSourceFileHandle(this.data, path));
				}
			}
			catch (final RuntimeException e) {
				LauncherLog.w("Unable to read the font", e);
			}
			this.generators.put(name, generator);
		}
		return this.generators.get(name);
	}

	private String pathOf(final String name) {
		final SkinArt.Item item = this.items.get(name);
		return item == null ? null : item.path;
	}

	/**
	 * The skin's font file: the one the game's own skin names when it is not one of the launcher's Latin fonts (they
	 * have no Chinese, Korean or Cyrillic signs), else the Reforged interface's where the game data has it, else Friz
	 * Quadrata.
	 */
	private String fontName(final boolean bold) {
		if (languageFont().length() > 0) {
			return LANGUAGE_FONT;
		}
		final String own = bold ? SkinArt.FONT_BOLD : SkinArt.FONT_MASTER;
		if (this.reforged && this.items.containsKey(own) && this.data.has(this.items.get(own).path)) {
			return own;
		}
		return SkinArt.FONT;
	}

	/** Whether a font file is one the launcher's skin uses for Latin text, which the data's skin may name as well. */
	private static boolean isLatinFont(final String path) {
		for (final SkinArt.Item item : SkinArt.items(true)) {
			if ((SkinArt.FONT.equals(item.name) || SkinArt.FONT_MASTER.equals(item.name)
					|| SkinArt.FONT_BOLD.equals(item.name)) && item.path.equalsIgnoreCase(path)) {
				return true;
			}
		}
		return false;
	}

	private String languageFont() {
		if (this.languageFont == null) {
			this.languageFont = "";
			try (InputStream stream = this.data.getResourceAsStream("UI\\war3skins.txt")) {
				final DataTable skins = new DataTable(StringBundle.EMPTY);
				skins.readTXT(stream, true);
				final Element defaults = skins.get("Default");
				final String font = defaults == null ? null : defaults.getField("MasterFont");
				if ((font != null) && !font.isEmpty() && !isLatinFont(font) && this.data.has(font)) {
					this.languageFont = font;
				}
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("Unable to read the skin's font", e);
			}
		}
		return this.languageFont;
	}

	/** Fonts are made for a scale; a new scale makes them again. */
	void dropFonts() {
		for (final BitmapFont font : this.fonts.values()) {
			font.dispose();
		}
		this.fonts.clear();
	}

	void dispose() {
		dropFonts();
		for (final FreeTypeFontGenerator generator : this.generators.values()) {
			if (generator != null) {
				generator.dispose();
			}
		}
		this.generators.clear();
		for (final Texture texture : this.owned.values()) {
			texture.dispose();
		}
		this.owned.clear();
		this.images.clear();
		this.frames.clear();
	}
}
