package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;

/**
 * MOBA controls for a game about one hero (the [Emulator] MobaControls=1 setting):
 * <ul>
 * <li>the camera is locked on the player's hero; Y toggles the lock, and while it is off, holding Space centers on the
 * hero;</li>
 * <li>Q, W, E, R and T cast the hero's first to fifth skill (in the order of its data) at once, at the unit or ground
 * under the cursor; over the interface the skill waits for a click instead;</li>
 * <li>Ctrl with those keys learns the skill;</li>
 * <li>1 to 6 use the items in the inventory slots, the same way.</li>
 * </ul>
 * Everything goes through the command card and the world click of the normal interface, so the game's own rules (cost,
 * cooldown, range, targets allowed) and the player's command stream are the same as with the mouse.
 */
final class MeleeUIMoba {
	private static final int ITEM_KEYS = 6;

	/** Q, W, E, R, T: the first to fifth skill; -1 for any other key. */
	private static int skillIndex(final int keycode) {
		switch (keycode) {
		case Input.Keys.Q:
			return 0;
		case Input.Keys.W:
			return 1;
		case Input.Keys.E:
			return 2;
		case Input.Keys.R:
			return 3;
		case Input.Keys.T:
			return 4;
		default:
			return -1;
		}
	}

	private final MeleeUI ui;
	private boolean locked = true;
	private boolean spaceHeld;
	/** The unit this class made the camera follow; a script's own camera target is left alone. */
	private RenderUnit followed;
	/** A unit the mobile controls follow instead of the hero while it is set (a courier being driven). */
	private RenderUnit followUnit;
	/** How far the camera leans off the hero, in the world, while the mobile controls aim a skill. */
	private float aimPanX;
	private float aimPanY;

	MeleeUIMoba(final MeleeUI ui) {
		this.ui = ui;
	}

	static boolean isEnabled() {
		return WarsmashConstants.MOBA_CONTROLS;
	}

	/**
	 * Follows a unit rather than the hero (a courier the player has selected), or the hero again when null; the camera
	 * lock and the pan of an aimed skill stay on whatever is followed.
	 */
	void follow(final RenderUnit unit) {
		this.followUnit = unit;
	}

	/** Leans the hero-locked camera off the hero toward an aimed skill (0, 0 to center it again). */
	void setAimPan(final float x, final float y) {
		this.aimPanX = x;
		this.aimPanY = y;
	}

	/** The player's hero: the first living one, or the first at all while they are all dead. */
	CUnit localHero() {
		if (this.ui.localPlayer == null) {
			return null;
		}
		CUnit first = null;
		for (final CUnit hero : this.ui.localPlayer.getHeroes()) {
			if (first == null) {
				first = hero;
			}
			if (!hero.isDead()) {
				return hero;
			}
		}
		return first;
	}

	void update() {
		if (!isEnabled() || !this.ui.userControlEnabled) {
			return;
		}
		final GameCameraManager cameraManager = this.ui.getCameraManager();
		final CUnit hero = localHero();
		final RenderUnit heroRender = hero == null ? null : this.ui.war3MapViewer.getRenderPeer(hero);
		final RenderUnit followed = (this.followUnit != null) ? this.followUnit : heroRender;
		if ((followed != null) && (this.locked || this.spaceHeld)) {
			if (cameraManager.getTargetControllerUnit() != followed) {
				cameraManager.setTargetController(followed, this.aimPanX, this.aimPanY, false);
			}
			else {
				cameraManager.setTargetControllerOffset(this.aimPanX, this.aimPanY);
			}
			this.followed = followed;
		}
		else if (this.followed != null) {
			if (cameraManager.getTargetControllerUnit() == this.followed) {
				cameraManager.setTargetController(null, 0, 0, false);
			}
			this.followed = null;
		}
	}

