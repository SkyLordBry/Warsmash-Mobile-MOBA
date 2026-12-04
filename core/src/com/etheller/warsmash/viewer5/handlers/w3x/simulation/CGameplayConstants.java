package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABDataText;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;

/**
 * Stores some gameplay constants at runtime in a java object (symbol table) to
 * maybe be faster than a map.
 */
public class CGameplayConstants {
	private final float attackHalfAngle;
	private final float[][] damageBonusTable;
	private final float maxCollisionRadius;
	private final float decayTime;
	private final float callForHelp;
	private final float creepCallForHelp;
	private final float aiCallForHelp;
	private final float guardDistance;
	private final float maxGuardDistance;
	private final float guardReturnTime;
	private final float boneDecayTime;
	private final float dissipateTime;
	private final float bulletDeathTime;
	private final float closeEnoughRange;
	private final float dawnTimeGameHours;
	private final float duskTimeGameHours;
	private final float gameDayHours;
	private final float gameDayLength;
	private final float structureDecayTime;
	private final float buildingAngle;
	private final float rootAngle;

	private final float fogFlashTime;
	private final float dyingRevealRadius;
	private final float foggedAttackRevealRadius;

	private final float defenseArmor;
	
	private final boolean canDisableDivineShield;

	private final float[] etherealDamageBonus;
	private final boolean etherealDamageBonusAlly;
	
	private final float frostAttackSpeedDecrease;
	private final float frostMoveSpeedDecrease;

	private final boolean allowMultiBounce;
	private final boolean abolishMagicSmartDispel;
	private final boolean invulnerableSummonsTakeDispelDamage;
	private final boolean magicImmuneResistsDamage;
	private final boolean magicImmuneResistsLeech;
	private final boolean magicImmuneResistsThorns;
	private final boolean magicImmuneResistsUltimates;

	private final boolean defendDeflection;

	private final int heroMaxReviveCostGold;
	private final int heroMaxReviveCostLumber;
	private final int heroMaxReviveTime;
	private final float constructionRefundRate;
	private final int foodCeiling;
	private final float upgradeRefundRate;
	private final float researchRefundRate;
	private final float trainRefundRate;
	private final float reviveRefundRate;
	private final boolean upgradeDamageRefundPenalty;
	private final boolean constructionDamageRefundPenalty;
	private final boolean ensnareIsMagic;
	private final boolean webIsMagic;
	private final boolean displayEnemyInventory;

	private final int heroMaxAwakenCostGold;
	private final int heroMaxAwakenCostLumber;

	private final float heroReviveManaStart;
	private final float heroReviveManaFactor;
	private final float heroReviveLifeFactor;
	private final float heroAwakenManaStart;
	private final float heroAwakenManaFactor;
	private final float heroAwakenLifeFactor;

	private final int heroExpRange;

	private final float reviveBaseFactor;
	private final float reviveLevelFactor;
	private final float reviveBaseLumberFactor;
	private final float reviveLumberLevelFactor;
	private final float reviveMaxFactor;
	private final float reviveTimeFactor;
	private final float reviveMaxTimeFactor;

	private final float awakenBaseFactor;
	private final float awakenLevelFactor;
	private final float awakenBaseLumberFactor;
	private final float awakenLumberLevelFactor;
	private final float awakenMaxFactor;

	private final int maxHeroLevel;
	private final int maxUnitLevel;
	private final int[] needHeroXp;
	private final int[] needHeroXpSum;
	private final int[] grantHeroXp;
	private final int[] grantNormalXp;
	private final int[] heroFactorXp;
	private final float summonedKillFactor;
	private final float strAttackBonus;
	private final float strHitPointBonus;
	private final float strRegenBonus;
	private final float intManaBonus;
	private final float intRegenBonus;
	private final float agiDefenseBonus;
	private final float agiDefenseBase;
	private final float agiMoveBonus;
	private final float agiAttackSpeedBonus;

	private final int needHeroXPFormulaA;
	private final int needHeroXPFormulaB;
	private final int needHeroXPFormulaC;
	private final int grantHeroXPFormulaA;
	private final int grantHeroXPFormulaB;
	private final int grantHeroXPFormulaC;
	private final int grantNormalXPFormulaA;
	private final int grantNormalXPFormulaB;
	private final int grantNormalXPFormulaC;

	private final int heroAbilityLevelSkip;

