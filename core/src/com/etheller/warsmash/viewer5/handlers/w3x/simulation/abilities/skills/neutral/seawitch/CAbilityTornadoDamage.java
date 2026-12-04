package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Tornado Damage (the Tornado): every second each structure it may hit within the area takes Data A, or Data C when
 * it is within Data B of the tornado.
 */
public class CAbilityTornadoDamage extends CAbilityPassiveSpellBase {
	private static final CDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private static final float INTERVAL = 1.0f;

	private float damage;
	private float closeRange;
	private float closeDamage;
	private War3ID buffId;
	private int nextPulseTick;

	public CAbilityTornadoDamage(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.closeRange = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.closeDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.nextPulseTick = game.getGameTurnTick() + CTimer.wholeSteps(INTERVAL);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit source) {
		if (isDisabled() || source.isDead() || source.isHidden() || source.isPaused()) {
			// Measured on 1.29: a paused tornado does no harm, and its seconds start over when it goes on.
			this.nextPulseTick = Math.max(this.nextPulseTick, game.getGameTurnTick() + 1);
			return;
		}
		final int tick = game.getGameTurnTick();
		if (tick < this.nextPulseTick) {
			return;
		}
		this.nextPulseTick = tick + CTimer.wholeSteps(INTERVAL);
		final float area = getAreaOfEffect();
		game.getWorldCollision().enumUnitsInRange(source.getX(), source.getY(), area, (enumUnit) -> {
			if ((enumUnit == source) || !enumUnit.isBuilding() || !source.canReach(enumUnit, area)
					|| !enumUnit.canBeAreaTargetedBy(game, source, CAreaTargetVisibility.ANY, getTargetsAllowed(),
							new BooleanAbilityTargetCheckReceiver<CWidget>())) {
				return false;
			}
			final float amount = source.canReach(enumUnit, this.closeRange) ? this.closeDamage : this.damage;
			enumUnit.damage(game, source, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
					CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
			markTarget(game, enumUnit);
			return false;
		});
	}

	/** Measured on 1.29: a structure in the area carries the buff until a pulse passes it by. */
	private void markTarget(final CSimulation game, final CUnit target) {
		if (War3ID.NONE.equals(this.buffId)) {
			return;
		}
		final CAbility previous = target.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(this.buffId));
		if (previous instanceof CBuffDamageMark) {
			target.remove(game, (CBuffDamageMark) previous);
		}
		target.add(game, new CBuffDamageMark(game.getHandleIdAllocator().createId(), this.buffId, INTERVAL));
	}

	private static final class CBuffDamageMark extends CBuffTimed {
		private CBuffDamageMark(final int handleId, final War3ID alias, final float duration) {
			super(handleId, alias, alias, duration);
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		}

		@Override
		public boolean isTimedLifeBar() {
			return false;
		}

		@Override
		public boolean isPositive() {
			return false;
		}
	}
}
