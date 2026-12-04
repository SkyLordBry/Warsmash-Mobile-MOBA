package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.Aliased;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CStoredUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

public class CAbilityHero extends AbstractCAbility {
	private Set<War3ID> skillsAvailable;
	private final List<CAbility> learnedAbilities;
	private int xp;
	private boolean xpSuspended;
	private int heroLevel = 0;
	private int skillPoints = 1;

	private HeroStatValue strength;
	private HeroStatValue agility;
	private HeroStatValue intelligence;
	private int nameIndex;
	private String properName;
	private boolean awaitingRevive;
	private boolean reviving;

	public CAbilityHero(final int handleId, final List<War3ID> skillsAvailable) {
		super(handleId, War3ID.fromString("AHer"));
		this.skillsAvailable = new LinkedHashSet<>(skillsAvailable);
		this.learnedAbilities = new ArrayList<>();
		setPermanent(true);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		if (this.heroLevel == 0) {
			this.heroLevel = 1;
			this.xp = 0;
			final CUnitType unitType = unit.getUnitType();
			this.strength = new HeroStatValue(unitType.getStartingStrength(), unitType.getStrengthPerLevel());
			this.agility = new HeroStatValue(unitType.getStartingAgility(), unitType.getAgilityPerLevel());
			this.intelligence = new HeroStatValue(unitType.getStartingIntelligence(),
					unitType.getIntelligencePerLevel());
			calculateDerivatedFields(game, unit);

			final int properNamesCount = unitType.getProperNamesCount();
			this.nameIndex = properNamesCount > 0 ? game.getSeededRandom().nextInt(properNamesCount) : 0;

			setHeroName(unitType);
		}
	}