	private final boolean globalExperience;
	private final boolean maxLevelHeroesDrainExp;
	private final boolean buildingKillsGiveExp;

	private final float dropItemRange;
	private final float giveItemRange;
	private final float pickupItemRange;
	private final float pawnItemRange;
	private final float pawnItemRate;
	private final float neutralBuildingPollPeriod;

	private final float followRange;
	private final float structureFollowRange;
	private final float followItemRange;
	private final float spellCastRangeBuffer;

	private final boolean relativeUpgradeCosts;
	private final float minUnitSpeed;
	private final float maxUnitSpeed;
	private final float minBldgSpeed;
	private final float maxBldgSpeed;

	private final float chanceToMiss;
	private final int[] upkeepUsage;
	private final float[] upkeepGoldTax;
	private final float[] upkeepLumberTax;
	private final float missDamageReduction;

	public CGameplayConstants(final DataTable parsedDataTable) {
		final Element miscData = parsedDataTable.get("Misc");
		// TODO use radians for half angle
		this.attackHalfAngle = (float) StrictMath.toDegrees(miscData.getFieldFloatValue("AttackHalfAngle"));
		this.maxCollisionRadius = miscData.getFieldFloatValue("MaxCollisionRadius");
		this.decayTime = miscData.getFieldFloatValue("DecayTime");
		this.callForHelp = miscData.getFieldFloatValue("CallForHelp");
		this.creepCallForHelp = miscData.getFieldFloatValue("CreepCallForHelp");
		this.aiCallForHelp = miscData.getFieldFloatValue("AICallForHelp");
		this.guardDistance = miscData.getFieldFloatValue("GuardDistance");
		this.maxGuardDistance = miscData.getFieldFloatValue("MaxGuardDistance");
		this.guardReturnTime = miscData.getFieldFloatValue("GuardReturnTime");
		this.boneDecayTime = miscData.getFieldFloatValue("BoneDecayTime");
		this.dissipateTime = miscData.getFieldFloatValue("DissipateTime");
		this.structureDecayTime = miscData.getFieldFloatValue("StructureDecayTime");
		this.bulletDeathTime = miscData.getFieldFloatValue("BulletDeathTime");
		this.closeEnoughRange = miscData.getFieldFloatValue("CloseEnoughRange");

		this.dawnTimeGameHours = miscData.getFieldFloatValue("Dawn");
		this.duskTimeGameHours = miscData.getFieldFloatValue("Dusk");
		this.gameDayHours = miscData.getFieldFloatValue("DayHours");
		this.gameDayLength = miscData.getFieldFloatValue("DayLength");

		this.buildingAngle = miscData.getFieldFloatValue("BuildingAngle");
		this.rootAngle = miscData.getFieldFloatValue("RootAngle");

		this.fogFlashTime = miscData.getFieldFloatValue("FogFlashTime");
		this.dyingRevealRadius = miscData.getFieldFloatValue("DyingRevealRadius");
		this.foggedAttackRevealRadius = miscData.getFieldFloatValue("FoggedAttackRevealRadius");
		
		this.canDisableDivineShield = miscData.getFieldValue("CanDeactivateDivineShield") != 0;

		final CDefenseType[] defenseTypeOrder = { CDefenseType.SMALL, CDefenseType.MEDIUM, CDefenseType.LARGE,
				CDefenseType.FORT, CDefenseType.NORMAL, CDefenseType.HERO, CDefenseType.DIVINE, CDefenseType.NONE, };
		this.damageBonusTable = new float[CAttackType.values().length][defenseTypeOrder.length];
		for (int i = 0; i < CAttackType.VALUES.length; i++) {
			Arrays.fill(this.damageBonusTable[i], 1.0f);
			final CAttackType attackType = CAttackType.VALUES[i];
			String fieldName = "DamageBonus" + attackType.getDamageKey();
			if (!miscData.hasField(fieldName) && attackType == CAttackType.SPELLS) {
				fieldName = "DamageBonus" + CAttackType.MAGIC.getDamageKey();
			}
			final String damageBonus = miscData.getField(fieldName);
			final String[] damageComponents = damageBonus.split(",");
			for (int j = 0; j < damageComponents.length; j++) {
				if (damageComponents[j].length() > 0) {
					final CDefenseType defenseType = defenseTypeOrder[j];
					try {
						this.damageBonusTable[i][defenseType.ordinal()] = Float.parseFloat(damageComponents[j]);
//						System.out.println(attackType + ":" + defenseType + ": " + damageComponents[j]);
					} catch (final NumberFormatException e) {
						throw new RuntimeException(fieldName, e);
					}
				}
			}
		}

		this.defenseArmor = miscData.getFieldFloatValue("DefenseArmor");

		final String damageBonus = miscData.getField("EtherealDamageBonus");
		final String[] damageComponents = damageBonus.split(",");
		this.etherealDamageBonus = new float[damageComponents.length + 1];
		this.etherealDamageBonus[this.etherealDamageBonus.length - 1] = 1;
		for (int j = 0; j < damageComponents.length; j++) {
			int iter = 0;
			if (j < 5) {
				iter = j + 1;
			} else if (j > 5) {
				iter = j;
			}
			/*
			 * The above reordering is to match the War3 attack type order. The ethereal
			 * table is organized:
			 * 
			 * Normal,Pierce,Siege,Magic,Chaos,Spells,Hero
			 * 
			 * 
			 * But the actual internal attack types are ordered:
			 * 
			 * Spells,Normal,Pierce,Siege,Magic,Chaos,Hero
			 */
			if (damageComponents[j].length() > 0) {
				try {
					this.etherealDamageBonus[iter] = Float.parseFloat(damageComponents[j]);
				} catch (final NumberFormatException e) {
					throw new RuntimeException("EtherealDamageBonus", e);
				}
			} else {
				this.etherealDamageBonus[iter] = 0;
			}
		}
		this.etherealDamageBonusAlly = miscData.getFieldValue("EtherealDamageBonusAlly") != 0;
		
		this.frostAttackSpeedDecrease = miscData.getFieldFloatValue("FrostAttackSpeedDecrease");
		this.frostMoveSpeedDecrease = miscData.getFieldFloatValue("FrostMoveSpeedDecrease");

		this.allowMultiBounce = miscData.getFieldValue("AllowMultiBounce") != 0;
		this.abolishMagicSmartDispel = miscData.getFieldValue("AbolishMagicDispelSmart") != 0;
		this.invulnerableSummonsTakeDispelDamage = miscData.getFieldValue("InvulnSummonDispelDamage") != 0;
		this.magicImmuneResistsDamage = miscData.getFieldValue("MagicImmunesResistDamage") != 0;
		this.magicImmuneResistsLeech = miscData.getFieldValue("MagicImmunesResistLeech") != 0;
		this.magicImmuneResistsThorns = miscData.getFieldValue("MagicImmunesResistThorns") != 0;
		this.magicImmuneResistsUltimates = miscData.getFieldValue("MagicImmunesResistUltimates") != 0;

		this.defendDeflection = miscData.getFieldValue("DefendDeflection") != 0;

		this.globalExperience = miscData.getFieldValue("GlobalExperience") != 0;
		this.maxLevelHeroesDrainExp = miscData.getFieldValue("MaxLevelHeroesDrainExp") != 0;
		this.buildingKillsGiveExp = miscData.getFieldValue("BuildingKillsGiveExp") != 0;

		// Measured: a map's cap of 0 makes the price 0 (HeroMaxReviveCostLumber); only a missing key caps nothing.
		this.heroMaxReviveCostGold = capField(miscData, "HeroMaxReviveCostGold");
		this.heroMaxReviveCostLumber = capField(miscData, "HeroMaxReviveCostLumber");
		this.heroMaxReviveTime = capField(miscData, "HeroMaxReviveTime");
		this.constructionRefundRate = miscData.getFieldFloatValue("ConstructionRefundRate");
		// Only a map's constants have this key; 0 is the game's own 100.
		final int foodCeilingField = miscData.getFieldValue("FoodCeiling");
		this.foodCeiling = foodCeilingField > 0 ? foodCeilingField : 100;
		this.upgradeRefundRate = miscData.getFieldFloatValue("UpgradeRefundRate");
		// Measured: a map's war3mapMisc.txt sets it; without the key a cancelled research gives everything back.
		this.researchRefundRate = miscData.hasFieldValue("ResearchRefundRate")
				? miscData.getFieldFloatValue("ResearchRefundRate")
				: 1.0f;
		// Measured: a map's war3mapMisc.txt rate applies to a cancelled unit in training, rounded down.
		this.trainRefundRate = miscData.hasFieldValue("TrainRefundRate")
				? miscData.getFieldFloatValue("TrainRefundRate")
				: 1.0f;
		// Measured: also for a revival cancelled while queued and for one whose altar dies, rounded down.
		this.reviveRefundRate = miscData.hasFieldValue("ReviveRefundRate")
				? miscData.getFieldFloatValue("ReviveRefundRate")
				: 1.0f;
		// Measured: a cancel then pays back less by the damage taken meanwhile (CUnitProduction.undamagedShare).
		this.constructionDamageRefundPenalty = miscData.getFieldValue("ConstructionDamageRefundPenalty") != 0;
		this.upgradeDamageRefundPenalty = miscData.getFieldValue("UpgradeDamageRefundPenalty") != 0;
		// Measured: when set, a magic-immune unit cannot be the target, as for other spells.
		this.ensnareIsMagic = miscData.getFieldValue("EnsnareIsMagic") != 0;
		this.webIsMagic = miscData.getFieldValue("WebIsMagic") != 0;
		this.displayEnemyInventory = !miscData.hasFieldValue("DisplayEnemyInventory")
				|| (miscData.getFieldValue("DisplayEnemyInventory") != 0);

		this.heroMaxAwakenCostGold = capField(miscData, "HeroMaxAwakenCostGold");
		this.heroMaxAwakenCostLumber = capField(miscData, "HeroMaxAwakenCostLumber");

		this.heroReviveManaStart = miscData.getFieldFloatValue("HeroReviveManaStart");
		this.heroReviveManaFactor = miscData.getFieldFloatValue("HeroReviveManaFactor");
		this.heroReviveLifeFactor = miscData.getFieldFloatValue("HeroReviveLifeFactor");
		this.heroAwakenManaStart = miscData.getFieldFloatValue("HeroAwakenManaStart");
		this.heroAwakenManaFactor = miscData.getFieldFloatValue("HeroAwakenManaFactor");
		this.heroAwakenLifeFactor = miscData.getFieldFloatValue("HeroAwakenLifeFactor");

		this.heroExpRange = miscData.getFieldValue("HeroExpRange");

		this.reviveBaseFactor = miscData.getFieldFloatValue("ReviveBaseFactor");
		this.reviveLevelFactor = miscData.getFieldFloatValue("ReviveLevelFactor");
		this.reviveBaseLumberFactor = miscData.getFieldFloatValue("ReviveBaseLumberFactor");
		this.reviveLumberLevelFactor = miscData.getFieldFloatValue("ReviveLumberLevelFactor");
		this.reviveMaxFactor = miscData.getFieldFloatValue("ReviveMaxFactor");
		this.reviveTimeFactor = miscData.getFieldFloatValue("ReviveTimeFactor");
		this.reviveMaxTimeFactor = miscData.getFieldFloatValue("ReviveMaxTimeFactor");

		this.awakenBaseFactor = miscData.getFieldFloatValue("AwakenBaseFactor");
		this.awakenLevelFactor = miscData.getFieldFloatValue("AwakenLevelFactor");
		this.awakenBaseLumberFactor = miscData.getFieldFloatValue("AwakenBaseLumberFactor");
		this.awakenLumberLevelFactor = miscData.getFieldFloatValue("AwakenLumberLevelFactor");
		this.awakenMaxFactor = miscData.getFieldFloatValue("AwakenMaxFactor");

		this.maxHeroLevel = miscData.getFieldValue("MaxHeroLevel");
		this.maxUnitLevel = miscData.getFieldValue("MaxUnitLevel");

		this.needHeroXPFormulaA = miscData.getFieldValue("NeedHeroXPFormulaA");
		this.needHeroXPFormulaB = miscData.getFieldValue("NeedHeroXPFormulaB");
		this.needHeroXPFormulaC = miscData.getFieldValue("NeedHeroXPFormulaC");
		this.grantHeroXPFormulaA = miscData.getFieldValue("GrantHeroXPFormulaA");
		this.grantHeroXPFormulaB = miscData.getFieldValue("GrantHeroXPFormulaB");
		this.grantHeroXPFormulaC = miscData.getFieldValue("GrantHeroXPFormulaC");
		this.grantNormalXPFormulaA = miscData.getFieldValue("GrantNormalXPFormulaA");
		this.grantNormalXPFormulaB = miscData.getFieldValue("GrantNormalXPFormulaB");
		this.grantNormalXPFormulaC = miscData.getFieldValue("GrantNormalXPFormulaC");

		// NeedHeroXP is the total experience for each level, starting at level 2 (200, 500, 900, 1400...).
		this.needHeroXpSum = parseTable(miscData.getField("NeedHeroXP"), this.needHeroXPFormulaA,
				this.needHeroXPFormulaB, this.needHeroXPFormulaC, this.maxHeroLevel, 2);
		this.needHeroXp = new int[this.needHeroXpSum.length];
		for (int i = 0; i < this.needHeroXp.length; i++) {
			this.needHeroXp[i] = i == 0 ? this.needHeroXpSum[i] : this.needHeroXpSum[i] - this.needHeroXpSum[i - 1];
		}
		this.grantHeroXp = parseTable(miscData.getField("GrantHeroXP"), this.grantHeroXPFormulaA,
				this.grantHeroXPFormulaB, this.grantHeroXPFormulaC, this.maxHeroLevel);
		this.grantNormalXp = parseTable(miscData.getField("GrantNormalXP"), this.grantNormalXPFormulaA,
				this.grantNormalXPFormulaB, this.grantNormalXPFormulaC, this.maxUnitLevel, 1);
		this.heroFactorXp = parseIntArray(miscData.getField("HeroFactorXP"));
		this.upkeepUsage = parseIntArray(miscData.getField("UpkeepUsage"));
		this.upkeepGoldTax = parseFloatArray(miscData.getField("UpkeepGoldTax"));
		this.upkeepLumberTax = parseFloatArray(miscData.getField("UpkeepLumberTax"));
		this.summonedKillFactor = miscData.getFieldFloatValue("SummonedKillFactor");
		this.strAttackBonus = miscData.getFieldFloatValue("StrAttackBonus");
		this.strHitPointBonus = miscData.getFieldFloatValue("StrHitPointBonus");
		this.strRegenBonus = miscData.getFieldFloatValue("StrRegenBonus");
		this.intManaBonus = miscData.getFieldFloatValue("IntManaBonus");
		this.intRegenBonus = miscData.getFieldFloatValue("IntRegenBonus");
		this.agiDefenseBonus = miscData.getFieldFloatValue("AgiDefenseBonus");
		this.agiDefenseBase = miscData.getFieldFloatValue("AgiDefenseBase");
		this.agiMoveBonus = miscData.getFieldFloatValue("AgiMoveBonus");
		this.agiAttackSpeedBonus = miscData.getFieldFloatValue("AgiAttackSpeedBonus");

		this.heroAbilityLevelSkip = miscData.getFieldValue("HeroAbilityLevelSkip");

		this.dropItemRange = miscData.getFieldFloatValue("DropItemRange");
		this.giveItemRange = miscData.getFieldFloatValue("GiveItemRange");
		this.pickupItemRange = miscData.getFieldFloatValue("PickupItemRange");
		this.pawnItemRange = miscData.getFieldFloatValue("PawnItemRange");
		this.pawnItemRate = miscData.getFieldFloatValue("PawnItemRate");
		this.neutralBuildingPollPeriod = miscData.getFieldFloatValue("NeutralBuildingPollPeriod");

		this.followRange = miscData.getFieldFloatValue("FollowRange");
		this.structureFollowRange = miscData.getFieldFloatValue("StructureFollowRange");
		this.followItemRange = miscData.getFieldFloatValue("FollowItemRange");

		this.spellCastRangeBuffer = miscData.getFieldFloatValue("SpellCastRangeBuffer");

		this.relativeUpgradeCosts = miscData.getFieldValue("RelativeUpgradeCost") == 0;

		this.minUnitSpeed = miscData.getFieldFloatValue("MinUnitSpeed");
		this.maxUnitSpeed = miscData.getFieldFloatValue("MaxUnitSpeed");
		this.minBldgSpeed = miscData.getFieldFloatValue("MinBldgSpeed");
		this.maxBldgSpeed = miscData.getFieldFloatValue("MaxBldgSpeed");

		this.chanceToMiss = miscData.getFieldFloatValue("ChanceToMiss");
		this.missDamageReduction = miscData.getFieldFloatValue("MissDamageReduction");
	}

