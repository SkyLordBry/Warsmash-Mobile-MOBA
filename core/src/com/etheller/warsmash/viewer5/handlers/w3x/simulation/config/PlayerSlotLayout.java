package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;

/**
 * Player numbering of a map. A map saved by a World Editor older than 1.29 numbers its players for 12 players and 16
 * slots, with the neutral players at 12 to 15. Measured on 1.29: such a map keeps that numbering for its script and
 * its placed units while the game keeps all its slots, so Player(12) to Player(15) and Player(24) to Player(27) are the
 * same neutral players, and GetPlayerId reports 12 to 15 for them.
 */
public final class PlayerSlotLayout {
	/** The editor version of 1.29.0, the first one that saves maps for 24 players. */
	public static final int FIRST_24_PLAYER_EDITOR_VERSION = 6060;
	private static final int LEGACY_PLAYERS = 12;
	private static final int LEGACY_SLOTS = 16;
	private static final int NEUTRAL_PLAYERS = 4;
	/** Map information versions of the 1.29 editor; later formats are always saved for 24 players. */
	private static final int REIGN_OF_CHAOS_FORMAT = 18;
	private static final int FROZEN_THRONE_FORMAT = 25;
	private static final int FIRST_24_PLAYER_FORMAT = 28;

	private PlayerSlotLayout() {
	}

	/**
	 * Measured on 1.29: format 25 maps with editor 6059 use the old numbering and with 6060 or 6061 the new one; an
	 * unknown format before 28 (26) uses the old numbering whatever the editor version.
	 */
	public static boolean isLegacy(final War3MapW3i mapInfo) {
		return isLegacy(mapInfo.getVersion(), mapInfo.getEditorVersion());
	}

	static boolean isLegacy(final int format, final int editorVersion) {
		if (format >= FIRST_24_PLAYER_FORMAT) {
			return false;
		}
		final boolean knownFormat = (format == REIGN_OF_CHAOS_FORMAT) || (format == FROZEN_THRONE_FORMAT);
		return !knownFormat || (editorVersion < FIRST_24_PLAYER_EDITOR_VERSION);
	}

	/** The game's slot of a player number from the map (its script or its placed units). */
	public static int toSlot(final boolean legacy, final int maxSlots, final int number) {
		if (legacy && (number >= LEGACY_PLAYERS) && (number < LEGACY_SLOTS)) {
			return (number - LEGACY_PLAYERS) + (maxSlots - NEUTRAL_PLAYERS);
		}
		return number;
	}

	/** The player number the map's script sees for a game slot. */
	public static int toNumber(final boolean legacy, final int maxSlots, final int slot) {
		if (legacy && (slot >= (maxSlots - NEUTRAL_PLAYERS)) && (slot < maxSlots)) {
			return (slot - (maxSlots - NEUTRAL_PLAYERS)) + LEGACY_PLAYERS;
		}
		return slot;
	}

	/** The number of player slots the map's script sees (bj_MAX_PLAYER_SLOTS). */
	public static int scriptSlots(final boolean legacy, final int maxSlots) {
		return legacy ? LEGACY_SLOTS : maxSlots;
	}

	/** The number of non-neutral players the map's script sees (bj_MAX_PLAYERS). */
	public static int scriptPlayers(final boolean legacy, final int maxSlots) {
		return scriptSlots(legacy, maxSlots) - NEUTRAL_PLAYERS;
	}
}
