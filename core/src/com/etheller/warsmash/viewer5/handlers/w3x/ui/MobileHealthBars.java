package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Health bars over every unit the player sees, always, as mobile MOBAs draw them: wide ones for heroes (with
 * their mana, their level, and a mark every 250 life to read it at a glance), towers and other buildings, and small
 * ones for creeps. Green for the player's side (brightest for the player's own), red for enemies, orange for
 * neutral creeps. Locust dummies and the neutral shops that cannot be hurt get none.
 */
final class MobileHealthBars {
	private static final float LIFE_PER_MARK = 250f;
	private static final int MAX_HERO_LEVEL_BADGES = 32;

	private final MeleeUI ui;
	private final MeleeUIMobile hud;
	private final float[] world = new float[3];
	private final float[] screen = new float[2];
	private int heroLevelCount;
	private final float[] heroLevelX = new float[MAX_HERO_LEVEL_BADGES];
	private final float[] heroLevelY = new float[MAX_HERO_LEVEL_BADGES];
	private final float[] heroLevelSize = new float[MAX_HERO_LEVEL_BADGES];
	private final int[] heroLevelValues = new int[MAX_HERO_LEVEL_BADGES];

	MobileHealthBars(final MeleeUI ui, final MeleeUIMobile hud) {
		this.ui = ui;
		this.hud = hud;
	}

	void render(final SpriteBatch batch, final int width, final int height, final float s) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final CPlayer local = this.ui.localPlayer;
		if (local == null) {
			return;
		}
		this.heroLevelCount = 0;
		final int localIndex = local.getId();
		for (final RenderUnit unit : this.ui.war3MapViewer.units) {
			final CUnit simulationUnit = unit.getSimulationUnit();
			if (simulationUnit.isDead() || simulationUnit.isHidden() || !unit.isShownToLocalPlayer()
					|| (simulationUnit.getMaximumLife() <= 0) || !unit.isSelectable(game, localIndex)
					|| (simulationUnit.isInvulnerable() && game.isNeutralPlayer(simulationUnit.getPlayerIndex()))) {
				continue;
			}
			float top = unit.getZ();
			final Bounds bounds = unit.getInstance().getBounds();
			final BoundingBox box = bounds == null ? null : bounds.getBoundingBox();
			if (box != null) {
				top += box.max.z;
			}
			this.world[0] = unit.getX();
			this.world[1] = unit.getY();
			this.world[2] = top;
			this.ui.worldToScreen(this.world, this.screen);
			final float x = this.screen[0];
			final float y = (height - this.screen[1]) + (s * 0.012f);
			if ((x < (-s * 0.1f)) || (x > (width + (s * 0.1f))) || (y < 0) || (y > (height + (s * 0.05f)))) {
				continue;
			}
			final int owner = simulationUnit.getPlayerIndex();
			final boolean own = owner == localIndex;
			final boolean ally = own || local.hasAlliance(owner, CAllianceType.PASSIVE);
			final boolean neutral = !ally && game.isNeutralPlayer(owner);
			float r;
			float g;
			float b;
			if (own) {
				r = 0.45f;
				g = 0.92f;
				b = 0.3f;
			}
			else if (ally) {
				r = 0.22f;
				g = 0.7f;
				b = 0.28f;
			}
			else if (neutral) {
				r = 0.9f;
				g = 0.6f;
				b = 0.2f;
			}
			else {
				r = 0.88f;
				g = 0.2f;
				b = 0.18f;
			}
			final float life = Math.max(0, simulationUnit.getLife());
			final float maxLife = simulationUnit.getMaximumLife();
			final float fraction = Math.min(1, life / maxLife);
			if (simulationUnit.isHero()) {
				drawHeroBar(batch, simulationUnit, x, y, s, fraction, maxLife, r, g, b);
			}
			else if (simulationUnit.isBuilding()) {
				drawBar(batch, x, y, s * 0.1f, s * 0.011f, fraction, r, g, b);
			}
			else {
				drawBar(batch, x, y, s * 0.05f, s * 0.0075f, fraction, r, g, b);
			}
		}
		for (int i = 0; i < this.heroLevelCount; i++) {
			this.hud.text(batch, Integer.toString(this.heroLevelValues[i]), this.heroLevelX[i], this.heroLevelY[i],
					this.heroLevelSize[i], 1, 0.9f, 0.6f, 1);
		}
	}

	private void drawHeroBar(final SpriteBatch batch, final CUnit hero, final float x, final float y, final float s,
			final float fraction, final float maxLife, final float r, final float g, final float b) {
		final float w = s * 0.11f;
		final float h = s * 0.014f;
		final float manaH = s * 0.006f;
		final float left = x - (w / 2);
		drawBar(batch, x, y, w, h, fraction, r, g, b);
		// A thin dark mark every 250 life.
		final int marks = (int) (maxLife / LIFE_PER_MARK);
		if ((marks > 1) && (marks < 60)) {
			batch.setColor(0, 0, 0, 0.55f);
			final float markWidth = Math.max(1, s * 0.0012f);
			for (int i = 1; i <= marks; i++) {
				final float at = (i * LIFE_PER_MARK) / maxLife;
				if (at >= 1) {
					break;
				}
				this.hud.rect(batch, left + (w * at), y - (h / 2), markWidth, h * 0.6f);
			}
		}
		final int maxMana = hero.getMaximumMana();
		if (maxMana > 0) {
			final float manaY = y - (h / 2) - (manaH / 2) - Math.max(1, s * 0.0015f);
			batch.setColor(0, 0, 0, 0.75f);
			this.hud.rect(batch, left - 1, manaY - (manaH / 2) - 1, w + 2, manaH + 2);
			batch.setColor(0.25f, 0.45f, 0.95f, 1);
			this.hud.rect(batch, left, manaY - (manaH / 2), w * Math.min(1, hero.getMana() / maxMana), manaH);
		}
		if (hero.getHeroData() != null) {
			// The level, in a dark square to the bar's left.
			final float side = h + manaH + (s * 0.003f);
			final float badgeX = left - side - (s * 0.003f);
			final float badgeY = (y + (h / 2)) - side;
			batch.setColor(0.08f, 0.08f, 0.1f, 0.9f);
			this.hud.rect(batch, badgeX, badgeY, side, side);
			if (this.heroLevelCount < MAX_HERO_LEVEL_BADGES) {
				final int idx = this.heroLevelCount++;
				this.heroLevelX[idx] = badgeX + (side / 2);
				this.heroLevelY[idx] = badgeY + (side / 2);
				this.heroLevelSize[idx] = side * 0.55f;
				this.heroLevelValues[idx] = hero.getHeroData().getHeroLevel();
			}
		}
	}

	/** A bar centred on a point: a black frame, a dark back, and the part of it the life fills. */
	private void drawBar(final SpriteBatch batch, final float x, final float y, final float w, final float h,
			final float fraction, final float r, final float g, final float b) {
		final float left = x - (w / 2);
		final float bottom = y - (h / 2);
		batch.setColor(0, 0, 0, 0.8f);
		this.hud.rect(batch, left - 1, bottom - 1, w + 2, h + 2);
		batch.setColor(0.12f, 0.12f, 0.12f, 0.85f);
		this.hud.rect(batch, left, bottom, w, h);
		batch.setColor(r, g, b, 1);
		this.hud.rect(batch, left, bottom, w * fraction, h);
	}
}