	public float getAttackHalfAngle() {
		return this.attackHalfAngle;
	}

	public float getDamageRatioAgainst(final CAttackType attackType, final CDefenseType defenseType) {
		return this.damageBonusTable[attackType.ordinal()][defenseType.ordinal()];
	}

	public float getMaxCollisionRadius() {
		return this.maxCollisionRadius;
	}

	public float getDecayTime() {
		return this.decayTime;
	}

	public float getCallForHelp() {
		return this.callForHelp;
	}

	public float getCreepCallForHelp() {
		return this.creepCallForHelp;
	}

	public float getAICallForHelp() {
		return this.aiCallForHelp;
	}

	public float getGuardDistance() {
		return this.guardDistance;
	}

	public float getMaxGuardDistance() {
		return this.maxGuardDistance;
	}

	public float getGuardReturnTime() {
		return this.guardReturnTime;
	}

	public float getBoneDecayTime() {
		return this.boneDecayTime;
	}

	public float getDissipateTime() {
		return this.dissipateTime;
	}

	public float getBulletDeathTime() {
		return this.bulletDeathTime;
	}

	public float getCloseEnoughRange() {
		return this.closeEnoughRange;
	}

	public float getGameDayHours() {
		return this.gameDayHours;
	}

	public float getGameDayLength() {
		return this.gameDayLength;
	}

