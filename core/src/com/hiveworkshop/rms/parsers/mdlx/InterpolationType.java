package com.hiveworkshop.rms.parsers.mdlx;

public enum InterpolationType {
	DONT_INTERP("DontInterp"), LINEAR("Linear"), HERMITE("Hermite"), BEZIER("Bezier");

	public static final InterpolationType[] VALUES = values();

	private final String token;

    InterpolationType(final String token) {
		this.token = token;
	}

	public static InterpolationType getType(final int whichValue) {
		if ((whichValue < 0) || (whichValue >= VALUES.length)) {
			throw new IllegalArgumentException("Unknown interpolation type " + whichValue);
		}
		return VALUES[whichValue];
	}

	public boolean tangential() {
		return ordinal() > 1;
	}

	@Override
	public String toString() {
		return token;
	}
}
