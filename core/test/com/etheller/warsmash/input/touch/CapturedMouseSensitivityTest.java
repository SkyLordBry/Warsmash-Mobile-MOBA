package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CapturedMouseSensitivityTest {
	@Test
	void stepsAreParsedAndClamped() {
		assertEquals(1, CapturedMouse.parseSensitivityStep("1"));
		assertEquals(5, CapturedMouse.parseSensitivityStep(" 5 "));
		assertEquals(5, CapturedMouse.parseSensitivityStep("9"));
		assertEquals(1, CapturedMouse.parseSensitivityStep("0"));
	}

	@Test
	void missingOrBrokenValueKeepsTheDefault() {
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep(null));
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep(""));
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep("fast"));
	}
}