	public float getDawnTimeGameHours() {
		return this.dawnTimeGameHours;
	}

	public float getDuskTimeGameHours() {
		return this.duskTimeGameHours;
	}

	public float getStructureDecayTime() {
		return this.structureDecayTime;
	}

	public float getBuildingAngle() {
		return this.buildingAngle;
	}

	public float getRootAngle() {
		return this.rootAngle;
	}

	public float getFogFlashTime() {
		return fogFlashTime;
	}

	public float getDyingRevealRadius() {
		return dyingRevealRadius;
	}

	public float getFoggedAttackRevealRadius() {
		return foggedAttackRevealRadius;
	}

	public float getDefenseArmor() {
		return this.defenseArmor;
	}

	public boolean isCanDisableDivineShield() {
		return canDisableDivineShield;
	}

	public float[] getEtherealDamageBonus() {
		return etherealDamageBonus;
	}

	public boolean isEtherealDamageBonusAlly() {
		return etherealDamageBonusAlly;
	}

	public float getFrostAttackSpeedDecrease() {
		return frostAttackSpeedDecrease;
	}

	public float getFrostMoveSpeedDecrease() {
		return frostMoveSpeedDecrease;
	}

	public boolean isAllowMultiBounce() {
		return allowMultiBounce;
	}

	public boolean isAbolishMagicSmartDispel() {
		return abolishMagicSmartDispel;
	}

