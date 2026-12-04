package com.etheller.interpreter.ast.scope.trigger;

public abstract class RemovableTriggerEvent {
	public RemovableTriggerEvent(final Trigger t) {
		if (t != null)
			t.addEvent(this);
	}

	public abstract void remove();

//	RemovableTriggerEvent DO_NOTHING = new RemovableTriggerEvent() {
//		@Override
//		public void remove() {
//		}
//	};

	public static RemovableTriggerEvent doNothing(final Trigger trigger) {
		return new DoNothing(trigger);
	}

	private static final class DoNothing extends RemovableTriggerEvent {
		private DoNothing(final Trigger trigger) {
			super(trigger);
		}

		@Override
		public void remove() {
		}
	}
}