	boolean keyDown(final int keycode) {
		if (!isEnabled() || MeleeUIInput.isAltDown()) {
			return false;
		}
		if (keycode == Input.Keys.Y) {
			this.locked = !this.locked;
			update();
			return true;
		}
		if (keycode == Input.Keys.SPACE) {
			this.spaceHeld = true;
			update();
			return true;
		}
		if ((keycode >= Input.Keys.NUM_1) && (keycode < (Input.Keys.NUM_1 + ITEM_KEYS))
				&& !MeleeUIInput.isControlDown() && !MeleeUIInput.isShiftDown()) {
			return useItem(keycode - Input.Keys.NUM_1);
		}
		final int skill = skillIndex(keycode);
		if (skill != -1) {
			return MeleeUIInput.isControlDown() ? learnSkill(skill) : castSkill(skill, true);
		}
		return false;
	}

	boolean keyUp(final int keycode) {
		if (!isEnabled()) {
			return false;
		}
		if (keycode == Input.Keys.SPACE) {
			this.spaceHeld = false;
			update();
			return true;
		}
		return false;
	}

	/**
	 * The unit the keys act on: the selected unit when it is one of the player's heroes (a second hero the map gives),
	 * otherwise the player's hero, which is selected for it.
	 */
	RenderUnit actingHero() {
		final RenderUnit selected = this.ui.selectedUnit;
		if ((selected != null) && selected.getSimulationUnit().isHero()
				&& (selected.getSimulationUnit().getPlayerIndex() == this.ui.localPlayer.getId())) {
			return selected;
		}
		final CUnit hero = localHero();
		if ((hero == null) || hero.isDead()) {
			return null;
		}
		final RenderUnit heroRender = this.ui.war3MapViewer.getRenderPeer(hero);
		if (heroRender == null) {
			return null;
		}
		select(heroRender);
		return heroRender;
	}

	private static final War3ID ATTRIBUTE_BONUS = War3ID.fromString("Aamk");
	private final Map<CAbilityHero, List<War3ID>> orderedSkillCache = new IdentityHashMap<>();
	private final Map<CAbilityHero, Integer> orderedSkillSourceSize = new IdentityHashMap<>();

	/**
	 * The hero's skills in the order of the skill menu, row by row and left to right (Q, W, E, R, T), the slots the map
	 * gives them. The data order is not that (DotA lists Attribute Bonus first); skills without a place follow, and
	 * Attribute Bonus comes last.
	 */
	private List<War3ID> orderedSkills(final CAbilityHero heroData) {
		final Set<War3ID> raw = heroData.getSkillsAvailable();
		final List<War3ID> cached = this.orderedSkillCache.get(heroData);
		final Integer cachedSize = this.orderedSkillSourceSize.get(heroData);
		if ((cached != null) && (cachedSize != null) && (cachedSize.intValue() == raw.size())) {
			return cached;
		}
		final List<War3ID> skills = new java.util.ArrayList<>(raw);
		final Map<War3ID, Integer> keys = new java.util.HashMap<>();
		for (int i = 0; i < skills.size(); i++) {
			final War3ID skill = skills.get(i);
			int key = 1000 + i;
			if (ATTRIBUTE_BONUS.equals(skill)) {
				key = 2000 + i;
			}
			else {
				final com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI abilityUI = this.ui.war3MapViewer
						.getAbilityDataUI().getUI(skill);
				// The skill menu's place (its learn button) is the slot the map gives the skill; the skill's own
				// button may be anywhere or nowhere (passives, abilities a script adds in its stead).
				com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI icon = abilityUI == null ? null
						: abilityUI.getLearnIconUI();
				if ((icon == null) && (abilityUI != null)) {
					icon = abilityUI.getOnIconUI(0);
				}
				if (icon != null) {
					final int x = icon.getButtonPositionX();
					final int y = icon.getButtonPositionY();
					if ((x >= 0) && (x < MeleeUI.COMMAND_CARD_WIDTH) && (y >= 0) && (y < MeleeUI.COMMAND_CARD_HEIGHT)) {
						key = (y * MeleeUI.COMMAND_CARD_WIDTH) + x;
					}
				}
			}
			keys.put(skill, key);
		}
		skills.sort(java.util.Comparator.comparingInt(keys::get));
		this.orderedSkillCache.put(heroData, skills);
		this.orderedSkillSourceSize.put(heroData, raw.size());
		return skills;
	}

