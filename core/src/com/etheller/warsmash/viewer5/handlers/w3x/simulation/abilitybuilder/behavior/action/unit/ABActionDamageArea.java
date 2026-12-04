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

public class ABActionDamageArea implements ABAction {

	private ABUnitCallback source;
	private ABLocationCallback target;
	private ABFloatCallback radius;
	private ABFloatCallback damage;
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

	public ABActionDamageArea() {
	}

	ABActionDamageArea(final ABFloatCallback damage, final ABLocationCallback target) {
		this.damage = damage;
		this.target = target;
	}

	private static float floatOrZero(final ABFloatCallback cb, final CSimulation game, final CUnit caster,
			final Map<String, Object> localStore, final int castId) {
		if (cb == null) {
			return 0f;
		}
		final Float val = cb.callback(game, caster, localStore, castId);
		return val == null ? 0f : val.floatValue();
	}

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		CAttackType theAttackType = CAttackType.SPELLS;
		CDamageType theDamageType = CDamageType.MAGIC;

		final Float damageVal = this.damage == null ? null : this.damage.callback(game, caster, localStore, castId);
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
			final float pfullRad = floatOrZero(this.radius, game, caster, localStore, castId);
			final float theMaxDamage = floatOrZero(this.maxDamage, game, caster, localStore, castId);
			CUnit theSource = caster;
			if (this.source != null) {
				theSource = this.source.callback(game, caster, localStore, castId);
			}

			final CAttackType ftheAttackType = theAttackType;
			final CDamageType ftheDamageType = theDamageType;
			final CUnit ftheSource = theSource;
			final float baseDamage = theDamage;

			if (theMaxDamage > 0) {
				List<CUnit> hits = new ArrayList<>();
				List<Float> counts = new ArrayList<>();
				game.getWorldCollision().enumUnitsInRange(loc.getX(), loc.getY(), pfullRad, new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit enumUnit) {
						localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, enumUnit);
						if (validTarget == null || validTarget.callback(game, caster, localStore, castId)) {
							hits.add(enumUnit);
							if (unitSpecificDamageMod != null) {
								final Float mod = unitSpecificDamageMod.callback(game, caster, localStore, castId);
								counts.add(mod == null ? 1f : mod);
							} else {
								counts.add(1f);
							}
						}
						localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);
						return false;
					}
				});

				float count = 0;
				for (float c : counts) {
					count += c;
				}
				float damPerTar = baseDamage * count > theMaxDamage ? theMaxDamage / count : baseDamage;
				for (CUnit hit : hits) {
					localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, hit);
					if (extraActions != null) {
						for (ABAction action : extraActions) {
							action.runAction(game, caster, localStore, castId);
						}
					}
					if (unitSpecificDamageMod != null) {
						final Float mod = unitSpecificDamageMod.callback(game, caster, localStore, castId);
						hit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
								CWeaponSoundTypeJass.WHOKNOWS.name(),
								damPerTar * (mod == null ? 1f : mod.floatValue()));
					} else {
						hit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
								CWeaponSoundTypeJass.WHOKNOWS.name(), damPerTar);
					}
					localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);
				}

			} else {
				game.getWorldCollision().enumUnitsInRange(loc.getX(), loc.getY(), pfullRad, new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit enumUnit) {
						localStore.put(ABLocalStoreKeys.ENUMUNIT + castId, enumUnit);
						if (validTarget == null || validTarget.callback(game, caster, localStore, castId)) {
							if (extraActions != null) {
								for (ABAction action : extraActions) {
									action.runAction(game, caster, localStore, castId);
								}
							}
							if (unitSpecificDamageMod != null) {
								final Float mod = unitSpecificDamageMod.callback(game, caster, localStore, castId);
								enumUnit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
										CWeaponSoundTypeJass.WHOKNOWS.name(),
										baseDamage * (mod == null ? 1f : mod.floatValue()));
							} else {
								enumUnit.damage(game, ftheSource, flags, ftheAttackType, ftheDamageType,
										CWeaponSoundTypeJass.WHOKNOWS.name(), baseDamage);
							}
						}
						localStore.remove(ABLocalStoreKeys.ENUMUNIT + castId);
						return false;
					}
				});
			}

		}
	}

}
