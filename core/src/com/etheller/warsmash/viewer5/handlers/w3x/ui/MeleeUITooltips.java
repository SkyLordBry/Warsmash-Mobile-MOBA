package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Locale;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.mdx.Geoset;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ModelTop;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType.UpgradeLevel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CUpgradeClass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;

/**
 * The console's tool tips, the hover tips over the world and the health and mana bars drawn
 * over units.
 */
final class MeleeUITooltips {
	private StringFrame tooltipText;
	private StringFrame tooltipUberTipText;
	private StringFrame tooltipInfoText;
	private SetPoint uberTipBelowInfoSetPoint;
	private UIFrame[] tooltipResourceFrames;
	private TextureFrame[] tooltipResourceIconFrames;
	private StringFrame[] tooltipResourceTextFrames;
	private SetPoint uberTipNoResourcesSetPoint;
	private SetPoint uberTipWithResourcesSetPoint;
	private static final float BAR_HEIGHT = 16;
	private static final float HERO_FRAME_PAD = 3;
	private static final float HERO_FRAME_HEIGHT_RATIO = 0.156f;
	private static final float BAR_GAP = 4;
	private final java.util.Map<MdxModel, Float> modelTops = new java.util.WeakHashMap<>();
	private final Vector3 topPoint = new Vector3();
	private final Vector2 topScreen = new Vector2();
	private final java.util.List<HeroBar> heroBars = new java.util.ArrayList<>();
	private BitmapFont levelFont;
	private WorldBarLayer worldBarLayer;
	private final java.util.Map<UIFrame, String[]> frameTooltips = new java.util.HashMap<>();

	private static final int RESOURCE_GOLD = 0;
	private static final int RESOURCE_LUMBER = 1;
	private static final int RESOURCE_SUPPLY = 2;
	private static final int RESOURCE_UPKEEP = 3;
	private static final int TIME_OF_DAY = 4;
	private static final int ATTACK_ONE = 5;
	private static final int ATTACK_TWO = 6;
	private static final int ARMOR = 7;
	private static final int HERO_ATTRIBUTES = 8;
	private static final int RANK = 9;
	private static final int FOOD = 10;
	private static final String GREEN = "|cff00ff00";
	private static final String RED = "|cffff0000";
	/** The gold key mark the game puts after a name, "(|cfffed312F8|r)". */
	private static final Pattern HOTKEY_MARK = Pattern.compile("(?i)\\s*\\(\\|cfffed312[^|]*\\|r\\)");
	private static final float RESOURCE_BAR_ICON_WIDTH = 0.01640625f;
	/** The clock dial at the top middle of the console; the sprite frame itself has no size. */
	private static final float CLOCK_WIDTH = 0.047f;
	private static final float CLOCK_HEIGHT = 0.045f;
	/*
	 * The console tool tip as 1.29 draws it: a box of fixed width over the command card's right edge whose name,
	 * never wrapped, widens it when longer; the costs follow the name, each after the number before it. The
	 * border is drawn inside the frame, so the frame is a little larger than the box seen.
	 */
	private static final float TOOLTIP_WIDTH = 0.2204f;
	private static final float TOOLTIP_BOTTOM = 0.1626f;
	private static final float TOOLTIP_RIGHT = 0.0005f;
	private static final float TOOLTIP_INSET = 0.0058f;
	private static final float TEXT_WRAP_WIDTH = 0.210f;
	private static final float TEXT_TOP = 0.0059f;
	private static final float TEXT_BOTTOM = 0.0027f;
	private static final float GAP_BELOW_NAME = 0.0050f;
	private static final float GAP_BELOW_INFO = 0.0037f;
	private static final float COSTS_ROW = 0.0131f;
	private static final float COSTS_BELOW_NAME = 0.0076f;
	private static final float COST_SPACING = 0.007f;
	private static final float GAP_BELOW_COSTS = COSTS_ROW + GAP_BELOW_NAME;
	/*
	 * Without the enhanced tool tips 1.29 draws a box just around the name, the costs, the gray lines and the
	 * requirements, right of the pointer and on the part pointed at; the resource bar then has none.
	 */
	private static final float SIMPLE_TIP_RIGHT_OF_POINTER = 0.021f;
	private static final float SIMPLE_TIP_OVER_FRAME = 0.001f;
	private static final float SIMPLE_TEXT_WRAP_WIDTH = 0.200f;

	final MeleeUI ui;
	/** Where the pointer was when the tool tip came up, for the box without the enhanced tool tips. */
	private float pointerX;

	MeleeUITooltips(final MeleeUI ui) {
		this.ui = ui;
	}

