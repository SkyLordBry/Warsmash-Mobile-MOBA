package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Mine (the Goblin Land Mine): the mine hides from its enemies once the transition time has passed, is armed after
 * the activation delay and blows up (its Death Damage ability does the damage) when an enemy ground unit comes into
 * its range. Measured (1.29): it looks for enemies every half second, shows itself when it finds one and dies a
 * tenth of a second later.
 */
public class CAbilityMine extends CAbilityPassiveSpellBase {
	private static final float SCAN_INTERVAL = 0.5f;
	private static final float DETONATION_DELAY = 0.1f;

	private float activationDelay;
	private float invisibilityTransition;

	private final StateModBuff invisibility = new StateModBuff(StateModBuffType.INVISIBLE, 1);
	private boolean hidden;
	private boolean triggered;
	private int createTick;
	private int nextScanTick;

	public CAbilityMine(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.activationDelay = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.invisibilityTransition = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.createTick = game.getGameTurnTick();
		this.nextScanTick = this.createTick + CTimer.wholeSteps(SCAN_INTERVAL);
		this.hidden = false;
		this.triggered = false;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.triggered || unit.isDead() || unit.isRemovedFromGame() || game.isRemovalPending(unit)) {
			return;
		}
		final int tick = game.getGameTurnTick();
		// Measured on 1.29: the enemy has lost sight of the mine one step before the transition time is over.
		if (!this.hidden && (tick >= ((this.createTick + CTimer.wholeSteps(this.invisibilityTransition)) - 1))) {
			this.hidden = true;
			unit.addStateModBuff(this.invisibility);
			unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		}
		if (tick < this.nextScanTick) {
			return;
		}
		this.nextScanTick += CTimer.wholeSteps(SCAN_INTERVAL);
		if ((tick > (this.createTick + CTimer.wholeSteps(this.activationDelay))) && enemyInRange(game, unit)) {
			detonate(game, unit);
		}
	}

	private boolean enemyInRange(final CSimulation game, final CUnit mine) {
		final float range = getCastRange();
		final boolean[] found = new boolean[1];
		game.getWorldCollision().enumUnitsInRange(mine.getX(), mine.getY(), range, (enumUnit) -> {
			if ((enumUnit != mine) && !enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isBuilding()
					&& (enumUnit.getMovementType() != PathingGrid.MovementType.FLY) && !enumUnit.isUnitAlly(game.getPlayer(mine.getPlayerIndex()))
					&& enumUnit.canReach(mine.getX(), mine.getY(), range)) {
				found[0] = true;
				return true;
			}
			return false;
		});
		return found[0];
	}

	private void detonate(final CSimulation game, final CUnit mine) {
		this.triggered = true;
		removeInvisibility(game, mine);
		final CTimer fuse = new CTimer() {
			@Override
			public void onFire(final CSimulation simulation) {
				if (!mine.isDead() && !mine.isRemovedFromGame() && !simulation.isRemovalPending(mine)) {
					mine.kill(simulation);
				}
			}
		};
		fuse.setTimeoutTime(DETONATION_DELAY);
		fuse.start(game);
	}

	private void removeInvisibility(final CSimulation game, final CUnit unit) {
		if (this.hidden) {
			this.hidden = false;
			unit.removeStateModBuff(this.invisibility);
			unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		removeInvisibility(game, unit);
	}
}
