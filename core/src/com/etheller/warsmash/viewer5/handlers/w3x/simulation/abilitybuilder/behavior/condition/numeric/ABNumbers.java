package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.numeric;

/**
 * A number an ability callback did not produce (a value the ability has not stored yet) compares as 0, as an unset
 * JASS integer or real does, instead of stopping the game.
 */
final class ABNumbers {
	private ABNumbers() {
	}

	static Integer orZero(final Integer value) {
		return value == null ? Integer.valueOf(0) : value;
	}

	static Float orZero(final Float value) {
		return value == null ? Float.valueOf(0f) : value;
	}
}
