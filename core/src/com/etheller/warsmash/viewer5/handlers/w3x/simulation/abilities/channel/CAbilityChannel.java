package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Channel (ANcl), the empty spell maps build their own spells on: it does nothing itself, and the map's triggers do
 * the work on its spell events. As in the original it takes its target type, order, visibility and channel time from
 * its data:
 * <ul>
 * <li>DataA, Follow Through Time: how long the caster channels after the effect (0: the spell ends at once);</li>
 * <li>DataB, Target Type: 0 none, 1 unit, 2 point, 3 unit or point;</li>
 * <li>DataC, Options: 1 visible (has a button), 2 area target, 4 physical spell, 8 universal spell;</li>
 * <li>DataD, Art Duration;</li>
 * <li>DataF, Base Order ID: the order name the spell is cast with, so that several Channel spells on one unit each
 * answer their own order.</li>
 * </ul>
 * Mana, cooldown, range, casting time and the spell events come from the spell base, as for any spell.
 */
public class CAbilityChannel extends CAbilitySpellBase {
	private static final int TARGET_NONE = 0;
	private static final int TARGET_UNIT = 1;
	private static final int TARGET_POINT = 2;
	private static final int TARGET_UNIT_OR_POINT = 3;
	private static final int OPTION_VISIBLE = 1;
	private static final int OPTION_PHYSICAL = 4;
	private static final int OPTION_UNIVERSAL = 8;

	private CBehaviorTargetSpellBase targetBehavior;
	private CBehaviorNoTargetSpellBase noTargetBehavior;
	private float followThroughTime;
	private int targetType;
	private int options = OPTION_VISIBLE;
	private float artDuration;
	private int baseOrderId = OrderIds.channel;
	private int channelEndTick;

	public CAbilityChannel(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.baseOrderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.followThroughTime = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.targetType = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_B + level, 0);
		this.options = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
		this.artDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		final String orderString = worldEditorAbility.getFieldAsString(AbilityFields.DATA_F + level, 0);
		int orderId = 0;
		if ((orderString != null) && !orderString.isEmpty() && !"_".equals(orderString)) {
			orderId = OrderIdUtils.getOrderId(orderString.trim());
		}
		this.baseOrderId = orderId != 0 ? orderId : OrderIds.channel;
		setIconShowing((this.options & OPTION_VISIBLE) != 0);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.targetBehavior = new CBehaviorTargetSpellBase(unit, this);
		this.noTargetBehavior = new CBehaviorNoTargetSpellBase(unit, this);
	}

	private boolean acceptsUnits() {
		return (this.targetType == TARGET_UNIT) || (this.targetType == TARGET_UNIT_OR_POINT);
	}

	private boolean acceptsPoints() {
		return (this.targetType == TARGET_POINT) || (this.targetType == TARGET_UNIT_OR_POINT);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return acceptsUnits() ? this.targetBehavior.reset(game, target) : null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return acceptsPoints() ? this.targetBehavior.reset(game, point) : null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return this.targetType == TARGET_NONE ? this.noTargetBehavior.reset() : null;
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (!acceptsUnits()) {
			receiver.orderIdNotAccepted();
			return;
		}
		if (target.canBeTargetedBy(game, unit, getTargetsAllowed(), receiver)) {
			if (!unit.isMovementDisabled() || unit.canReach(target, getCastRange())) {
				receiver.targetOk(target);
			}
			else {
				receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE);
			}
		}
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		if (!acceptsPoints()) {
			receiver.orderIdNotAccepted();
			return;
		}
		if (!unit.isMovementDisabled() || unit.canReach(target, getCastRange())) {
			receiver.targetOk(target);
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE);
		}
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (this.targetType == TARGET_NONE) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	/** The map's triggers do the spell's work on its events; Channel only keeps the caster busy for its time. */
	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		if (this.followThroughTime <= 0) {
			return false;
		}
		this.channelEndTick = simulation.getGameTurnTick()
				+ (int) Math.ceil(this.followThroughTime / WarsmashConstants.SIMULATION_STEP_TIME);
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return simulation.getGameTurnTick() < this.channelEndTick;
	}

	public void setArtDuration(final float artDuration) {
		this.artDuration = artDuration;
	}

	public float getArtDuration() {
		return this.artDuration;
	}

	public float getFollowThroughTime() {
		return this.followThroughTime;
	}

	@Override
	public boolean isPhysical() {
		return (this.options & OPTION_PHYSICAL) != 0;
	}

	@Override
	public boolean isUniversal() {
		return (this.options & OPTION_UNIVERSAL) != 0;
	}

	@Override
	public boolean isMagic() {
		return !isPhysical() && !isUniversal();
	}
}
