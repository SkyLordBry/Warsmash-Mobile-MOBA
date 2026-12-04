package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import java.util.Arrays;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericAliasedAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CAbilityNeutralBuilding extends AbstractGenericAliasedAbility {
	private final class CUnitEnumFunctionImplementation implements CUnitEnumFunction {
		private final int maxMapPlayers;
		private final CSimulation game;
		private final CUnit unit;
		private boolean updated = false;

		private CUnitEnumFunctionImplementation(final int maxMapPlayers, final CSimulation game, final CUnit unit) {
			this.maxMapPlayers = maxMapPlayers;
			this.game = game;
			this.unit = unit;
		}

		@Override
		public boolean call(final CUnit enumUnit) {
			final int playerIndex = enumUnit.getPlayerIndex();
			if (playerIndex < this.maxMapPlayers) {
				if (CAbilityNeutralBuilding.this.selectedPlayerUnit[playerIndex] == null) {
					if (canSelectUnit(this.game, this.unit, enumUnit)) {
						selectUnit(this.game, enumUnit, playerIndex);
						this.updated = true;
					}
				}
			}
			return false;
		}
	}

	// Measured (1.29, whose data has no NeutralBuildingPollPeriod): a shop finds its patrons 2 s after it is made.
	private static final float DEFAULT_POLL_PERIOD = 2.0f;

	private static final int INTERACTION_TYPE_ANY_UNIT_W_INVENTORY = 1;
	private static final int INTERACTION_TYPE_ANY_NON_BUILDING = 2;
	private static final int INTERACTION_TYPE_ANY = 4;
	private static final int INTERACTION_TYPE_ANY_ANE2 = 16;

	private float activationRadius;
	private int interactionType;
	private boolean showSelectUnitButton;
	private boolean showUnitIndicator;
	private final boolean onlySelectAllies;

	private int nextUpdateTick = 0;
	// Sized by the game's player count on first use: the ability is created without a game at hand.
	private CUnit[] selectedPlayerUnit = new CUnit[0];
	private SimulationRenderComponent[] selectedPlayerUnitFx = new SimulationRenderComponent[0];
	private final Rectangle recycleRect = new Rectangle();

	public CAbilityNeutralBuilding(final int handleId, final War3ID code, final War3ID alias,
			final float activationRadius, final int interactionType, final boolean showSelectUnitButton,
			final boolean showUnitIndicator, final boolean onlySelectAllies) {
		super(handleId, code, alias);
		this.activationRadius = activationRadius;
		this.interactionType = interactionType;
		this.showSelectUnitButton = showSelectUnitButton;
		this.showUnitIndicator = showUnitIndicator;
		this.onlySelectAllies = onlySelectAllies;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		// Measured (1.29): a new shop first looks for patrons one poll period after it is made, so nothing can be
		// bought from it before then.
		this.nextUpdateTick = game.getGameTurnTick() + pollPeriodTicks(game);
	}

	private static int pollPeriodTicks(final CSimulation game) {
		final float period = game.getGameplayConstants().getNeutralBuildingPollPeriod();
		return Math.max(1, CTimer.ceilSteps(period > 0 ? period : DEFAULT_POLL_PERIOD));
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		// TODO Auto-generated method stub

	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		ensurePlayerSlots(game);
		final int gameTurnTick = game.getGameTurnTick();
		if (gameTurnTick >= this.nextUpdateTick) {
			boolean searchUnits = false;
			final int maxMapPlayers = game.getGameData().getMaxPlayers() - 4;
			for (int i = 0; i < maxMapPlayers; i++) {
				final CUnit selectedUnit = this.selectedPlayerUnit[i];
				if (!canSelectUnit(game, unit, selectedUnit)) {
					unselectUnit(i);
					searchUnits = true;
				}
			}
			if (searchUnits) {
				final CUnitEnumFunctionImplementation perUnitCallback = new CUnitEnumFunctionImplementation(
						maxMapPlayers, game, unit);
				game.getWorldCollision().enumUnitsInRect(this.recycleRect.set(unit.getX() - this.activationRadius,
						unit.getY() - this.activationRadius, this.activationRadius * 2, this.activationRadius * 2),
						perUnitCallback);
				unit.notifyOrdersChanged();
			}
			this.nextUpdateTick = gameTurnTick + pollPeriodTicks(game);
		}
	}

	private void ensurePlayerSlots(final CSimulation game) {
		final int maxPlayers = game.getGameData().getMaxPlayers();
		if (this.selectedPlayerUnit.length < maxPlayers) {
			this.selectedPlayerUnit = Arrays.copyOf(this.selectedPlayerUnit, maxPlayers);
			this.selectedPlayerUnitFx = Arrays.copyOf(this.selectedPlayerUnitFx, maxPlayers);
		}
	}

	private void unselectUnit(final int i) {
		if (i >= this.selectedPlayerUnit.length) {
			return;
		}
		if (this.selectedPlayerUnit[i] != null) {
			this.selectedPlayerUnit[i].notifyOrdersChanged();
			this.selectedPlayerUnit[i] = null;
		}
		if (this.selectedPlayerUnitFx[i] != null) {
			this.selectedPlayerUnitFx[i].remove();
			this.selectedPlayerUnitFx[i] = null;
		}
	}

	private boolean canSelectUnit(final CSimulation game, final CUnit shop, final CUnit unit) {
		if ((unit == null) || !shop.canReach(unit, this.activationRadius) || unit.isDead()
				|| (this.onlySelectAllies && !unit.isUnitAlly(game.getPlayer(shop.getPlayerIndex())))) {
			return false;
		}
		switch (this.interactionType) {
		case INTERACTION_TYPE_ANY:
		case INTERACTION_TYPE_ANY_ANE2:
			return true;
		case INTERACTION_TYPE_ANY_NON_BUILDING:
			return !unit.isBuilding();
		case INTERACTION_TYPE_ANY_UNIT_W_INVENTORY:
			return unit.getInventoryData() != null;
		}
		return false;
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		// TODO Auto-generated method stub

	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
		// TODO Auto-generated method stub

	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (this.showSelectUnitButton && (orderId == OrderIds.neutralinteract)
				&& canSelectUnit(game, caster, targetUnit)) {
			unselectUnit(playerIndex);
			selectUnit(game, targetUnit, playerIndex);
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (this.showSelectUnitButton && (orderId == OrderIds.neutralinteract)
				&& canSelectUnit(game, unit, target.visit(AbilityTargetVisitor.UNIT))) {
			receiver.targetOk(target);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	public float getActivationRadius() {
		return this.activationRadius;
	}

	public int getInteractionType() {
		return this.interactionType;
	}

	public boolean isShowSelectUnitButton() {
		return this.showSelectUnitButton;
	}

	public boolean isShowUnitIndicator() {
		return this.showUnitIndicator;
	}

	public void setActivationRadius(final float activationRadius) {
		this.activationRadius = activationRadius;
	}

	public void setInteractionType(final int interactionType) {
		this.interactionType = interactionType;
	}

	public void setShowSelectUnitButton(final boolean showSelectUnitButton) {
		this.showSelectUnitButton = showSelectUnitButton;
	}

	public void setShowUnitIndicator(final boolean showUnitIndicator) {
		this.showUnitIndicator = showUnitIndicator;
	}

	public CUnit getSelectedPlayerUnit(final int playerIndex) {
		return (playerIndex < this.selectedPlayerUnit.length) ? this.selectedPlayerUnit[playerIndex] : null;
	}

	/** How near a shop a unit has to stand to buy there, when the shop's own data does not say. */
	public static final float DEFAULT_SHOP_REACH = 1000f;

	private boolean allowsBuildings() {
		return (this.interactionType == INTERACTION_TYPE_ANY) || (this.interactionType == INTERACTION_TYPE_ANY_ANE2);
	}

	/** The units of one patron search, kept so that a purchase allocates nothing. */
	private static final class PatronSearch implements CUnitEnumFunction {
		private CUnit shop;
		private int playerIndex;
		private float reach;
		private boolean carryingItems;
		private boolean allowsBuildings;
		private boolean requiresInventory;
		private CUnit hero;
		private CUnit nearest;
		private float nearestDistance = Float.MAX_VALUE;
		private CUnit nearestBuilding;
		private float nearestBuildingDistance = Float.MAX_VALUE;

		private PatronSearch reset(final CUnit shop, final int playerIndex, final float reach,
				final boolean carryingItems) {
			final CAbilityNeutralBuilding neutralBuildingData = shop.getNeutralBuildingData();
			this.shop = shop;
			this.playerIndex = playerIndex;
			this.reach = reach;
			this.carryingItems = carryingItems;
			this.allowsBuildings = (neutralBuildingData == null) ? !carryingItems
					: neutralBuildingData.allowsBuildings();
			this.requiresInventory = carryingItems || ((neutralBuildingData != null)
					&& (neutralBuildingData.interactionType == INTERACTION_TYPE_ANY_UNIT_W_INVENTORY));
			this.hero = null;
			this.nearest = null;
			this.nearestDistance = Float.MAX_VALUE;
			this.nearestBuilding = null;
			this.nearestBuildingDistance = Float.MAX_VALUE;
			return this;
		}

		@Override
		public boolean call(final CUnit unit) {
			final boolean building = unit.isBuilding();
			if ((unit == this.shop) || (unit.getPlayerIndex() != this.playerIndex) || unit.isDead() || unit.isHidden()
					|| (building && !this.allowsBuildings)
					|| (this.requiresInventory && (unit.getInventoryData() == null))
					|| !this.shop.canReach(unit, this.reach)) {
				return false;
			}
			if (unit.isHero()) {
				this.hero = unit;
				return true;
			}
			final float dx = unit.getX() - this.shop.getX();
			final float dy = unit.getY() - this.shop.getY();
			final float distance = (dx * dx) + (dy * dy);
			if (building) {
				if (distance < this.nearestBuildingDistance) {
					this.nearestBuilding = unit;
					this.nearestBuildingDistance = distance;
				}
			}
			else if (distance < this.nearestDistance) {
				this.nearest = unit;
				this.nearestDistance = distance;
			}
			return false;
		}
	}

	/** How near a shop a unit has to stand to buy there: the reach its own data gives, else a shop's usual one. */
	public static float shopReach(final CUnit shop) {
		final CAbilityNeutralBuilding neutralBuildingData = (shop == null) ? null : shop.getNeutralBuildingData();
		final float reach = (neutralBuildingData == null) ? 0 : neutralBuildingData.getActivationRadius();
		return (reach > 0) ? reach : DEFAULT_SHOP_REACH;
	}

	/**
	 * The unit a player buys from a shop with: one of his within the shop's reach, his hero when one of them stands
	 * there, else the nearest of them; null when none of his is near. Another player's shop is no different, and the
	 * shop's own owner is no exception: no buying from across the map.
	 */
	public static CUnit patronAt(final CSimulation game, final CUnit shop, final int playerIndex) {
		return patronAt(game, shop, playerIndex, false);
	}

	/** As patronAt, also asking that the unit can take the item bought: a hero, or a courier carrying items. */
	public static CUnit patronAt(final CSimulation game, final CUnit shop, final int playerIndex,
			final boolean carryingItems) {
		if ((game == null) || (shop == null)) {
			return null;
		}
		final float reach = shopReach(shop);
		final PatronSearch search = new PatronSearch().reset(shop, playerIndex, reach, carryingItems);
		// A shop is a building, and a unit beside one stands further from its centre than its reach: look wider, and
		// let the shop's own pathing-aware reach decide.
		game.getWorldCollision().enumUnitsInRange(shop.getX(), shop.getY(),
				(reach * 2f) + Math.max(64f, shop.getUnitType().getCollisionSize()), search);
		if (search.hero != null) {
			return search.hero;
		}
		return (search.nearest != null) ? search.nearest : search.nearestBuilding;
	}

	private void selectUnit(final CSimulation game, final CUnit enumUnit, final int playerIndex) {
		ensurePlayerSlots(game);
		this.selectedPlayerUnit[playerIndex] = enumUnit;
		if (this.showUnitIndicator) {
			this.selectedPlayerUnitFx[playerIndex] = game.createPersistentSpellEffectOnUnit(enumUnit, getAlias(),
					CEffectType.TARGET, 0);
		}
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.CORE;
	}
}