	public boolean isInvulnerableSummonsTakeDispelDamage() {
		return invulnerableSummonsTakeDispelDamage;
	}

	public boolean isMagicImmuneResistsDamage() {
		return magicImmuneResistsDamage;
	}

	public boolean isMagicImmuneResistsLeech() {
		return magicImmuneResistsLeech;
	}

	public boolean isMagicImmuneResistsThorns() {
		return magicImmuneResistsThorns;
	}

	public boolean isMagicImmuneResistsUltimates() {
		return magicImmuneResistsUltimates;
	}

	public boolean isDefendDeflection() {
		return defendDeflection;
	}

	public boolean isGlobalExperience() {
		return this.globalExperience;
	}

	public boolean isMaxLevelHeroesDrainExp() {
		return this.maxLevelHeroesDrainExp;
	}

	public boolean isBuildingKillsGiveExp() {
		return this.buildingKillsGiveExp;
	}

	public int getHeroAbilityLevelSkip() {
		return this.heroAbilityLevelSkip;
	}

	public int getHeroExpRange() {
		return this.heroExpRange;
	}

	public int getMaxHeroLevel() {
		return this.maxHeroLevel;
	}

	public float getSummonedKillFactor() {
		return this.summonedKillFactor;
	}

	public float getStrAttackBonus() {
		return this.strAttackBonus;
	}

