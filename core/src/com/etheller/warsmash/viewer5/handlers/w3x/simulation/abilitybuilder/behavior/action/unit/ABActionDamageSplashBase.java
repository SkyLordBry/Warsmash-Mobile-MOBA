package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.enumcallbacks.ABAttackTypeCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.enumcallbacks.ABDamageTypeCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Shared implementation of the damage actions with a full radius plus reduced-damage radii. Subclasses declare the
 * JSON fields that name the base damage and each reduced radius, and how a reduced value maps to a damage amount.
 */
public abstract class ABActionDamageSplashBase implements ABAction {

	private ABUnitCallback source;
	private ABLocationCallback target;
	private ABFloatCallback fullDamageRadius;
	private ABBooleanCallback validTarget;

	private ABFloatCallback unitSpecificDamageMod;
	private ABFloatCallback maxDamage;

	private ABBooleanCallback isAttack;
	private ABBooleanCallback isRanged;
	private ABAttackTypeCallback attackType;
	private ABDamageTypeCallback damageType;

	private ABBooleanCallback ignoreLTEZero;
	private ABBooleanCallback damageInvulnerable;
	private ABBooleanCallback explodeOnDeath;
	private ABBooleanCallback onlyDamageSummons;
	private ABBooleanCallback nonlethal;

	private List<ABAction> extraActions;

	protected final void setTarget(final ABLocationCallback target) {
		this.target = target;
	}

	private static float floatOr(final ABFloatCallback cb, final float fallback, final CSimulation game,
			final CUnit caster, final Map<String, Object> localStore, final int castId) {
		if (cb == null) {
			return fallback;
		}
		final Float val = cb.callback(game, caster, localStore, castId);
		return val == null ? fallback : val.floatValue();
	}

	protected abstract ABFloatCallback baseDamageCallback();

	/** Radius that takes the full damage; the actions that have no reduced tiers name it differently. */
	protected ABFloatCallback fullRadiusCallback() {
		return fullDamageRadius;
	}

	protected abstract int tierCount();

	protected abstract ABFloatCallback tierRadiusCallback(int tier);

	protected abstract ABFloatCallback tierValueCallback(int tier);

	/** Damage dealt to a unit in the tier when no maximum damage is set. */
	protected abstract float tierDamage(float tierValue, float baseDamage);

	/** Share of the full damage that a unit in the tier receives. */
	protected abstract float tierRatio(float tierValue, float baseDamage);

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		CAttackType theAttackType = CAttackType.SPELLS;
		CDamageType theDamageType = CDamageType.MAGIC;

		final ABFloatCallback damageCb = baseDamageCallback();
		final Float damageVal = damageCb == null ? null : damageCb.callback(game, caster, localStore, castId);
		if (damageVal == null) {
			return;
		}
		final float theDamage = damageVal.floatValue();
		final CDamageFlags flags = ABDamageFlagsBuilder.build(game, caster, localStore, castId, isAttack, isRanged,
				damageInvulnerable, explodeOnDeath, onlyDamageSummons, nonlethal);

