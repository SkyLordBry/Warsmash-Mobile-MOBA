package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * What an aimed skill looks like on the ground while it is dragged, read from the game's own data for the skill:
 * <ul>
 * <li>{@link Shape#NONE}: cast at once, nothing to show;</li>
 * <li>{@link Shape#AROUND}: cast at once on the area around the caster (Thunder Clap);</li>
 * <li>{@link Shape#FRONT}: cast at once on a spot in front of the caster (DotA's Shadowrazes);</li>
 * <li>{@link Shape#UNIT}: a unit in reach, the one nearest the aim;</li>
 * <li>{@link Shape#POINT}: a point in reach;</li>
 * <li>{@link Shape#AREA}: a point in reach, and the area around it;</li>
 * <li>{@link Shape#LINE}: a wave from the caster toward the aim, as wide as its area (Shockwave, Carrion Swarm).</li>
 * </ul>
 * The reach is the skill's cast range, the area its area of effect, both at its current level. Spells a map's
 * script carries out by itself say nothing of where they land; those few are listed here by their ids.
 */
final class MobileAimShape {
	enum Shape {
		NONE, AROUND, FRONT, UNIT, POINT, AREA, LINE
	}

	/** Base abilities that send a wave out in a line. */
	private final String[] lineCodes = { "AUcs", "ACcs", "AOsh", "ACsh", "ANbf", "ACbf", "AUim", "ACim" };

	/**
	 * Skills a map's script resolves by itself, as {id, distance in front, radius}. DotA 6.83d: Shadow Fiend's
	 * Shadowrazes (Z, X, C) strike 200, 450 and 700 in front of him, 250 wide.
	 */
	private final Object[][] frontSkills = { { "A0EY", 200f, 250f }, { "A0FH", 450f, 250f },
			{ "A0F0", 700f, 250f } };

	Shape shape = Shape.NONE;
	/** How far the skill reaches, 0 when unknown. */
	float range;
	/** The area it covers, 0 when none. */
	float area;
	/** For {@link Shape#FRONT}: how far in front of the caster it lands. */
	float front;

	void describe(final CSimulation game, final CUnit caster, final int playerIndex, final CAbility ability,
			final int orderId) {
		this.shape = Shape.NONE;
		this.range = 0;
		this.area = 0;
		this.front = 0;
		if ((ability == null) || (caster == null)) {
			return;
		}
		final String alias = ability.getAlias() == null ? "" : ability.getAlias().asStringValue();
		for (final Object[] front : this.frontSkills) {
			if (front[0].equals(alias)) {
				this.shape = Shape.FRONT;
				this.front = (Float) front[1];
				this.area = (Float) front[2];
				return;
			}
		}
		if (ability instanceof CAbilitySpellBase) {
			this.range = ((CAbilitySpellBase) ability).getCastRange();
		}
		else if (ability instanceof CAbilityAbilityBuilderGenericActive) {
			this.range = ((CAbilityAbilityBuilderGenericActive) ability).getCastRange();
		}
		if (ability instanceof CAbilityBlink) {
			final float maxBlink = ((CAbilityBlink) ability).getMaximumRange();
			if (maxBlink > 0) {
				this.range = maxBlink;
			}
		}
		if (ability instanceof GenericSingleIconActiveAbility) {
			final float uiArea = ((GenericSingleIconActiveAbility) ability).getUIAreaOfEffect();
			this.area = Float.isNaN(uiArea) ? 0 : uiArea;
		}
		if (ability instanceof CAbilityAbilityBuilderGenericActive) {
			this.area = Math.max(this.area, ((CAbilityAbilityBuilderGenericActive) ability).getArea());
		}
		this.range = Math.max(0, this.range);

		final BooleanAbilityTargetCheckReceiver<Void> none = BooleanAbilityTargetCheckReceiver.<Void>getInstance()
				.reset();
		ability.checkCanTargetNoTarget(game, caster, playerIndex, orderId, false, none);
		if (none.isTargetable()) {
			this.shape = this.area > 0 ? Shape.AROUND : Shape.NONE;
			return;
		}
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> point = BooleanAbilityTargetCheckReceiver
				.<AbilityPointTarget>getInstance();
		final double facing = Math.toRadians(caster.getFacing());
		final float cosFacing = (float) Math.cos(facing);
		final float sinFacing = (float) Math.sin(facing);
		// Probe beyond typical minimum-range thresholds first (e.g. Blink DataB) before falling back to unit targeting.
		final float midRange = this.range > 0 ? Math.min(this.range * 0.5f, 450f) : 300f;
		final float[] probeDistances = { 250f, midRange, 50f };
		boolean pointTargetable = false;
		for (final float probe : probeDistances) {
			if (probe <= 0f) {
				continue;
			}
			point.reset();
			ability.checkCanTarget(game, caster, playerIndex, orderId, false,
					new AbilityPointTarget(caster.getX() + (cosFacing * probe),
							caster.getY() + (sinFacing * probe)),
					point);
			if (point.isTargetable()) {
				pointTargetable = true;
				break;
			}
		}
		if (pointTargetable) {
			final War3ID code = ability.getCode();
			final String codeName = code == null ? "" : code.asStringValue();
			for (final String line : this.lineCodes) {
				if (line.equals(codeName)) {
					this.shape = Shape.LINE;
					this.area = Math.max(this.area, 100);
					return;
				}
			}
			this.shape = this.area > 0 ? Shape.AREA : Shape.POINT;
			return;
		}
		this.shape = Shape.UNIT;
	}

	/** Whether the skill can be cast on that unit now. */
	static boolean canTarget(final CSimulation game, final CUnit caster, final int playerIndex,
			final CAbility ability, final int orderId, final CWidget target) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver
				.<CWidget>getInstance().reset();
		ability.checkCanTarget(game, caster, playerIndex, orderId, false, target, receiver);
		return receiver.isTargetable();
	}

	/** Whether it is cast where the thumb lets go (a target, a point, a line), not at once. */
	boolean isAimed() {
		return (this.shape == Shape.UNIT) || (this.shape == Shape.POINT) || (this.shape == Shape.AREA)
				|| (this.shape == Shape.LINE);
	}
}