	public float getStrHitPointBonus() {
		return this.strHitPointBonus;
	}

	public float getStrRegenBonus() {
		return this.strRegenBonus;
	}

	public float getIntManaBonus() {
		return this.intManaBonus;
	}

	public float getIntRegenBonus() {
		return this.intRegenBonus;
	}

	public float getAgiDefenseBonus() {
		return this.agiDefenseBonus;
	}

	public float getAgiDefenseBase() {
		return this.agiDefenseBase;
	}

	public float getAgiMoveBonus() {
		return this.agiMoveBonus;
	}

	public float getAgiAttackSpeedBonus() {
		return this.agiAttackSpeedBonus;
	}

	public float getHeroFactorXp(final int level) {
		return getTableValue(this.heroFactorXp, level) / 100f;
	}

	public int getNeedHeroXP(final int level) {
		return getTableValue(this.needHeroXp, level);
	}

	public int getNeedHeroXPSum(final int level) {
		return getTableValue(this.needHeroXpSum, level);
	}

	public int getGrantHeroXP(final int level) {
		return getTableValue(this.grantHeroXp, level);
	}

	public int getGrantNormalXP(final int level) {
		return getTableValue(this.grantNormalXp, level);
	}

	public float getDropItemRange() {
		return this.dropItemRange;
	}