	public void setHeroName(final CUnitType unitType) {
		String properName;
		final List<String> heroProperNames = unitType.getHeroProperNames();
		final int cnt = unitType.getProperNamesCount() > 0
				? Math.min(heroProperNames.size(), unitType.getProperNamesCount())
				: heroProperNames.size();
		if ((heroProperNames.size() > 0) && (cnt > 0)) {
			properName = heroProperNames.get(this.nameIndex % cnt);
		}
		else {
			properName = WarsmashConstants.DEFAULT_STRING;
		}
		this.properName = properName;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {

	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		// The order comes from a player's command: only a skill of this hero it may learn now (points, level).
		if (this.skillsAvailable.contains(orderIdAsRawtype)) {
			selectHeroSkill(game, caster, orderIdAsRawtype);
		}
		return false;
	}

	private void learnSkill(final CSimulation game, final CUnit caster, final War3ID skillId) {
		final CAbilityType<?> abilityType = game.getAbilityData().getAbilityType(skillId);
		if (abilityType != null) {
			final CLevelingAbility existingAbility = caster
					.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(skillId));
			// An order can arrive without the menu's checks (a hotkey, a replay, another player's machine): a skill
			// at its last level or a hero without points learns nothing, as in the original.
			if ((this.skillPoints <= 0)
					|| ((existingAbility != null) && (existingAbility.getLevel() >= abilityType.getLevelCount()))) {
				return;
			}
			final int priorLevel = existingAbility == null ? 0 : existingAbility.getLevel();
			if (this.heroLevel < game.getAbilityData().getHeroRequiredLevel(game, skillId, priorLevel)) {
				return;
			}
			this.skillPoints--;
			if (existingAbility == null) {
				final CAbility newAbility = abilityType.createAbility(game.getHandleIdAllocator().createId());
				newAbility.setHero(true);
				this.learnedAbilities.add(newAbility);
				caster.add(game, newAbility);
				caster.fireHeroSkillEvents(game, skillId, 1);
			}
			else {
				abilityType.setLevel(game, caster, existingAbility, existingAbility.getLevel() + 1);
				caster.fireHeroSkillEvents(game, skillId, existingAbility.getLevel());
			}
		}
		else {
			game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
					"NOTEXTERN: Ability is not yet programmed, unable to learn!");
		}
	}

	public void copyProperName(final CAbilityHero source) {
		this.nameIndex = source.nameIndex;
		this.properName = source.properName;
	}

	/**
	 * Gives an illusion the skills its original learned, at their levels, without spending skill points.
	 */
	public void copyLearnedSkills(final CSimulation game, final CUnit unit, final CAbilityHero source) {
		for (final CAbility learned : source.learnedAbilities) {
			if (!(learned instanceof CLevelingAbility) || !(learned instanceof Aliased)) {
				continue;
			}
			final CAbilityType<?> abilityType = game.getAbilityData().getAbilityType(((Aliased) learned).getAlias());
			if (abilityType == null) {
				continue;
			}
			final CAbility copy = abilityType.createAbility(game.getHandleIdAllocator().createId());
			copy.setHero(true);
			this.learnedAbilities.add(copy);
			unit.add(game, copy);
			final int level = ((CLevelingAbility) learned).getLevel();
			if ((level > 1) && (copy instanceof CLevelingAbility)) {
				abilityType.setLevel(game, unit, (CLevelingAbility) copy, level);
			}
		}
	}

	/**
	 * Gives an illusion its original's level and experience; it gains no level, so there are no level up events or
	 * effects and no experience counts for the player.
	 */
	public void copyHeroLevel(final CSimulation game, final CUnit unit, final CAbilityHero source) {
		this.xp = source.xp;
		this.heroLevel = source.heroLevel;
		this.skillPoints = 0;
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
	}

	/**
	 * A hero restored from a game cache: back at the stored experience, without level up effects.
	 */
	public void setXpQuiet(final CSimulation game, final CUnit unit, final int xp) {
		this.xp = xp;
		levelUpHero(game, unit, false, false);
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
	}

	public void restoreLearnedSkills(final CSimulation game, final CUnit unit,
			final List<CStoredUnit.StoredSkill> skills) {
		for (final CStoredUnit.StoredSkill skill : skills) {
			for (int level = 0; level < skill.level; level++) {
				learnSkill(game, unit, skill.abilityId);
			}
		}
	}

	/**
	 * UnitStripHeroLevel, measured: the hero drops to the experience the lower level starts at and loses the skill
	 * points of those levels; asking for too many stops at level 1. Measured on 1.29: the levels go one at a time;
	 * at each, skill levels the hero level no longer allows are unlearned first, then, while points are missing, a
	 * level of the highest learned skill (the first in the hero's skill list on a tie).
	 */
	public boolean stripLevels(final CSimulation game, final CUnit unit, final int levels) {
		final int newLevel = Math.max(1, this.heroLevel - levels);
		final int lost = this.heroLevel - newLevel;
		if (lost <= 0) {
			return false;
		}
		while (this.heroLevel > newLevel) {
			this.heroLevel--;
			this.skillPoints--;
			unlearnForHeroLevel(game, unit);
		}
		this.xp = newLevel > 1 ? game.getGameplayConstants().getNeedHeroXPSum(newLevel - 1) : 0;
		this.skillPoints = Math.max(0, this.skillPoints);
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
		return true;
	}

	private void unlearnForHeroLevel(final CSimulation game, final CUnit unit) {
		final CAbilityData abilityData = game.getAbilityData();
		for (final War3ID skillId : this.skillsAvailable) {
			CLevelingAbility ability = learnedSkill(unit, skillId);
			while ((ability != null) && (this.heroLevel < abilityData.getHeroRequiredLevel(game, skillId,
					ability.getLevel() - 1))) {
				unlearnSkillLevel(game, unit, skillId, ability);
				ability = learnedSkill(unit, skillId);
			}
		}
		while (this.skillPoints < 0) {
			War3ID highestId = null;
			CLevelingAbility highest = null;
			for (final War3ID skillId : this.skillsAvailable) {
				final CLevelingAbility ability = learnedSkill(unit, skillId);
				if ((ability != null) && ((highest == null) || (ability.getLevel() > highest.getLevel()))) {
					highestId = skillId;
					highest = ability;
				}
			}
			if (highest == null) {
				break;
			}
			unlearnSkillLevel(game, unit, highestId, highest);
		}
	}

	private CLevelingAbility learnedSkill(final CUnit unit, final War3ID skillId) {
		final CLevelingAbility ability = unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(skillId));
		if ((ability == null) || !this.learnedAbilities.contains(ability) || (ability.getLevel() <= 0)) {
			return null;
		}
		return ability;
	}

	private void unlearnSkillLevel(final CSimulation game, final CUnit unit, final War3ID skillId,
			final CLevelingAbility ability) {
		final int level = ability.getLevel();
		if (level > 1) {
			game.getAbilityData().getAbilityType(skillId).setLevel(game, unit, ability, level - 1);
		}
		else {
			this.learnedAbilities.remove(ability);
			unit.remove(game, ability);
		}
		this.skillPoints++;
	}

	/**
	 * Whether the hero has learned a skill that is not in cooldown: what the Tome of Retraining needs. A skill in
	 * cooldown is kept (measured).
	 */
	public boolean isRetrainable(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : this.learnedAbilities) {
			if (isRetrainableSkill(game, unit, ability)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isRetrainableSkill(final CSimulation game, final CUnit unit, final CAbility ability) {
		if (!(ability instanceof Aliased) || !(ability instanceof CLevelingAbility)
				|| (((CLevelingAbility) ability).getLevel() <= 0)) {
			return false;
		}
		if (ability instanceof AbilityBuilderAbility) {
			return ((AbilityBuilderAbility) ability).getCooldownRemainingTicks(game, unit) <= 0;
		}
		return !(ability instanceof CAbilitySpellBase)
				|| (unit.getCooldownRemainingTicks(game, ((CAbilitySpellBase) ability).getCooldownKey()) <= 0);
	}

	/**
	 * Forgets every learned skill that is not in cooldown and gives the skill points of their levels back.
	 */
	public void retrain(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : new ArrayList<>(this.learnedAbilities)) {
			if (!(ability instanceof CLevelingAbility) || !isRetrainableSkill(game, unit, ability)) {
				continue;
			}
			this.skillPoints += Math.max(0, ((CLevelingAbility) ability).getLevel());
			this.learnedAbilities.remove(ability);
			unit.remove(game, ability);
		}
		unit.internalPublishHeroStatsChanged();
	}

	/** BlzDeleteHeroAbility: the skill goes without giving its skill points back. */
	public void deleteAbility(final CSimulation game, final CUnit unit, final CAbility ability) {
		this.learnedAbilities.remove(ability);
		unit.remove(game, ability);
	}

	public List<CAbility> getLearnedHeroAbilities() {
		return this.learnedAbilities;
	}

	public void selectHeroSkill(final CSimulation game, final CUnit caster, final War3ID skillId) {
		final BooleanAbilityActivationReceiver activationReceiver = new BooleanAbilityActivationReceiver();
		checkCanUse(game, caster, caster.getPlayerIndex(), skillId.getValue(), false, activationReceiver);
		if (activationReceiver.isOk()) {
			learnSkill(game, caster, skillId);
		}
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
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
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		if (this.skillsAvailable.contains(orderIdAsRawtype)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		if (this.skillsAvailable.contains(orderIdAsRawtype)) {
			if (this.skillPoints > 0) {
				final CAbilityData abilityData = game.getAbilityData();
				final int priorLevel = unit.getAbilityLevel(orderIdAsRawtype);
				final int heroRequiredLevel = abilityData.getHeroRequiredLevel(game, orderIdAsRawtype, priorLevel);
				final CAbilityType<?> abilityType = abilityData.getAbilityType(orderIdAsRawtype);
				// TODO check abilityType.getRequiredLevel() which api doesn't currently offer!!
				if ((abilityType == null) || (priorLevel < abilityType.getLevelCount())) {
					if (this.heroLevel >= heroRequiredLevel) {
						receiver.useOk();
					}
					else {
						receiver.missingHeroLevelRequirement(heroRequiredLevel);
					}
				}
				else {
					receiver.techtreeMaximumReached();
				}
			}
			else {
				receiver.noHeroSkillPointsAvailable();
			}
		}
		else {
			receiver.useOk();
		}
	}

	public int getSkillPoints() {
		return this.skillPoints;
	}

	public void setSkillPoints(final int skillPoints) {
		this.skillPoints = skillPoints;
	}

	public int getXp() {
		return this.xp;
	}

	public boolean isXpSuspended() {
		return this.xpSuspended;
	}

	public void setXpSuspended(final boolean xpSuspended) {
		this.xpSuspended = xpSuspended;
	}

	public void setXp(final int xp) {
		this.xp = xp;
	}

	public int getHeroLevel() {
		return this.heroLevel;
	}

	public HeroStatValue getStrength() {
		return this.strength;
	}

	public HeroStatValue getAgility() {
		return this.agility;
	}

	public HeroStatValue getIntelligence() {
		return this.intelligence;
	}

	public String getProperName() {
		return this.properName;
	}

	public void setProperName(final String properName) {
		this.properName = properName;
	}

	public void setAwaitingRevive(final boolean awaitingRevive) {
		this.awaitingRevive = awaitingRevive;
	}

	public boolean isAwaitingRevive() {
		return this.awaitingRevive;
	}

	public void setReviving(final boolean reviving) {
		this.reviving = reviving;
	}

	public boolean isReviving() {
		return this.reviving;
	}

	/**
	 * Measured (1.29): a level gained or an attribute set by a script raises the current life and mana by the rise of
	 * the maximums (not by their share).
	 */
	private void raisingMaximums(final CSimulation simulation, final CUnit unit, final Runnable change) {
		final int oldMaximumLife = unit.getMaximumLife();
		final float oldLife = unit.getLife();
		final int oldMaximumMana = unit.getMaximumMana();
		final float oldMana = unit.getMana();
		change.run();
		if (unit.isDead()) {
			return;
		}
		final int lifeGain = unit.getMaximumLife() - oldMaximumLife;
		final int manaGain = unit.getMaximumMana() - oldMaximumMana;
		if (lifeGain > 0) {
			unit.setLife(simulation, Math.min(unit.getMaximumLife(), oldLife + lifeGain));
		}
		if (manaGain > 0) {
			unit.setMana(Math.min(unit.getMaximumMana(), oldMana + manaGain));
		}
	}

	public void setStrengthBaseRaisingMaximums(final CSimulation game, final CUnit unit, final int strengthBase) {
		raisingMaximums(game, unit, () -> setStrengthBase(game, unit, strengthBase));
	}

	public void setAgilityBaseRaisingMaximums(final CSimulation game, final CUnit unit, final int agilityBase) {
		raisingMaximums(game, unit, () -> setAgilityBase(game, unit, agilityBase));
	}

	public void setIntelligenceBaseRaisingMaximums(final CSimulation game, final CUnit unit,
			final int intelligenceBase) {
		raisingMaximums(game, unit, () -> setIntelligenceBase(game, unit, intelligenceBase));
	}

	private void levelUpHero(final CSimulation simulation, final CUnit unit, final boolean showEffect,
			final boolean fillMaximumGain) {
		final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
		while ((this.heroLevel < gameplayConstants.getMaxHeroLevel())
				&& (this.xp >= gameplayConstants.getNeedHeroXPSum(this.heroLevel))) {
			this.heroLevel++;
			this.skillPoints++;
			if (fillMaximumGain) {
				raisingMaximums(simulation, unit, () -> calculateDerivatedFields(simulation, unit));
			}
			else {
				calculateDerivatedFields(simulation, unit);
			}
			simulation.unitGainLevelEvent(unit, showEffect);
		}
	}

	public void addXp(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEffect) {
		final int before = this.xp;
		this.xp += xp * simulation.getPlayer(unit.getPlayerIndex()).getHandicapXP();
		simulation.getPlayer(unit.getPlayerIndex()).addExperienceGained(this.xp - before);
		levelUpHero(simulation, unit, showEffect, true);
		unit.internalPublishHeroStatsChanged();
	}

	// In the original engine setXp is only called if the passed xp value > the
	// hero's current xp.
	// setXp cannot be used to decrease the hero's xp or level.
	public void setXp(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEyeCandy) {
		final int newXpVal = xp * Math.round(simulation.getPlayer(unit.getPlayerIndex()).getHandicapXP());
		if (newXpVal > this.xp) {
			addXp(simulation, unit, newXpVal - this.xp, showEyeCandy);
		}
	}

	public void setHeroLevel(final CSimulation simulation, final CUnit unit, final int level,
			final boolean showEffect) {
		final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
		final int neededTotalXp = gameplayConstants.getNeedHeroXPSum(level - 1);
		if (this.xp < neededTotalXp) {
			addXp(simulation, unit,
					(int) Math.ceil(
							(neededTotalXp - this.xp) / simulation.getPlayer(unit.getPlayerIndex()).getHandicapXP()),
					showEffect);
		}
		// Measured: a level below the hero's own changes nothing; only UnitStripHeroLevel lowers a level.
	}

	public void setStrengthBase(final CSimulation game, final CUnit unit, final int strengthBase) {
		this.strength.setBase(strengthBase);
		calculateDerivatedFields(game, unit);
	}

	public void setAgilityBase(final CSimulation game, final CUnit unit, final int agilityBase) {
		this.agility.setBase(agilityBase);
		calculateDerivatedFields(game, unit);
	}

	public void setIntelligenceBase(final CSimulation game, final CUnit unit, final int intelligenceBase) {
		this.intelligence.setBase(intelligenceBase);
		calculateDerivatedFields(game, unit);
	}

	public void setStrengthBuffBonus(final CSimulation game, final CUnit unit, final int strengthBuffBonus) {
		this.strength.setBuffBonus(strengthBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void setAgilityBuffBonus(final CSimulation game, final CUnit unit, final int agilityBuffBonus) {
		this.agility.setBuffBonus(agilityBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void setIntelligenceBuffBonus(final CSimulation game, final CUnit unit, final int intelligenceBuffBonus) {
		this.intelligence.setBuffBonus(intelligenceBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addStrengthBonus(final CSimulation game, final CUnit unit, final int strengthBonus) {
		this.strength.setBonus(this.strength.getBonus() + strengthBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addAgilityBonus(final CSimulation game, final CUnit unit, final int agilityBonus) {
		this.agility.setBonus(this.agility.getBonus() + agilityBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addIntelligenceBonus(final CSimulation game, final CUnit unit, final int intelligenceBonus) {
		this.intelligence.setBonus(this.intelligence.getBonus() + intelligenceBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addStrengthBase(final CSimulation game, final CUnit unit, final int strengthBonus) {
		this.strength.setBase(this.strength.getBase() + strengthBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addAgilityBase(final CSimulation game, final CUnit unit, final int agilityBonus) {
		this.agility.setBase(this.agility.getBase() + agilityBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addIntelligenceBase(final CSimulation game, final CUnit unit, final int intelligenceBonus) {
		this.intelligence.setBase(this.intelligence.getBase() + intelligenceBonus);
		calculateDerivatedFields(game, unit);
	}

	private HeroStatValue getStat(final CPrimaryAttribute attribute) {
		switch (attribute) {
		case AGILITY:
			return this.agility;
		case INTELLIGENCE:
			return this.intelligence;
		default:
		case STRENGTH:
			return this.strength;
		}
	}

	public void calculateDerivatedFields(final CSimulation game, final CUnit unit) {
		final CGameplayConstants gameplayConstants = game.getGameplayConstants();
		final int prevStrength = this.strength.getCurrent();
		final int prevAgility = this.agility.getCurrent();
		final int prevIntelligence = this.intelligence.getCurrent();
		this.strength.calculate(this.heroLevel);
		this.agility.calculate(this.heroLevel);
		this.intelligence.calculate(this.heroLevel);
		final int currentStrength = this.strength.getCurrent();
		final int deltaStrength = currentStrength - prevStrength;
		final int currentIntelligence = this.intelligence.getCurrent();
		final int deltaIntelligence = currentIntelligence - prevIntelligence;
		final int currentAgility = this.agility.getCurrent();
		final int currentAgilityBase = this.agility.getCurrentBase();
		final int currentAgilityBonus = this.agility.getBonus() + this.agility.getBuffBonus();

		final HeroStatValue primaryAttributeStat = getStat(unit.getUnitType().getPrimaryAttribute());
		final int primaryAttributeBase = primaryAttributeStat.getCurrentBase();
		final int primaryAttributeBonus = primaryAttributeStat.getBonus() + primaryAttributeStat.getBuffBonus();
		final float agiAttackSpeedBonus = gameplayConstants.getAgiAttackSpeedBonus() * currentAgility;
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			attack.setPrimaryAttributePermanentDamageBonus(
					(int) (primaryAttributeBase * gameplayConstants.getStrAttackBonus()));
			attack.setPrimaryAttributeTemporaryDamageBonus(
					(int) (primaryAttributeBonus * gameplayConstants.getStrAttackBonus()));
			attack.setAgilityAttackSpeedBonus(agiAttackSpeedBonus);
		}

		final float hitPointIncrease = gameplayConstants.getStrHitPointBonus() * deltaStrength;
		final int oldMaximumLife = unit.getMaximumLife();
		final float oldLife = unit.getLife();
		// The attribute bonus goes into the base maximum: the buffs on top (Metamorphosis) are not counted twice.
		unit.setMaximumLife(Math.round(unit.getBaseMaximumLife() + hitPointIncrease));
		final float newLife = (oldLife * unit.getMaximumLife()) / oldMaximumLife;
		unit.setLife(game, newLife);

		final float manaPointIncrease = gameplayConstants.getIntManaBonus() * deltaIntelligence;
		final int oldMaximumMana = unit.getMaximumMana();
		final float oldMana = unit.getMana();
		unit.setMaximumMana(Math.round(unit.getBaseMaximumMana() + manaPointIncrease));
		final float newMana = (oldMana * unit.getMaximumMana()) / oldMaximumMana;
		unit.setMana(newMana);

		final float agilityDefenseBonus = gameplayConstants.getAgiDefenseBase()
				+ (gameplayConstants.getAgiDefenseBonus() * currentAgilityBase);
		unit.setAgilityDefensePermanentBonus(agilityDefenseBonus);
		unit.setAgilityDefenseTemporaryBonus(gameplayConstants.getAgiDefenseBonus() * currentAgilityBonus);
		unit.setAgilityMoveBonus(gameplayConstants.getAgiMoveBonus() * currentAgility);
		unit.setLifeRegenStrengthBonus(currentStrength * gameplayConstants.getStrRegenBonus());
		unit.setManaRegenIntelligenceBonus(currentIntelligence * gameplayConstants.getIntRegenBonus());
	}

	public void recalculateAllStats(final CSimulation game, final CUnit unit) {
		final CGameplayConstants gameplayConstants = game.getGameplayConstants();
		this.strength.calculate(this.heroLevel);
		this.agility.calculate(this.heroLevel);
		this.intelligence.calculate(this.heroLevel);
		final int currentStrength = this.strength.getCurrent();
		final int currentIntelligence = this.intelligence.getCurrent();
		final int currentAgility = this.agility.getCurrent();
		final int currentAgilityBase = this.agility.getCurrentBase();
		final int currentAgilityBonus = this.agility.getBonus() + this.agility.getBuffBonus();

		final HeroStatValue primaryAttributeStat = getStat(unit.getUnitType().getPrimaryAttribute());
		final int primaryAttributeBase = primaryAttributeStat.getCurrentBase();
		final int primaryAttributeBonus = primaryAttributeStat.getBonus() + primaryAttributeStat.getBuffBonus();
		final float agiAttackSpeedBonus = gameplayConstants.getAgiAttackSpeedBonus() * currentAgility;
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			attack.setPrimaryAttributePermanentDamageBonus(
					(int) (primaryAttributeBase * gameplayConstants.getStrAttackBonus()));
			attack.setPrimaryAttributeTemporaryDamageBonus(
					(int) (primaryAttributeBonus * gameplayConstants.getStrAttackBonus()));
			attack.setAgilityAttackSpeedBonus(agiAttackSpeedBonus);
		}

		final float hitPointIncrease = gameplayConstants.getStrHitPointBonus() * currentStrength;
		final int oldMaximumLife = unit.getMaximumLife();
		final float oldLife = unit.getLife();
		// The attribute bonus goes into the base maximum: the buffs on top (Metamorphosis) are not counted twice.
		unit.setMaximumLife(Math.round(unit.getBaseMaximumLife() + hitPointIncrease));
		final float newLife = (oldLife * unit.getMaximumLife()) / oldMaximumLife;
		unit.setLife(game, newLife);

		final float manaPointIncrease = gameplayConstants.getIntManaBonus() * currentIntelligence;
		final int oldMaximumMana = unit.getMaximumMana();
		final float oldMana = unit.getMana();
		unit.setMaximumMana(Math.round(unit.getBaseMaximumMana() + manaPointIncrease));
		final float newMana = (oldMana * unit.getMaximumMana()) / oldMaximumMana;
		unit.setMana(newMana);

		final float agilityDefenseBonus = gameplayConstants.getAgiDefenseBase()
				+ (gameplayConstants.getAgiDefenseBonus() * currentAgilityBase);
		unit.setAgilityDefensePermanentBonus(agilityDefenseBonus);
		unit.setAgilityDefenseTemporaryBonus(gameplayConstants.getAgiDefenseBonus() * currentAgilityBonus);
		unit.setAgilityMoveBonus(gameplayConstants.getAgiMoveBonus() * currentAgility);
		unit.setLifeRegenStrengthBonus(currentStrength * gameplayConstants.getStrRegenBonus());
		unit.setManaRegenIntelligenceBonus(currentIntelligence * gameplayConstants.getIntRegenBonus());
	}

	public static final class HeroStatValue {
		private final float perLevelFactor;
		private int base;
		private int bonus;
		private int buffbonus = 0;
		private int currentBase;
		private int current;

		private HeroStatValue(final int base, final float perLevelFactor) {
			this.base = base;
			this.perLevelFactor = perLevelFactor;
		}

		public void calculate(final int level) {
			this.currentBase = this.base + (int) ((level - 1) * this.perLevelFactor);
			this.current = this.currentBase + (this.bonus + this.buffbonus);
		}

		public void setBase(final int base) {
			this.base = base;
		}

		public void setBonus(final int bonus) {
			this.bonus = bonus;
		}

		public void setBuffBonus(final int buffbonus) {
			this.buffbonus = buffbonus;
		}

		public int getBase() {
			return this.base;
		}

		public int getCurrentBase() {
			return this.currentBase;
		}

		public int getBonus() {
			return this.bonus;
		}

		public int getBuffBonus() {
			return this.buffbonus;
		}

		public int getCurrent() {
			return this.current;
		}

		public String getDisplayText() {
			String text = Integer.toString(this.currentBase);
			if ((this.bonus + this.buffbonus) != 0) {
				if ((this.bonus + this.buffbonus) > 0) {
					text += "|cFF00FF00 +" + (this.bonus + this.buffbonus) + "";
				}
				else {
					text += "|cFFFF0000 " + (this.bonus + this.buffbonus) + "";
				}
			}
			return text;
		}
	}

	public Set<War3ID> getSkillsAvailable() {
		return this.skillsAvailable;
	}

	public void setSkillsAvailable(final List<War3ID> skillsAvailable) {
		this.skillsAvailable = new LinkedHashSet<>(skillsAvailable);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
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
