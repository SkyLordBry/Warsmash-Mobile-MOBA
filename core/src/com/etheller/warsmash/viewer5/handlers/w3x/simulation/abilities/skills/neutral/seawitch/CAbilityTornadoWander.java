package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Tornado Wander: the tornado never stands; it walks straight legs in random directions, each up to the cast range
 * long, without leaving the area around the place where it came.
 */
public class CAbilityTornadoWander extends CAbilityPassiveSpellBase {
	private boolean started;
	private float originX;
	private float originY;

	public CAbilityTornadoWander(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.started = false;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (isDisabled() || unit.isDead() || unit.isMovementDisabled()) {
			return;
		}
		if (!this.started) {
			this.started = true;
			this.originX = unit.getX();
			this.originY = unit.getY();
		}
		if ((unit.getCurrentBehavior() != null) && !(unit.getCurrentBehavior() instanceof CBehaviorStop)) {
			return;
		}
		final float angle = game.getSeededRandom().nextFloat() * (float) Math.PI * 2.f;
		final float length = game.getSeededRandom().nextFloat() * getCastRange();
		float x = unit.getX() + (float) (StrictMath.cos(angle) * length);
		float y = unit.getY() + (float) (StrictMath.sin(angle) * length);
		final float area = getAreaOfEffect();
		final double fromOrigin = StrictMath.hypot(x - this.originX, y - this.originY);
		if ((area > 0) && (fromOrigin > area)) {
			// A leg that would leave the area turns back towards the place the tornado came from.
			x = this.originX + (float) (((x - this.originX) * area) / fromOrigin);
			y = this.originY + (float) (((y - this.originY) * area) / fromOrigin);
		}
		unit.order(game, OrderIds.move, new AbilityPointTarget(x, y));
	}
}