	public float getPickupItemRange() {
		return this.pickupItemRange;
	}

	public float getGiveItemRange() {
		return this.giveItemRange;
	}

	public float getPawnItemRange() {
		return this.pawnItemRange;
	}

	public int getPawnItemValue(final int cost) {
		// rates such as 0.7f sit just below their decimal value; the bias keeps whole products whole
		return (int) ((cost * this.pawnItemRate) + 0.001f);
	}

	public float getNeutralBuildingPollPeriod() {
		return this.neutralBuildingPollPeriod;
	}

	public float getFollowRange() {
		return this.followRange;
	}

	public float getSpellCastRangeBuffer() {
		return this.spellCastRangeBuffer;
	}

	public int getHeroReviveGoldCost(final int originalCost, final int level) {
		final int goldRevivalCost = (int) (originalCost
				* (this.reviveBaseFactor + (this.reviveLevelFactor * (level - 1))));
		return capped(Math.min(goldRevivalCost, (int) (originalCost * this.reviveMaxFactor)),
				this.heroMaxReviveCostGold);
	}

	private static int capped(final int value, final int cap) {
		return cap >= 0 ? Math.min(value, cap) : value;
	}

	private static int capField(final Element miscData, final String key) {
		return miscData.hasFieldValue(key) ? miscData.getFieldValue(key) : -1;
	}

	public int getHeroReviveLumberCost(final int originalCost, final int level) {
		final int lumberRevivalCost = (int) (originalCost
				* (this.reviveBaseLumberFactor + (this.reviveLumberLevelFactor * (level - 1))));
		return capped(Math.min(lumberRevivalCost, (int) (originalCost * this.reviveMaxFactor)),
				this.heroMaxReviveCostLumber);
	}

	public int getHeroReviveTime(final int originalTime, final int level) {
		final int revivalTime = (int) (originalTime * level * this.reviveTimeFactor);
		return capped(Math.min(revivalTime, (int) (originalTime * this.reviveMaxTimeFactor)),
				this.heroMaxReviveTime);
	}

	/** The food cap ceiling the players who take part in the game start with. */
	public int getFoodCeiling() {
		return this.foodCeiling;
	}

	public float getConstructionRefundRate() {
		return this.constructionRefundRate;
	}

	public float getUpgradeRefundRate() {
		return this.upgradeRefundRate;
	}

	public float getResearchRefundRate() {
		return this.researchRefundRate;
	}

	public float getTrainRefundRate() {
		return this.trainRefundRate;
	}

	public float getReviveRefundRate() {
		return this.reviveRefundRate;
	}

	public boolean isConstructionDamageRefundPenalty() {
		return this.constructionDamageRefundPenalty;
	}

	public boolean isUpgradeDamageRefundPenalty() {
		return this.upgradeDamageRefundPenalty;
	}

	public boolean isEnsnareIsMagic() {
		return this.ensnareIsMagic;
	}

	public boolean isWebIsMagic() {
		return this.webIsMagic;
	}

	public boolean isDisplayEnemyInventory() {
		return this.displayEnemyInventory;
	}

	public int getHeroAwakenGoldCost(final int originalCost, final int level) {
		final int goldAwakenCost = (int) (originalCost
				* (this.awakenBaseFactor + (this.awakenLevelFactor * (level - 1))));
		return capped(Math.min(goldAwakenCost, (int) (originalCost * this.awakenMaxFactor)),
				this.heroMaxAwakenCostGold);
	}

