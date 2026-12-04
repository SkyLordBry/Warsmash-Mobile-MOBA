package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class ABActionPeriodicExecute implements ABAction {
	private final static int HARD_LOOP_CAP = 100;

	private List<ABAction> periodicActions;
	private ABFloatCallback delaySeconds;
	private ABBooleanCallback initialTick;

	private ABCallback unique;

	public ABActionPeriodicExecute() {
	}

	ABActionPeriodicExecute(final List<ABAction> periodicActions, final ABFloatCallback delaySeconds,
			final ABBooleanCallback initialTick) {
		this.periodicActions = periodicActions;
		this.delaySeconds = delaySeconds;
		this.initialTick = initialTick;
	}

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		double nextActiveTick = 0;
		Object u = null;
		if (this.unique != null) {
			u = this.unique.callback(game, caster, localStore, castId);
			if (localStore.containsKey(ABLocalStoreKeys.PERIODICNEXTTICK + castId + "$" + u)) {
				nextActiveTick = ((Number) localStore.get(ABLocalStoreKeys.PERIODICNEXTTICK + castId + "$" + u))
						.doubleValue();
			}
		}
		else {
			if (localStore.containsKey(ABLocalStoreKeys.PERIODICNEXTTICK + castId)) {
				nextActiveTick = ((Number) localStore.get(ABLocalStoreKeys.PERIODICNEXTTICK + castId)).doubleValue();
			}
		}

		final int currentTick = game.getGameTurnTick();
		int iter = 0;
		boolean run = true;
		while (run && (currentTick >= (int) nextActiveTick) && (iter < HARD_LOOP_CAP)) {
			final boolean wasChanneling = Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.CHANNELING));
			final float delaySeconds = this.delaySeconds.callback(game, caster, localStore, castId);
			final boolean zeroDelay = !(delaySeconds > 0);
			final double step = periodSteps(delaySeconds);
			if (nextActiveTick <= 0) {
				final boolean runInitial = (this.initialTick != null)
						&& this.initialTick.callback(game, caster, localStore, castId);
				if (runInitial || zeroDelay) {
					run = runPeriodicActions(game, caster, localStore, castId);
				}
				if (zeroDelay) {
					nextActiveTick = currentTick + 1;
					break;
				}
				nextActiveTick = currentTick + step;
			}
			else {
				run = runPeriodicActions(game, caster, localStore, castId);
				if (zeroDelay) {
					nextActiveTick = currentTick + 1;
					break;
				}
				nextActiveTick += step;
			}
			if (wasChanneling && !Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.CHANNELING))) {
				break;
			}
			iter++;
		}

		if (this.unique != null) {
			localStore.put(ABLocalStoreKeys.PERIODICNEXTTICK + castId + "$" + u, nextActiveTick);
		}
		else {
			localStore.put(ABLocalStoreKeys.PERIODICNEXTTICK + castId, nextActiveTick);
		}
	}

	private boolean runPeriodicActions(final CSimulation game, final CUnit caster,
			final Map<String, Object> localStore, final int castId) {
		if (this.periodicActions == null) {
			return true;
		}
		for (final ABAction periodicAction : this.periodicActions) {
			periodicAction.runAction(game, caster, localStore, castId);
			final Boolean brk = (Boolean) localStore.remove(ABLocalStoreKeys.BREAK);
			if ((brk != null) && brk) {
				return false;
			}
		}
		return true;
	}

	/**
	 * A period keeps its part of a step, but one that is a whole number of steps (0.65 s is 12.9999995 steps as a
	 * float) counts as exactly that, so its periods neither come a step early nor drift.
	 */
	private static double periodSteps(final float seconds) {
		if (!(seconds > 0)) {
			// no delay: the actions run once in each step, not over and over in the same step
			return 1;
		}
		final double steps = seconds / (double) WarsmashConstants.SIMULATION_STEP_TIME;
		final int whole = CTimer.wholeSteps(seconds);
		return Math.abs(steps - whole) < 1e-3 ? whole : steps;
	}

	@Override
	public void generateJassEquivalent(final int indent, final JassTextGenerator jassTextGenerator) {
		String uniquenessKeyExpression;
		if (this.unique != null) {
			uniquenessKeyExpression = "I2S(" + jassTextGenerator.getCastId() + ") + \"$\" + "
					+ this.unique.generateJassEquivalent(jassTextGenerator);
		}
		else {
			uniquenessKeyExpression = "I2S(" + jassTextGenerator.getCastId() + ")";
		}
		String initialTickExpression;
		if (this.initialTick != null) {
			initialTickExpression = this.initialTick.generateJassEquivalent(jassTextGenerator);
		}
		else {
			initialTickExpression = "false";
		}

		final StringBuilder sb = new StringBuilder();
		JassTextGenerator.Util.indent(indent, sb);
		sb.append("if PeriodicExecuteAU(");
		sb.append(jassTextGenerator.getTriggerLocalStore());
		sb.append(", ");
		sb.append(this.delaySeconds.generateJassEquivalent(jassTextGenerator));
		sb.append(", ");
		sb.append(initialTickExpression);
		sb.append(", ");
		sb.append(uniquenessKeyExpression);
		sb.append(") then");
		jassTextGenerator.println(sb.toString());
		final int childIndent = indent + 1;
		if (this.periodicActions != null) {
			for (final ABAction action : this.periodicActions) {
				action.generateJassEquivalent(childIndent, jassTextGenerator);
			}
		}
		sb.setLength(0);
		JassTextGenerator.Util.indent(indent, sb);
		sb.append("endif");
		jassTextGenerator.println(sb.toString());
	}
}
