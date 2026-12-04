package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

/**
 * Demolish (Robo-Goblin) and the damage-multiplier items built on it: with the chance (Data A) an attack deals a
 * multiple of its damage, by kind of target: structures (Data B), other units (Data C), heroes (Data D). A multiplier
 * of 0 leaves that kind as it is.
 */
public class CAbilityDemolish extends CAbilityPassiveSpellBase implements CUnitAttackPreDamageListener {
	private float chancePercent;
	private float buildingMultiplier;
	private float unitMultiplier;
	private float heroMultiplier;

	public CAbilityDemolish(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.chancePercent = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buildingMultiplier = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.unitMultiplier = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.heroMultiplier = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(final CSimulation simulation, final CUnit attacker,
			final AbilityTarget target, final AbilityPointTarget attackImpactLocation, final CUnitAttack attack,
			final CUnitAttackSettings settings, final CUnitAttackPreDamageListenerDamageModResult damageResult) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit != null) && !isDisabled()) {
			final float multiplier = targetUnit.isBuilding() ? this.buildingMultiplier
					: targetUnit.isHero() ? this.heroMultiplier : this.unitMultiplier;
			if ((multiplier > 0) && (multiplier != 1) && targetUnit.canBeTargetedBy(simulation, attacker,
					getTargetsAllowed()) && rolls(simulation)) {
				damageResult.addDamageMultiplier(multiplier);
			}
		}
		return new CUnitAttackEffectListenerStacking();
	}

	private boolean rolls(final CSimulation simulation) {
		if (this.chancePercent >= 100) {
			return true;
		}
		return (simulation.getCombatRandom().nextFloat() * 100) < this.chancePercent;
	}
}