		if (this.attackType != null) {
			theAttackType = this.attackType.callback(game, caster, localStore, castId);
		}
		if (this.damageType != null) {
			theDamageType = this.damageType.callback(game, caster, localStore, castId);
		}
		if (theDamage > 0 || ignoreLTEZero == null || !ignoreLTEZero.callback(game, caster, localStore, castId)) {
			final AbilityPointTarget loc = target == null ? null : target.callback(game, caster, localStore, castId);
			if (loc == null) {
				return;
			}
			final int tiers = tierCount();
			final float pfullRad = floatOr(fullRadiusCallback(), 0f, game, caster, localStore, castId);
			final float[] tierRad = new float[tiers];
			final float[] tierValue = new float[tiers];
			final float theMaxDamage = floatOr(this.maxDamage, 0f, game, caster, localStore, castId);
			CUnit theSource = caster;
			for (int i = 0; i < tiers; i++) {
				tierRad[i] = floatOr(tierRadiusCallback(i), 0f, game, caster, localStore, castId);
			}
			for (int i = 0; i < tiers; i++) {
				tierValue[i] = floatOr(tierValueCallback(i), 0f, game, caster, localStore, castId);
			}
			if (this.source != null) {
				theSource = this.source.callback(game, caster, localStore, castId);
			}

			final float fullRad = pfullRad;
			final CAttackType ftheAttackType = theAttackType;
			final CDamageType ftheDamageType = theDamageType;
			final CUnit ftheSource = theSource;
			final float baseDamage = theDamage;
			float maxRad = pfullRad;
			for (int i = 0; i < tiers; i++) {
				maxRad = Math.max(maxRad, tierRad[i]);
			}

			if (theMaxDamage > 0) {
				final List<CUnit> fullhits = new ArrayList<>();
				final List<List<CUnit>> tierhits = new ArrayList<>();
				final float[] ratio = new float[tiers];
				for (int i = 0; i < tiers; i++) {
					tierhits.add(new ArrayList<>());
					ratio[i] = tierRatio(tierValue[i], baseDamage);
				}
				final List<Float> counts = new ArrayList<>();
				game.getWorldCollision().enumUnitsInRange(loc.getX(), loc.getY(), maxRad, new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit enumUnit) {
						localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, enumUnit);
						if (validTarget == null || validTarget.callback(game, caster, localStore, castId)) {
							if (enumUnit.canReach(loc, fullRad)) {
								fullhits.add(enumUnit);
								counts.add(1f);
							} else {
								for (int i = 0; i < tiers; i++) {
									if (enumUnit.canReach(loc, tierRad[i])) {
										tierhits.get(i).add(enumUnit);
										counts.add(ratio[i]);
										break;
									}
								}
							}
						}
						localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);
						return false;
					}
				});

				// the maximum is shared by the units; a modifier such as a building's reduction applies after it
				float count = 0;
				for (float c : counts) {
					count += c;
				}
				final float damPerTar = baseDamage * count > theMaxDamage ? theMaxDamage / count : baseDamage;

				for (CUnit hit : fullhits) {
					localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, hit);
					runExtraActions(game, caster, localStore, castId);
					final float mod = floatOr(unitSpecificDamageMod, 1f, game, caster, localStore, castId);
					hit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
							CWeaponSoundTypeJass.WHOKNOWS.name(), damPerTar * mod);
				}
				for (int i = 0; i < tiers; i++) {
					for (CUnit hit : tierhits.get(i)) {
						localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, hit);
						runExtraActions(game, caster, localStore, castId);
						final float mod = floatOr(unitSpecificDamageMod, 1f, game, caster, localStore, castId);
						hit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
								CWeaponSoundTypeJass.WHOKNOWS.name(), damPerTar * ratio[i] * mod);
					}
				}
				localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);

			} else {
				game.getWorldCollision().enumUnitsInRange(loc.getX(), loc.getY(), maxRad, new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit enumUnit) {
						localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, enumUnit);
						if (validTarget == null || validTarget.callback(game, caster, localStore, castId)) {
							float amount = 0;
							boolean reached = false;
							if (enumUnit.canReach(loc, fullRad)) {
								amount = baseDamage;
								reached = true;
							} else {
								for (int i = 0; i < tiers; i++) {
									if (enumUnit.canReach(loc, tierRad[i])) {
										amount = tierDamage(tierValue[i], baseDamage);
										reached = true;
										break;
									}
								}
							}
							if (reached) {
								runExtraActions(game, caster, localStore, castId);
								final float mod = floatOr(unitSpecificDamageMod, 1f, game, caster, localStore, castId);
								enumUnit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
										CWeaponSoundTypeJass.WHOKNOWS.name(), amount * mod);
							}
						}
						localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);
						return false;
					}
				});
			}
		}
	}

	private void runExtraActions(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		if (extraActions != null) {
			for (ABAction action : extraActions) {
				action.runAction(game, caster, localStore, castId);
			}
		}
	}
}