	void select(final RenderUnit unit) {
		final List<RenderWidget> selection = Arrays.asList(unit);
		this.ui.input.selectWidgets(selection);
		this.ui.war3MapViewer.doSelectUnit(selection);
	}

	/** @param quick cast a skill that needs a target at once, at the cursor, as the keys do */
	boolean castSkill(final int index, final boolean quick) {
		final RenderUnit hero = actingHero();
		if (hero == null) {
			return false;
		}
		final CAbilityHero heroData = hero.getSimulationUnit().getHeroData();
		if (heroData == null) {
			return false;
		}
		final List<War3ID> skills = orderedSkills(heroData);
		if (index >= skills.size()) {
			return true;
		}
		final War3ID skillId = skills.get(index);
		CAbility skill = null;
		for (final CAbility ability : hero.getSimulationUnit().getAbilities()) {
			if (!(ability instanceof CAbilityHero) && skillId.equals(ability.getAlias())) {
				skill = ability;
				break;
			}
		}
		if (skill == null) {
			// Not learned yet.
			return true;
		}
		CommandCardIcon button = findCommandButton(skill.getHandleId());
		if (button == null) {
			// The card shows a sub menu (the skill menu, a spell book); the skill is on the main card.
			this.ui.commands.openMenu(0);
			button = findCommandButton(skill.getHandleId());
		}
		if (button == null) {
			return true;
		}
		button.onClick(Input.Buttons.LEFT);
		if (quick) {
			quickCastAtCursor();
		}
		return true;
	}

	boolean learnSkill(final int index) {
		final RenderUnit hero = actingHero();
		if (hero == null) {
			return false;
		}
		final CUnit unit = hero.getSimulationUnit();
		final CAbilityHero heroData = unit.getHeroData();
		if ((heroData == null) || (heroData.getSkillPoints() <= 0)) {
			return true;
		}
		final List<War3ID> skills = orderedSkills(heroData);
		if (index >= skills.size()) {
			return true;
		}
		// The skill menu's buttons give the hero ability the skill's id as the order.
		this.ui.onClick(heroData.getHandleId(), skills.get(index).getValue(), false);
		return true;
	}

	private boolean useItem(final int slot) {
		return useItem(slot, true);
	}

	boolean useItem(final int slot, final boolean quick) {
		RenderUnit unit = this.ui.selectedUnit;
		if ((unit == null) || (unit.getSimulationUnit().getPlayerIndex() != this.ui.localPlayer.getId())
				|| (unit.getSimulationUnit().getInventoryData() == null)) {
			unit = actingHero();
		}
		if ((unit == null) || (unit.getSimulationUnit().getInventoryData() == null)) {
			return false;
		}
		final int width = this.ui.inventoryWidth;
		if (slot >= (MeleeUI.INVENTORY_HEIGHT * width)) {
			return false;
		}
		final CommandCardIcon icon = this.ui.inventoryIcons[slot / width][slot % width];
		if ((icon == null) || (icon.getOrderId() == 0)) {
			return true;
		}
		icon.onClick(Input.Buttons.LEFT);
		if (quick) {
			quickCastAtCursor();
		}
		return true;
	}