	public int getHeroAwakenLumberCost(final int originalCost, final int level) {
		final int lumberAwakenCost = (int) (originalCost
				* (this.awakenBaseLumberFactor + (this.awakenLumberLevelFactor * (level - 1))));
		return capped(Math.min(lumberAwakenCost, (int) (originalCost * this.awakenMaxFactor)),
				this.heroMaxAwakenCostLumber);
	}

	public float getHeroAwakenLifeFactor() {
		return this.heroAwakenLifeFactor;
	}

	public float getHeroAwakenManaFactor() {
		return this.heroAwakenManaFactor;
	}

	public float getHeroAwakenManaStart() {
		return this.heroAwakenManaStart;
	}

	public float getHeroReviveLifeFactor() {
		return this.heroReviveLifeFactor;
	}

	public float getHeroReviveManaFactor() {
		return this.heroReviveManaFactor;
	}

	public float getHeroReviveManaStart() {
		return this.heroReviveManaStart;
	}

	public boolean isRelativeUpgradeCosts() {
		return this.relativeUpgradeCosts;
	}

	public float getMinUnitSpeed() {
		return minUnitSpeed;
	}

	public float getMaxUnitSpeed() {
		return maxUnitSpeed;
	}

	public float getMinBldgSpeed() {
		return minBldgSpeed;
	}

	public float getMaxBldgSpeed() {
		return maxBldgSpeed;
	}

	public float getChanceToMiss() {
		return chanceToMiss;
	}

	public float getMissDamageReduction() {
		return missDamageReduction;
	}

	private static int getTableValue(final int[] table, int level) {
		if (level <= 0) {
			return 0;
		}
		if (level > table.length) {
			level = table.length;
		}
		return table[level - 1];
	}

	/*
	 * This incorporates the function "f(x)" documented both on
	 * http://classic.battle.net/war3/basics/heroes.shtml and also on MiscGame.txt.
	 */
	private static int[] parseTable(final String txt, final int formulaA, final int formulaB, final int formulaC,
			final int tableSize) {
		return parseTable(txt, formulaA, formulaB, formulaC, tableSize, 0);
	}

	/**
	 * firstLevel is the x of the first entry in f(x): GrantNormalXP starts at unit level 1 (25, 40, 60, 85...),
	 * NeedHeroXP at hero level 2.
	 */
	private static int[] parseTable(final String txt, final int formulaA, final int formulaB, final int formulaC,
			final int tableSize, final int firstLevel) {
		final String[] splitTxt = txt.split(",");
		final int[] result = new int[tableSize];
		for (int i = 0; i < tableSize; i++) {
			if (i < splitTxt.length) {
				result[i] = ABDataText.parseInt(splitTxt[i]);
			} else {
				result[i] = (formulaA * result[i - 1]) + (formulaB * (i + firstLevel)) + formulaC;
			}
		}
		return result;
	}

	public int getUpkeepLevel(final int foodUsed) {
		int level = 0;
		while ((level < this.upkeepUsage.length) && (foodUsed > this.upkeepUsage[level])) {
			level++;
		}
		return level;
	}

	public int[] getUpkeepUsage() {
		return this.upkeepUsage;
	}

	public float[] getUpkeepGoldTax() {
		return this.upkeepGoldTax;
	}

	public float[] getUpkeepLumberTax() {
		return this.upkeepLumberTax;
	}

	public int applyUpkeepGoldTax(final int gold, final int foodUsed) {
		return applyTax(gold, this.upkeepGoldTax, getUpkeepLevel(foodUsed));
	}

	public int applyUpkeepLumberTax(final int lumber, final int foodUsed) {
		return applyTax(lumber, this.upkeepLumberTax, getUpkeepLevel(foodUsed));
	}

	private static int applyTax(final int amount, final float[] taxes, final int level) {
		if (taxes.length == 0) {
			return amount;
		}
		return Math.round(amount * (1 - taxes[Math.min(level, taxes.length - 1)]));
	}

	private static float[] parseFloatArray(final String txt) {
		final String[] splitTxt = txt.split(",");
		final float[] result = new float[splitTxt.length];
		for (int i = 0; i < splitTxt.length; i++) {
			result[i] = ABDataText.parseFloat(splitTxt[i]);
		}
		return result;
	}

	private static int[] parseIntArray(final String txt) {
		final String[] splitTxt = txt.split(",");
		final int[] result = new int[splitTxt.length];
		for (int i = 0; i < splitTxt.length; i++) {
			result[i] = ABDataText.parseInt(splitTxt[i]);
		}
		return result;
	}
}