	void createTooltips() {
		this.ui.tooltipFrame = this.ui.rootFrame.createFrame("SmashToolTip", this.ui.rootFrame, 0, 0);
		this.ui.tooltipFrame.setWidth(GameUI.convertX(this.ui.uiViewport, TOOLTIP_WIDTH));
		this.tooltipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashToolTipText", 0);
		// The name never wraps: a longer one widens the box instead.
		this.tooltipText.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT,
				GameUI.convertX(this.ui.uiViewport, TOOLTIP_INSET), GameUI.convertY(this.ui.uiViewport, -TEXT_TOP)));
		this.ui.tooltipFrame.setVisible(false);

		this.ui.hovertipFrame = this.ui.rootFrame.createFrame("SmashHoverTip", this.ui.rootFrame, 0, 0);
		this.ui.hovertipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashHoverTipText", 0);
		this.ui.hovertipText.setWidth(GameUI.convertX(this.ui.uiViewport, 0.274f));
		this.ui.hovertipText.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT,
				GameUI.convertX(this.ui.uiViewport, 0.006f), GameUI.convertY(this.ui.uiViewport, -0.006f)));
		this.ui.hovertipFrame.setVisible(false);

		this.tooltipUberTipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashUberTipText", 0);
		this.tooltipUberTipText.setWidth(GameUI.convertX(this.ui.uiViewport, TEXT_WRAP_WIDTH));
		this.uberTipNoResourcesSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_NAME));
		this.uberTipWithResourcesSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_COSTS));
		this.tooltipUberTipText.addSetPoint(this.uberTipNoResourcesSetPoint);
		this.tooltipInfoText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashToolTipInfoText", 0);
		this.tooltipInfoText.setWidth(GameUI.convertX(this.ui.uiViewport, TEXT_WRAP_WIDTH));
		this.tooltipInfoText.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_NAME)));
		this.uberTipBelowInfoSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipInfoText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_INFO));
		this.tooltipResourceFrames = new UIFrame[ResourceType.VALUES.length];
		this.tooltipResourceIconFrames = new TextureFrame[ResourceType.VALUES.length];
		this.tooltipResourceTextFrames = new StringFrame[ResourceType.VALUES.length];
		for (int i = 0; i < this.tooltipResourceFrames.length; i++) {
			this.tooltipResourceFrames[i] = this.ui.rootFrame.createFrame("SmashToolTipIconResource",
					this.ui.tooltipFrame, 0, i);
			this.tooltipResourceIconFrames[i] = (TextureFrame) this.ui.rootFrame
					.getFrameByName("SmashToolTipIconResourceBackdrop", i);
			this.tooltipResourceTextFrames[i] = (StringFrame) this.ui.rootFrame
					.getFrameByName("SmashToolTipIconResourceLabel", i);
			// Each cost follows the number before it, so a longer number pushes the next one along.
			if (i == 0) {
				this.tooltipResourceFrames[i].addSetPoint(new SetPoint(FramePoint.LEFT, this.tooltipText,
						FramePoint.BOTTOMLEFT, 0, GameUI.convertY(this.ui.uiViewport, -COSTS_BELOW_NAME)));
			}
			else {
				this.tooltipResourceFrames[i].addSetPoint(new SetPoint(FramePoint.LEFT,
						this.tooltipResourceTextFrames[i - 1], FramePoint.RIGHT,
						GameUI.convertX(this.ui.uiViewport, COST_SPACING), 0));
			}
			// have we really no better API than the below???
			((AbstractUIFrame) this.ui.tooltipFrame).add(this.tooltipResourceFrames[i]);
			this.ui.rootFrame.remove(this.tooltipResourceFrames[i]);
		}
	}

	String getWorldFrameHoverTipText(final CSimulation game, final RenderWidget whichUnit) {
		if (whichUnit instanceof RenderUnit) {
			final RenderUnit renderUnit = (RenderUnit) whichUnit;
			final CUnit simulationUnit = renderUnit.getSimulationUnit();
			final CAbilityHero heroData = simulationUnit.getHeroData();
			final int simulationUnitPlayerIndex = simulationUnit.getFakePlayerIndex();
			final boolean neutralHostile = simulationUnitPlayerIndex == (this.ui.war3MapViewer.getGameData().getMaxPlayers() - 4);
			final boolean neutralPassive = simulationUnitPlayerIndex == (this.ui.war3MapViewer.getGameData().getMaxPlayers() - 1);
			String returnValue = "";
			if ((simulationUnitPlayerIndex != this.ui.localPlayer.getId())
					&& (!this.ui.localPlayer.hasAlliance(simulationUnitPlayerIndex, CAllianceType.SHARED_CONTROL))
					&& (simulationUnitPlayerIndex < (this.ui.war3MapViewer.getGameData().getMaxPlayers() - 4))) {
				final CPlayer unitPlayer = game.getPlayer(simulationUnitPlayerIndex);
				final String name = unitPlayer.getName();
				if (name != null) {
					if (unitPlayer.hasAlliance(this.ui.localPlayer.getId(), CAllianceType.PASSIVE)) {
						if (unitPlayer.hasAlliance(this.ui.localPlayer.getId(), CAllianceType.SHARED_SPELLS)) {
							returnValue = "|CFF00FF00" + name;
						}
						else {
							returnValue = "|CFFFFFF00" + name;
						}
					}
					else {
						returnValue = "|CFFFF0000" + name;
					}
				}
			}
			if (heroData != null) {
				if (!returnValue.isEmpty()) {
					returnValue += "|r|n";
				}
				final String level = this.ui.rootFrame.getTemplates().getDecoratedString("LEVEL");
				return returnValue + heroData.getProperName() + "|n" + level + " " + heroData.getHeroLevel();
			}
			final CAbilityGoldMinable goldMineData = simulationUnit.getGoldMineData();
			final CAbilityOverlayedMine blightedGoldMineData = simulationUnit.getOverlayedGoldMineData();
			final boolean neutral = (neutralPassive && simulationUnit.isBuilding()) || neutralHostile
					|| (goldMineData != null) || (blightedGoldMineData != null);
			if (neutral) {
				if (!returnValue.isEmpty()) {
					returnValue += "|n";
				}
				returnValue += simulationUnit.getName();
				if (goldMineData != null) {
					final String colonGold = this.ui.rootFrame.getTemplates().getDecoratedString("COLON_GOLD");
					returnValue += "|n" + colonGold + " " + goldMineData.getGold();
				}
				else {
					if (blightedGoldMineData != null) {
						final String colonGold = this.ui.rootFrame.getTemplates().getDecoratedString("COLON_GOLD");
						returnValue += "|n" + colonGold + " " + blightedGoldMineData.getGold();
					}
				}
				final int creepLevel = simulationUnit.getUnitType().getLevel();
				if (neutralHostile && (creepLevel > 0)) {
					final String level = this.ui.rootFrame.getTemplates().getDecoratedString("LEVEL");
					returnValue += "|n" + level + " " + creepLevel;
				}
			}
			if (!returnValue.isEmpty()) {
				return returnValue;
			}
		}
		else if (whichUnit instanceof RenderItem) {
			final RenderItem renderItem = (RenderItem) whichUnit;
			final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI()
					.getItemUI(renderItem.getSimulationItem().getTypeId());
			final String nameOverride = renderItem.getSimulationItem().getNameOverride();
			return nameOverride != null ? nameOverride : itemUI.getName();
		}
		else if (whichUnit instanceof RenderDestructable) {
			final RenderDestructable renderDest = (RenderDestructable) whichUnit;
			final String name = renderDest.getSimulationDestructable().getDestType().getName();
			return name;
		}
		return null;
	}

	/**
	 * Draws the bars of the units in view: every unit when {@code all}, otherwise only the heroes, whose health, mana and
	 * level are always shown. What the mouse is over or a drag selection previews is drawn by its own code.
	 */
	void showStatusBars(final boolean all) {
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		final int width = Gdx.graphics.getWidth();
		final int height = Gdx.graphics.getHeight();
		for (final RenderUnit unit : this.ui.war3MapViewer.units) {
			final CUnit simulationUnit = unit.getSimulationUnit();
			final boolean hero = composedHero(simulationUnit);
			if ((!all && !hero) || ((unit == this.ui.mouseOverUnit) && (this.ui.mouseOverBarsShown || !hero))
					|| this.ui.dragSelectPreviewUnits.contains(unit) || simulationUnit.isDead()
					|| simulationUnit.isInvulnerable() || !unit.isSelectable(simulation, localPlayerIndex)) {
				continue;
			}
			MeleeUI.clickLocationTemp.set(unit.getX(), unit.getY(), unit.getZ());
			this.ui.war3MapViewer.worldScene.camera.worldToScreen(MeleeUI.screenCoordsVector,
					MeleeUI.clickLocationTemp);
			if ((MeleeUI.screenCoordsVector.x < 0) || (MeleeUI.screenCoordsVector.x > width)
					|| (MeleeUI.screenCoordsVector.y < 0) || (MeleeUI.screenCoordsVector.y > height)) {
				continue;
			}
			positionUnitBars(unit);
		}
	}

	static boolean isHero(final CUnit unit) {
		return unit.isHero() && !unit.isIllusion() && (unit.getHeroData() != null);
	}

	/** A hero shown with the composed bar; with the option off a hero has the plain bars every unit has. */
	private static boolean composedHero(final CUnit unit) {
		return isHero(unit) && GameOptions.get().isNewHeroBars();
	}

	/**
	 * Shows the bars of a unit: a hero's single composed bar, or a unit's health bar and its mana bar if it has any.
	 * Returns the health bar.
	 */
	SimpleStatusBarFrame positionUnitBars(final RenderUnit unit) {
		if (composedHero(unit.getSimulationUnit())) {
			return positionHeroBar(unit);
		}
		final SimpleStatusBarFrame healthBar = getHpBar();
		positionHealthBar(healthBar, unit, 1.0f);
		if (unit.getSimulationUnit().getMaximumMana() > 0) {
			positionManaBar(getHpBar(), unit, 1.0f);
		}
		return healthBar;
	}

	/**
	 * One hero's bar: the level in a dark box, the health and mana bars and a gold frame around them, as a single frame
	 * with its own bars, so that nothing of it can be left bound to another unit. Every point is given by the health
	 * bar, which is placed first.
	 */
	SimpleStatusBarFrame positionHeroBar(final RenderUnit unit) {
		final GameUI root = this.ui.rootFrame;
		if (this.ui.heroBarIndex >= this.heroBars.size()) {
			this.heroBars.add(new HeroBar(this.heroBars.size()));
		}
		final HeroBar bar = this.heroBars.get(this.ui.heroBarIndex++);
		final CUnit simulationUnit = unit.getSimulationUnit();
		final boolean mana = simulationUnit.getMaximumMana() > 0;
		final float side = BAR_HEIGHT * (mana ? 2 : 1);
		bar.frame.setVisible(true);
		positionHealthBar(bar.health, unit, 1.0f);
		bar.mana.setVisible(mana);
		if (mana) {
			positionManaBar(bar.mana, unit, 1.0f);
		}
		bar.back.setWidth(side);
		bar.back.setHeight(side);
		bar.back.clearFramePointAssignments();
		bar.back.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, bar.health, FramePoint.TOPLEFT, 0, 0));
		bar.gold.clearFramePointAssignments();
		bar.gold.addSetPoint(new SetPoint(FramePoint.TOPLEFT, bar.health, FramePoint.TOPLEFT, -side - HERO_FRAME_PAD,
				HERO_FRAME_PAD));
		bar.gold.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, bar.health, FramePoint.BOTTOMRIGHT, HERO_FRAME_PAD,
				-(mana ? BAR_HEIGHT : 0) - HERO_FRAME_PAD));
		bar.text.setText(Integer.toString(simulationUnit.getHeroData().getHeroLevel()));
		bar.frame.positionBounds(root, this.ui.uiViewport);
		return bar.health;
	}

	/** Hides the hero bars no hero took this frame. */
	void hideUnusedHeroBars() {
		for (int i = this.ui.heroBarIndex; i < this.heroBars.size(); i++) {
			this.heroBars.get(i).frame.setVisible(false);
		}
	}

	private final class HeroBar {
		final SimpleFrame frame;
		final TextureFrame gold;
		final TextureFrame back;
		final SimpleStatusBarFrame health;
		final SimpleStatusBarFrame mana;
		final SingleStringFrame text;

		HeroBar(final int n) {
			final GameUI root = MeleeUITooltips.this.ui.rootFrame;
			this.frame = new SimpleFrame("SmashHeroBar" + n, worldBarLayer());
			this.gold = new TextureFrame("SmashHeroBarFrame" + n, this.frame, true, null);
			this.gold.setTexture("HeroFrameBackground", root);
			this.back = new TextureFrame("SmashHeroBarLevelBack" + n, this.frame, true, null);
			this.back.setTexture("HeroFrameLevelBackground", root);
			this.health = new SimpleStatusBarFrame("SmashHeroHp" + n, this.frame, true, true, 3.0f);
			this.mana = new SimpleStatusBarFrame("SmashHeroMana" + n, this.frame, true, true, 3.0f);
			if (MeleeUITooltips.this.levelFont == null) {
				MeleeUITooltips.this.levelFont = root.generateFont(0.011f);
			}
			this.text = new SingleStringFrame("SmashHeroLevelText" + n, this.frame, Color.WHITE, TextJustify.CENTER,
					TextJustify.MIDDLE, MeleeUITooltips.this.levelFont);
			this.text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.back, FramePoint.TOPLEFT, 0, 0));
			this.text.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.back, FramePoint.BOTTOMRIGHT, 0, 0));
			this.frame.add(this.gold);
			this.frame.add(this.back);
			this.frame.add(this.health);
			this.frame.add(this.mana);
			this.frame.add(this.text);
			worldBarLayer().add(this.frame);
		}
	}

	/**
	 * The layer holding every world bar. It lies under the interface and clips its bars to the strip of the screen
	 * the world is seen in, so that no bar covers the console, the top bar or the clock.
	 */
	private final class WorldBarLayer extends SimpleFrame {
		private final Rectangle clip = new Rectangle();
		private final Rectangle scissor = new Rectangle();
		private final IntBuffer sceneScissor = BufferUtils.newIntBuffer(16);

		WorldBarLayer(final GameUI root) {
			super("SmashWorldBars", root);
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
				final GlyphLayout glyphLayout) {
			if (!MeleeUITooltips.this.ui.worldBarClip(this.clip)) {
				super.internalRender(batch, baseFont, glyphLayout);
				return;
			}
			batch.flush();
			// Popping the last scissor only switches the test off and leaves the box at the bars' strip, which the
			// interface's models drawn after this layer (the autocast sparkles of the command card) would then be cut by.
			Gdx.gl.glGetIntegerv(GL20.GL_SCISSOR_BOX, this.sceneScissor);
			final Viewport viewport = MeleeUITooltips.this.ui.uiViewport;
			ScissorStack.calculateScissors(viewport.getCamera(), viewport.getScreenX(), viewport.getScreenY(),
					viewport.getScreenWidth(), viewport.getScreenHeight(), batch.getTransformMatrix(), this.clip,
					this.scissor);
			if (ScissorStack.pushScissors(this.scissor)) {
				super.internalRender(batch, baseFont, glyphLayout);
				batch.flush();
				ScissorStack.popScissors();
			}
			Gdx.gl.glScissor(this.sceneScissor.get(0), this.sceneScissor.get(1), this.sceneScissor.get(2),
					this.sceneScissor.get(3));
		}
	}

	private WorldBarLayer worldBarLayer() {
		if (this.worldBarLayer == null) {
			final GameUI root = this.ui.rootFrame;
			this.worldBarLayer = new WorldBarLayer(root);
			final int console = root.getChildFrames().indexOf(this.ui.consoleUI);
			if (console >= 0) {
				root.add(console, this.worldBarLayer);
			}
			else {
				root.add(this.worldBarLayer);
			}
		}
		return this.worldBarLayer;
	}

	void positionHealthBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderWidget unit,
			final float alpha) {
		final float lifeRatioRemaining = unit.getSimulationWidget().getLife() / unit.getSimulationWidget().getMaxLife();
		positionStatusBar(simpleStatusBarFrame, unit, alpha, lifeRatioRemaining,
				Math.min(1.0f, 2.0f - (lifeRatioRemaining * 2)), Math.min(1.0f, lifeRatioRemaining * 2), 0, 0);
	}

	void positionManaBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderUnit unit,
			final float alpha) {
		positionStatusBar(simpleStatusBarFrame, unit, alpha,
				unit.getSimulationUnit().getMana() / unit.getSimulationUnit().getMaximumMana(), 0,
				olderHeroBar(unit) ? 0 : 0.68f, 1, BAR_HEIGHT);
	}

	private void positionStatusBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderWidget unit,
			final float alpha, final float ratio, final float red, final float green, final float blue,
			final float offsetY) {
		simpleStatusBarFrame.setVisible(true);
		MeleeUI.clickLocationTemp.x = unit.getX();
		MeleeUI.clickLocationTemp.y = unit.getY();
		MeleeUI.clickLocationTemp.z = unit.getZ();
		this.ui.war3MapViewer.worldScene.camera.worldToScreen(MeleeUI.screenCoordsVector, MeleeUI.clickLocationTemp);
		final boolean older = olderHeroBar(unit);
		// The bar hangs above the middle of the unit, over the top of the model on the screen. Perspective leans the top
		// of a tall building away from the screen's centre, so only the height is taken from the top.
		MeleeUI.screenCoordsVector.y = screenTop(unit);
		simpleStatusBarFrame.getBarFrame().setTexture("SimpleHpBarConsole", this.ui.rootFrame);
		simpleStatusBarFrame.getBorderFrame().setTexture("Textures\\Black32.blp", this.ui.rootFrame);
		simpleStatusBarFrame.getBorderFrame().setColor(0f, 0f, 0f, alpha);
		simpleStatusBarFrame.getBarFrame().setColor(red, green, blue, alpha);
		final Vector2 unprojected = this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		// A building's bar is as wide as its selection circle; a unit's is wider than its circle.
		final boolean building = (unit instanceof RenderUnit) && ((RenderUnit) unit).getSimulationUnit().isBuilding();
		final float widthPerSelectionScale = building ? 1.2f : 1.5f;
		final boolean heroBar = (unit instanceof RenderUnit) && isHero(((RenderUnit) unit).getSimulationUnit())
				&& !older;
		simpleStatusBarFrame.setWidth(heroBar ? heroBarWidth() : older ? olderHeroBarWidth()
				: (unit.getSelectionScale() * widthPerSelectionScale * Gdx.graphics.getWidth()) / 2560);
		simpleStatusBarFrame.setHeight(BAR_HEIGHT);
		// The bars stand on the top of the model with a small gap, the mana bar under the health bar; a hero's gold
		// frame reaches a pad further down.
		final boolean mana = (unit instanceof RenderUnit)
				&& (((RenderUnit) unit).getSimulationUnit().getMaximumMana() > 0);
		final float lift = BAR_GAP + (BAR_HEIGHT / 2) + (heroBar ? HERO_FRAME_PAD : 0) + (mana ? BAR_HEIGHT : 0);
		simpleStatusBarFrame.addSetPoint(new SetPoint(FramePoint.CENTER, this.ui.rootFrame, FramePoint.BOTTOMLEFT,
				unprojected.x, unprojected.y - offsetY + lift));
		simpleStatusBarFrame.setValue(ratio);
		simpleStatusBarFrame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
	}

	/** With the new hero bars off, a hero gets the plain health and mana bars, as wide as a Footman's, above its model. */
	private static boolean olderHeroBar(final RenderWidget unit) {
		return (unit instanceof RenderUnit) && isHero(((RenderUnit) unit).getSimulationUnit())
				&& !GameOptions.get().isNewHeroBars();
	}

	/**
	 * The screen height of the top of the unit's model: of the points that bound its standing pose, placed like the
	 * model, or else of its highest bind-pose vertex or its extent over the unit's position.
	 */
	private float screenTop(final RenderWidget unit) {
		final MdxComplexInstance instance = unit.getInstance();
		final MdxModel model = (MdxModel) instance.model;
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		final float[] points = ModelTop.standingPoints(model, instance.sequence);
		if (points != null) {
			float top = Float.POSITIVE_INFINITY;
			for (int i = 0; i < points.length; i += 3) {
				this.topPoint.set(points[i], points[i + 1], points[i + 2]).mul(instance.worldMatrix);
				camera.worldToScreen(this.topScreen, this.topPoint);
				top = Math.min(top, this.topScreen.y);
			}
			return top;
		}
		this.topPoint.set(unit.getX(), unit.getY(), unit.getZ() + (bindTop(instance) * instance.worldScale.z));
		return camera.worldToScreen(this.topScreen, this.topPoint).y;
	}

	private float bindTop(final MdxComplexInstance instance) {
		final MdxModel model = (MdxModel) instance.model;
		Float top = this.modelTops.get(model);
		if (top == null) {
			float max = Float.NaN;
			for (final Geoset geoset : model.geosets) {
				final FloatBuffer vertices = geoset.pickVertices;
				if (vertices != null) {
					for (int i = 2; i < vertices.limit(); i += 3) {
						if (!(vertices.get(i) <= max)) {
							max = vertices.get(i);
						}
					}
				}
			}
			if (Float.isNaN(max)) {
				final Bounds bounds = instance.getBounds();
				if ((bounds == null) || (bounds.getBoundingBox() == null)) {
					return 0;
				}
				return bounds.getBoundingBox().max.z;
			}
			top = max;
			this.modelTops.put(model, top);
		}
		return top;
	}

	/** The plain hero bar is as wide as a Footman's bar, which is its selection circle scaled once, not by the hero's. */
	private float olderHeroBarWidth() {
		return (this.ui.war3MapViewer.getSelectionCircleScaleFactor() * 1.5f * Gdx.graphics.getWidth()) / 2560;
	}

	/** Every hero's bar is the same size: its whole frame, level box included, is a fixed share of the screen height. */
	private static float heroBarWidth() {
		return (Gdx.graphics.getHeight() * HERO_FRAME_HEIGHT_RATIO) - (2 * BAR_HEIGHT) - (2 * HERO_FRAME_PAD);
	}

	SimpleStatusBarFrame getHpBar() {
		final SimpleStatusBarFrame simpleStatusBarFrame;
		if (this.ui.hpBarFrameIndex >= this.ui.hpBarFrames.size()) {
			simpleStatusBarFrame = new SimpleStatusBarFrame("SmashHpBar" + this.ui.hpBarFrameIndex, worldBarLayer(),
					true, true, 3.0f);
			worldBarLayer().add(simpleStatusBarFrame);
			this.ui.hpBarFrames.add(simpleStatusBarFrame);
		}
		else {
			simpleStatusBarFrame = this.ui.hpBarFrames.get(this.ui.hpBarFrameIndex);
		}
		this.ui.hpBarFrameIndex++;
		return simpleStatusBarFrame;
	}

	void setFrameTooltip(final UIFrame frame, final String key) {
		if (frame != null) {
			this.frameTooltips.put(frame, new String[] { key, key + "_UBER" });
		}
	}

	void setPointer(final float x) {
		this.pointerX = x;
	}

	void loadTooltip(final ClickableActionFrame mousedUIFrame) {
		showTooltip(mousedUIFrame.getToolTip(), mousedUIFrame.getInfoTip(), mousedUIFrame.getUberTip(),
				mousedUIFrame.getToolTipGoldCost(), mousedUIFrame.getToolTipLumberCost(),
				mousedUIFrame.getToolTipFoodCost(), mousedUIFrame.getToolTipManaCost(), mousedUIFrame);
	}

	void loadFrameTooltip(final UIFrame frame) {
		final String[] keys = this.frameTooltips.get(frame);
		if (keys == null) {
			this.ui.tooltipFrame.setVisible(false);
			return;
		}
		showTooltip(decorated(keys[0]), null, decorated(keys[1]), 0, 0, 0, 0, frame);
	}

	/**
	 * The part of the console under the point that shows a tool tip without being a button: a resource of the
	 * resource bar (its text and, left of gold, lumber and food, the icon), the clock, and the damage, armor and
	 * hero attribute icons of the selected unit.
	 */
	int panelTipAt(final float x, final float y) {
		if ((this.ui.consoleUI == null) || !this.ui.consoleUI.isVisible()) {
			return -1;
		}
		if ((this.ui.resourceBar != null) && this.ui.resourceBar.isVisible()) {
			final StringFrame[] texts = { this.ui.resourceBarGoldText, this.ui.resourceBarLumberText,
					this.ui.resourceBarSupplyText, this.ui.resourceBarUpkeepText };
			for (int i = 0; i < texts.length; i++) {
				final Rectangle bounds = texts[i].getRenderBounds();
				final float left = bounds.x - (i == RESOURCE_UPKEEP ? 0
						: GameUI.convertX(this.ui.uiViewport, RESOURCE_BAR_ICON_WIDTH));
				if ((x >= left) && (x <= (bounds.x + bounds.width)) && (y >= bounds.y)
						&& (y <= (bounds.y + bounds.height))) {
					return i;
				}
			}
		}
		if (overClock(x, y)) {
			return TIME_OF_DAY;
		}
		if (this.ui.selectedUnit == null) {
			return -1;
		}
		if (contains(this.ui.attack1Icon, x, y)) {
			return ATTACK_ONE;
		}
		if (contains(this.ui.attack2Icon, x, y)) {
			return ATTACK_TWO;
		}
		if (contains(this.ui.armorIcon, x, y)) {
			return ARMOR;
		}
		if (contains(this.ui.heroInfoPanel, x, y)) {
			return HERO_ATTRIBUTES;
		}
		if (contains(this.ui.rankIcon, x, y)) {
			return RANK;
		}
		if (contains(this.ui.foodIcon, x, y)) {
			return FOOD;
		}
		return -1;
	}

	private boolean overClock(final float x, final float y) {
		if ((this.ui.timeIndicator == null) || !this.ui.timeIndicator.isVisibleOnScreen()
				|| !(this.ui.consoleUI instanceof AbstractRenderableFrame)) {
			return false;
		}
		final Rectangle console = ((AbstractRenderableFrame) this.ui.consoleUI).getRenderBounds();
		final float top = console.y + console.height;
		return (Math.abs(x - (console.x + (console.width / 2))) <= (GameUI.convertX(this.ui.uiViewport, CLOCK_WIDTH) / 2))
				&& (y <= top) && (y >= (top - GameUI.convertY(this.ui.uiViewport, CLOCK_HEIGHT)));
	}

	private static boolean contains(final UIFrame frame, final float x, final float y) {
		return (frame instanceof AbstractRenderableFrame) && frame.isVisibleOnScreen()
				&& ((AbstractRenderableFrame) frame).getRenderBounds().contains(x, y);
	}

	/** Shows the tool tip of a part found by {@link #panelTipAt}; false when it has none now. */
	boolean loadPanelTip(final int tip) {
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		final CPlayer player = simulation.getPlayer(this.ui.war3MapViewer.getViewingPlayerIndex());
		switch (tip) {
		case RESOURCE_GOLD:
			showTooltip(decorated("COLON_GOLD") + " " + player.getGold(), null, decorated("RESOURCE_UBERTIP_GOLD"));
			return true;
		case RESOURCE_LUMBER:
			showTooltip(decorated("COLON_LUMBER") + " " + player.getLumber(), null,
					decorated("RESOURCE_UBERTIP_LUMBER"));
			return true;
		case RESOURCE_SUPPLY: {
			final int foodCap = player.getFoodCapShown();
			final String food = foodCap == 0 ? Integer.toString(player.getFoodUsed())
					: ((player.getFoodUsed() > foodCap ? RED : "") + player.getFoodUsed() + "/" + foodCap);
			showTooltip(decorated("COLON_FOOD") + " " + food, null, decorated("RESOURCE_UBERTIP_SUPPLY"));
			return true;
		}
		case RESOURCE_UPKEEP:
			loadUpkeepTip(simulation.getGameplayConstants(), player);
			return true;
		case TIME_OF_DAY: {
			final int minutes = (int) (simulation.getGameTimeOfDay() * 60);
			final String time = String.format(Locale.ROOT, "%d:%02d", (minutes / 60) % 24, minutes % 60);
			showTooltip(String.format(Locale.ROOT, decorated("TIME_OF_DAY_TOOLTIP"), time), null,
					decorated("TIME_OF_DAY_UBERTIP"));
			return true;
		}
		default:
			return loadUnitStatTip(tip);
		}
	}

	private String decorated(final String key) {
		return this.ui.rootFrame.getTemplates().getDecoratedString(key);
	}

	/** The current upkeep level and its income rate, then every level up to the food ceiling. */
	private void loadUpkeepTip(final CGameplayConstants constants, final CPlayer player) {
		final int[] usage = constants.getUpkeepUsage();
		final float[] goldTax = constants.getUpkeepGoldTax();
		final float[] lumberTax = constants.getUpkeepLumberTax();
		final int ceiling = player.getFoodCapCeiling();
		final String[] names = { "UPKEEP_NONE", "UPKEEP_LOW", "UPKEEP_HIGH" };
		boolean taxesLumber = false;
		for (final float tax : lumberTax) {
			taxesLumber |= tax != 0;
		}
		final StringBuilder text = new StringBuilder(decorated("RESOURCE_UBERTIP_UPKEEP"));
		int low = 0;
		for (int level = 0; low <= ceiling; level++) {
			final int high = (level < usage.length) ? Math.min(usage[level], ceiling) : ceiling;
			final String name = decorated(names[Math.min(level, names.length - 1)]);
			final int goldKept = Math.round(100 * (1 - tax(goldTax, level)));
			if (taxesLumber) {
				text.append(String.format(Locale.ROOT, decorated("RESOURCE_UBERTIP_UPKEEP_INFO_WOOD"), low, high, name, goldKept,
						Math.round(100 * (1 - tax(lumberTax, level)))));
			}
			else {
				text.append(String.format(Locale.ROOT, decorated("RESOURCE_UBERTIP_UPKEEP_INFO"), low, high, name, goldKept));
			}
			low = high + 1;
		}
		final int level = constants.getUpkeepLevel(player.getFoodUsed());
		String info = decorated("COLON_GOLD_INCOME_RATE") + " " + Math.round(100 * (1 - tax(goldTax, level))) + "%";
		if (taxesLumber) {
			info += "|n" + decorated("COLON_LUMBER_INCOME_RATE") + " "
					+ Math.round(100 * (1 - tax(lumberTax, level))) + "%";
		}
		showTooltip(decorated(names[Math.min(level, names.length - 1)]), info, text.toString());
	}

	private static float tax(final float[] taxes, final int level) {
		return taxes.length == 0 ? 0 : taxes[Math.min(level, taxes.length - 1)];
	}

	private boolean loadUnitStatTip(final int tip) {
		final UIFrame[] frames = { this.ui.attack1Icon, this.ui.attack2Icon, this.ui.armorIcon,
				this.ui.heroInfoPanel, this.ui.rankIcon, this.ui.foodIcon };
		// The selection may have changed since the mouse came here, and its panel with it.
		if ((this.ui.selectedUnit == null) || (tip < ATTACK_ONE) || (tip > FOOD)
				|| (frames[tip - ATTACK_ONE] == null) || !frames[tip - ATTACK_ONE].isVisibleOnScreen()) {
			return false;
		}
		final CUnit unit = this.ui.selectedUnit.getSimulationUnit();
		switch (tip) {
		case ATTACK_ONE:
		case ATTACK_TWO: {
			final int index = tip == ATTACK_ONE ? 0 : 1;
			if (unit.getCurrentAttacks().size() <= index) {
				return false;
			}
			loadAttackTip(unit, unit.getCurrentAttacks().get(index), frames[tip - ATTACK_ONE]);
			return true;
		}
		case ARMOR:
			loadArmorTip(unit, frames[tip - ATTACK_ONE]);
			return true;
		case HERO_ATTRIBUTES:
			if (unit.getHeroData() == null) {
				return false;
			}
			loadHeroAttributesTip(unit, frames[tip - ATTACK_ONE]);
			return true;
		case RANK:
			loadRankTip(unit, frames[tip - ATTACK_ONE]);
			return true;
		case FOOD:
			showTooltip(decorated("COLON_FOOD"), null,
					decorated("COLON_PROVIDED") + unit.getUnitType().getFoodMade(), frames[tip - ATTACK_ONE]);
			return true;
		default:
			return false;
		}
	}

	/** Type, range and speed of the attack, the speed in the five steps the move speed is told in. */
	private void loadAttackTip(final CUnit unit, final CUnitAttack attack, final UIFrame frame) {
		final String key = damageKey(attack.getAttackType());
		final Element limits = this.ui.war3MapViewer.miscData.get("InfoPanel");
		final int range = attack.getRange();
		final String rangeText = range <= limit(limits, "MeleeRangeMax", 128) ? decorated("MELEE")
				: Integer.toString(range);
		final float cooldown = attack.getCooldownTime();
		final String speed;
		if (cooldown >= limit(limits, "AttackVerySlow", 3)) {
			speed = "MOVESPEEDVERYSLOW";
		}
		else if (cooldown >= limit(limits, "AttackSlow", 2)) {
			speed = "MOVESPEEDSLOW";
		}
		else if (cooldown >= limit(limits, "AttackAverage", 1.5f)) {
			speed = "MOVESPEEDAVERAGE";
		}
		else if (cooldown >= limit(limits, "AttackFast", 1)) {
			speed = "MOVESPEEDFAST";
		}
		else {
			speed = "MOVESPEEDVERYFAST";
		}
		final String info = decorated("DAMAGE_" + key) + "|n" + decorated("COLON_RANGE") + " " + rangeText + "|n"
				+ decorated("COLON_SPEED") + " "
				+ bonusColored(decorated(speed), attack.getTotalAttackSpeedPercent() - 1)
				+ upgradeLine(unit, CUpgradeClass.MELEE, CUpgradeClass.RANGED, CUpgradeClass.ARTILLERY);
		showTooltip(decorated("COLON_DAMAGE") + " " + MeleeUIInfoPanel.damageText(attack), info,
				decorated("DAMAGETIP_" + key), frame);
	}

	private void loadArmorTip(final CUnit unit, final UIFrame frame) {
		final String key = armorKey(unit.getDefenseType());
		final float armor = unit.getDefense();
		final float armorFactor = this.ui.war3MapViewer.simulation.getGameplayConstants().getDefenseArmor();
		final float reduction = armor >= 0 ? (armor * armorFactor) / (1 + (armor * armorFactor))
				: (float) (StrictMath.pow(1 - armorFactor, -armor) - 1);
		final StringBuilder info = new StringBuilder(decorated("ARMOR_" + key));
		info.append("|n").append(decorated("COLON_DAMAGE_REDUCTION")).append(' ')
				.append(bonusColored(Integer.toString(Math.round(reduction * 100)),
						unit.getTotalTemporaryDefenseBonus()))
				.append('%');
		if (!unit.isBuilding()) {
			final Element limits = this.ui.war3MapViewer.miscData.get("InfoPanel");
			final int speed = unit.getSpeed();
			final String speedKey;
			if (speed < limit(limits, "SpeedVerySlow", 175)) {
				speedKey = "MOVESPEEDVERYSLOW";
			}
			else if (speed < limit(limits, "SpeedSlow", 220)) {
				speedKey = "MOVESPEEDSLOW";
			}
			else if (speed < limit(limits, "SpeedAverage", 280)) {
				speedKey = "MOVESPEEDAVERAGE";
			}
			else if (speed < limit(limits, "SpeedFast", 350)) {
				speedKey = "MOVESPEEDFAST";
			}
			else {
				speedKey = "MOVESPEEDVERYFAST";
			}
			info.append("|n").append(decorated("COLON_MOVE_SPEED")).append(' ')
					.append(bonusColored(decorated(speedKey), unit.getSpeedBonus()));
		}
		info.append(upgradeLine(unit, CUpgradeClass.ARMOR));
		showTooltip(decorated("COLON_ARMOR") + " " + MeleeUIInfoPanel.defenseText(this.ui.rootFrame, unit),
				info.toString(), decorated("ARMORTIP_" + key), frame);
	}

	/** The line of the unit's upgrade of the first of these classes it has, named as its first level before any. */
	private String upgradeLine(final CUnit unit, final CUpgradeClass... classes) {
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		for (final CUpgradeClass upgradeClass : classes) {
			final War3ID upgradeId = unit.getUnitType().getUpgradeClassToType().get(upgradeClass);
			final CUpgradeType upgrade = upgradeId == null ? null : simulation.getUpgradeData().getType(upgradeId);
			if (upgrade == null) {
				continue;
			}
			final int level = simulation.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(upgradeId);
			final UpgradeLevel named = upgrade.getLevel(Math.max(level, 1) - 1);
			if (named == null) {
				continue;
			}
			return "|n" + decorated("COLON_UPGRADE") + " "
					+ String.format(Locale.ROOT, decorated("UPGRADE_TOOLTIP"), named.getName(), level);
		}
		return "";
	}

	/** The rank name, the training that raises it and the spells the caster has at this rank. */
	private void loadRankTip(final CUnit unit, final UIFrame frame) {
		final int rank = casterRank(this.ui.war3MapViewer.simulation, unit);
		final String name = this.ui.infoPanel.casterField(unit, MeleeUIInfoPanel.CASTER_RANK_NAMES, rank);
		final String spells = this.ui.infoPanel.casterField(unit, MeleeUIInfoPanel.CASTER_RANK_SPELLS, rank);
		showTooltip(decorated("COLON_RANK"),
				decorated("COLON_NAME") + " " + (name == null ? "" : name) + upgradeLine(unit, CUpgradeClass.CASTER),
				spells == null ? "" : (decorated("COLON_SPELLS") + "|n" + spells), frame);
	}

	/** How many levels of its caster training the caster's owner has. */
	static int casterRank(final CSimulation simulation, final CUnit unit) {
		final War3ID training = unit.getUnitType().getUpgradeClassToType().get(CUpgradeClass.CASTER);
		return training == null ? 0 : simulation.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(training);
	}

	private void loadHeroAttributesTip(final CUnit unit, final UIFrame frame) {
		final CGameplayConstants constants = this.ui.war3MapViewer.simulation.getGameplayConstants();
		final CPrimaryAttribute primary = unit.getUnitType().getPrimaryAttribute();
		final StringBuilder text = new StringBuilder();
		attribute(text, "COLON_STRENGTH", primary == CPrimaryAttribute.STRENGTH, constants);
		text.append("|n")
				.append(String.format(Locale.ROOT, decorated("BONUS_HITPOINTS"), Math.round(constants.getStrHitPointBonus())));
		text.append("|n").append(decorated("BONUS_HPREGEN"));
		text.append("|n");
		attribute(text, "COLON_AGILITY", primary == CPrimaryAttribute.AGILITY, constants);
		final float agilityDefense = constants.getAgiDefenseBonus();
		if (agilityDefense > 0) {
			text.append("|n");
			if (agilityDefense < 1) {
				text.append(String.format(Locale.ROOT, decorated("BONUS_DEFENSE_FIXED"), Math.round(1 / agilityDefense)));
			}
			else {
				text.append(String.format(Locale.ROOT, decorated("BONUS_DEFENSE"), 1, Math.round(agilityDefense)));
			}
		}
		text.append("|n").append(decorated("BONUS_ATTACK_SPEED"));
		text.append("|n");
		attribute(text, "COLON_INTELLECT", primary == CPrimaryAttribute.INTELLIGENCE, constants);
		text.append("|n").append(String.format(Locale.ROOT, decorated("BONUS_MANA"), Math.round(constants.getIntManaBonus())));
		text.append("|n").append(decorated("BONUS_MANAREGEN"));
		showTooltip(decorated("COLON_HERO_ATTRIBUTES"), null, text.toString(), frame);
	}

	/** The attribute's name, and for the primary one its mark and the damage each point adds. */
	private void attribute(final StringBuilder text, final String nameKey, final boolean primary,
			final CGameplayConstants constants) {
		text.append(decorated(nameKey));
		if (primary) {
			text.append("|n - ").append(decorated("PRIMARY_ATTRIBUTE"));
			text.append("|n")
					.append(String.format(Locale.ROOT, decorated("BONUS_DAMAGE"), Math.round(constants.getStrAttackBonus())));
		}
	}

	private static String bonusColored(final String text, final float bonus) {
		if (bonus > 0.0001f) {
			return GREEN + text + "|r";
		}
		if (bonus < -0.0001f) {
			return RED + text + "|r";
		}
		return text;
	}

	private static float limit(final Element limits, final String field, final float fallback) {
		if ((limits == null) || !limits.hasField(field)) {
			return fallback;
		}
		return limits.getFieldFloatValue(field);
	}

	private static String damageKey(final CAttackType attackType) {
		switch (attackType) {
		case SPELLS:
		case MAGIC:
			return "MAGIC";
		case NORMAL:
		case PIERCE:
		case SIEGE:
		case CHAOS:
		case HERO:
			return attackType.name();
		default:
			return "UNKNOWN";
		}
	}

	private static String armorKey(final CDefenseType defenseType) {
		switch (defenseType) {
		case SMALL:
		case MEDIUM:
		case LARGE:
		case FORT:
		case HERO:
		case DIVINE:
		case NONE:
		case NORMAL:
			return defenseType.name();
		default:
			return "UNKNOWN";
		}
	}

	private void showTooltip(final String toolTip, final String info, final String uberTip) {
		showTooltip(toolTip, info, uberTip, 0, 0, 0, 0, null);
	}

	private void showTooltip(final String toolTip, final String info, final String uberTip, final UIFrame frame) {
		showTooltip(toolTip, info, uberTip, 0, 0, 0, 0, frame);
	}

	/**
	 * Shows the console tool tip. The frame is the part pointed at: without the enhanced tool tips the box goes on
	 * it, and a tip with no frame then shows nothing.
	 */
	private void showTooltip(final String toolTip, final String info, final String uberTip, final int goldCost,
			final int lumberCost, final int foodCost, final int manaCost, final UIFrame frame) {
		final boolean enhanced = GameOptions.get().isEnhancedTooltips();
		// A finger carrying an item passes over buttons on its way; their tips would only cover the drop point.
		final boolean fingerCarriesItem = VirtualCursor.isFingerInput() && (this.ui.draggingItem != null);
		if ((toolTip == null) || (uberTip == null) || (!enhanced && !(frame instanceof AbstractRenderableFrame))
				|| fingerCarriesItem) {
			this.ui.tooltipFrame.setVisible(false);
			return;
		}
		final String shownUberTip = enhanced ? uberTip : requirementLines(uberTip);
		final float wrapWidth = GameUI.convertX(this.ui.uiViewport, enhanced ? TEXT_WRAP_WIDTH : SIMPLE_TEXT_WRAP_WIDTH);
		this.tooltipInfoText.setWidth(wrapWidth);
		this.tooltipUberTipText.setWidth(wrapWidth);
		this.ui.rootFrame.setText(this.tooltipUberTipText, shownUberTip);
		int resourceIndex = 0;
		if (goldCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipGoldIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(goldCost));
			resourceIndex++;
		}
		if (lumberCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipLumberIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(lumberCost));
			resourceIndex++;
		}
		if (foodCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipSupplyIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(foodCost));
			resourceIndex++;
		}
		if (manaCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipManaIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(manaCost));
			resourceIndex++;
		}
		for (int i = resourceIndex; i < this.tooltipResourceFrames.length; i++) {
			this.tooltipResourceFrames[i].setVisible(false);
		}
		final boolean hasInfo = (info != null) && !info.isEmpty() && (resourceIndex == 0);
		final boolean hasUberTip = !shownUberTip.isEmpty();
		this.ui.rootFrame.setText(this.tooltipInfoText, hasInfo ? info : "");
		this.tooltipInfoText.setVisible(hasInfo);
		this.tooltipUberTipText.setVisible(hasUberTip);
		float gapsHeight;
		if (hasInfo) {
			this.tooltipUberTipText.addSetPoint(this.uberTipBelowInfoSetPoint);
			gapsHeight = GAP_BELOW_NAME + (hasUberTip ? GAP_BELOW_INFO : 0);
		}
		else if (resourceIndex != 0) {
			this.tooltipUberTipText.addSetPoint(this.uberTipWithResourcesSetPoint);
			gapsHeight = COSTS_ROW + (hasUberTip ? GAP_BELOW_NAME : 0);
		}
		else {
			this.tooltipUberTipText.addSetPoint(this.uberTipNoResourcesSetPoint);
			gapsHeight = hasUberTip ? GAP_BELOW_NAME : 0;
		}
		// A touch screen has no keyboard: the gold key marks of the names go.
		this.ui.rootFrame.setText(this.tooltipText,
				TouchInputRouter.isActive() ? HOTKEY_MARK.matcher(toolTip).replaceAll("") : toolTip);
		this.ui.tooltipFrame.setHeight(this.tooltipText.getPredictedViewportHeight()
				+ (hasInfo ? this.tooltipInfoText.getPredictedViewportHeight() : 0)
				+ (hasUberTip ? this.tooltipUberTipText.getPredictedViewportHeight() : 0)
				+ GameUI.convertY(this.ui.uiViewport, TEXT_TOP + gapsHeight + TEXT_BOTTOM));
		final float insets = 2 * GameUI.convertX(this.ui.uiViewport, TOOLTIP_INSET);
		float width = this.tooltipText.getPredictedViewportWidth() + insets;
		if (enhanced) {
			width = Math.max(width, GameUI.convertX(this.ui.uiViewport, TOOLTIP_WIDTH));
		}
		else {
			if (hasInfo) {
				width = Math.max(width, this.tooltipInfoText.getPredictedViewportWidth() + insets);
			}
			if (hasUberTip) {
				width = Math.max(width, this.tooltipUberTipText.getPredictedViewportWidth() + insets);
			}
		}
		final AbstractRenderableFrame box = (AbstractRenderableFrame) this.ui.tooltipFrame;
		box.setWidth(width);
		box.clearFramePointAssignments();
		box.addAnchor(new AnchorDefinition(FramePoint.BOTTOMRIGHT, GameUI.convertX(this.ui.uiViewport, TOOLTIP_RIGHT),
				GameUI.convertY(this.ui.uiViewport, TOOLTIP_BOTTOM)));
		box.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		if (!enhanced) {
			if (resourceIndex != 0) {
				final Rectangle lastCost = this.tooltipResourceTextFrames[resourceIndex - 1].getRenderBounds();
				width = Math.max(width, (lastCost.x + lastCost.width) - this.tooltipText.getRenderBounds().x + insets);
				box.setWidth(width);
			}
			final Rectangle console = this.ui.rootFrame.getRenderBounds();
			final Rectangle over = ((AbstractRenderableFrame) frame).getRenderBounds();
			final float left = Math.min(this.pointerX + GameUI.convertX(this.ui.uiViewport, SIMPLE_TIP_RIGHT_OF_POINTER),
					(console.x + console.width) - width);
			box.clearFramePointAssignments();
			box.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT, left - console.x,
					(over.y + over.height + GameUI.convertY(this.ui.uiViewport, SIMPLE_TIP_OVER_FRAME)) - console.y));
			box.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
		this.ui.tooltipFrame.setVisible(true);
	}

	/** The requirement lines the command card puts before a description; they stay without the enhanced tool tips. */
	private String requirementLines(final String uberTip) {
		final int end = uberTip.indexOf("|n|r");
		if ((end < 0) || !uberTip.startsWith(decorated("REQUIRESTOOLTIP"))) {
			return "";
		}
		return uberTip.substring(0, end);
	}
}
