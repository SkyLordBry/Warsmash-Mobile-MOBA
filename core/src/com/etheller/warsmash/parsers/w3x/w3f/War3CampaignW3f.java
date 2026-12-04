package com.etheller.warsmash.parsers.w3x.w3f;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * war3campaign.w3f - the information of a custom campaign (.w3n): its name and texts, the campaign screen's look, the
 * mission buttons and the maps the campaign holds.
 */
public final class War3CampaignW3f {
	/** Set in {@link #getFlags()}: the player picks the difficulty; else the campaign has one of its own. */
	public static final int FLAG_VARIABLE_DIFFICULTY = 1;
	/** Set in {@link #getFlags()}: the campaign's maps need The Frozen Throne. */
	public static final int FLAG_EXPANSION = 2;
	/** Set in a button's flags: the button shows from the start, without a script showing it. */
	public static final int BUTTON_VISIBLE = 1;
	/** Later formats put fields of their own after the interface race; never more than this many. */
	private static final int MAX_LATER_FIELDS = 16;

	/** A mission button of the campaign screen. */
	public static final class Button {
		private final int flags;
		private final String chapter;
		private final String title;
		private final String mapPath;

		public Button(final int flags, final String chapter, final String title, final String mapPath) {
			this.flags = flags;
			this.chapter = chapter;
			this.title = title;
			this.mapPath = mapPath;
		}

		public int getFlags() {
			return this.flags;
		}

		public boolean isVisibleFromStart() {
			return (this.flags & BUTTON_VISIBLE) != 0;
		}

		public String getChapter() {
			return this.chapter;
		}

		public String getTitle() {
			return this.title;
		}

		public String getMapPath() {
			return this.mapPath;
		}
	}

	private int version;
	private int campaignVersion;
	private int editorVersion;
	private String name;
	private String difficulty;
	private String author;
	private String description;
	private int flags;
	private int backgroundIndex;
	private String backgroundModel;
	private String previewImage;
	private int ambientSoundIndex;
	private String ambientSound;
	private int fogStyle;
	private float fogStart;
	private float fogEnd;
	private float fogDensity;
	/** red, green, blue, alpha */
	private final int[] fogColor = new int[4];
	private int interfaceRace;
	private List<Button> buttons = Collections.emptyList();
	private List<String> maps = Collections.emptyList();

	public War3CampaignW3f(final byte[] data) throws IOException {
		final ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
		try {
			this.version = in.getInt();
			this.campaignVersion = in.getInt();
			this.editorVersion = in.getInt();
			this.name = string(in);
			this.difficulty = string(in);
			this.author = string(in);
			this.description = string(in);
			this.flags = in.getInt();
			this.backgroundIndex = in.getInt();
			this.backgroundModel = string(in);
			this.previewImage = string(in);
			this.ambientSoundIndex = in.getInt();
			this.ambientSound = string(in);
			this.fogStyle = in.getInt();
			this.fogStart = in.getFloat();
			this.fogEnd = in.getFloat();
			this.fogDensity = in.getFloat();
			for (int i = 0; i < 4; i++) {
				this.fogColor[i] = in.get() & 0xFF;
			}
			this.interfaceRace = in.getInt();
		}
		catch (final BufferUnderflowException e) {
			throw new IOException("The campaign information ends too early", e);
		}
		// The first format lists the buttons right after the interface race. Later editors put fields of their own
		// there, which no document describes; the lists are found where they read through to the end of the file.
		final int listsAt = in.position();
		for (int skipped = 0; skipped <= MAX_LATER_FIELDS; skipped++) {
			final int at = listsAt + (skipped * 4);
			if (at > data.length) {
				break;
			}
			if (readLists(data, at)) {
				return;
			}
		}
		throw new IOException("The campaign's mission list cannot be read (format " + this.version + ")");
	}

	private boolean readLists(final byte[] data, final int at) {
		final ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
		in.position(at);
		try {
			final int buttonCount = in.getInt();
			if ((buttonCount < 0) || (buttonCount > in.remaining())) {
				return false;
			}
			final List<Button> buttons = new ArrayList<>(buttonCount);
			for (int i = 0; i < buttonCount; i++) {
				final int buttonFlags = in.getInt();
				buttons.add(new Button(buttonFlags, string(in), string(in), string(in)));
			}
			final int mapCount = in.getInt();
			if ((mapCount < 0) || (mapCount > in.remaining())) {
				return false;
			}
			final List<String> maps = new ArrayList<>(mapCount);
			for (int i = 0; i < mapCount; i++) {
				// A text before each map's path, empty in every campaign seen.
				string(in);
				maps.add(string(in));
			}
			if (in.hasRemaining()) {
				return false;
			}
			this.buttons = Collections.unmodifiableList(buttons);
			this.maps = Collections.unmodifiableList(maps);
			return true;
		}
		catch (final BufferUnderflowException | IllegalArgumentException e) {
			return false;
		}
	}

	private static String string(final ByteBuffer in) {
		final int start = in.position();
		int end = start;
		while (in.get() != 0) {
			end++;
		}
		return new String(in.array(), start, end - start, StandardCharsets.UTF_8);
	}

	public int getVersion() {
		return this.version;
	}

	public int getCampaignVersion() {
		return this.campaignVersion;
	}

	public int getEditorVersion() {
		return this.editorVersion;
	}

	public String getName() {
		return this.name;
	}

	/** The difficulty text the campaign screen shows (a campaign of fixed difficulty names its own). */
	public String getDifficulty() {
		return this.difficulty;
	}

	public String getAuthor() {
		return this.author;
	}

	public String getDescription() {
		return this.description;
	}

	public int getFlags() {
		return this.flags;
	}

	public boolean isVariableDifficulty() {
		return (this.flags & FLAG_VARIABLE_DIFFICULTY) != 0;
	}

	public boolean isExpansion() {
		return (this.flags & FLAG_EXPANSION) != 0;
	}

	/** One of the game's campaign backgrounds, or -1 for {@link #getBackgroundModel()}. */
	public int getBackgroundIndex() {
		return this.backgroundIndex;
	}

	public String getBackgroundModel() {
		return this.backgroundModel;
	}

	/** The picture the campaign shows itself with in the custom campaign list, in the campaign's files. */
	public String getPreviewImage() {
		return this.previewImage;
	}

	public int getAmbientSoundIndex() {
		return this.ambientSoundIndex;
	}

	public String getAmbientSound() {
		return this.ambientSound;
	}

	public int getFogStyle() {
		return this.fogStyle;
	}

	public float getFogStart() {
		return this.fogStart;
	}

	public float getFogEnd() {
		return this.fogEnd;
	}

	public float getFogDensity() {
		return this.fogDensity;
	}

	public int[] getFogColor() {
		return this.fogColor.clone();
	}

	/** The race whose interface the campaign screens wear: 0 human, 1 orc, 2 undead, 3 night elf; -1 for none. */
	public int getInterfaceRace() {
		return this.interfaceRace;
	}

	public List<Button> getButtons() {
		return this.buttons;
	}

	/** Every map of the campaign, those without a button too (maps that only other maps change to). */
	public List<String> getMaps() {
		return this.maps;
	}
}
