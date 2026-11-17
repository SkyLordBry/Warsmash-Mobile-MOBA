package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;
import java.util.List;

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

	MeleeUIMoba(final MeleeUI ui) {
		this.ui = ui;
	}

	static boolean isEnabled() {
		return WarsmashConstants.MOBA_CONTROLS;
	}

	/** The player's hero: the first living one, or the first at all while they are all dead. */
	private CUnit localHero() {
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
		if ((heroRender != null) && (this.locked || this.spaceHeld)) {
			if (cameraManager.getTargetControllerUnit() != heroRender) {
				cameraManager.setTargetController(heroRender, 0, 0, false);
			}
			this.followed = heroRender;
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
			return MeleeUIInput.isControlDown() ? learnSkill(skill) : castSkill(skill);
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
	private RenderUnit actingHero() {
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

	/**
	 * The hero's skills in the order of the skill menu, row by row and left to right (Q, W, E, R, T), the slots the map
	 * gives them. The data order is not that (DotA lists Attribute Bonus first); skills without a place follow, and
	 * Attribute Bonus comes last.
	 */
	private List<War3ID> orderedSkills(final CAbilityHero heroData) {
		final List<War3ID> skills = new java.util.ArrayList<>(heroData.getSkillsAvailable());
		final java.util.Map<War3ID, Integer> keys = new java.util.HashMap<>();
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
		return skills;
	}

	private void select(final RenderUnit unit) {
		final List<RenderWidget> selection = Arrays.asList(unit);
		this.ui.input.selectWidgets(selection);
		this.ui.war3MapViewer.doSelectUnit(selection);
	}

	private boolean castSkill(final int index) {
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
		quickCastAtCursor();
		return true;
	}

	private boolean learnSkill(final int index) {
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
		quickCastAtCursor();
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