	private CommandCardIcon findCommandButton(final int abilityHandleId) {
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				final CommandCardIcon button = this.ui.commandCard[j][i];
				if ((button != null) && !button.isMenuButton() && (button.getOrderId() != 0)
						&& (button.getAbilityHandleId() == abilityHandleId)) {
					return button;
				}
			}
		}
		return null;
	}

	/** The hero's skill in that place (Q to T), learned or not; null when there is none. */
	War3ID skillAt(final CUnit hero, final int index) {
		final CAbilityHero heroData = hero == null ? null : hero.getHeroData();
		if (heroData == null) {
			return null;
		}
		final List<War3ID> skills = orderedSkills(heroData);
		return index < skills.size() ? skills.get(index) : null;
	}

	/** The icon of the hero's skill in that place, learned or not; null when there is none. */
	com.badlogic.gdx.graphics.Texture skillIcon(final CUnit hero, final int index) {
		final War3ID skillId = skillAt(hero, index);
		if (skillId == null) {
			return null;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI abilityUI = this.ui.war3MapViewer
				.getAbilityDataUI().getUI(skillId);
		if (abilityUI == null) {
			return null;
		}
		com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI icon = abilityUI.getOnIconUI(0);
		if (icon == null) {
			icon = abilityUI.getLearnIconUI();
		}
		return icon == null ? null : icon.getIcon();
	}

	/** The command button of the hero's skill in that place, as the command card shows it now; null when not learned. */
	CommandCardIcon skillButton(final CUnit hero, final int index) {
		final War3ID skillId = skillAt(hero, index);
		if (skillId == null) {
			return null;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (!(ability instanceof CAbilityHero) && skillId.equals(ability.getAlias())) {
				return findCommandButton(ability.getHandleId());
			}
		}
		return null;
	}

	/** The level the hero has of the skill in that place, 0 when not learned. */
	int skillLevel(final CUnit hero, final int index) {
		final War3ID skillId = skillAt(hero, index);
		if (skillId == null) {
			return 0;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (!(ability instanceof CAbilityHero) && skillId.equals(ability.getAlias())) {
				return ability instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility
						? Math.max(1,
								((com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility) ability)
										.getLevel())
						: 1;
			}
		}
		return 0;
	}

	/** How many levels the skill in that place has, 0 when unknown. */
	int skillMaxLevel(final CUnit hero, final int index) {
		final War3ID skillId = skillAt(hero, index);
		if (skillId == null) {
			return 0;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType<?> type = this.ui.war3MapViewer.simulation
				.getAbilityData().getAbilityType(skillId);
		return type == null ? 0 : type.getLevelCount();
	}

	/** Whether the hero can learn a level of the skill in that place now. */
	boolean canLearn(final CUnit hero, final int index) {
		final CAbilityHero heroData = hero == null ? null : hero.getHeroData();
		final War3ID skillId = skillAt(hero, index);
		if ((heroData == null) || (skillId == null) || (heroData.getSkillPoints() <= 0)) {
			return false;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation game = this.ui.war3MapViewer.simulation;
		int level = 0;
		for (final CAbility ability : hero.getAbilities()) {
			if (!(ability instanceof CAbilityHero) && skillId.equals(ability.getAlias())
					&& (ability instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility)) {
				level = ((com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility) ability)
						.getLevel();
			}
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType<?> type = game
				.getAbilityData().getAbilityType(skillId);
		return (type != null) && (level < type.getLevelCount())
				&& (heroData.getHeroLevel() >= game.getAbilityData().getHeroRequiredLevel(game, skillId, level));
	}

	/** The inventory button of the slot (0 to 5), as the console shows it now; null when the slot is empty. */
	CommandCardIcon itemButton(final int slot) {
		final int width = this.ui.inventoryWidth;
		if ((width <= 0) || (slot >= (MeleeUI.INVENTORY_HEIGHT * width))) {
			return null;
		}
		final CommandCardIcon icon = this.ui.inventoryIcons[slot / width][slot % width];
		return (icon == null) || (icon.getOrderId() == 0) ? null : icon;
	}

	/** A skill or item waiting for a target gets the unit or ground under the screen point, as a click there. */
	void castAt(final int screenX, final int screenY) {
		if (this.ui.activeCommand == null) {
			return;
		}
		final float worldScreenY = Gdx.graphics.getHeight() - screenY;
		// Straight to the world click, past the mobile buttons, which would take a point over them.
		this.ui.input.touchDown(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
		this.ui.input.touchUp(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
	}

	/** Gives the waiting point/area skill exact world coordinates, bypassing HUD/minimap screen-hit interception. */
	boolean castAtWorldPoint(final float worldX, final float worldY) {
		if ((this.ui.activeCommand == null) || (this.ui.activeCommandUnit == null)
				|| (this.ui.draggingItem != null)) {
			return false;
		}
		final AbilityPointTarget targetPoint = new AbilityPointTarget(worldX, worldY);
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver = BooleanAbilityTargetCheckReceiver
				.<AbilityPointTarget>getInstance().reset();
		this.ui.activeCommand.checkCanTarget(this.ui.war3MapViewer.simulation,
				this.ui.activeCommandUnit.getSimulationUnit(), this.ui.localPlayer.getId(),
				this.ui.activeCommandOrderId, false, targetPoint, receiver);
		if (!receiver.isTargetable()) {
			return false;
		}
		MeleeUI.clickLocationTemp.set(worldX, worldY,
				this.ui.war3MapViewer.terrain.getGroundHeight(worldX, worldY));
		this.ui.war3MapViewer.showConfirmation(MeleeUI.clickLocationTemp, 0, 1, 0);
		this.ui.unitOrderListener.issuePointOrder(this.ui.activeCommandUnit.getSimulationUnit().getHandleId(),
				this.ui.activeCommand.getHandleId(), this.ui.activeCommandOrderId, worldX, worldY, false);
		final RenderUnit selected = this.ui.getSelectedUnit();
		if ((selected != null) && selected.soundset.yes.playUnitResponse(
				this.ui.war3MapViewer.worldScene.audioContext, selected)) {
			this.ui.infoPanel.portraitTalk(selected.soundset.yes);
		}
		this.ui.selectedSoundCount = 0;
		this.ui.subMenuOrderIdStack.clear();
		this.ui.activeCommandUnit = null;
		this.ui.activeCommand = null;
		this.ui.activeCommandOrderId = -1;
		this.ui.commands.clearAndRepopulateCommandCard();
		return true;
	}

	/** Gives the waiting unit-targeted skill a specific unit, bypassing screen raycast occlusion. */
	boolean castAtUnit(final CUnit target) {
		if ((this.ui.activeCommand == null) || (this.ui.activeCommandUnit == null) || (target == null)) {
			return false;
		}
		final CWidgetAbilityTargetCheckReceiver receiver = CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		this.ui.activeCommand.checkCanTarget(this.ui.war3MapViewer.simulation,
				this.ui.activeCommandUnit.getSimulationUnit(), this.ui.localPlayer.getId(),
				this.ui.activeCommandOrderId, false, target, receiver);
		if (receiver.getTarget() == null) {
			return false;
		}
		final RenderWidget renderTarget = this.ui.war3MapViewer.getRenderPeer(receiver.getTarget());
		if (renderTarget != null) {
			this.ui.commands.useActiveCommandOnUnit(false, renderTarget);
			return true;
		}
		return false;
	}

	/**
	 * A skill that needs a target is now waiting for a click; it gets one at once where the cursor is, as a click on
	 * the world there would give it. Over the interface or the minimap it keeps waiting for the player's click.
	 */
	private void quickCastAtCursor() {
		if (this.ui.activeCommand == null) {
			return;
		}
		final int screenX = Gdx.input.getX();
		final int screenY = Gdx.input.getY();
		if (this.ui.input.isOverClickableUi(screenX, screenY)) {
			return;
		}
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		if (this.ui.meleeUIMinimap.containsMouse(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)) {
			return;
		}
		final float worldScreenY = Gdx.graphics.getHeight() - screenY;
		this.ui.touchDown(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
		this.ui.touchUp(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
	}
}
