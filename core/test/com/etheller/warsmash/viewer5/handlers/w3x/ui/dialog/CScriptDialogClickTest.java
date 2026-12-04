package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;

/**
 * A click's triggers run while the click is handed out, and a map's dialog handler often registers the next dialog's
 * events or removes its own (Footmen Frenzy's game type dialog): the click goes to the triggers registered when it
 * came, without failing.
 */
class CScriptDialogClickTest {
	private static final class RecordingTrigger extends Trigger {
		private final String name;
		private final List<String> fired;
		private Runnable onFire;

		RecordingTrigger(final String name, final List<String> fired) {
			this.name = name;
			this.fired = fired;
		}

		@Override
		public void fire(final GlobalScope globalScope, final TriggerExecutionScope evaluateScope,
				final TriggerExecutionScope executeScope) {
			this.fired.add(this.name);
			if (this.onFire != null) {
				this.onFire.run();
			}
		}
	}

	@Test
	void dialogClickTriggersMayRegisterEventsOnTheDialog() {
		final CScriptDialog dialog = new CScriptDialog(new GlobalScope(), null, null);
		final CScriptDialogButton button = new CScriptDialogButton(null, null, "Normal", 0);
		final List<String> fired = new ArrayList<>();
		final RecordingTrigger first = new RecordingTrigger("first", fired);
		final RecordingTrigger second = new RecordingTrigger("second", fired);
		final RecordingTrigger later = new RecordingTrigger("later", fired);
		dialog.addEvent(first);
		dialog.addEvent(second);
		first.onFire = () -> dialog.addEvent(later);
		button.click(dialog);
		assertEquals(List.of("first", "second"), fired);
		fired.clear();
		first.onFire = null;
		dialog.onButtonClick(button);
		assertEquals(List.of("first", "second", "later"), fired);
	}

	@Test
	void buttonClickTriggersMayRemoveTheirEvents() {
		final CScriptDialog dialog = new CScriptDialog(new GlobalScope(), null, null);
		final CScriptDialogButton button = new CScriptDialogButton(null, null, "Normal", 0);
		final List<String> fired = new ArrayList<>();
		final RecordingTrigger first = new RecordingTrigger("first", fired);
		final RecordingTrigger second = new RecordingTrigger("second", fired);
		final var registration = button.addEvent(first);
		button.addEvent(second);
		first.onFire = registration::remove;
		button.click(dialog);
		assertEquals(List.of("first", "second"), fired);
		fired.clear();
		button.click(dialog);
		assertEquals(List.of("second"), fired);
	}
}
