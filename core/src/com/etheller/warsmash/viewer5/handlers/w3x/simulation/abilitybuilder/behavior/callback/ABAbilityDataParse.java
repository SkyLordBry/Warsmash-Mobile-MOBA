package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback;

/**
 * Reads a number from an ability data cell the way the game does: an empty or missing cell is 0, and so are the "-"
 * and "_" placeholders. Map optimizers drop every 0 cell from the tables they ship, so empty cells are common there.
 */
public final class ABAbilityDataParse {
	private ABAbilityDataParse() {
	}

	private static boolean isEmpty(final String data) {
		if (data == null) {
			return true;
		}
		final String trimmed = data.trim();
		return trimmed.isEmpty() || "-".equals(trimmed) || "_".equals(trimmed);
	}

	public static int parseInt(final String data) {
		if (isEmpty(data)) {
			return 0;
		}
		final String trimmed = data.trim();
		try {
			return Integer.parseInt(trimmed);
		}
		catch (final NumberFormatException e) {
			// a whole number written as a real ("1.0")
			return (int) Float.parseFloat(trimmed);
		}
	}

	public static float parseFloat(final String data) {
		if (isEmpty(data)) {
			return 0f;
		}
		return Float.parseFloat(data.trim());
	}
}
