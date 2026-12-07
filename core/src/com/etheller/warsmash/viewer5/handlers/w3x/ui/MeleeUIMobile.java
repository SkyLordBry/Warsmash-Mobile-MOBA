package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;

/**
 * Touch controls for a game about one hero, in place of the console (the Mobile Controls option, with the MOBA
 * controls on). Where everything goes is {@link Control}'s table, from the layout made in the HUD layout editor.
 * <ul>
 * <li>a fixed joystick: the hero walks where it points and stops when it is let go. It waits while the hero casts,
 * channels or is in an attack's swing, and walks anyway when it is held pushed for {@link #BUSY_OVERRIDE_NANOS};</li>
 * <li>an attack button: the hero attacks the nearest enemy it can see, or attack-moves where it stands. Pressing it
 * again while the hero already attacks a living enemy changes nothing, so tapping it never restarts a swing; with the
 * joystick held, the hero lands one attack and then walks on (kiting);</li>
 * <li>a last hit button: the hero attacks the lowest-health enemy creep (or other non-hero unit) within its own attack
 * range, so creep gold is never lost to the attack button preferring a nearby hero;</li>
 * <li>the hero's skills: a tap casts, and a skill that needs a target then waits for a tap on the map, which drops
 * the skill when it finds no target; a drag away from the button aims, and letting go casts at that point. A "+"
 * learns a level. The fifth place (Attribute Bonus in DotA) shows only while it can be learned;</li>
 * <li>two places for spells a hero gets besides its skills (Invoker's invoked spells), shown when it has them;</li>
 * <li>the six item slots, three quick buttons for the first usable items and one for a teleport scroll;</li>
 * <li>health and mana, the hero's level (a tap selects the hero again), gold, the heroes of both sides with the game
 * time, the minimap, and buttons for the shop, the game menu, the courier, a ping, chat and the HUD layout editor.</li>
 * </ul>
 * The console is hidden while the hero is selected; selecting anything else (a shop to buy from) shows it again.
 * Everything goes through the command card, the orders and the world click of the normal interface, so the game's
 * rules and the player's command stream are those of the keyboard and mouse.
 */
final class MeleeUIMobile {
	private static final int SKILLS = 5;
	private static final int ITEMS = 6;
	private static final int EXTRAS = 2;
	private static final int QUICKS = 3;
	/** A joystick this far out of its middle (of the stick's reach) walks. */
	private static final float WALK_DEAD_ZONE = 0.2f;
	/** A new walk order when the stick turned this much, or at the latest after the longer time. */
	private static final float REORDER_ANGLE_COS = (float) Math.cos(Math.toRadians(12));
	private static final long REORDER_MIN_NANOS = 120_000_000L;
	private static final long REORDER_MAX_NANOS = 350_000_000L;
	/** How far ahead of the hero a walk order points, in screen size units. */
	private static final float WALK_REACH = 0.35f;
	/** How far ahead of the walking unit, in the world, a walk order points. */
	private static final float WALK_WORLD_REACH = 500f;
	/** How much of an aimed skill's reach the camera leans toward, and how fast it gets there. */
	private static final float AIM_PAN_SHARE = 0.55f;
	private static final float AIM_PAN_RATE = 7f;
	/** Where the cancel mark stands while aiming, from the right and the bottom, and its size (short side units). */
	private static final float CANCEL_FROM_RIGHT = 0.36f;
	private static final float CANCEL_FROM_BOTTOM = 0.64f;
	private static final float CANCEL_RADIUS = 0.055f;
	/** The swipe area that pans the camera: right of and above these shares of the screen. */
	private static final float SWIPE_FROM_X = 0.5f;
	private static final float SWIPE_FROM_Y = 0.45f;
	/** How far a touch there moves before it is a swipe, not a tap (short side units). */
	private static final float SWIPE_SLOP = 0.03f;
	/** How long an item is held before it is picked up to be dropped, given or moved. */
	private static final long CARRY_NANOS = 350_000_000L;
	/** How near a unit an item is let go to be given to it. */
	private static final float CARRY_PICK_RANGE = 140f;
	/** How far an aimed skill reaches at the drag's full length, in screen size units. */
	private static final float AIM_REACH = 0.55f;
	/** Caps world aim drag reach so global/ultra-long spells (Ball Lightning, etc.) stay controllable on screen. */
	private static final float MAX_DRAG_AIM_RANGE = 1600f;
	/** Caps camera pan lean while aiming long-range or global skills so the camera stays near the hero. */
	private static final float MAX_AIM_PAN = 520f;
	/** How far an attack button press looks for an enemy. */
	private static final float ATTACK_SEARCH_RANGE = 800f;
	/** A thumb this far from the joystick's middle (of its reach) takes the joystick. */
	private static final float JOYSTICK_GRAB = 1.7f;
	/** How long the joystick has to be held pushed while the hero is busy before it walks anyway. */
	private static final long BUSY_OVERRIDE_NANOS = 1_500_000_000L;
	/** How long an order may take to reach the hero (the game steps 20 times a second, a network game later). */
	private static final long ORDER_LAG_NANOS = 300_000_000L;
	/** The longest the joystick waits for an attack button's attack to land. */
	private static final long ATTACK_PENDING_MAX_NANOS = 3_000_000_000L;
	/**
	 * How long a skill that also has autocast (Traxex's Frost Arrows) is held for the hold to turn autocast on or off
	 * instead of casting it; a hold that drags still aims as any cast does.
	 */
	private static final long AUTOCAST_HOLD_NANOS = 450_000_000L;
	/** How near the driven unit, in the world, an item on the ground is offered with a floating button. */
	private static final float PICKUP_OFFER_RANGE = 900f;
	/** How near a dragged attack button's thumb a unit or item has to be, in screen size units, to be its target. */
	private static final float TARGET_PICK_SLOP = 0.085f;
	/** How near the ground under the thumb, in the world, the attack button looks for a target at all. */
	private static final float TARGET_PICK_REACH = 2000f;
	/** How much of an icon's edge, its baked in bevel, a round button leaves out on each side. */
	private static final float ICON_CROP = 0.08f;
	private static final War3ID TOWN_PORTAL = War3ID.fromString("AItp");
	private static final War3ID MASS_TELEPORT = War3ID.fromString("AImt");

	private static final int LEFT = 0;
	private static final int CENTRE = 1;
	private static final int RIGHT = 2;
	private static final int TOP = 0;
	private static final int BOTTOM = 1;

	/**
	 * The layout: each control's middle as a distance from the screen edge it keeps to (or from the middle, plus to
	 * the right), and its size, all in units of the screen's short side; a circle's size is its diameter.
	 */
	/** How long a skill or item must be held still to show its tooltip info. */
	private static final long INFO_HOLD_NANOS = 450_000_000L;
	private static final int MAX_SHOWN_BUFFS = 12;
	private static final int ATTACK_ALL = 0;
	private static final int ATTACK_MINION = 1;
	private static final int ATTACK_GATE = 2;
	private static final int ATTACK_LASTHIT = 3;

	private enum Control {
		JOYSTICK(LEFT, BOTTOM, 0.23f, 0.2f, 0.26f, 0.26f, true),
		ATTACK(RIGHT, BOTTOM, 0.18f, 0.2f, 0.2f, 0.2f, true),
		MINION(RIGHT, BOTTOM, 0.295f, 0.088f, 0.082f, 0.082f, true),
		GATE(RIGHT, BOTTOM, 0.065f, 0.315f, 0.082f, 0.082f, true),
		LASTHIT(RIGHT, BOTTOM, 0.065f, 0.09f, 0.082f, 0.082f, true),
		SKILL1(RIGHT, BOTTOM, 0.42f, 0.12f, 0.117f, 0.117f, true),
		SKILL2(RIGHT, BOTTOM, 0.38f, 0.26f, 0.12f, 0.12f, true),
		SKILL3(RIGHT, BOTTOM, 0.31f, 0.39f, 0.12f, 0.12f, true),
		SKILL4(RIGHT, BOTTOM, 0.17f, 0.44f, 0.14f, 0.14f, true),
		SKILL5(RIGHT, TOP, 0.35f, 0.42f, 0.1f, 0.1f, false),
		EXTRA1(RIGHT, BOTTOM, 0.51f, 0.38f, 0.095f, 0.095f, false),
		EXTRA2(RIGHT, BOTTOM, 0.45f, 0.49f, 0.095f, 0.095f, false),
		QUICK1(RIGHT, TOP, 0.08f, 0.34f, 0.08f, 0.08f, true),
		QUICK2(RIGHT, TOP, 0.08f, 0.44f, 0.08f, 0.08f, true),
		QUICK3(RIGHT, TOP, 0.19f, 0.38f, 0.08f, 0.08f, true),
		TP(RIGHT, TOP, 0.29f, 0.34f, 0.07f, 0.07f, true),
		INVENTORY(CENTRE, BOTTOM, 0f, 0.14f, 0.46f, 0.1f, true),
		BARS(CENTRE, BOTTOM, 0f, 0.04f, 0.531f, 0.082f, true),
		LEVEL(LEFT, BOTTOM, 0.45f, 0.1f, 0.11f, 0.11f, true),
		MINIMAP(LEFT, TOP, 0.2075f, 0.1775f, 0.26f, 0.26f, true),
		TOPBAR(CENTRE, TOP, 0f, 0.05f, 0.705f, 0.07f, true),
		GOLD(RIGHT, TOP, 0.31f, 0.05f, 0.21f, 0.06f, true),
		SHOP(RIGHT, TOP, 0.08f, 0.08f, 0.13f, 0.13f, true),
		SETTINGS(RIGHT, TOP, 0.08f, 0.22f, 0.08f, 0.08f, true),
		COURIER(RIGHT, TOP, 0.21f, 0.26f, 0.08f, 0.08f, true),
		PING(LEFT, TOP, 0.12f, 0.37f, 0.07f, 0.07f, true),
		CHAT(LEFT, TOP, 0.21f, 0.37f, 0.07f, 0.07f, true),
		LAYOUT(LEFT, TOP, 0.12f, 0.47f, 0.08f, 0.08f, true);

		final int anchorX;
		final int anchorY;
		final float dx;
		final float dy;
		final float w;
		final float h;
		final boolean visible;

		Control(final int anchorX, final int anchorY, final float dx, final float dy, final float w, final float h,
				final boolean visible) {
			this.anchorX = anchorX;
			this.anchorY = anchorY;
			this.dx = dx;
			this.dy = dy;
			this.w = w;
			this.h = h;
			this.visible = visible;
		}
	}

	private final Control[] CONTROLS = Control.values();
	private final Control[] SKILL_CONTROLS = { Control.SKILL1, Control.SKILL2, Control.SKILL3, Control.SKILL4,
			Control.SKILL5 };
	private final Control[] EXTRA_CONTROLS = { Control.EXTRA1, Control.EXTRA2 };
	private final Control[] QUICK_CONTROLS = { Control.QUICK1, Control.QUICK2, Control.QUICK3 };
	private final Control[] TAP_CONTROLS = { Control.LEVEL, Control.SHOP, Control.SETTINGS, Control.COURIER,
			Control.PING, Control.CHAT, Control.LAYOUT };
	private final Control[] SHOW_CONTROLS = { Control.BARS, Control.GOLD, Control.TOPBAR, Control.INVENTORY };
	private final Control[] ROUND_BUTTONS = { Control.SHOP, Control.SETTINGS, Control.COURIER, Control.PING,
			Control.CHAT, Control.LAYOUT };

	private enum Kind {
		NONE, ATTACK, SKILL, LEARN, ITEM, EXTRA, UNIT_SKILL, PASSIVE, BUFF, BUTTON, BLOCK
	}

	private final MeleeUI ui;
	private final MeleeUIMoba moba;
	private Texture controlsTexture;
	private TextureRegion disc;
	private TextureRegion ring;
	private ShaderProgram roundShader;
	private boolean roundShaderFailed;
	private BitmapFont font;
	private float fontCapHeight;
	private final GlyphLayout glyphs = new GlyphLayout();
	private final Color textColor = new Color();
	private final Color savedColor = new Color();
	private final MeleeUIMobileShop shop;

	// Pre-allocated batching queues so all circular icons share one roundShader bind per frame and all HUD texts draw together.
	private static final int MAX_QUEUED_ICONS = 64;
	private int queuedIconCount;
	private final Texture[] iconQueueTex = new Texture[MAX_QUEUED_ICONS];
	private final float[] iconQueueX = new float[MAX_QUEUED_ICONS];
	private final float[] iconQueueY = new float[MAX_QUEUED_ICONS];
	private final float[] iconQueueR = new float[MAX_QUEUED_ICONS];
	private final float[] iconQueueCooldown = new float[MAX_QUEUED_ICONS];
	private final float[] iconQueueColor = new float[MAX_QUEUED_ICONS * 4];

	private static final int MAX_QUEUED_TEXTS = 96;
	private int queuedTextCount;
	private final String[] textQueueStr = new String[MAX_QUEUED_TEXTS];
	private final float[] textQueueX = new float[MAX_QUEUED_TEXTS];
	private final float[] textQueueY = new float[MAX_QUEUED_TEXTS];
	private final float[] textQueueSize = new float[MAX_QUEUED_TEXTS];
	private final float[] textQueueColor = new float[MAX_QUEUED_TEXTS * 4];
	/**
	 * DotA's revive queue, read from the map script (6.83d names: the heroes waiting, when each revives on the
	 * script's game clock, and that clock). Null names or a failed read mean no countdown, only "Dead".
	 */
	private static final String REVIVE_HEROES = "EQ0";
	private static final String REVIVE_TIMES = "EU0";
	private static final String REVIVE_CLOCK = "M";
	private boolean reviveQueueMissing;
	private final Matrix4 screenProjection = new Matrix4();
	private final Matrix4 savedProjection = new Matrix4();

	// Layout, in screen pixels with y up, made again when the screen size changes.
	private int layoutWidth;
	private int layoutHeight;
	private float unit;
	private final float[] cx = new float[CONTROLS.length];
	private final float[] cy = new float[CONTROLS.length];
	private final float[] cw = new float[CONTROLS.length];
	private final float[] ch = new float[CONTROLS.length];
	private final float[] slotX = new float[ITEMS];
	private final float[] slotY = new float[ITEMS];
	private float slotSize;

	// What the controls show now, found once a frame.
	private final CommandCardIcon[] extraButtons = new CommandCardIcon[EXTRAS];
	/** A selected courier's own buttons, in the skills' places. */
	private final CommandCardIcon[] unitButtons = new CommandCardIcon[SKILLS];
	private final List<CUnit> couriers = new ArrayList<>();
	/** How the buttons feel: one key per control, then one per item slot. */
	private final MobileButtonFeel feel = new MobileButtonFeel(Control.values().length + ITEMS);
	/** The key of the button held now, -1 for none. */
	private int heldKey = -1;
	/** Each skill's and extra's cooldown the frame before, to flash the one that just came off it. */
	private final float[] lastCooldown = new float[SKILLS + EXTRAS];
	private float knobShownX = Float.NaN;
	/** Looking around: the pointer that does it (on the minimap, or a swipe), and where the camera looks off the hero. */
	private int lookPointer = Integer.MIN_VALUE;
	private boolean lookOnMinimap;
	private float lookX;
	private float lookY;
	private float lookLastX;
	private float lookLastY;
	private float lookPlaneZ;
	private final com.badlogic.gdx.math.Vector2 lookPointHeap = new com.badlogic.gdx.math.Vector2();
	private final com.badlogic.gdx.math.Vector2 rayScreenHeap = new com.badlogic.gdx.math.Vector2();
	private final float[] rayHeap = new float[6];
	private final float[] planeFrom = new float[2];
	private final float[] planeTo = new float[2];
	/** A touch in the swipe area that has not yet moved far enough to be a swipe. */
	private int swipeCandidate = Integer.MIN_VALUE;
	private float swipeStartX;
	private float swipeStartY;
	/** A swipe took over a touch the map had begun; the interface drops its own handling of it once. */
	private boolean tookOver;
	/** An item picked up by a long press, carried under the thumb. */
	private boolean carrying;
	private long buttonDownAt;
	private final MobileHealthBars healthBars;
	/** The unit the driven unit attacks now, the one a held attack button or a held skill would hit, if any. */
	private CUnit attackingTarget;
	private CWidget previewTarget;
	private final List<String> buffVisibleGroups = new ArrayList<>();
	private int shownBuffCount;
	private final float[] buffX = new float[MAX_SHOWN_BUFFS];
	private final float[] buffY = new float[MAX_SHOWN_BUFFS];
	private float buffSize;
	private final CBuff[] buffRefs = new CBuff[MAX_SHOWN_BUFFS];
	private boolean infoSuppressed;
	private boolean infoHeldShown;
	private float markerTime;
	/** What a held attack button is dragged onto: the unit or item to hit, or null for the ground. */
	private CWidget dragTarget;
	private final float[] attackAimWorld = new float[2];
	private boolean attackAimValid;
	private final float[] attackAimScreen = new float[2];
	/** The item on the ground nearest the driven unit, offered with a floating button; null when there is none. */
	private CItem floatingItem;
	private final float[] floatingScreen = new float[2];
	private boolean floatingOnScreen;
	private float floatingTime;
	/** What the held skill looks like on the ground, the ability and order behind it, and where it lands now. */
	private final MobileAimShape aimShape = new MobileAimShape();
	private CAbility aimAbility;
	private int aimOrderId;
	private CUnit aimTarget;
	private final float[] aimWorld = new float[2];
	private boolean aimWorldValid;
	private final float[] aimDir = new float[2];
	private TextureRegion whiteRegion;
	private float knobShownY;
	private float panX;
	private float panY;
	private final int[] quickSlots = new int[QUICKS];
	private int tpSlot = -1;
	private final List<CUnit> allyHeroes = new ArrayList<>();
	private final List<CUnit> enemyHeroes = new ArrayList<>();
	private int heroScanCountdown;
	/** Whether the minimap is where the layout puts it (it is moved back while the console shows). */
	private boolean minimapPlaced;

	// The HUD layout editor: while it is up, every control can be dragged and the map takes no orders.
	private boolean editingLayout;
	private int editPointer = Integer.MIN_VALUE;
	private Control editControl;
	private float editGrabX;
	private float editGrabY;
	private boolean editMoved;
	private int editCommandPointer = Integer.MIN_VALUE;
	private int editCommand;

	// The joystick.
	private int joyPointer = Integer.MIN_VALUE;
	private float joyKnobX;
	private float joyKnobY;
	private boolean walking;
	private float lastWalkDirX;
	private float lastWalkDirY;
	private long lastWalkOrderAt;
	/** When the joystick began to be held pushed while the hero was busy; 0 when it is not. */
	private long busySince;
	/** The attack button was pressed and the hero has not landed that attack yet: the joystick waits for it. */
	private boolean attackPending;
	/** The pending attack's swing has started. */
	private boolean attackSwung;
	private long attackOrderedAt;
	/** A spell or active item order was just issued: the joystick waits so lockstep lag never cancels the cast/channel. */
	private boolean spellPending;
	private long spellOrderedAt;

	// A held button.
	private int buttonPointer = Integer.MIN_VALUE;
	private Kind buttonKind = Kind.NONE;
	private int buttonIndex;
	private float buttonDownX;
	private float buttonDownY;
	private float touchDownX;
	private float touchDownY;
	private float buttonX;
	private float buttonY;

	MeleeUIMobile(final MeleeUI ui, final MeleeUIMoba moba) {
		this.ui = ui;
		this.moba = moba;
		this.shop = new MeleeUIMobileShop(this, ui);
		this.healthBars = new MobileHealthBars(ui, this);
	}

	/** Whether the touch controls are shown and take touches. */
	boolean isActive() {
		// Off while the console is shown (a shop or a tavern is selected), whose buttons lie under them.
		return this.ui.userControlEnabled && (this.ui.localPlayer != null) && hidesConsole();
	}

	private boolean mobileControlsConfigured() {
		return (this.ui.localPlayer != null) && MeleeUIMoba.isEnabled() && GameOptions.get().isMobileControls();
	}

	/**
	 * The full HUD is hidden during some game-start phases (selection/cinematic rules), but chat and the menu still
	 * need to be reachable. Draw and handle only those buttons in that case.
	 */
	private void renderAlwaysOnButtons(final SpriteBatch batch) {
		layout();
		ensureTextures();
		this.savedProjection.set(batch.getProjectionMatrix());
		this.screenProjection.setToOrtho2D(0, 0, this.layoutWidth, this.layoutHeight);
		batch.setProjectionMatrix(this.screenProjection);
		this.savedColor.set(batch.getColor());
		this.queuedIconCount = 0;
		this.queuedTextCount = 0;
		drawAlwaysOnRoundButton(batch, Control.SETTINGS);
		drawAlwaysOnRoundButton(batch, Control.CHAT);
		flushRoundIcons(batch);
		flushQueuedTexts(batch);
		batch.setColor(this.savedColor);
		batch.setProjectionMatrix(this.savedProjection);
	}

	private void drawAlwaysOnRoundButton(final SpriteBatch batch, final Control control) {
		final int c = control.ordinal();
		final float r = radius(control);
		batch.setColor(0.08f, 0.08f, 0.1f, 0.72f);
		circle(batch, this.disc, this.cx[c], this.cy[c], r);
		batch.setColor(0.58f, 0.58f, 0.62f, 1);
		circle(batch, this.ring, this.cx[c], this.cy[c], r);
		switch (control) {
		case SETTINGS:
			for (int i = 0; i < 4; i++) {
				final float a = i * (float) Math.PI / 4f;
				rect(batch, this.cx[c] + (((float) Math.cos(a)) * r * 0.38f) - (r * 0.12f),
						this.cy[c] + (((float) Math.sin(a)) * r * 0.38f) - (r * 0.12f), r * 0.24f, r * 0.24f);
			}
			circle(batch, this.ring, this.cx[c], this.cy[c], r * 0.28f);
			break;
		case CHAT:
			queueText("...", this.cx[c], this.cy[c], r * 0.5f, 0.9f, 0.9f, 0.9f, 1);
			break;
		default:
			break;
		}
	}

	private boolean alwaysOnPointerDown(final int pointer, final float screenX, final float screenYDown) {
		layout();
		final float x = screenX;
		final float y = this.layoutHeight - screenYDown;
		final Control[] always = { Control.SETTINGS, Control.CHAT };
		for (final Control control : always) {
			if (inControl(control, x, y, 1.1f)) {
				pressControl(control);
				return true;
			}
		}
		return false;
	}

	/** Whether the console is hidden: the controls are on and the selection is the player's hero (or nothing). */
	boolean hidesConsole() {
		if (!MeleeUIMoba.isEnabled() || !GameOptions.get().isMobileControls()) {
			return false;
		}
		final RenderUnit selected = this.ui.selectedUnit;
		if (selected == null) {
			return true;
		}
		final CUnit unit = selected.getSimulationUnit();
		return (this.ui.localPlayer != null) && (unit.getPlayerIndex() == this.ui.localPlayer.getId())
				&& (unit.isHero() || isCourier(unit, this.ui.localPlayer.getId()));
	}

	/** A unit of the player's that carries items and is not a hero: a courier (a team may have several), a bear. */
	private static boolean isCourier(final CUnit unit, final int playerIndex) {
		return (unit.getPlayerIndex() == playerIndex) && !unit.isHero() && !unit.isDead() && !unit.isHidden()
				&& (unit.getInventoryData() != null) && !unit.isBuilding();
	}

	/** The unit the controls drive: the selected courier, else the hero. */
	private CUnit controlled() {
		final RenderUnit selected = this.ui.selectedUnit;
		if ((selected != null) && (this.ui.localPlayer != null)
				&& isCourier(selected.getSimulationUnit(), this.ui.localPlayer.getId())) {
			return selected.getSimulationUnit();
		}
		return this.moba.localHero();
	}

	/** Whether a courier, not the hero, is driven now: its own buttons take the skills' places. */
	private boolean courierMode() {
		final CUnit unit = controlled();
		return (unit != null) && !unit.isHero();
	}

	private RenderUnit controlledRender() {
		if (courierMode()) {
			return this.ui.selectedUnit;
		}
		return this.moba.actingHero();
	}

	/** Whether the layout keeps the minimap while the console is hidden. */
	boolean showsMinimap() {
		return Control.MINIMAP.visible;
	}

	private void layout() {
		final int width = Gdx.graphics.getWidth();
		final int height = Gdx.graphics.getHeight();
		if ((width == this.layoutWidth) && (height == this.layoutHeight)) {
			return;
		}
		this.layoutWidth = width;
		this.layoutHeight = height;
		this.minimapPlaced = false;
		final float s = Math.min(width, height);
		this.unit = s;
		final GameOptions options = GameOptions.get();
		for (final Control control : CONTROLS) {
			final int i = control.ordinal();
			this.cx[i] = baseCenterX(control, width, s)
					+ ((options.getLayoutOffset(control.name(), false) * s) / 10000f);
			this.cy[i] = baseCenterY(control, height, s)
					+ ((options.getLayoutOffset(control.name(), true) * s) / 10000f);
			this.cw[i] = control.w * s;
			this.ch[i] = control.h * s;
			this.cx[i] = clampCenterX(this.cx[i], this.cw[i], width);
			this.cy[i] = clampCenterY(this.cy[i], this.ch[i], height);
		}
		layoutItems();
		makeFont();
	}

	/** Where the six item slots sit inside the inventory box, from that box's place and size. */
	private void layoutItems() {
		final int inv = Control.INVENTORY.ordinal();
		final boolean row = (this.cw[inv] / this.ch[inv]) > 2.2f;
		final int columns = row ? 6 : 3;
		final int rows = row ? 1 : 2;
		final float cell = Math.min(this.cw[inv] / columns, this.ch[inv] / rows);
		final float gap = cell * 0.1f;
		this.slotSize = cell - gap;
		for (int i = 0; i < ITEMS; i++) {
			final int column = i % columns;
			final int line = i / columns;
			this.slotX[i] = (this.cx[inv] - ((columns * cell) / 2)) + (column * cell) + (gap / 2);
			this.slotY[i] = ((this.cy[inv] + ((rows * cell) / 2)) - ((line + 1) * cell)) + (gap / 2);
		}
	}

	private static float baseCenterX(final Control control, final int width, final float s) {
		return control.anchorX == LEFT ? control.dx * s
				: control.anchorX == RIGHT ? width - (control.dx * s) : (width / 2f) + (control.dx * s);
	}

	private static float baseCenterY(final Control control, final int height, final float s) {
		return control.anchorY == TOP ? height - (control.dy * s) : control.dy * s;
	}

	/** Keeps a dragged control wholly on the screen, so it can never be lost off an edge. */
	private static float clampCenterX(final float x, final float w, final int width) {
		return w >= width ? width / 2f : Math.max(w / 2, Math.min(width - (w / 2), x));
	}

	private static float clampCenterY(final float y, final float h, final int height) {
		return h >= height ? height / 2f : Math.max(h / 2, Math.min(height - (h / 2), y));
	}

	/** Makes the next frame find the controls again, after their places changed. */
	private void invalidateLayout() {
		this.layoutWidth = 0;
		this.layoutHeight = 0;
	}

	private void makeFont() {
		if (this.font != null) {
			this.font.dispose();
		}
		// Large enough for the biggest text (the level), scaled down for the rest.
		final float pixels = this.unit * 0.06f;
		this.font = this.ui.rootFrame.generateFont((pixels * 0.6f) / Math.max(1, this.layoutHeight));
		this.font.setUseIntegerPositions(false);
		this.font.getData().setScale(1);
		this.fontCapHeight = Math.max(1, this.font.getCapHeight());
	}

	private float radius(final Control control) {
		return this.cw[control.ordinal()] / 2;
	}

	private boolean inControl(final Control control, final float x, final float y, final float slack) {
		final int i = control.ordinal();
		if (control.w == control.h) {
			return inCircle(x, y, this.cx[i], this.cy[i], (this.cw[i] / 2) * slack);
		}
		return (Math.abs(x - this.cx[i]) <= (this.cw[i] / 2)) && (Math.abs(y - this.cy[i]) <= (this.ch[i] / 2));
	}

	private static boolean inCircle(final float x, final float y, final float cx, final float cy, final float r) {
		final float dx = x - cx;
		final float dy = y - cy;
		return ((dx * dx) + (dy * dy)) <= (r * r);
	}

	/** Whether the skill in that place is shown: the fifth only while it can be learned, unless the layout shows it. */
	private boolean skillShown(final CUnit hero, final int index) {
		if (this.moba.skillAt(hero, index) == null) {
			return false;
		}
		return SKILL_CONTROLS[index].visible || this.moba.canLearn(hero, index);
	}

	// ---------------------------------------------------------------------------------------------- touches

	/**
	 * A finger or the mouse went down, at screen pixels with y down as libGDX gives them.
	 *
	 * @return whether the controls took it; then its moves and lifting come here too
	 */
	boolean pointerDown(final int pointer, final float screenX, final float screenYDown) {
		if (this.editingLayout) {
			return editPointerDown(pointer, screenX, screenYDown);
		}
		if (!isActive()) {
			return mobileControlsConfigured() && alwaysOnPointerDown(pointer, screenX, screenYDown);
		}
		layout();
		final float x = screenX;
		final float y = this.layoutHeight - screenYDown;
		final CUnit hero = this.moba.localHero();
		if (this.shop.pointerDown(pointer, x, y, hero)) {
			return true;
		}
		if (this.shop.trackerPointerDown(pointer, x, y)) {
			return true;
		}
		final boolean courier = courierMode();
		if (this.buttonPointer == Integer.MIN_VALUE) {
			for (int i = 0; (i < SKILLS) && !courier; i++) {
				if (skillShown(hero, i) && this.moba.canLearn(hero, i)
						&& inCircle(x, y, learnX(i), learnY(i), learnRadius(i) * 1.6f)) {
					return pressButton(pointer, Kind.LEARN, i, x, y, learnX(i), learnY(i));
				}
			}
			if (inControl(Control.ATTACK, x, y, 1)) {
				return pressAt(pointer, Kind.ATTACK, ATTACK_ALL, x, y, Control.ATTACK);
			}
			if (Control.MINION.visible && inControl(Control.MINION, x, y, 1.15f)) {
				return pressAt(pointer, Kind.ATTACK, ATTACK_MINION, x, y, Control.MINION);
			}
			if (Control.GATE.visible && inControl(Control.GATE, x, y, 1.15f)) {
				return pressAt(pointer, Kind.ATTACK, ATTACK_GATE, x, y, Control.GATE);
			}
			if (Control.LASTHIT.visible && inControl(Control.LASTHIT, x, y, 1.15f)) {
				return pressAt(pointer, Kind.ATTACK, ATTACK_LASTHIT, x, y, Control.LASTHIT);
			}
			for (int i = 0; i < SKILLS; i++) {
				if (courier) {
					if ((this.unitButtons[i] != null) && inControl(SKILL_CONTROLS[i], x, y, 1.15f)) {
						return pressAt(pointer, Kind.UNIT_SKILL, i, x, y, SKILL_CONTROLS[i]);
					}
				}
				else if (skillShown(hero, i) && inControl(SKILL_CONTROLS[i], x, y, 1.15f)) {
					if (this.moba.skillButton(hero, i) == null) {
						// A passive or unlearned skill: cannot cast, but long-press shows its info.
						return pressAt(pointer, Kind.PASSIVE, i, x, y, SKILL_CONTROLS[i]);
					}
					return pressAt(pointer, Kind.SKILL, i, x, y, SKILL_CONTROLS[i]);
				}
			}
			for (int i = 0; i < EXTRAS; i++) {
				if ((this.extraButtons[i] != null) && inControl(EXTRA_CONTROLS[i], x, y, 1.15f)) {
					return pressAt(pointer, Kind.EXTRA, i, x, y, EXTRA_CONTROLS[i]);
				}
			}
			for (int i = 0; i < QUICKS; i++) {
				if (QUICK_CONTROLS[i].visible && inControl(QUICK_CONTROLS[i], x, y, 1.15f)) {
					if (this.quickSlots[i] < 0) {
						return pressAt(pointer, Kind.BLOCK, 0, x, y, QUICK_CONTROLS[i]);
					}
					return pressAt(pointer, Kind.ITEM, this.quickSlots[i], x, y, QUICK_CONTROLS[i]);
				}
			}
			if (Control.TP.visible && inControl(Control.TP, x, y, 1.15f)) {
				return this.tpSlot < 0 ? pressAt(pointer, Kind.BLOCK, 0, x, y, Control.TP)
						: pressAt(pointer, Kind.ITEM, this.tpSlot, x, y, Control.TP);
			}
			if (Control.INVENTORY.visible) {
				for (int i = 0; i < ITEMS; i++) {
					if ((x >= this.slotX[i]) && (x <= (this.slotX[i] + this.slotSize)) && (y >= this.slotY[i])
							&& (y <= (this.slotY[i] + this.slotSize))) {
						return pressButton(pointer, Kind.ITEM, i, x, y, this.slotX[i] + (this.slotSize / 2),
								this.slotY[i] + (this.slotSize / 2));
					}
				}
			}
			for (int i = 0; i < this.shownBuffCount; i++) {
				if ((x >= this.buffX[i]) && (x <= (this.buffX[i] + this.buffSize)) && (y >= this.buffY[i])
						&& (y <= (this.buffY[i] + this.buffSize))) {
					return pressButton(pointer, Kind.BUFF, i, x, y, this.buffX[i] + (this.buffSize / 2),
							this.buffY[i] + (this.buffSize / 2));
				}
			}
			for (final Control control : TAP_CONTROLS) {
				if (controlShown(control) && inControl(control, x, y, 1.1f)) {
					return pressAt(pointer, Kind.BUTTON, control.ordinal(), x, y, control);
				}
			}
			// Taps on what only shows something must not walk the hero under it.
			for (final Control control : SHOW_CONTROLS) {
				if (control.visible && inControl(control, x, y, 1)) {
					return pressAt(pointer, Kind.BLOCK, 0, x, y, control);
				}
			}
		}
		if (floatingTap(x, y)) {
			return true;
		}
		if ((this.lookPointer == Integer.MIN_VALUE) && Control.MINIMAP.visible && inControl(Control.MINIMAP, x, y, 1)
				&& !this.ui.minimapSignalTargeting) {
			// The minimap: the camera looks where the thumb is on it, until it lifts.
			this.lookPointer = pointer;
			this.lookOnMinimap = true;
			lookAtMinimap(screenX, screenYDown);
			return true;
		}
		if ((this.lookPointer == Integer.MIN_VALUE) && (this.swipeCandidate == Integer.MIN_VALUE)
				&& (x > (this.layoutWidth * SWIPE_FROM_X)) && (y > (this.layoutHeight * SWIPE_FROM_Y))) {
			// Maybe a swipe that pans the camera; a tap stays a tap on the map.
			this.swipeCandidate = pointer;
			this.swipeStartX = x;
			this.swipeStartY = y;
		}
		final int joy = Control.JOYSTICK.ordinal();
		if ((this.joyPointer == Integer.MIN_VALUE)
				&& inCircle(x, y, this.cx[joy], this.cy[joy], radius(Control.JOYSTICK) * JOYSTICK_GRAB)
				&& !this.ui.isOverClickableUi((int) screenX, (int) screenYDown)) {
			this.joyPointer = pointer;
			this.walking = false;
			this.busySince = 0;
			moveKnob(x, y);
			return true;
		}
		return false;
	}

	private void moveKnob(final float x, final float y) {
		final int joy = Control.JOYSTICK.ordinal();
		final float reach = radius(Control.JOYSTICK);
		float dx = x - this.cx[joy];
		float dy = y - this.cy[joy];
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length > reach) {
			dx *= reach / length;
			dy *= reach / length;
		}
		this.joyKnobX = this.cx[joy] + dx;
		this.joyKnobY = this.cy[joy] + dy;
	}

	private boolean pressAt(final int pointer, final Kind kind, final int index, final float x, final float y,
			final Control control) {
		pressButton(pointer, kind, index, x, y, this.cx[control.ordinal()], this.cy[control.ordinal()]);
		this.heldKey = control.ordinal();
		return true;
	}

	private boolean pressButton(final int pointer, final Kind kind, final int index, final float x, final float y,
			final float centerX, final float centerY) {
		this.buttonPointer = pointer;
		this.buttonKind = kind;
		this.buttonIndex = index;
		this.buttonDownX = centerX;
		this.buttonDownY = centerY;
		this.touchDownX = x;
		this.touchDownY = y;
		this.buttonX = x;
		this.buttonY = y;
		this.buttonDownAt = System.nanoTime();
		this.carrying = false;
		this.infoSuppressed = false;
		this.infoHeldShown = false;
		this.heldKey = kind == Kind.LEARN ? SKILL_CONTROLS[index].ordinal()
				: kind == Kind.ITEM ? CONTROLS.length + index : -1;
		if (kind != Kind.BLOCK) {
			MobileButtonFeel.tap();
		}
		if (isAimKind(kind)) {
			describeAim(kind, index);
		}
		return true;
	}

	boolean pointerMoved(final int pointer, final float screenX, final float screenYDown) {
		if (this.editingLayout) {
			return editPointerMoved(pointer, screenX, screenYDown);
		}
		if (this.shop.owns(pointer)) {
			this.shop.pointerMoved(pointer, this.layoutHeight - screenYDown);
			return true;
		}
		final float x = screenX;
		final float y = this.layoutHeight - screenYDown;
		if (pointer == this.lookPointer) {
			if (this.lookOnMinimap) {
				lookAtMinimap(screenX, screenYDown);
			}
			else {
				swipeLook(x, y);
			}
			return true;
		}
		if (pointer == this.swipeCandidate) {
			final float dx = x - this.swipeStartX;
			final float dy = y - this.swipeStartY;
			if (((dx * dx) + (dy * dy)) < ((SWIPE_SLOP * this.unit) * (SWIPE_SLOP * this.unit))) {
				return false;
			}
			// Far enough: a swipe. The map's own handling of this touch is dropped.
			this.swipeCandidate = Integer.MIN_VALUE;
			this.lookPointer = pointer;
			this.lookOnMinimap = false;
			this.lookLastX = x;
			this.lookLastY = y;
			this.lookX = this.panX;
			this.lookY = this.panY;
			final CUnit base = controlled();
			this.lookPlaneZ = base == null ? 0f
					: this.ui.war3MapViewer.terrain.getGroundHeight(base.getX(), base.getY());
			this.tookOver = true;
			return true;
		}
		if (pointer == this.joyPointer) {
			moveKnob(x, y);
			return true;
		}
		if (pointer == this.buttonPointer) {
			this.buttonX = x;
			this.buttonY = y;
			final float sdx = x - this.touchDownX;
			final float sdy = y - this.touchDownY;
			final float slideSq = (sdx * sdx) + (sdy * sdy);
			final float swipeThresh = this.buttonKind == Kind.BUFF
					? Math.max(this.unit * 0.02f, this.buffSize * 0.45f)
					: (this.heldKey >= CONTROLS.length ? this.slotSize * 0.45f : radius(Control.SKILL1) * 0.48f);
			if (slideSq >= (swipeThresh * swipeThresh)) {
				this.infoSuppressed = true;
				this.infoHeldShown = false;
			}
			return true;
		}
		return false;
	}

	boolean pointerUp(final int pointer, final float screenX, final float screenYDown, final boolean cancelled) {
		if (this.editingLayout) {
			return editPointerUp(pointer);
		}
		if (this.shop.owns(pointer)) {
			this.shop.release(pointer, this.layoutHeight - screenYDown);
			return true;
		}
		if (pointer == this.lookPointer) {
			this.lookPointer = Integer.MIN_VALUE;
			return true;
		}
		if (pointer == this.swipeCandidate) {
			this.swipeCandidate = Integer.MIN_VALUE;
			return false;
		}
		if (pointer == this.joyPointer) {
			this.joyPointer = Integer.MIN_VALUE;
			this.busySince = 0;
			if (this.walking) {
				this.walking = false;
				stopWalking();
			}
			return true;
		}
		if (pointer == this.buttonPointer) {
			pointerMoved(pointer, screenX, screenYDown);
			final boolean cancelledByThumb = isAimKind(this.buttonKind) && overCancel();
			this.buttonPointer = Integer.MIN_VALUE;
			final Kind kind = this.buttonKind;
			this.buttonKind = Kind.NONE;
			this.heldKey = -1;
			if (this.carrying) {
				this.carrying = false;
				if (!cancelled && !cancelledByThumb && isActive()) {
					putDownCarried(this.buttonX, this.buttonY);
				}
				else {
					MobileButtonFeel.refuse();
				}
			}
			else if (cancelledByThumb) {
				// Dragged onto the cancel mark: nothing is cast.
				MobileButtonFeel.refuse();
			}
			else if (!cancelled && isActive()) {
				release(kind, this.buttonIndex);
			}
			return true;
		}
		return false;
	}

	/** The drag of a held button past its dead zone; null for a tap. */
	private float[] aimOffset() {
		if (this.buttonKind == Kind.ATTACK) {
			final float dx = this.buttonX - this.touchDownX;
			final float dy = this.buttonY - this.touchDownY;
			final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
			final float buttonRadius = radius(Control.SKILL1);
			final float deadZone = buttonRadius * 0.72f;
			if (length < deadZone) {
				return null;
			}
			final float maxDrag = buttonRadius * 3.5f;
			final float reach = Math.min(1, (length - deadZone) / (maxDrag - deadZone)) * AIM_REACH * this.unit;
			return new float[] { (dx / length) * reach, (dy / length) * reach };
		}
		final float sdx = this.buttonX - this.touchDownX;
		final float sdy = this.buttonY - this.touchDownY;
		final float slideMin = radius(Control.SKILL1) * 0.35f;
		if (((sdx * sdx) + (sdy * sdy)) < (slideMin * slideMin)) {
			return null;
		}
		final float dx = this.buttonX - this.buttonDownX;
		final float dy = this.buttonY - this.buttonDownY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		final float buttonRadius = radius(Control.SKILL1);
		final float deadZone = buttonRadius * 0.8f;
		if (length < deadZone) {
			return null;
		}
		final float maxDrag = buttonRadius * 3.5f;
		final float reach = Math.min(1, (length - deadZone) / (maxDrag - deadZone)) * AIM_REACH * this.unit;
		return new float[] { (dx / length) * reach, (dy / length) * reach };
	}

	private void release(final Kind kind, final int index) {
		switch (kind) {
		case BUFF:
		case PASSIVE:
			break;
		case LEARN:
			this.moba.learnSkill(index);
			this.feel.startFlash(SKILL_CONTROLS[index].ordinal());
			break;
		case ATTACK:
			attackRelease(index);
			break;
		case SKILL:
		case ITEM:
		case EXTRA:
		case UNIT_SKILL: {
			final float[] aim = aimOffset();
			if (this.infoHeldShown && (aim == null)) {
				// Long press inspected the skill/item without swiping: dismiss without casting or consuming it.
				break;
			}
			if ((kind == Kind.SKILL) && toggleAutocast(index, aim)) {
				break;
			}
			if (!refuseIfNotReady(kind, index)) {
				this.spellPending = true;
				this.spellOrderedAt = System.nanoTime();
				this.attackPending = false;
				this.busySince = 0;
			}
			if (kind == Kind.SKILL) {
				this.moba.castSkill(index, false);
			}
			else if (kind == Kind.ITEM) {
				this.moba.useItem(index, false);
			}
			else {
				final CommandCardIcon button = kind == Kind.EXTRA ? this.extraButtons[index]
						: this.unitButtons[index];
				if ((button == null) || (button.getOrderId() == 0)) {
					this.spellPending = false;
					return;
				}
				button.onClick(com.badlogic.gdx.Input.Buttons.LEFT);
			}
			// A skill that needs a target waits for it: an aimed one gets the point aimed at, a tapped one the next
			// tap on the map.
			if ((aim != null) && (this.ui.activeCommand != null)) {
				if ((this.aimAbility != null) && this.aimShape.isAimed()) {
					updateAimWorld();
					if (this.aimShape.shape == MobileAimShape.Shape.UNIT) {
						if (this.aimTarget != null) {
							if (!this.moba.castAtUnit(this.aimTarget)) {
								castAtWorld(this.aimTarget.getX(), this.aimTarget.getY());
							}
						}
						else {
							// Nothing it can be cast on near the aim: nothing is cast.
							this.ui.commands.cancelActiveCommand();
							MobileButtonFeel.refuse();
							this.spellPending = false;
						}
					}
					else if (this.aimWorldValid) {
						castAtWorld(this.aimWorld[0], this.aimWorld[1]);
					}
				}
				else {
					final float[] heroScreen = heroScreen();
					if (heroScreen != null) {
						this.moba.castAt(Math.round(heroScreen[0] + aim[0]),
								Math.round(this.layoutHeight - (heroScreen[1] + aim[1])));
					}
				}
			}
			else if ((aim == null) && (this.ui.activeCommand != null)) {
				if ((this.aimAbility != null) && this.aimShape.isAimed()) {
					// A tap: cast on the target the priority picks in reach, as mobile MOBAs quick-cast; with none in
					// reach, cancel targeting instead of leaving the skills disabled behind Cancel.
					final CUnit target = quickTarget();
					if (target != null) {
						if ((this.aimShape.shape != MobileAimShape.Shape.UNIT) || !this.moba.castAtUnit(target)) {
							castAtWorld(target.getX(), target.getY());
						}
					}
					else {
						this.ui.commands.cancelActiveCommand();
						MobileButtonFeel.refuse();
						this.spellPending = false;
					}
				}
				else if (kind != Kind.ITEM) {
					this.ui.commands.cancelActiveCommand();
					MobileButtonFeel.refuse();
					this.spellPending = false;
				}
			}
			if ((kind != Kind.ITEM) && (this.ui.activeCommand != null)) {
				// Never leave mobile skill buttons hidden/disabled in desktop targeting mode.
				this.ui.commands.cancelActiveCommand();
				MobileButtonFeel.refuse();
				this.spellPending = false;
			}
			if (this.spellPending) {
				this.spellOrderedAt = System.nanoTime();
			}
			break;
		}
		case BUTTON:
			pressControl(CONTROLS[index]);
			break;
		default:
			break;
		}
	}

	private void pressControl(final Control control) {
		switch (control) {
		case LEVEL:
			this.moba.actingHero();
			break;
		case SHOP:
			// The panel lists the shops the unit being driven stands at: a courier's while it is driven.
			this.shop.toggle(controlled());
			break;
		case SETTINGS:
			if (this.ui.openMenuAction != null) {
				this.ui.openMenuAction.run();
			}
			break;
		case COURIER:
			selectCourier();
			break;
		case PING:
			// The next tap on the map pings there for the allies.
			this.ui.minimapSignalTargeting = true;
			break;
		case CHAT:
			this.ui.chat.openEntry(null);
			break;
		case LAYOUT:
			startLayoutEditor();
			break;
		default:
			break;
		}
	}

	// ------------------------------------------------------------------------------------- layout editor

	/** Freezes the controls into editing: every control follows the thumb that holds it, and no map input passes. */
	private void startLayoutEditor() {
		layout();
		if (this.walking) {
			this.walking = false;
			stopWalking();
		}
		this.buttonPointer = Integer.MIN_VALUE;
		this.buttonKind = Kind.NONE;
		this.heldKey = -1;
		this.joyPointer = Integer.MIN_VALUE;
		this.lookPointer = Integer.MIN_VALUE;
		this.swipeCandidate = Integer.MIN_VALUE;
		this.busySince = 0;
		this.attackPending = false;
		this.spellPending = false;
		this.ui.commands.cancelActiveCommand();
		this.editingLayout = true;
	}

	private void finishLayoutEditor() {
		this.editingLayout = false;
		this.editPointer = Integer.MIN_VALUE;
		this.editCommandPointer = Integer.MIN_VALUE;
		this.editCommand = 0;
		this.editControl = null;
		GameOptions.get().save();
	}

	/** The back key while the layout editor is up closes it, saving the layout; false when it was not up. */
	boolean closeLayoutEditor() {
		if (!this.editingLayout) {
			return false;
		}
		finishLayoutEditor();
		return true;
	}

	private boolean editPointerDown(final int pointer, final float screenX, final float screenYDown) {
		layout();
		final float x = screenX;
		final float y = this.layoutHeight - screenYDown;
		if (inCircle(x, y, editButtonX(true), editButtonY(), editButtonRadius() * 1.15f)) {
			this.editCommandPointer = pointer;
			this.editCommand = 1;
			return true;
		}
		if (inCircle(x, y, editButtonX(false), editButtonY(), editButtonRadius() * 1.15f)) {
			this.editCommandPointer = pointer;
			this.editCommand = 2;
			return true;
		}
		for (int i = CONTROLS.length - 1; i >= 0; i--) {
			final Control control = CONTROLS[i];
			if (inControl(control, x, y, 1.05f)) {
				this.editPointer = pointer;
				this.editControl = control;
				this.editGrabX = x - this.cx[i];
				this.editGrabY = y - this.cy[i];
				this.editMoved = false;
				MobileButtonFeel.tap();
				return true;
			}
		}
		return true;
	}

	private boolean editPointerMoved(final int pointer, final float screenX, final float screenYDown) {
		if ((pointer == this.editPointer) && (this.editControl != null)) {
			final int i = this.editControl.ordinal();
			this.cx[i] = clampCenterX(screenX - this.editGrabX, this.cw[i], this.layoutWidth);
			this.cy[i] = clampCenterY((this.layoutHeight - screenYDown) - this.editGrabY, this.ch[i],
					this.layoutHeight);
			this.editMoved = true;
			saveControlPosition(this.editControl);
			if (this.editControl == Control.INVENTORY) {
				layoutItems();
			}
			else if (this.editControl == Control.MINIMAP) {
				// The real minimap panel is placed from this frame's position.
				this.minimapPlaced = false;
			}
		}
		return true;
	}

	private boolean editPointerUp(final int pointer) {
		if (pointer == this.editCommandPointer) {
			final int command = this.editCommand;
			this.editCommandPointer = Integer.MIN_VALUE;
			this.editCommand = 0;
			if (command == 1) {
				finishLayoutEditor();
			}
			else if (command == 2) {
				GameOptions.get().resetLayoutOffsets();
				invalidateLayout();
				layout();
			}
			return true;
		}
		if (pointer == this.editPointer) {
			this.editPointer = Integer.MIN_VALUE;
			if (this.editControl != null) {
				saveControlPosition(this.editControl);
			}
			this.editControl = null;
			this.editMoved = false;
		}
		return true;
	}

	/** Writes a control's place as a nudge from where the layout designs it, so the screen size can change. */
	private void saveControlPosition(final Control control) {
		final int i = control.ordinal();
		final float s = this.unit;
		final GameOptions options = GameOptions.get();
		options.setLayoutOffset(control.name(), false,
				Math.round(((this.cx[i] - baseCenterX(control, this.layoutWidth, s)) / s) * 10000f));
		options.setLayoutOffset(control.name(), true,
				Math.round(((this.cy[i] - baseCenterY(control, this.layoutHeight, s)) / s) * 10000f));
	}

	private float editButtonRadius() {
		return this.unit * 0.055f;
	}

	private float editButtonY() {
		return this.layoutHeight - (this.unit * 0.16f);
	}

	/** Done when right, Reset when left. */
	private float editButtonX(final boolean done) {
		return (this.layoutWidth / 2f) + ((done ? 1 : -1) * this.unit * 0.12f);
	}

	/**
	 * Whether a round button has something to do now: the shop only while a shop is near enough to buy from, the
	 * courier only while the player has one. The rest always show.
	 */
	private boolean controlShown(final Control control) {
		if (!control.visible) {
			return false;
		}
		if (control == Control.SHOP) {
			return shopNear(controlled());
		}
		if (control == Control.COURIER) {
			return findCourier() != null;
		}
		return true;
	}

	/**
	 * Whether a shop is near enough to that unit to buy from it: the same reach the game asks for when an item is
	 * bought, so the shop button shows exactly while buying works (for a courier too, which is driven on its own).
	 */
	boolean shopNear(final CUnit unit) {
		if ((unit == null) || unit.isDead()) {
			return false;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		for (final CUnit shop : game.getUnits()) {
			if (shop.isDead() || shop.isHidden() || !shop.isVisible(game, playerIndex)) {
				continue;
			}
			if ((shop.getFirstAbilityOfType(CAbilitySellItems.class) == null)
					&& (shop.getFirstAbilityOfType(CAbilitySellUnits.class) == null)) {
				continue;
			}
			if (shop.canReach(unit, CAbilityNeutralBuilding.shopReach(shop))) {
				return true;
			}
		}
		return false;
	}

	/** The unit the controls drive now: a selected courier, else the hero. */
	CUnit drivenUnit() {
		return controlled();
	}

	/** Selects the shop nearest the hero, which shows the console with its wares. */
	private void selectNearestShop() {
		final CUnit hero = this.moba.localHero();
		if (hero == null) {
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		CUnit best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : game.getUnits()) {
			if (unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)
					|| (unit.getFirstAbilityOfType(CAbilitySellItems.class) == null)) {
				continue;
			}
			final float dx = unit.getX() - hero.getX();
			final float dy = unit.getY() - hero.getY();
			final float distance = (dx * dx) + (dy * dy);
			if (distance < bestDistance) {
				best = unit;
				bestDistance = distance;
			}
		}
		select(best);
	}

	/**
	 * Steps through the player's couriers: from the hero to the first, from each to the next, from the last back to
	 * the hero.
	 */
	private void selectCourier() {
		final List<CUnit> couriers = findCouriers();
		if (couriers.isEmpty()) {
			return;
		}
		final CUnit current = courierMode() ? controlled() : null;
		final int index = current == null ? -1 : couriers.indexOf(current);
		if ((index + 1) < couriers.size()) {
			select(couriers.get(index + 1));
		}
		else {
			this.moba.actingHero();
		}
	}

	private List<CUnit> findCouriers() {
		this.couriers.clear();
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		for (final CUnit unit : game.getUnits()) {
			if (isCourier(unit, playerIndex)) {
				this.couriers.add(unit);
			}
		}
		return this.couriers;
	}

	private CUnit findCourier() {
		final CUnit current = courierMode() ? controlled() : null;
		if (current != null) {
			return current;
		}
		final List<CUnit> couriers = findCouriers();
		return couriers.isEmpty() ? null : couriers.get(0);
	}

	private void select(final CUnit unit) {
		if (unit == null) {
			return;
		}
		final RenderUnit render = this.ui.war3MapViewer.getRenderPeer(unit);
		if (render != null) {
			this.moba.select(render);
		}
	}

	// ---------------------------------------------------------------------------------------------- orders

	private final float[] worldHeap = new float[3];
	private final float[] screenHeap = new float[2];

	/** The driven unit's place on the screen (the hero's, or a selected courier's), in pixels with y up. */
	private float[] heroScreen() {
		final CUnit hero = controlled();
		if (hero == null) {
			return null;
		}
		final RenderUnit render = this.ui.war3MapViewer.getRenderPeer(hero);
		this.worldHeap[0] = hero.getX();
		this.worldHeap[1] = hero.getY();
		this.worldHeap[2] = render == null ? 0 : render.getZ();
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		return new float[] { this.screenHeap[0], this.layoutHeight - this.screenHeap[1] };
	}

	void update() {
		if (!isActive()) {
			this.joyPointer = Integer.MIN_VALUE;
			this.buttonPointer = Integer.MIN_VALUE;
			this.moba.follow(null);
			this.walking = false;
			this.attackPending = false;
			this.spellPending = false;
			this.busySince = 0;
			this.shop.close();
			if (this.minimapPlaced) {
				this.minimapPlaced = false;
				this.ui.restoreMinimapArea();
			}
			this.panX = 0;
			this.panY = 0;
			this.moba.setAimPan(0, 0);
			return;
		}
		layout();
		final CUnit hero = controlled();
		// The camera follows whatever is driven, so a courier is looked at while it is the one taking orders.
		this.moba.follow(courierMode() ? controlledRender() : null);
		findShownThings(hero);
		findFloatingItem(hero);
		if ((this.buttonPointer != Integer.MIN_VALUE) && isAimKind(this.buttonKind)) {
			updateAimWorld();
		}
		else {
			this.aimWorldValid = false;
			this.aimTarget = null;
		}
		if ((this.buttonPointer != Integer.MIN_VALUE) && (this.buttonKind == Kind.ATTACK)
				&& (this.buttonIndex == ATTACK_ALL)) {
			updateAttackAim(hero);
		}
		else {
			this.attackAimValid = false;
			this.dragTarget = null;
		}
		updateAimPan();
		flashReadySkills();
		updateTargets();
		checkItemPickUp();
		if (Control.MINIMAP.visible && !this.minimapPlaced) {
			this.minimapPlaced = true;
			final int i = Control.MINIMAP.ordinal();
			this.ui.placeMinimapOnScreen(this.cx[i] - (this.cw[i] / 2), this.cy[i] - (this.ch[i] / 2), this.cw[i],
					this.ch[i]);
		}
		final long now = System.nanoTime();
		trackAttack(hero, now);
		trackSpell(hero, now);
		if (this.joyPointer == Integer.MIN_VALUE) {
			return;
		}
		final int joy = Control.JOYSTICK.ordinal();
		final float reach = radius(Control.JOYSTICK);
		final float dx = this.joyKnobX - this.cx[joy];
		final float dy = this.joyKnobY - this.cy[joy];
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length < (WALK_DEAD_ZONE * reach)) {
			this.busySince = 0;
			return;
		}
		boolean force = false;
		final CBehavior currentBehavior = hero == null ? null : hero.getCurrentBehavior();
		final boolean channeling = (currentBehavior != null) && currentBehavior.isChanneling();
		if ((hero != null) && heroBusy(hero)) {
			// Active channels and spell casts during lockstep lag are never cut off by moving the joystick.
			if (this.spellPending || channeling) {
				this.busySince = 0;
				return;
			}
			if (this.busySince == 0) {
				this.busySince = now;
			}
			if ((now - this.busySince) < BUSY_OVERRIDE_NANOS) {
				return;
			}
			force = true;
			this.attackPending = false;
		}
		this.busySince = 0;
		final float dirX = dx / length;
		final float dirY = dy / length;
		final long since = now - this.lastWalkOrderAt;
		final boolean turned = ((dirX * this.lastWalkDirX) + (dirY * this.lastWalkDirY)) < REORDER_ANGLE_COS;
		if (!force && this.walking && (since < REORDER_MAX_NANOS) && (!turned || (since < REORDER_MIN_NANOS))) {
			return;
		}
		if (hero == null) {
			return;
		}
		// The stick's direction on the screen, turned into one on the ground (the camera may look along any way).
		if (!screenDirectionOnGround(dirX, dirY, this.aimDir)) {
			return;
		}
		final float worldDirX = this.aimDir[0];
		final float worldDirY = this.aimDir[1];
		if (walkTo(hero.getX() + (worldDirX * WALK_WORLD_REACH), hero.getY() + (worldDirY * WALK_WORLD_REACH))) {
			this.walking = true;
			this.lastWalkDirX = dirX;
			this.lastWalkDirY = dirY;
			this.lastWalkOrderAt = now;
		}
	}

	/**
	 * While a skill or item is aimed by dragging, the camera leans toward where it is aimed, as far as part of the
	 * aim, and eases back when it is let go.
	 */
	private void updateAimPan() {
		float wantX = 0;
		float wantY = 0;
		final boolean aiming = (this.buttonPointer != Integer.MIN_VALUE) && ((this.buttonKind == Kind.SKILL)
				|| (this.buttonKind == Kind.ITEM) || (this.buttonKind == Kind.EXTRA)
				|| (this.buttonKind == Kind.UNIT_SKILL));
		final float[] aim = aiming ? aimOffset() : null;
		final float[] from = aim == null ? null : heroScreen();
		final CUnit unit = controlled();
		if ((aim != null) && this.aimWorldValid && (unit != null)) {
			wantX = (this.aimWorld[0] - unit.getX()) * AIM_PAN_SHARE;
			wantY = (this.aimWorld[1] - unit.getY()) * AIM_PAN_SHARE;
		}
		else if ((aim != null) && (from != null) && (unit != null)) {
			this.ui.screenToWorld(Math.round(from[0] + aim[0]), Math.round(this.layoutHeight - (from[1] + aim[1])),
					this.worldHeap);
			wantX = (this.worldHeap[0] - unit.getX()) * AIM_PAN_SHARE;
			wantY = (this.worldHeap[1] - unit.getY()) * AIM_PAN_SHARE;
		}
		final float wantLengthSquared = (wantX * wantX) + (wantY * wantY);
		if (wantLengthSquared > (MAX_AIM_PAN * MAX_AIM_PAN)) {
			final float scale = MAX_AIM_PAN / (float) Math.sqrt(wantLengthSquared);
			wantX *= scale;
			wantY *= scale;
		}
		if (this.lookPointer != Integer.MIN_VALUE) {
			this.panX = this.lookX;
			this.panY = this.lookY;
			this.moba.setAimPan(this.panX, this.panY);
			return;
		}
		final float ease = Math.min(1, Gdx.graphics.getDeltaTime() * AIM_PAN_RATE);
		this.panX += (wantX - this.panX) * ease;
		this.panY += (wantY - this.panY) * ease;
		if ((Math.abs(this.panX) < 1) && (Math.abs(this.panY) < 1) && (aim == null)) {
			this.panX = 0;
			this.panY = 0;
		}
		this.moba.setAimPan(this.panX, this.panY);
	}

	/** Finds what the extra, quick and teleport buttons stand for, and now and then the heroes of the top bar. */
	private void findShownThings(final CUnit hero) {
		this.extraButtons[0] = null;
		this.extraButtons[1] = null;
		for (int i = 0; i < SKILLS; i++) {
			this.unitButtons[i] = null;
		}
		this.tpSlot = -1;
		for (int i = 0; i < QUICKS; i++) {
			this.quickSlots[i] = -1;
		}
		if ((hero != null) && !hero.isHero()) {
			findUnitButtons(hero);
		}
		if (hero != null) {
			if (hero.isHero()) {
				findExtras(hero);
			}
			this.tpSlot = teleportSlot(hero);
			int quick = 0;
			for (int slot = 0; (slot < ITEMS) && (quick < QUICKS); slot++) {
				final CItem held = heldItem(hero, slot);
				if ((slot != this.tpSlot) && (held != null) && held.getItemType().isActivelyUsed()) {
					this.quickSlots[quick++] = slot;
				}
			}
		}
		if (--this.heroScanCountdown <= 0) {
			this.heroScanCountdown = 30;
			findHeroes();
		}
	}

	/**
	 * A courier's own buttons for the skills' places: what its command card offers besides moving, stopping, holding,
	 * patrolling and its inventory (DotA's speed burst, return and transfer items).
	 */
	private void findUnitButtons(final CUnit courier) {
		int found = 0;
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon button : row) {
				if ((found >= SKILLS) || (button == null) || button.isMenuButton() || (button.getOrderId() == 0)) {
					continue;
				}
				final int order = button.getOrderId();
				if ((order == OrderIds.move) || (order == OrderIds.stop) || (order == OrderIds.holdposition)
						|| (order == OrderIds.patrol) || (order == OrderIds.smart) || (order == OrderIds.attack)) {
					continue;
				}
				CAbility ability = null;
				for (final CAbility candidate : courier.getAbilities()) {
					if (candidate.getHandleId() == button.getAbilityHandleId()) {
						ability = candidate;
						break;
					}
				}
				if ((ability == null) || (ability instanceof CAbilityMove) || (ability instanceof CAbilityAttack)
						|| (ability instanceof CAbilityInventory)) {
					continue;
				}
				this.unitButtons[found++] = button;
			}
		}
	}

	/** The spells on the hero's command card that are not its skills, its move or its attack: Invoker's. */
	private void findExtras(final CUnit hero) {
		final CAbilityHero heroData = hero.getHeroData();
		int found = 0;
		// The bottom row first: a skill's companions (Shadow Fiend's X and C razes) stand there, below passives that
		// only show a count (his Necromastery Effect).
		for (int rowIndex = this.ui.commandCard.length - 1; rowIndex >= 0; rowIndex--) {
			for (final CommandCardIcon button : this.ui.commandCard[rowIndex]) {
				if ((found >= EXTRAS) || (button == null) || button.isMenuButton() || (button.getOrderId() == 0)) {
					continue;
				}
				CAbility ability = null;
				for (final CAbility candidate : hero.getAbilities()) {
					if (candidate.getHandleId() == button.getAbilityHandleId()) {
						ability = candidate;
						break;
					}
				}
				if ((ability == null) || (ability instanceof CAbilityMove) || (ability instanceof CAbilityAttack)
						|| (ability instanceof CAbilityHero) || (ability instanceof CAbilityInventory)
						|| ((heroData != null) && heroData.getSkillsAvailable().contains(ability.getAlias()))) {
					continue;
				}
				this.extraButtons[found++] = button;
			}
		}
	}

	/** The slot of a town portal scroll the hero carries, or -1. */
	private int teleportSlot(final CUnit hero) {
		final CAbilityInventory inventory = hero.getInventoryData();
		if (inventory == null) {
			return -1;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int slots = Math.min(ITEMS, inventory.getItemCapacity());
		for (int slot = 0; slot < slots; slot++) {
			final CItem item = inventory.getItemInSlot(slot);
			if (item == null) {
				continue;
			}
			for (final War3ID abilityId : item.getItemType().getAbilityList()) {
				final CAbilityType<?> type = game.getAbilityData().getAbilityType(abilityId);
				if ((type != null) && (TOWN_PORTAL.equals(type.getCode()) || MASS_TELEPORT.equals(type.getCode()))) {
					return slot;
				}
			}
		}
		return -1;
	}

	private void findHeroes() {
		this.allyHeroes.clear();
		this.enemyHeroes.clear();
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final CPlayer local = this.ui.localPlayer;
		for (final CUnit unit : game.getUnits()) {
			if (!unit.isHero() || unit.isHidden() || (unit.getHeroData() == null)) {
				continue;
			}
			// Illusions and summoned copies are not players' heroes; the first hero of each player is.
			if (containsPlayer(this.allyHeroes, unit) || containsPlayer(this.enemyHeroes, unit)) {
				continue;
			}
			if ((unit.getPlayerIndex() == local.getId())
					|| local.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
				this.allyHeroes.add(unit);
			}
			else {
				this.enemyHeroes.add(unit);
			}
		}
	}

	private static boolean containsPlayer(final List<CUnit> heroes, final CUnit unit) {
		for (final CUnit hero : heroes) {
			if (hero.getPlayerIndex() == unit.getPlayerIndex()) {
				return true;
			}
		}
		return false;
	}

	private boolean walkTo(final float x, final float y) {
		final RenderUnit hero = controlledRender();
		if (hero == null) {
			return false;
		}
		final CAbilityMove move = hero.getSimulationUnit().getFirstAbilityOfType(CAbilityMove.class);
		if (move == null) {
			return false;
		}
		this.ui.unitOrderListener.issuePointOrder(hero.getSimulationUnit().getHandleId(), move.getHandleId(),
				OrderIds.move, x, y, false);
		return true;
	}

	/**
	 * The joystick was let go: the walk stops, but not a cast, a channel or an attack the hero went on to meanwhile.
	 */
	private void stopWalking() {
		final CUnit hero = controlled();
		if ((hero == null) || hero.isDead()) {
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if ((behavior != null) && ((behavior.getBehaviorCategory() == CBehaviorCategory.SPELL)
				|| (behavior instanceof CBehaviorAttack) || (behavior instanceof CBehaviorAttackMove))) {
			return;
		}
		if (this.attackPending || this.spellPending) {
			return;
		}
		this.ui.unitOrderListener.issueImmediateOrder(hero.getHandleId(), 0, OrderIds.stop, false);
	}

	/** Whether a walk order now would cut off something the hero is doing: a cast, a channel or a swing. */
	private boolean heroBusy(final CUnit hero) {
		if (this.attackPending || this.spellPending) {
			return true;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior == null) {
			return false;
		}
		if (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL) {
			return true;
		}
		return (behavior instanceof CBehaviorAttack) && ((CBehaviorAttack) behavior).isBeforeDamagePoint();
	}

	/** Waits across lockstep order latency right after a spell/item press until SPELL behavior actually begins. */
	private void trackSpell(final CUnit hero, final long now) {
		if (!this.spellPending) {
			return;
		}
		final long age = now - this.spellOrderedAt;
		if ((hero == null) || hero.isDead() || (age > ATTACK_PENDING_MAX_NANOS)) {
			this.spellPending = false;
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if ((behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL)) {
			this.spellPending = false;
		}
		else if (age > ORDER_LAG_NANOS) {
			this.spellPending = false;
		}
	}

	/**
	 * Follows the attack the attack button asked for: it is done once a swing reached its damage point, or when the
	 * hero does something else. Orders reach the hero a step or two later, so a fresh one is given that long.
	 */
	private void trackAttack(final CUnit hero, final long now) {
		if (!this.attackPending) {
			return;
		}
		final long age = now - this.attackOrderedAt;
		if ((hero == null) || hero.isDead() || (age > ATTACK_PENDING_MAX_NANOS)) {
			this.attackPending = false;
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior instanceof CBehaviorAttack) {
			if (((CBehaviorAttack) behavior).isBeforeDamagePoint()) {
				this.attackSwung = true;
			}
			else if (this.attackSwung) {
				this.attackPending = false;
			}
		}
		else if ((age > ORDER_LAG_NANOS) && !(behavior instanceof CBehaviorAttackMove)) {
			this.attackPending = false;
		}
	}

	/**
	 * Attacks the nearest enemy the player sees near the hero, or attack-moves where the hero stands. An attack on a
	 * living enemy goes on: giving it again would start its swing over.
	 */
	private void attack() {
		final RenderUnit heroRender = controlledRender();
		if (heroRender == null) {
			return;
		}
		final CUnit hero = heroRender.getSimulationUnit();
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return;
		}
		final long now = System.nanoTime();
		if (this.attackPending && ((now - this.attackOrderedAt) < ORDER_LAG_NANOS)) {
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior instanceof CBehaviorAttack) {
			final CUnit target = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
			if ((target != null) && !target.isDead()) {
				if (!this.attackPending) {
					this.attackPending = true;
					this.attackSwung = false;
					this.attackOrderedAt = now;
				}
				return;
			}
		}
		final CUnit best = pickTarget(hero, attackReach(hero), null, 0);
		if (best != null) {
			this.ui.unitOrderListener.issueTargetOrder(hero.getHandleId(), attack.getHandleId(), OrderIds.attack,
					best.getHandleId(), false);
			this.attackPending = true;
			this.attackSwung = false;
			this.attackOrderedAt = now;
		}
	}

	/**
	 * The attack (or minion/gate) button let go: minion/gate buttons attack only that category; the main attack
	 * button attacks on tap, or on drag hits ONLY the locked target under the reticle without moving on empty ground.
	 */
	private void attackRelease(final int mode) {
		if (mode == ATTACK_MINION) {
			this.feel.startRipple(Control.MINION.ordinal());
			attackSpecial(true);
			return;
		}
		if (mode == ATTACK_GATE) {
			this.feel.startRipple(Control.GATE.ordinal());
			attackSpecial(false);
			return;
		}
		if (mode == ATTACK_LASTHIT) {
			this.feel.startRipple(Control.LASTHIT.ordinal());
			lastHit();
			return;
		}
		this.feel.startRipple(Control.ATTACK.ordinal());
		if (aimOffset() == null) {
			attack();
			return;
		}
		final CUnit unit = controlled();
		updateAttackAim(unit);
		if (this.dragTarget != null) {
			attackTarget(this.dragTarget);
			return;
		}
		final float dx = this.buttonX - this.buttonDownX;
		final float dy = this.buttonY - this.buttonDownY;
		final float far = radius(Control.ATTACK) * 1.3f;
		if (((dx * dx) + (dy * dy)) < (far * far)) {
			attack();
		}
		else {
			MobileButtonFeel.refuse();
		}
	}

	private void attackSpecial(final boolean minionsOnly) {
		final CUnit hero = controlled();
		if (hero == null) {
			return;
		}
		final CWidget target = minionsOnly ? pickMinionTarget(hero, attackReach(hero))
				: pickStructureOrGateTarget(hero, Math.max(attackReach(hero), 1000f));
		if (target == null) {
			MobileButtonFeel.refuse();
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		if (!minionsOnly && isPortalUnit(game, hero, target)) {
			enterPortal(hero, (CUnit) target);
			return;
		}
		if (hero.getFirstAbilityOfType(CAbilityAttack.class) == null) {
			return;
		}
		final long now = System.nanoTime();
		if (this.attackPending && ((now - this.attackOrderedAt) < ORDER_LAG_NANOS)) {
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior instanceof CBehaviorAttack) {
			final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget atkTarget = ((CBehaviorAttack) behavior)
					.getTarget();
			final CUnit atkUnit = atkTarget.visit(AbilityTargetVisitor.UNIT);
			final CDestructable atkDest = atkTarget.visit(AbilityTargetVisitor.DESTRUCTABLE);
			final boolean alive = ((atkUnit != null) && !atkUnit.isDead()) || ((atkDest != null) && !atkDest.isDead());
			if (alive) {
				final boolean matches = minionsOnly
						? (atkUnit != null) && !atkUnit.isHero() && !atkUnit.isBuilding()
						: (atkDest != null) || ((atkUnit != null) && atkUnit.isBuilding());
				if (matches) {
					if (!this.attackPending) {
						this.attackPending = true;
						this.attackSwung = false;
						this.attackOrderedAt = now;
					}
					return;
				}
			}
		}
		attackTarget(target);
		this.attackPending = true;
		this.attackSwung = false;
		this.attackOrderedAt = now;
	}

	/**
	 * The last hit button: attacks the enemy creep nearest death within the hero's own attack reach, so creep gold is
	 * not lost to the attack button preferring a nearby hero. With no such creep it refuses instead of walking off.
	 */
	private void lastHit() {
		final CUnit hero = controlled();
		final CAbilityAttack attack = hero == null ? null : hero.getFirstAbilityOfType(CAbilityAttack.class);
		final CUnit target = ((attack == null) || (hero == null) || hero.isDead()) ? null
				: pickLastHitTarget(hero, attackRange(hero));
		if (target == null) {
			MobileButtonFeel.refuse();
			return;
		}
		final long now = System.nanoTime();
		if (this.attackPending && ((now - this.attackOrderedAt) < ORDER_LAG_NANOS)) {
			return;
		}
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior instanceof CBehaviorAttack) {
			final CUnit current = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
			if (current == target) {
				// Already on it: a fresh order would start its swing over.
				if (!this.attackPending) {
					this.attackPending = true;
					this.attackSwung = false;
					this.attackOrderedAt = now;
				}
				return;
			}
		}
		this.ui.unitOrderListener.issueTargetOrder(hero.getHandleId(), attack.getHandleId(), OrderIds.attack,
				target.getHandleId(), false);
		this.attackPending = true;
		this.attackSwung = false;
		this.attackOrderedAt = now;
	}

	/** Updates the world-space aim point and lock-on target from the character while swiping the attack button. */
	private void updateAttackAim(final CUnit unit) {
		this.attackAimValid = false;
		this.dragTarget = null;
		if ((unit == null) || !aimDrag(this.dragHeap)
				|| !screenDirectionOnGround(this.dragHeap[0], this.dragHeap[1], this.aimDir)) {
			return;
		}
		final float reach = attackReach(unit);
		final float distance = this.dragHeap[2] * reach;
		this.attackAimWorld[0] = unit.getX() + (this.aimDir[0] * distance);
		this.attackAimWorld[1] = unit.getY() + (this.aimDir[1] * distance);
		this.attackAimValid = true;
		toScreen(this.attackAimWorld[0], this.attackAimWorld[1], this.attackAimScreen);
		this.dragTarget = widgetAtWorld(this.attackAimWorld[0], this.attackAimWorld[1], this.attackAimScreen[0],
				this.attackAimScreen[1], unit);
	}

	/**
	 * The unit or item nearest the ground aim point (within a thumb's reach on screen): what a swiped attack lands on.
	 * Items are offered too, so a dropped item can be destroyed, and the player's own units, so a creep can be denied.
	 */
	private CWidget widgetAtWorld(final float worldX, final float worldY, final float screenX, final float screenY,
			final CUnit self) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		final float slop = TARGET_PICK_SLOP * this.unit;
		final float slopSquared = slop * slop;
		final float reachSquared = TARGET_PICK_REACH * TARGET_PICK_REACH;
		CWidget best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : game.getUnits()) {
			if ((unit == self) || unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)
					|| (squaredDistance(unit.getX(), unit.getY(), worldX, worldY) > reachSquared)) {
				continue;
			}
			final float distance = screenDistance(unit.getX(), unit.getY(), screenX, screenY);
			if ((distance <= slopSquared) && (distance < bestDistance)) {
				best = unit;
				bestDistance = distance;
			}
		}
		for (final CItem item : game.getItems()) {
			if (item.isDead() || item.isHidden() || (item.getContainedInventory() != null)
					|| (squaredDistance(item.getX(), item.getY(), worldX, worldY) > reachSquared)) {
				continue;
			}
			final float distance = screenDistance(item.getX(), item.getY(), screenX, screenY);
			// An item on the ground wins a tie: it is small, and a creep standing on it is easy to miss.
			if ((distance <= slopSquared) && (distance <= bestDistance)) {
				best = item;
				bestDistance = distance;
			}
		}
		return best;
	}

	private static float squaredDistance(final float fromX, final float fromY, final float toX, final float toY) {
		final float dx = fromX - toX;
		final float dy = fromY - toY;
		return (dx * dx) + (dy * dy);
	}

	/** How far a point on the ground and a point on the screen are apart, on the screen, squared. */
	private float screenDistance(final float worldX, final float worldY, final float x, final float y) {
		this.worldHeap[0] = worldX;
		this.worldHeap[1] = worldY;
		this.worldHeap[2] = this.ui.war3MapViewer.terrain.getGroundHeight(worldX, worldY);
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		final float dx = this.screenHeap[0] - x;
		final float dy = (this.layoutHeight - this.screenHeap[1]) - y;
		return (dx * dx) + (dy * dy);
	}

	/** Orders the driven unit to attack exactly that unit or item, walking there if it has to. */
	private void attackTarget(final CWidget target) {
		final CUnit unit = controlled();
		if ((unit == null) || (target == null)) {
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		for (final CAbility ability : unit.getAbilities()) {
			ability.checkCanTarget(game, unit, playerIndex, OrderIds.attack, false, target,
					CWidgetAbilityTargetCheckReceiver.INSTANCE.reset());
			final CWidget accepted = CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget();
			if (accepted != null) {
				this.ui.unitOrderListener.issueTargetOrder(unit.getHandleId(), ability.getHandleId(), OrderIds.attack,
						accepted.getHandleId(), false);
				return;
			}
		}
		MobileButtonFeel.refuse();
	}

	/** Attack-moves the driven unit to a world point. */
	private void attackMoveAtWorld(final float worldX, final float worldY) {
		final CUnit unit = controlled();
		if (unit == null) {
			return;
		}
		final CAbilityAttack attack = unit.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return;
		}
		this.ui.unitOrderListener.issuePointOrder(unit.getHandleId(), attack.getHandleId(), OrderIds.attack, worldX,
				worldY, false);
	}

	/** Gives a unit a smart order on a widget: picks an item up, uses a waygate/portal, hits an enemy. */
	private boolean smartOrder(final CUnit unit, final CWidget target) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		for (final CAbility ability : unit.getAbilities()) {
			ability.checkCanTarget(game, unit, playerIndex, OrderIds.smart, false, target,
					CWidgetAbilityTargetCheckReceiver.INSTANCE.reset());
			final CWidget accepted = CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget();
			if (accepted != null) {
				this.ui.unitOrderListener.issueTargetOrder(unit.getHandleId(), ability.getHandleId(), OrderIds.smart,
						accepted.getHandleId(), false);
				return true;
			}
		}
		return false;
	}

	/** Orders the hero to enter a Way Gate or scripted portal just like a desktop right-click does. */
	private void enterPortal(final CUnit hero, final CUnit portal) {
		if (!smartOrder(hero, portal)) {
			final CAbilityMove move = hero.getFirstAbilityOfType(CAbilityMove.class);
			if (move != null) {
				this.ui.unitOrderListener.issuePointOrder(hero.getHandleId(), move.getHandleId(), OrderIds.smart,
						portal.getX(), portal.getY(), false);
			}
		}
	}

	private boolean isPortalUnit(final CSimulation game, final CUnit caster, final CWidget widget) {
		if (!(widget instanceof CUnit) || (caster == null)) {
			return false;
		}
		final CUnit unit = (CUnit) widget;
		if (unit.isDead() || unit.isHidden() || (unit == caster)) {
			return false;
		}
		if (CAbilityWayGate.getWayGateAbility(game, caster, unit, true, false) != null) {
			return true;
		}
		final boolean friendlyOrNeutral = (unit.getPlayerIndex() == caster.getPlayerIndex())
				|| this.ui.localPlayer.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)
				|| game.isNeutralPlayer(unit.getPlayerIndex());
		if (!friendlyOrNeutral || unit.isHero()
				|| (unit.getFirstAbilityOfType(CAbilitySellItems.class) != null)
				|| (unit.getFirstAbilityOfType(CAbilitySellUnits.class) != null)) {
			return false;
		}
		final String name = unit.getUnitType() == null ? null : unit.getUnitType().getName();
		if (name == null) {
			return false;
		}
		final String lower = name.toLowerCase(java.util.Locale.ROOT);
		return lower.contains("portal") || lower.contains("waygate") || lower.contains("twin gate");
	}

	/**
	 * A skill that also has autocast (Traxex's Frost Arrows) casts on a tap, as the mouse casts it; a hold without a
	 * drag turns its autocast on or off instead, which is what a right click does with the mouse. True when it did.
	 */
	private boolean toggleAutocast(final int index, final float[] aim) {
		if (aim != null) {
			return false;
		}
		final CommandCardIcon button = this.moba.skillButton(this.moba.localHero(), index);
		if ((button == null) || !button.isAutoCastCapable()
				|| ((System.nanoTime() - this.buttonDownAt) < AUTOCAST_HOLD_NANOS)) {
			return false;
		}
		button.onClick(Input.Buttons.RIGHT);
		this.feel.startFlash(SKILL_CONTROLS[index].ordinal());
		return true;
	}

	// ---------------------------------------------------------------------------------------------- picking up items

	/** The item on the ground nearest the driven unit, which the floating button offers to pick up. */
	private void findFloatingItem(final CUnit unit) {
		this.floatingTime += Gdx.graphics.getDeltaTime();
		this.floatingItem = null;
		this.floatingOnScreen = false;
		if (unit == null) {
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		CItem best = null;
		float bestDistance = PICKUP_OFFER_RANGE * PICKUP_OFFER_RANGE;
		for (final CItem item : game.getItems()) {
			if (item.isDead() || item.isHidden() || (item.getContainedInventory() != null)) {
				continue;
			}
			final float dx = item.getX() - unit.getX();
			final float dy = item.getY() - unit.getY();
			final float distance = (dx * dx) + (dy * dy);
			if (distance < bestDistance) {
				best = item;
				bestDistance = distance;
			}
		}
		if (best == null) {
			return;
		}
		this.floatingItem = best;
		this.worldHeap[0] = best.getX();
		this.worldHeap[1] = best.getY();
		this.worldHeap[2] = this.ui.war3MapViewer.terrain.getGroundHeight(best.getX(), best.getY()) + 135;
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		this.floatingScreen[0] = this.screenHeap[0];
		this.floatingScreen[1] = this.layoutHeight - this.screenHeap[1];
		this.floatingOnScreen = (this.floatingScreen[0] > 0) && (this.floatingScreen[0] < this.layoutWidth)
				&& (this.floatingScreen[1] > 0) && (this.floatingScreen[1] < this.layoutHeight)
				&& !inControl(Control.MINIMAP, this.floatingScreen[0], this.floatingScreen[1], 1);
	}

	/** A tap on the floating item picks it up, through a smart order, so the game's own rules decide. */
	private boolean floatingTap(final float x, final float y) {
		if (!this.floatingOnScreen || (this.floatingItem == null)) {
			return false;
		}
		if (!inCircle(x, y, this.floatingScreen[0], this.floatingScreen[1], this.unit * 0.062f)) {
			return false;
		}
		final CUnit unit = controlled();
		if (unit == null) {
			return false;
		}
		smartOrder(unit, this.floatingItem);
		MobileButtonFeel.tap();
		return true;
	}

	/** The floating button over an item on the ground near the driven unit; a tap there picks it up. */
	private void drawFloatingPickupBack(final SpriteBatch batch) {
		if (!this.floatingOnScreen || (this.floatingItem == null)) {
			return;
		}
		final float x = this.floatingScreen[0];
		final float bob = (float) Math.sin(this.floatingTime * 4) * this.unit * 0.004f;
		final float y = this.floatingScreen[1] + bob;
		final float r = this.unit * 0.028f;
		batch.setColor(0, 0, 0, 0.45f);
		circle(batch, this.disc, x, y, r * 1.35f);
		final Texture icon = itemIcon(this.floatingItem);
		if (icon != null) {
			queueRoundIcon(icon, x, y, r, 0, 1, 1, 1, 1);
		}
	}

	private void drawFloatingPickupFront(final SpriteBatch batch) {
		if (!this.floatingOnScreen || (this.floatingItem == null)) {
			return;
		}
		final float x = this.floatingScreen[0];
		final float bob = (float) Math.sin(this.floatingTime * 4) * this.unit * 0.004f;
		final float y = this.floatingScreen[1] + bob;
		final float r = this.unit * 0.028f;
		batch.setColor(0.95f, 0.85f, 0.45f, 0.85f + (0.15f * (float) Math.sin(this.floatingTime * 6)));
		circle(batch, this.ring, x, y, r);
		// A small mark under it, pointing down at the item below without obscuring it.
		final float tipY = y - (r * 1.3f);
		final float thickness = Math.max(1.5f, this.unit * 0.0035f);
		segment(batch, x - (r * 0.42f), tipY + (r * 0.42f), x, tipY, thickness);
		segment(batch, x + (r * 0.42f), tipY + (r * 0.42f), x, tipY, thickness);
	}

	// ---------------------------------------------------------------------------------------------- looking

	/** The camera looks at the world point under the thumb on the minimap across the full map bounds. */
	private void lookAtMinimap(final float screenX, final float screenYDown) {
		final CUnit base = controlled();
		if (base == null) {
			return;
		}
		this.lookPointHeap.set(screenX, screenYDown);
		this.ui.uiViewport.unproject(this.lookPointHeap);
		final com.badlogic.gdx.math.Vector2 worldPoint = this.ui.meleeUIMinimap
				.getWorldPointFromScreen(this.lookPointHeap.x, this.lookPointHeap.y);
		if (worldPoint == null) {
			return;
		}
		this.ui.getCameraManager().clampToBounds(worldPoint);
		this.lookX = worldPoint.x - base.getX();
		this.lookY = worldPoint.y - base.getY();
	}

	/** A swipe drags the world along under the thumb using a fast single Z-plane intersection (no mesh raycast). */
	private void swipeLook(final float x, final float y) {
		if (!screenPointOnPlane(this.lookLastX, this.lookLastY, this.lookPlaneZ, this.planeFrom)
				|| !screenPointOnPlane(x, y, this.lookPlaneZ, this.planeTo)) {
			this.lookLastX = x;
			this.lookLastY = y;
			return;
		}
		final float sign = GameOptions.get().isInvertScreenDrag() ? -1f : 1f;
		float nextX = this.lookX + ((this.planeFrom[0] - this.planeTo[0]) * sign);
		float nextY = this.lookY + ((this.planeFrom[1] - this.planeTo[1]) * sign);
		final CUnit base = controlled();
		if (base != null) {
			this.lookPointHeap.set(base.getX() + nextX, base.getY() + nextY);
			this.ui.getCameraManager().clampToBounds(this.lookPointHeap);
			nextX = this.lookPointHeap.x - base.getX();
			nextY = this.lookPointHeap.y - base.getY();
		}
		this.lookX = nextX;
		this.lookY = nextY;
		this.lookLastX = x;
		this.lookLastY = y;
	}

	/** Projects a bottom-up screen coordinate onto a horizontal plane without raycasting terrain triangles. */
	private boolean screenPointOnPlane(final float x, final float yUp, final float planeZ, final float[] out) {
		final com.etheller.warsmash.viewer5.Camera camera = this.ui.war3MapViewer.worldScene.camera;
		this.rayScreenHeap.set(x, yUp);
		camera.screenToWorldRay(this.rayHeap, this.rayScreenHeap);
		final float dz = this.rayHeap[5] - this.rayHeap[2];
		if (Math.abs(dz) < 1e-5f) {
			return false;
		}
		final float t = (planeZ - this.rayHeap[2]) / dz;
		out[0] = this.rayHeap[0] + ((this.rayHeap[3] - this.rayHeap[0]) * t);
		out[1] = this.rayHeap[1] + ((this.rayHeap[4] - this.rayHeap[1]) * t);
		return true;
	}

	/** Whether a swipe has just taken over a touch the interface had begun; answers true once. */
	boolean consumeTakeover() {
		final boolean took = this.tookOver;
		this.tookOver = false;
		return took;
	}

	// ---------------------------------------------------------------------------------------------- carrying items

	/** Dragging an inventory item past a short hold picks it up to move/drop; holding still shows item info instead. */
	private void checkItemPickUp() {
		if (this.carrying || (this.buttonPointer == Integer.MIN_VALUE) || (this.buttonKind != Kind.ITEM)
				|| (this.heldKey < CONTROLS.length) || ((System.nanoTime() - this.buttonDownAt) < CARRY_NANOS)) {
			return;
		}
		final float dx = this.buttonX - this.touchDownX;
		final float dy = this.buttonY - this.touchDownY;
		final float distSq = (dx * dx) + (dy * dy);
		if ((distSq > ((this.slotSize * 0.45f) * (this.slotSize * 0.45f)))
				&& (heldItem(controlled(), this.buttonIndex) != null)) {
			this.carrying = true;
			this.infoHeldShown = false;
			this.infoSuppressed = true;
			MobileButtonFeel.tap();
		}
	}

	/**
	 * Puts a carried item down where the thumb lifts: on another slot it moves there (swapping), on a unit of the
	 * player's side that carries items it is given, on a shop it is sold, anywhere else on the map it is dropped.
	 */
	private void putDownCarried(final float x, final float y) {
		final CUnit carrier = controlled();
		final CItem item = heldItem(carrier, this.buttonIndex);
		if ((carrier == null) || (item == null)) {
			return;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory inventory = carrier
				.getInventoryData();
		for (int slot = 0; slot < ITEMS; slot++) {
			if ((x >= this.slotX[slot]) && (x <= (this.slotX[slot] + this.slotSize)) && (y >= this.slotY[slot])
					&& (y <= (this.slotY[slot] + this.slotSize))) {
				if (slot != this.buttonIndex) {
					this.ui.unitOrderListener.issueTargetOrder(carrier.getHandleId(), inventory.getHandleId(),
							OrderIds.itemDragFirst(this.ui.war3MapViewer.getGameData().isUseNineItemInventory())
									+ slot,
							item.getHandleId(), false);
				}
				return;
			}
		}
		if (Control.INVENTORY.visible && inControl(Control.INVENTORY, x, y, 1)) {
			return;
		}
		final CUnit receiver = carryTarget(x, y, carrier);
		if (receiver != null) {
			this.ui.unitOrderListener.issueDropItemAtTargetOrder(carrier.getHandleId(), inventory.getHandleId(),
					OrderIds.dropitem, item.getHandleId(), receiver.getHandleId(), false);
			return;
		}
		this.ui.screenToWorld(Math.round(x), Math.round(this.layoutHeight - y), this.worldHeap);
		this.ui.unitOrderListener.issueDropItemAtPointOrder(carrier.getHandleId(), inventory.getHandleId(),
				OrderIds.dropitem, item.getHandleId(), this.worldHeap[0], this.worldHeap[1], false);
	}

	/** A unit near a screen point that takes an item: one of the player's side that carries items, or a shop. */
	private CUnit carryTarget(final float x, final float y, final CUnit carrier) {
		this.ui.screenToWorld(Math.round(x), Math.round(this.layoutHeight - y), this.worldHeap);
		final float worldX = this.worldHeap[0];
		final float worldY = this.worldHeap[1];
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		CUnit best = null;
		float bestDistance = CARRY_PICK_RANGE * CARRY_PICK_RANGE;
		for (final CUnit unit : game.getUnits()) {
			if ((unit == carrier) || unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)) {
				continue;
			}
			final boolean friend = (unit.getPlayerIndex() == playerIndex)
					|| this.ui.localPlayer.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE);
			final boolean takes = (friend && (unit.getInventoryData() != null))
					|| (unit.getFirstAbilityOfType(CAbilitySellItems.class) != null) || (unit.getFirstAbilityOfType(
							com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits.class) != null);
			if (!takes) {
				continue;
			}
			final float dx = unit.getX() - worldX;
			final float dy = unit.getY() - worldY;
			final float distance = (dx * dx) + (dy * dy);
			if (distance < bestDistance) {
				best = unit;
				bestDistance = distance;
			}
		}
		return best;
	}

	/** The carried item under the thumb, with what letting go will do. */
	private void drawCarried(final SpriteBatch batch) {
		if (!this.carrying || (this.buttonPointer == Integer.MIN_VALUE)) {
			return;
		}
		final CUnit carrier = controlled();
		final Texture icon = itemIcon(heldItem(carrier, this.buttonIndex));
		if (icon == null) {
			return;
		}
		final float[] drag = aimOffset();
		if (drag != null) {
			drawCancelMark(batch);
		}
		final float size = this.slotSize * 1.15f;
		// Above the thumb, so the thumb does not hide it.
		final float x = this.buttonX - (size / 2);
		final float y = this.buttonY + (this.unit * 0.03f);
		batch.setColor(1, 1, 1, 0.9f);
		batch.draw(icon, x, y, size, size);
		String what = null;
		boolean overSlot = false;
		for (int slot = 0; slot < ITEMS; slot++) {
			if ((this.buttonX >= this.slotX[slot]) && (this.buttonX <= (this.slotX[slot] + this.slotSize))
					&& (this.buttonY >= this.slotY[slot]) && (this.buttonY <= (this.slotY[slot] + this.slotSize))) {
				overSlot = true;
				what = slot == this.buttonIndex ? null : "Move";
			}
		}
		if (!overSlot && (drag != null) && overCancel()) {
			what = "Cancel";
		}
		else if (!overSlot && !(Control.INVENTORY.visible && inControl(Control.INVENTORY, this.buttonX, this.buttonY, 1))) {
			final CUnit receiver = carryTarget(this.buttonX, this.buttonY, carrier);
			if (receiver == null) {
				what = "Drop";
			}
			else if ((receiver.getFirstAbilityOfType(CAbilitySellItems.class) != null) || (receiver
					.getFirstAbilityOfType(
							com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits.class) != null)) {
				what = "Sell";
			}
			else {
				what = "Give";
			}
			if (receiver != null) {
				batch.setColor(0.4f, 1f, 0.5f, 0.9f);
				groundRing(batch, receiver.getX(), receiver.getY(), 90, Math.max(2.5f, this.unit * 0.006f));
			}
		}
		if (what != null) {
			batch.setColor(0, 0, 0, 0.7f);
			final float labelW = this.unit * 0.12f;
			final float labelH = this.unit * 0.04f;
			rect(batch, this.buttonX - (labelW / 2), y + size + (this.unit * 0.008f), labelW, labelH);
			text(batch, what, this.buttonX, y + size + (this.unit * 0.008f) + (labelH / 2), labelH * 0.5f, 1, 1, 1, 1);
		}
	}

	// ---------------------------------------------------------------------------------------------- targeting

	/**
	 * The unit to hit within reach of the caster, by the priority chosen in the options: the closest, the lowest
	 * health share, or the least health; ties go to the closer. With an ability, what it can be cast on (allies too,
	 * for a heal); without one, the enemies an attack can hurt.
	 */
	private CUnit pickTarget(final CUnit caster, final float reach, final CAbility ability, final int orderId) {
		return pickUnitTarget(caster, reach, ability, orderId, ATTACK_ALL);
	}

	private CUnit pickMinionTarget(final CUnit caster, final float reach) {
		return pickUnitTarget(caster, reach, null, 0, ATTACK_MINION);
	}

	/**
	 * The creep the last hit button hits: the living, visible enemy creep (or other non-hero unit) the hero's attack
	 * can hit within the last hit reach that has the least health left. Ties go to the closer one. Null when there is
	 * none, so the button never makes the hero walk or hit a hero.
	 */
	private CUnit pickLastHitTarget(final CUnit hero, final float reach) {
		if (hero == null) {
			return null;
		}
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return null;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		final float reachSquared = reach * reach;
		CUnit best = null;
		float bestLife = Float.MAX_VALUE;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : game.getUnits()) {
			if ((unit == hero) || unit.isDead() || unit.isHidden() || unit.isHero() || unit.isBuilding()
					|| unit.isInvulnerable() || !unit.isVisible(game, playerIndex)
					|| (unit.getPlayerIndex() == playerIndex)
					|| this.ui.localPlayer.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
				continue;
			}
			final float distance = squaredDistance(unit.getX(), unit.getY(), hero.getX(), hero.getY());
			if (distance > reachSquared) {
				continue;
			}
			// Some creeps (wards, spell immune buildings) refuse a plain attack; only offer what it can hit.
			attack.checkCanTarget(game, hero, playerIndex, OrderIds.attack, false, unit,
					CWidgetAbilityTargetCheckReceiver.INSTANCE.reset());
			if (CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() == null) {
				continue;
			}
			final float life = Math.max(0, unit.getLife());
			if ((life < bestLife) || ((life == bestLife) && (distance < bestDistance))) {
				best = unit;
				bestLife = life;
				bestDistance = distance;
			}
		}
		return best;
	}

	private CUnit pickUnitTarget(final CUnit caster, final float reach, final CAbility ability, final int orderId,
			final int filterMode) {
		if (caster == null) {
			return null;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		final int priority = filterMode == ATTACK_MINION ? GameOptions.get().getCreepPriority()
				: GameOptions.get().getTargetPriority();
		final float reachSquared = reach * reach;
		CUnit best = null;
		boolean bestIsHero = false;
		float bestScore = Float.MAX_VALUE;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : game.getUnits()) {
			if ((unit == caster) || unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)) {
				continue;
			}
			if ((filterMode == ATTACK_MINION) && (unit.isHero() || unit.isBuilding())) {
				continue;
			}
			if ((filterMode == ATTACK_GATE) && !unit.isBuilding()) {
				continue;
			}
			final boolean isHero = (filterMode == ATTACK_ALL) && unit.isHero();
			if (bestIsHero && !isHero) {
				continue;
			}
			final float dx = unit.getX() - caster.getX();
			final float dy = unit.getY() - caster.getY();
			final float distance = (dx * dx) + (dy * dy);
			if (distance > reachSquared) {
				continue;
			}
			if (ability == null) {
				if (unit.isInvulnerable() || (unit.getPlayerIndex() == playerIndex)
						|| this.ui.localPlayer.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
					continue;
				}
			}
			else if (!MobileAimShape.canTarget(game, caster, playerIndex, ability, orderId, unit)) {
				continue;
			}
			final float life = Math.max(0, unit.getLife());
			final float score;
			switch (priority) {
			case GameOptions.TARGET_LOWEST_HEALTH_PERCENT:
				score = life / Math.max(1, unit.getMaximumLife());
				break;
			case GameOptions.TARGET_LOWEST_HEALTH:
				score = life;
				break;
			default:
				score = distance;
				break;
			}
			if ((isHero && !bestIsHero) || (score < bestScore) || ((score == bestScore) && (distance < bestDistance))) {
				best = unit;
				bestIsHero = isHero;
				bestScore = score;
				bestDistance = distance;
			}
		}
		return best;
	}

	/** Picks the nearest Way Gate / portal, attackable structure/tower, or attackable destructable gate. */
	private CWidget pickStructureOrGateTarget(final CUnit caster, final float reach) {
		if (caster == null) {
			return null;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int playerIndex = this.ui.localPlayer.getId();
		final float portalReach = Math.max(reach, 1400f);
		final float portalReachSq = portalReach * portalReach;
		CUnit bestPortal = null;
		float bestPortalDist = Float.MAX_VALUE;
		for (final CUnit unit : game.getUnits()) {
			if ((unit == caster) || unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)) {
				continue;
			}
			if (isPortalUnit(game, caster, unit)) {
				final float dist = squaredDistance(unit.getX(), unit.getY(), caster.getX(), caster.getY());
				if ((dist <= portalReachSq) && (dist < bestPortalDist)) {
					bestPortal = unit;
					bestPortalDist = dist;
				}
			}
		}
		final CUnit building = pickUnitTarget(caster, reach, null, 0, ATTACK_GATE);
		float bestDist = building == null ? reach * reach
				: squaredDistance(building.getX(), building.getY(), caster.getX(), caster.getY());
		CWidget best = building;
		for (final CDestructable dest : game.getDestructables()) {
			if (dest.isDead() || dest.isInvulnerable()) {
				continue;
			}
			final float dist = squaredDistance(dest.getX(), dest.getY(), caster.getX(), caster.getY());
			if (dist >= bestDist) {
				continue;
			}
			boolean canAttack = false;
			for (final CAbility ability : caster.getAbilities()) {
				ability.checkCanTarget(game, caster, playerIndex, OrderIds.attack, false, dest,
						CWidgetAbilityTargetCheckReceiver.INSTANCE.reset());
				if (CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null) {
					canAttack = true;
					break;
				}
			}
			if (canAttack) {
				best = dest;
				bestDist = dist;
			}
		}
		if ((bestPortal != null) && ((best == null) || (bestPortalDist <= bestDist))) {
			return bestPortal;
		}
		return best;
	}

	/** How far the attack button looks for an enemy: past the attack's range, at least the old search range. */
	private float attackReach(final CUnit unit) {
		int range = 0;
		for (final com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack attack : unit
				.getCurrentAttacks()) {
			range = Math.max(range, attack.getRange());
		}
		return Math.max(ATTACK_SEARCH_RANGE, range + 250f);
	}

	/**
	 * How far the last hit button looks for a creep: the hero's own attack range with a little slack, so the hero takes
	 * a step to reach a dying creep but never chases one across the lane.
	 */
	private float attackRange(final CUnit unit) {
		int range = 0;
		for (final com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack attack : unit
				.getCurrentAttacks()) {
			range = Math.max(range, attack.getRange());
		}
		return Math.max(128f, range + 60f);
	}

	/** What a tapped skill would be cast on: the priority's pick within its range. */
	private CUnit quickTarget() {
		final CUnit caster = controlled();
		if ((caster == null) || (this.aimAbility == null) || !this.aimShape.isAimed()) {
			return null;
		}
		final float reach = (this.aimShape.range > 0 ? Math.min(this.aimShape.range, MAX_DRAG_AIM_RANGE) : 600) + 50;
		if (this.aimShape.shape == MobileAimShape.Shape.UNIT) {
			return pickTarget(caster, reach, this.aimAbility, this.aimOrderId);
		}
		// A point, an area or a line: aimed at an enemy.
		return pickTarget(caster, reach, null, 0);
	}

	/** Follows what the driven unit attacks, and what a held attack button or a held, undragged skill would hit. */
	private void updateTargets() {
		this.markerTime += Gdx.graphics.getDeltaTime();
		final CUnit unit = controlled();
		this.attackingTarget = null;
		this.previewTarget = null;
		if (unit == null) {
			return;
		}
		final CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorAttack) {
			final CUnit target = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
			if ((target != null) && !target.isDead()) {
				this.attackingTarget = target;
			}
		}
		if (this.buttonPointer == Integer.MIN_VALUE) {
			return;
		}
		if (this.buttonKind == Kind.ATTACK) {
			if (this.buttonIndex == ATTACK_MINION) {
				this.previewTarget = pickMinionTarget(unit, attackReach(unit));
			}
			else if (this.buttonIndex == ATTACK_GATE) {
				this.previewTarget = pickStructureOrGateTarget(unit, Math.max(attackReach(unit), 1000f));
			}
			else if (this.buttonIndex == ATTACK_LASTHIT) {
				this.previewTarget = pickLastHitTarget(unit, attackRange(unit));
			}
			else {
				final float[] drag = aimOffset();
				if (drag == null) {
					this.previewTarget = this.attackingTarget != null ? this.attackingTarget
							: pickTarget(unit, attackReach(unit), null, 0);
				}
				else if (this.dragTarget instanceof CUnit) {
					this.previewTarget = (CUnit) this.dragTarget;
				}
			}
		}
		else if (isAimKind(this.buttonKind) && !this.carrying && (aimOffset() == null)) {
			this.previewTarget = quickTarget();
		}
	}

	/** Marks on the targeted units: what the hero attacks, and what the held button would hit. */
	private void drawTargetMarkers(final SpriteBatch batch) {
		final boolean aimingSkill = isAimKind(this.buttonKind) && (this.buttonPointer != Integer.MIN_VALUE);
		if ((this.previewTarget != null) && (this.previewTarget != this.attackingTarget)) {
			if (this.previewTarget instanceof CUnit) {
				if (aimingSkill) {
					drawTargetMarker(batch, (CUnit) this.previewTarget, 1f, 0.62f, 0.2f, true);
				}
				else {
					drawTargetMarker(batch, (CUnit) this.previewTarget, 1f, 0.3f, 0.22f, true);
				}
			}
			else {
				drawItemMarker(batch, this.previewTarget);
			}
		}
		if (this.attackingTarget != null) {
			drawTargetMarker(batch, this.attackingTarget, 1f, 0.25f, 0.2f,
					(this.previewTarget == this.attackingTarget) && !aimingSkill);
		}
		if ((this.aimTarget != null) && aimingSkill && (aimOffset() != null)) {
			drawTargetMarker(batch, this.aimTarget, 1f, 0.62f, 0.2f, true);
		}
		if ((this.buttonKind == Kind.ATTACK) && (this.dragTarget != null) && !(this.dragTarget instanceof CUnit)) {
			drawItemMarker(batch, this.dragTarget);
		}
	}

	/** A lock-on mark on an item on the ground: a ring around it and an arrow over it. */
	private void drawItemMarker(final SpriteBatch batch, final CWidget item) {
		toScreen(item.getX(), item.getY(), this.groundScreen);
		// Read before the ring, which draws through the same scratch arrays.
		final float x = this.groundScreen[0];
		final float tipY = this.groundScreen[1] + (this.unit * 0.05f);
		batch.setColor(1f, 0.3f, 0.22f, 0.85f);
		groundRing(batch, item.getX(), item.getY(), 40, Math.max(2.5f, this.unit * 0.006f));
		final float size = this.unit * 0.026f;
		final float thickness = Math.max(2.5f, size * 0.28f);
		batch.setColor(0, 0, 0, 0.6f);
		segment(batch, x - size, tipY + size + 1, x, tipY - 1, thickness + 2);
		segment(batch, x + size, tipY + size + 1, x, tipY - 1, thickness + 2);
		batch.setColor(1f, 0.3f, 0.22f, 1);
		segment(batch, x - size, tipY + size, x, tipY, thickness);
		segment(batch, x + size, tipY + size, x, tipY, thickness);
	}

	/**
	 * A lock-on mark: a ring on the ground around the unit and an arrow over its head pointing down at it, bobbing;
	 * stronger (and pulsing) while a button is held for it.
	 */
	private void drawTargetMarker(final SpriteBatch batch, final CUnit target, final float r, final float g,
			final float b, final boolean strong) {
		final float pulse = strong ? (0.75f + (0.25f * (float) Math.sin(this.markerTime * 10))) : 0.7f;
		final float radius = target.isBuilding() ? 170 : (target.isHero() ? 85 : 65);
		batch.setColor(r, g, b, 0.9f * pulse);
		groundRing(batch, target.getX(), target.getY(), radius, Math.max(2.5f, this.unit * (strong ? 0.008f : 0.005f)));
		// The arrow, over the unit's head.
		final RenderUnit render = this.ui.war3MapViewer.getRenderPeer(target);
		float top = render == null ? 0 : render.getZ();
		if (render != null) {
			final com.etheller.warsmash.viewer5.Bounds bounds = render.getInstance().getBounds();
			final com.badlogic.gdx.math.collision.BoundingBox box = bounds == null ? null : bounds.getBoundingBox();
			if (box != null) {
				top += box.max.z;
			}
		}
		this.worldHeap[0] = target.getX();
		this.worldHeap[1] = target.getY();
		this.worldHeap[2] = top;
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		final float x = this.screenHeap[0];
		final float bob = (float) Math.sin(this.markerTime * 6) * this.unit * 0.006f;
		final float tipY = (this.layoutHeight - this.screenHeap[1]) + (this.unit * 0.04f) + bob;
		final float size = this.unit * (strong ? 0.03f : 0.024f);
		final float thickness = Math.max(2.5f, size * 0.28f);
		batch.setColor(0, 0, 0, 0.6f);
		segment(batch, x - size, tipY + size + 1, x, tipY - 1, thickness + 2);
		segment(batch, x + size, tipY + size + 1, x, tipY - 1, thickness + 2);
		batch.setColor(r, g, b, pulse);
		segment(batch, x - size, tipY + size, x, tipY, thickness);
		segment(batch, x + size, tipY + size, x, tipY, thickness);
	}

	// ---------------------------------------------------------------------------------------------- feel

	/** A button's radius as it bounces. */
	private float fr(final int key, final Control control) {
		return radius(control) * this.feel.scale(key);
	}

	/** A button's middle as it shakes. */
	private float fx(final int key, final Control control) {
		return this.cx[key] + this.feel.shakeOffset(key, radius(control));
	}

	/** The ring a ready flash or an attack's ripple sends out from a button. */
	private void drawGlow(final SpriteBatch batch, final int key, final float r) {
		final float flash = this.feel.flash(key);
		if (flash > 0) {
			batch.setColor(1f, 1f, 1f, flash * 0.28f);
			circle(batch, this.disc, this.cx[key], this.cy[key], r);
			batch.setColor(1f, 0.93f, 0.62f, flash * 0.95f);
			circle(batch, this.ring, this.cx[key], this.cy[key], r * (1 + (0.5f * (1 - flash))));
		}
		final float ripple = this.feel.ripple(key);
		if (ripple > 0) {
			batch.setColor(1f, 0.62f, 0.45f, ripple * 0.8f);
			circle(batch, this.ring, this.cx[key], this.cy[key], r * (1 + (0.6f * (1 - ripple))));
		}
	}

	/** Steps the springs, and brings the joystick's knob to the thumb, or back to the middle, quickly but not at once. */
	private void stepFeel() {
		final float delta = Gdx.graphics.getDeltaTime();
		this.feel.update(delta, this.heldKey);
		final int joy = Control.JOYSTICK.ordinal();
		final boolean held = this.joyPointer != Integer.MIN_VALUE;
		final float toX = held ? this.joyKnobX : this.cx[joy];
		final float toY = held ? this.joyKnobY : this.cy[joy];
		if (Float.isNaN(this.knobShownX)) {
			this.knobShownX = toX;
			this.knobShownY = toY;
		}
		final float ease = Math.min(1, delta * (held ? 40f : 16f));
		this.knobShownX += (toX - this.knobShownX) * ease;
		this.knobShownY += (toY - this.knobShownY) * ease;
	}

	/** A skill (or extra) that just came off its cooldown flashes once. */
	private void flashReadySkills() {
		final CUnit hero = this.moba.localHero();
		final boolean courier = courierMode();
		for (int i = 0; i < SKILLS; i++) {
			final CommandCardIcon button = courier ? this.unitButtons[i] : this.moba.skillButton(hero, i);
			noteCooldown(i, button, SKILL_CONTROLS[i].ordinal());
		}
		for (int i = 0; i < EXTRAS; i++) {
			noteCooldown(SKILLS + i, courier ? null : this.extraButtons[i], EXTRA_CONTROLS[i].ordinal());
		}
	}

	private void noteCooldown(final int index, final CommandCardIcon button, final int key) {
		final float cooldown = button == null ? 0 : button.getCooldownFraction();
		if ((this.lastCooldown[index] > 0) && (cooldown <= 0) && (button != null)) {
			this.feel.startFlash(key);
		}
		this.lastCooldown[index] = cooldown;
	}

	/** A press on something that cannot be used now shakes, with a firmer buzz; returns true if refused. */
	private boolean refuseIfNotReady(final Kind kind, final int index) {
		final CommandCardIcon button;
		final int key;
		switch (kind) {
		case SKILL:
			button = this.moba.skillButton(this.moba.localHero(), index);
			key = SKILL_CONTROLS[index].ordinal();
			break;
		case UNIT_SKILL:
			button = this.unitButtons[index];
			key = SKILL_CONTROLS[index].ordinal();
			break;
		case EXTRA:
			button = this.extraButtons[index];
			key = EXTRA_CONTROLS[index].ordinal();
			break;
		case ITEM:
			button = this.moba.itemButton(index);
			key = this.heldKeyOfSlot(index);
			break;
		default:
			return false;
		}
		if ((button != null) && ((button.getCooldownFraction() > 0) || button.isManaShort())) {
			this.feel.startShake(key);
			MobileButtonFeel.refuse();
			return true;
		}
		return false;
	}

	/** The key of the round button (quick item, teleport) standing for a slot, else the slot's own. */
	private int heldKeyOfSlot(final int slot) {
		for (int i = 0; i < QUICKS; i++) {
			if (this.quickSlots[i] == slot) {
				return QUICK_CONTROLS[i].ordinal();
			}
		}
		return slot == this.tpSlot ? Control.TP.ordinal() : CONTROLS.length + slot;
	}

	private static boolean isAimKind(final Kind kind) {
		return (kind == Kind.SKILL) || (kind == Kind.ITEM) || (kind == Kind.EXTRA) || (kind == Kind.UNIT_SKILL);
	}

	/** The cancel mark shown while aiming, above the skills, as Wild Rift puts its X. */
	private float cancelX() {
		return this.layoutWidth - (CANCEL_FROM_RIGHT * this.unit);
	}

	private float cancelY() {
		return CANCEL_FROM_BOTTOM * this.unit;
	}

	private float cancelRadius() {
		return CANCEL_RADIUS * this.unit;
	}

	/** Whether an aiming thumb rests on the cancel mark. */
	private boolean overCancel() {
		return (aimOffset() != null) && inCircle(this.buttonX, this.buttonY, cancelX(), cancelY(), cancelRadius() * 1.3f);
	}

	private void drawCancelMark(final SpriteBatch batch) {
		final boolean over = overCancel();
		final float r = cancelRadius() * (over ? 1.18f : 1f);
		batch.setColor(over ? 0.75f : 0.25f, 0.08f, 0.08f, over ? 0.95f : 0.7f);
		circle(batch, this.disc, cancelX(), cancelY(), r);
		batch.setColor(1f, 0.75f, 0.7f, 0.9f);
		circle(batch, this.ring, cancelX(), cancelY(), r);
		text(batch, "X", cancelX(), cancelY(), r * 0.8f, 1, 1, 1, 1);
	}

	// ---------------------------------------------------------------------------------------------- drawing

	private float learnRadius(final int index) {
		return radius(SKILL_CONTROLS[index]) * 0.45f;
	}

	private float learnX(final int index) {
		return this.cx[SKILL_CONTROLS[index].ordinal()] + (radius(SKILL_CONTROLS[index]) * 0.72f);
	}

	private float learnY(final int index) {
		return this.cy[SKILL_CONTROLS[index].ordinal()] + (radius(SKILL_CONTROLS[index]) * 0.72f);
	}

	private void ensureTextures() {
		if (this.controlsTexture != null) {
			return;
		}
		final int size = 128;
		final int atlasW = size * 2;
		final int atlasH = size + 32;
		final Pixmap pixels = new Pixmap(atlasW, atlasH, Pixmap.Format.RGBA8888);
		final float middle = (size - 1) / 2f;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				final float distance = (float) Math.hypot(x - middle, y - middle) / middle;
				// Soft edges, a pixel and a half wide.
				final float edge = 1.5f / middle;
				final float discAlpha = Math.max(0, Math.min(1, (1 - distance) / edge));
				final float ringAlpha = Math.max(0, Math.min(1, (1 - distance) / edge))
						* Math.max(0, Math.min(1, (distance - 0.86f) / edge));
				pixels.drawPixel(x, y, Color.rgba8888(1, 1, 1, discAlpha));
				pixels.drawPixel(size + x, y, Color.rgba8888(1, 1, 1, ringAlpha));
			}
		}
		// Solid padded white block inside the same atlas so rects, segments, discs and rings draw in one texture.
		for (int y = size + 4; y < (size + 20); y++) {
			for (int x = 4; x < 20; x++) {
				pixels.drawPixel(x, y, 0xFFFFFFFF);
			}
		}
		this.controlsTexture = new Texture(pixels, true);
		this.controlsTexture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
		this.disc = new TextureRegion(this.controlsTexture, 0, 0, size, size);
		this.ring = new TextureRegion(this.controlsTexture, size, 0, size, size);
		this.whiteRegion = new TextureRegion(this.controlsTexture, 8, size + 8, 8, 8);
		pixels.dispose();
	}

	TextureRegion disc() {
		return this.disc;
	}

	void circle(final SpriteBatch batch, final TextureRegion texture, final float x, final float y, final float r) {
		batch.draw(texture, x - r, y - r, r * 2, r * 2);
	}

	void rect(final SpriteBatch batch, final float x, final float y, final float w, final float h) {
		batch.draw(this.whiteRegion, x, y, w, h);
	}

	/** Text centred on a point, its capitals this tall. */
	void text(final SpriteBatch batch, final String text, final float x, final float y, final float capHeight,
			final float r, final float g, final float b, final float a) {
		if (this.font == null) {
			return;
		}
		this.font.getData().setScale(capHeight / this.fontCapHeight);
		this.font.setColor(r, g, b, a);
		this.glyphs.setText(this.font, text);
		this.font.draw(batch, this.glyphs, x - (this.glyphs.width / 2), y + (this.glyphs.height / 2));
	}

	/** Text starting at a point, its middle at that height. */
	void textLeft(final SpriteBatch batch, final String text, final float x, final float y, final float capHeight,
			final float r, final float g, final float b, final float a) {
		if (this.font == null) {
			return;
		}
		this.font.getData().setScale(capHeight / this.fontCapHeight);
		this.font.setColor(r, g, b, a);
		this.glyphs.setText(this.font, text);
		this.font.draw(batch, this.glyphs, x, y + (this.glyphs.height / 2));
	}

	/** One line of text cut short with "..." to fit a width. */
	void textClipped(final SpriteBatch batch, final String text, final float x, final float y, final float capHeight,
			final float width, final float r, final float g, final float b, final float a) {
		if (this.font == null) {
			return;
		}
		this.font.getData().setScale(capHeight / this.fontCapHeight);
		this.textColor.set(r, g, b, a);
		final String line = plain(text).replace("\n", " ");
		this.glyphs.setText(this.font, line, 0, line.length(), this.textColor, width,
				com.badlogic.gdx.utils.Align.left, false, "...");
		this.font.draw(batch, this.glyphs, x, y + (this.glyphs.height / 2));
	}

	/** Text wrapped to a width from its top; returns where the next line would start. */
	float textWrapped(final SpriteBatch batch, final String text, final float x, final float top, final float width,
			final float capHeight, final float r, final float g, final float b, final float a) {
		return textWrapped(batch, text, x, top, width, capHeight, r, g, b, a, -Float.MAX_VALUE);
	}

	/** Wrapped text that scales down slightly if needed before truncating above bottom. */
	float textWrappedFit(final SpriteBatch batch, final String text, final float x, final float top, final float width,
			final float capHeight, final float minCapHeight, final float r, final float g, final float b,
			final float a, final float bottom) {
		if ((this.font == null) || (width <= 0) || (text == null)) {
			return top;
		}
		float size = capHeight;
		final float maxHeight = Math.max(0f, top - bottom);
		this.textColor.set(r, g, b, a);
		while (size > minCapHeight) {
			this.font.getData().setScale(size / this.fontCapHeight);
			this.glyphs.setText(this.font, text, this.textColor, width, com.badlogic.gdx.utils.Align.left, true);
			if (this.glyphs.height <= maxHeight) {
				break;
			}
			size = Math.max(minCapHeight, size * 0.9f);
		}
		return textWrapped(batch, text, x, top, width, size, r, g, b, a, bottom);
	}

	/** Wrapped text that stops (with "...") before it would go below a height. */
	float textWrapped(final SpriteBatch batch, final String text, final float x, final float top, final float width,
			final float capHeight, final float r, final float g, final float b, final float a, final float bottom) {
		if ((this.font == null) || (width <= 0)) {
			return top;
		}
		this.font.getData().setScale(capHeight / this.fontCapHeight);
		this.textColor.set(r, g, b, a);
		String shown = text;
		this.glyphs.setText(this.font, shown, this.textColor, width, com.badlogic.gdx.utils.Align.left, true);
		// Shorten a description that runs into what is below it.
		while (((top - this.glyphs.height) < bottom) && (shown.length() > 20)) {
			shown = shown.substring(0, Math.max(20, (int) (shown.length() * 0.85f))).trim() + "...";
			this.glyphs.setText(this.font, shown, this.textColor, width, com.badlogic.gdx.utils.Align.left, true);
		}
		this.font.draw(batch, this.glyphs, x, top);
		return top - this.glyphs.height - (capHeight * 0.6f);
	}

	/** Game text without its colour codes, its line breaks as new lines. */
	static String plain(final String text) {
		if (text == null) {
			return "";
		}
		return text.replaceAll("\\|[cC][0-9a-fA-F]{8}", "").replaceAll("\\|[rR]", "").replace("|n", "\n")
				.replace("|N", "\n");
	}

	CUnit hero() {
		return this.moba.localHero();
	}

	/** Draws the shop, over the minimap: the interface draws it after the minimap. */
	void renderOverlay(final SpriteBatch batch) {
		if (!isActive() || !this.shop.isOpen()) {
			return;
		}
		layout();
		ensureTextures();
		this.savedProjection.set(batch.getProjectionMatrix());
		this.screenProjection.setToOrtho2D(0, 0, this.layoutWidth, this.layoutHeight);
		batch.setProjectionMatrix(this.screenProjection);
		this.savedColor.set(batch.getColor());
		this.shop.render(batch, this.layoutWidth, this.layoutHeight, this.unit);
		batch.setColor(this.savedColor);
		batch.setProjectionMatrix(this.savedProjection);
	}

	/** Draws in-world unit health/mana bars behind text tags and HUD messages. */
	void renderWorldBars(final SpriteBatch batch) {
		if (!isActive()) {
			return;
		}
		layout();
		ensureTextures();
		this.savedProjection.set(batch.getProjectionMatrix());
		this.screenProjection.setToOrtho2D(0, 0, this.layoutWidth, this.layoutHeight);
		batch.setProjectionMatrix(this.screenProjection);
		this.savedColor.set(batch.getColor());
		this.queuedIconCount = 0;
		this.queuedTextCount = 0;
		this.healthBars.render(batch, this.layoutWidth, this.layoutHeight, this.unit);
		flushQueuedTexts(batch);
		batch.setColor(this.savedColor);
		batch.setProjectionMatrix(this.savedProjection);
	}

	/** Draws the controls over the interface; the batch is drawing, with the interface's projection. */
	void render(final SpriteBatch batch) {
		final boolean active = isActive();
		if (!active && !this.editingLayout) {
			if (mobileControlsConfigured()) {
				renderAlwaysOnButtons(batch);
			}
			return;
		}
		layout();
		ensureTextures();
		this.savedProjection.set(batch.getProjectionMatrix());
		this.screenProjection.setToOrtho2D(0, 0, this.layoutWidth, this.layoutHeight);
		batch.setProjectionMatrix(this.screenProjection);
		this.savedColor.set(batch.getColor());
		final CUnit hero = this.moba.localHero();
		final CUnit driven = controlled();
		final boolean courier = courierMode();
		stepFeel();
		this.queuedIconCount = 0;
		this.queuedTextCount = 0;
		if (this.editingLayout) {
			// Dim the game so the layout being arranged stands out.
			batch.setColor(0, 0, 0, 0.5f);
			rect(batch, 0, 0, this.layoutWidth, this.layoutHeight);
		}

		drawTopBar(batch);
		drawMinimapFrame(batch);
		drawGold(batch);
		drawJoystick(batch);
		drawAttack(batch);
		drawAttackDrag(batch);
		drawBars(batch, driven);
		drawLevel(batch, hero);
		if (courier) {
			drawUnitButtonsBack(batch);
		}
		else {
			drawSkillsBack(batch, hero);
		}
		drawExtrasBack(batch);
		drawQuickAndTeleportBack(batch);
		drawButtonsBack(batch);
		drawFloatingPickupBack(batch);

		flushRoundIcons(batch);

		if (courier) {
			drawUnitButtonsFront(batch);
		}
		else {
			drawSkillsFront(batch, hero);
		}
		drawExtrasFront(batch);
		drawQuickAndTeleportFront(batch);
		drawButtonsFront(batch);
		drawFloatingPickupFront(batch);
		drawItems(batch);
		drawBuffs(batch, driven);
		drawRespawn(batch, hero);

		flushQueuedTexts(batch);

		drawAttackRange(batch);
		drawTargetMarkers(batch);
		drawAim(batch);
		drawInfoTooltip(batch, driven);
		drawCarried(batch);
		this.shop.renderTracker(batch, this.layoutWidth, this.layoutHeight, this.unit);
		drawLayoutEditor(batch);

		batch.setColor(this.savedColor);
		batch.setProjectionMatrix(this.savedProjection);
	}

	/**
	 * An attack button swiped off its middle: a line of ground dots from the character toward the aim point and a
	 * ground ring + crosshair when not locked on a unit/item (locked targets are marked by {@link #drawTargetMarkers}).
	 */
	private void drawAttackDrag(final SpriteBatch batch) {
		if ((this.buttonKind != Kind.ATTACK) || (this.buttonIndex != ATTACK_ALL) || (this.buttonPointer == Integer.MIN_VALUE)
				|| (aimOffset() == null) || !this.attackAimValid) {
			return;
		}
		final CUnit unit = controlled();
		if (unit == null) {
			return;
		}
		final float toX = (this.dragTarget != null) ? this.dragTarget.getX() : this.attackAimWorld[0];
		final float toY = (this.dragTarget != null) ? this.dragTarget.getY() : this.attackAimWorld[1];
		final float thickness = Math.max(2f, this.unit * 0.005f);
		batch.setColor(1f, 0.4f, 0.32f, 0.78f);
		groundDots(batch, unit.getX(), unit.getY(), toX, toY);
		if (this.dragTarget == null) {
			batch.setColor(0.95f, 0.4f, 0.3f, 0.85f);
			groundRing(batch, toX, toY, 55, thickness);
			toScreen(toX, toY, this.attackAimScreen);
			final float arm = this.unit * 0.022f;
			batch.setColor(1f, 0.85f, 0.7f, 0.85f);
			segment(batch, this.attackAimScreen[0] - arm, this.attackAimScreen[1], this.attackAimScreen[0] + arm,
					this.attackAimScreen[1], thickness);
			segment(batch, this.attackAimScreen[0], this.attackAimScreen[1] - arm, this.attackAimScreen[0],
					this.attackAimScreen[1] + arm, thickness);
		}
	}

	private void drawJoystick(final SpriteBatch batch) {
		final int i = Control.JOYSTICK.ordinal();
		final float r = radius(Control.JOYSTICK);
		final boolean held = this.joyPointer != Integer.MIN_VALUE;
		batch.setColor(0, 0, 0, held ? 0.35f : 0.2f);
		circle(batch, this.disc, this.cx[i], this.cy[i], r);
		batch.setColor(1, 1, 1, held ? 0.55f : 0.3f);
		circle(batch, this.ring, this.cx[i], this.cy[i], r);
		batch.setColor(1, 1, 1, held ? 0.8f : 0.45f);
		circle(batch, this.disc, this.knobShownX, this.knobShownY, r * 0.42f);
	}

	private void drawAttack(final SpriteBatch batch) {
		final int i = Control.ATTACK.ordinal();
		final float r = fr(i, Control.ATTACK);
		final boolean held = (this.buttonKind == Kind.ATTACK) && (this.buttonIndex == ATTACK_ALL);
		batch.setColor(0.55f, 0.12f, 0.08f, held ? 0.95f : 0.8f);
		circle(batch, this.disc, this.cx[i], this.cy[i], r);
		batch.setColor(1, 0.85f, 0.6f, 0.9f);
		circle(batch, this.ring, this.cx[i], this.cy[i], r);
		drawSword(batch, this.cx[i], this.cy[i], r * 0.55f);
		drawGlow(batch, i, r);
		if (Control.MINION.visible) {
			final int mc = Control.MINION.ordinal();
			final float mr = fr(mc, Control.MINION);
			final boolean mHeld = (this.buttonKind == Kind.ATTACK) && (this.buttonIndex == ATTACK_MINION);
			batch.setColor(0.14f, 0.25f, 0.28f, mHeld ? 0.95f : 0.8f);
			circle(batch, this.disc, this.cx[mc], this.cy[mc], mr);
			batch.setColor(0.65f, 0.9f, 0.82f, 0.9f);
			circle(batch, this.ring, this.cx[mc], this.cy[mc], mr);
			drawMinionMark(batch, this.cx[mc], this.cy[mc], mr * 0.55f);
			drawGlow(batch, mc, mr);
		}
		if (Control.GATE.visible) {
			final int gc = Control.GATE.ordinal();
			final float gr = fr(gc, Control.GATE);
			final boolean gHeld = (this.buttonKind == Kind.ATTACK) && (this.buttonIndex == ATTACK_GATE);
			batch.setColor(0.32f, 0.2f, 0.12f, gHeld ? 0.95f : 0.8f);
			circle(batch, this.disc, this.cx[gc], this.cy[gc], gr);
			batch.setColor(0.95f, 0.8f, 0.52f, 0.9f);
			circle(batch, this.ring, this.cx[gc], this.cy[gc], gr);
			drawGateMark(batch, this.cx[gc], this.cy[gc], gr * 0.55f);
			drawGlow(batch, gc, gr);
		}
		if (Control.LASTHIT.visible) {
			final int lc = Control.LASTHIT.ordinal();
			final float lr = fr(lc, Control.LASTHIT);
			final boolean lHeld = (this.buttonKind == Kind.ATTACK) && (this.buttonIndex == ATTACK_LASTHIT);
			batch.setColor(0.42f, 0.3f, 0.06f, lHeld ? 0.95f : 0.8f);
			circle(batch, this.disc, this.cx[lc], this.cy[lc], lr);
			batch.setColor(1f, 0.82f, 0.3f, 0.92f);
			circle(batch, this.ring, this.cx[lc], this.cy[lc], lr);
			drawLastHitMark(batch, this.cx[lc], this.cy[lc], lr * 0.62f);
			drawGlow(batch, lc, lr);
		}
	}

	/** A coin under a blade striking down on it, for the last hit button. */
	private void drawLastHitMark(final SpriteBatch batch, final float x, final float y, final float size) {
		batch.setColor(0.96f, 0.94f, 0.88f, 1);
		rect(batch, x - (size * 0.09f), y + (size * 0.2f), size * 0.18f, size * 0.7f);
		batch.setColor(0.85f, 0.65f, 0.25f, 1);
		rect(batch, x - (size * 0.34f), y + (size * 0.78f), size * 0.68f, size * 0.16f);
		batch.setColor(0.98f, 0.8f, 0.24f, 1);
		circle(batch, this.disc, x, y - (size * 0.32f), size * 0.36f);
		batch.setColor(0.45f, 0.3f, 0.05f, 1);
		circle(batch, this.ring, x, y - (size * 0.32f), size * 0.36f);
	}

	private void drawMinionMark(final SpriteBatch batch, final float x, final float y, final float size) {
		batch.setColor(0.85f, 0.96f, 0.9f, 1);
		circle(batch, this.disc, x, y + (size * 0.35f), size * 0.34f);
		rect(batch, x - (size * 0.45f), y - (size * 0.55f), size * 0.9f, size * 0.6f);
	}

	private void drawGateMark(final SpriteBatch batch, final float x, final float y, final float size) {
		batch.setColor(0.98f, 0.88f, 0.65f, 1);
		final float baseW = size * 1.15f;
		final float baseH = size * 0.85f;
		rect(batch, x - (baseW / 2), y - (baseH * 0.65f), baseW, baseH);
		final float merlonW = baseW * 0.26f;
		final float merlonH = size * 0.3f;
		rect(batch, x - (baseW / 2), y + (baseH * 0.2f), merlonW, merlonH);
		rect(batch, x - (merlonW / 2), y + (baseH * 0.2f), merlonW, merlonH);
		rect(batch, (x + (baseW / 2)) - merlonW, y + (baseH * 0.2f), merlonW, merlonH);
		batch.setColor(0.2f, 0.12f, 0.06f, 1);
		rect(batch, x - (size * 0.22f), y - (baseH * 0.65f), size * 0.44f, size * 0.52f);
	}

	/** A selected courier's own buttons in the skills' places. */
	private void drawUnitButtonsBack(final SpriteBatch batch) {
		for (int i = 0; i < SKILLS; i++) {
			final CommandCardIcon button = this.unitButtons[i];
			if (button == null) {
				continue;
			}
			final Control control = SKILL_CONTROLS[i];
			final int c = control.ordinal();
			final boolean pressed = (this.buttonKind == Kind.UNIT_SKILL) && (this.buttonIndex == i);
			drawButtonBack(batch, button, null, fx(c, control), this.cy[c], fr(c, control), pressed);
		}
	}

	private void drawUnitButtonsFront(final SpriteBatch batch) {
		for (int i = 0; i < SKILLS; i++) {
			final CommandCardIcon button = this.unitButtons[i];
			if (button == null) {
				continue;
			}
			final Control control = SKILL_CONTROLS[i];
			final int c = control.ordinal();
			final float r = fr(c, control);
			drawButtonFront(batch, button, fx(c, control), this.cy[c], r);
			queueCooldownText(button, fx(c, control), this.cy[c], r * 0.72f);
			drawGlow(batch, c, r);
		}
	}

	private void drawSkillsBack(final SpriteBatch batch, final CUnit hero) {
		for (int i = 0; i < SKILLS; i++) {
			if (!skillShown(hero, i)) {
				continue;
			}
			final Control control = SKILL_CONTROLS[i];
			final int c = control.ordinal();
			final CommandCardIcon button = this.moba.skillButton(hero, i);
			final boolean pressed = (this.buttonKind == Kind.SKILL) && (this.buttonIndex == i);
			if ((button == null) && (this.moba.skillLevel(hero, i) > 0)) {
				// Learned, but a passive (Necromastery, Presence of the Dark Lord): no button to press, so greyed out.
				drawPassiveBack(batch, this.moba.skillIcon(hero, i), fx(c, control), this.cy[c], fr(c, control));
			}
			else {
				drawButtonBack(batch, button, button == null ? this.moba.skillIcon(hero, i) : null, fx(c, control),
						this.cy[c], fr(c, control), pressed);
			}
		}
	}

	private void drawSkillsFront(final SpriteBatch batch, final CUnit hero) {
		for (int i = 0; i < SKILLS; i++) {
			if (!skillShown(hero, i)) {
				continue;
			}
			final Control control = SKILL_CONTROLS[i];
			final int c = control.ordinal();
			final CommandCardIcon button = this.moba.skillButton(hero, i);
			final float r = fr(c, control);
			final float x = fx(c, control);
			if ((button == null) && (this.moba.skillLevel(hero, i) > 0)) {
				drawPassiveFront(batch, x, this.cy[c], r);
			}
			else {
				drawButtonFront(batch, button, x, this.cy[c], r);
				queueCooldownText(button, x, this.cy[c], r * 0.72f);
			}
			drawGlow(batch, c, r);
			if ((button != null) && button.isAutoCastActive()) {
				// Autocast is on: a cyan ring, and a hold on the button turns it off.
				batch.setColor(0.35f, 0.88f, 1f, 0.9f);
				circle(batch, this.ring, x, this.cy[c], r * 1.14f);
			}
			drawLevelPips(batch, x, this.cy[c], r, this.moba.skillLevel(hero, i),
					this.moba.skillMaxLevel(hero, i));
			if (this.moba.canLearn(hero, i)) {
				final float lr = learnRadius(i);
				batch.setColor(0.95f, 0.8f, 0.2f, 1);
				circle(batch, this.disc, learnX(i), learnY(i), lr);
				batch.setColor(0.15f, 0.1f, 0, 1);
				final float bar = lr * 1.1f;
				final float thick = lr * 0.28f;
				rect(batch, learnX(i) - (bar / 2), learnY(i) - (thick / 2), bar, thick);
				rect(batch, learnX(i) - (thick / 2), learnY(i) - (bar / 2), thick, bar);
			}
		}
	}

	private void drawExtrasBack(final SpriteBatch batch) {
		for (int i = 0; i < EXTRAS; i++) {
			final CommandCardIcon button = this.extraButtons[i];
			if (button == null) {
				continue;
			}
			final Control control = EXTRA_CONTROLS[i];
			final int c = control.ordinal();
			final boolean pressed = (this.buttonKind == Kind.EXTRA) && (this.buttonIndex == i);
			drawButtonBack(batch, button, null, fx(c, control), this.cy[c], fr(c, control), pressed);
		}
	}

	private void drawExtrasFront(final SpriteBatch batch) {
		for (int i = 0; i < EXTRAS; i++) {
			final CommandCardIcon button = this.extraButtons[i];
			if (button == null) {
				continue;
			}
			final Control control = EXTRA_CONTROLS[i];
			final int c = control.ordinal();
			final float r = fr(c, control);
			drawButtonFront(batch, button, fx(c, control), this.cy[c], r);
			queueCooldownText(button, fx(c, control), this.cy[c], r * 0.72f);
			drawGlow(batch, c, r);
		}
	}

	private void drawItems(final SpriteBatch batch) {
		if (!Control.INVENTORY.visible) {
			return;
		}
		final CUnit hero = controlled();
		final float frame = Math.max(2, this.slotSize * 0.05f);
		for (int i = 0; i < ITEMS; i++) {
			batch.setColor(0.85f, 0.75f, 0.5f, 0.55f);
			rect(batch, this.slotX[i] - frame, this.slotY[i] - frame, this.slotSize + (2 * frame),
					this.slotSize + (2 * frame));
			batch.setColor(0, 0, 0, 0.6f);
			rect(batch, this.slotX[i], this.slotY[i], this.slotSize, this.slotSize);
		}
		for (int i = 0; i < ITEMS; i++) {
			final CItem item = heldItem(hero, i);
			final Texture icon = itemIcon(item);
			if (icon != null) {
				final boolean pressed = (this.buttonKind == Kind.ITEM) && (this.buttonIndex == i);
				final float shade = pressed ? 0.7f : 1f;
				batch.setColor(shade, shade, shade, 1);
				final float sunk = this.slotSize * (1 - this.feel.scale(CONTROLS.length + i));
				batch.draw(icon, this.slotX[i] + (sunk / 2), this.slotY[i] + (sunk / 2), this.slotSize - sunk,
						this.slotSize - sunk);
			}
		}
		for (int i = 0; i < ITEMS; i++) {
			final CItem item = heldItem(hero, i);
			if (itemIcon(item) != null) {
				final float cooldown = itemCooldown(i);
				if (cooldown > 0) {
					batch.setColor(0, 0, 0, 0.6f);
					rect(batch, this.slotX[i], this.slotY[i], this.slotSize, this.slotSize * cooldown);
					queueCooldownText(this.moba.itemButton(i), this.slotX[i] + (this.slotSize / 2),
							this.slotY[i] + (this.slotSize / 2), this.slotSize * 0.36f);
				}
				drawCharges(batch, item, (this.slotX[i] + this.slotSize) - (this.slotSize * 0.18f),
						this.slotY[i] + (this.slotSize * 0.18f), this.slotSize * 0.17f);
			}
		}
	}

	/** Draws the active buffs and debuffs of the driven unit cleanly above the bottom inventory item row. */
	private void drawBuffs(final SpriteBatch batch, final CUnit hero) {
		this.shownBuffCount = 0;
		if ((hero == null) || hero.isDead() || !Control.INVENTORY.visible) {
			return;
		}
		this.buffVisibleGroups.clear();
		final float size = this.unit * 0.044f;
		this.buffSize = size;
		final float gap = size * 0.16f;
		final float step = size + gap;
		final int inv = Control.INVENTORY.ordinal();
		final float y = this.cy[inv] + (this.ch[inv] / 2) + (this.unit * 0.014f);
		final int maxShown = MAX_SHOWN_BUFFS;
		int count = 0;
		for (final CAbility ability : hero.getAbilities()) {
			if (!(ability instanceof CBuff)) {
				continue;
			}
			final CBuff buff = (CBuff) ability;
			if (!buff.isIconShowing() || buff.isTimedLifeBar()) {
				continue;
			}
			final String group = buff.getVisibilityGroup();
			if ((group != null) && this.buffVisibleGroups.contains(group)) {
				continue;
			}
			final BuffUI buffUI = this.ui.war3MapViewer.getAbilityDataUI().getBuffUI(buff.getAlias());
			final IconUI iconUI = buffUI == null ? null : buffUI.getOnIconUI();
			if ((iconUI == null) || (iconUI.getIcon() == null)) {
				continue;
			}
			if (group != null) {
				this.buffVisibleGroups.add(group);
			}
			count++;
			if (count >= maxShown) {
				break;
			}
		}
		if (count == 0) {
			return;
		}
		final float totalWidth = (count * size) + ((count - 1) * gap);
		final float startX = this.cx[inv] - (totalWidth / 2f);
		final float border = Math.max(1.5f, size * 0.06f);
		final CSimulation game = this.ui.war3MapViewer.simulation;
		this.buffVisibleGroups.clear();
		int index = 0;
		for (final CAbility ability : hero.getAbilities()) {
			if (!(ability instanceof CBuff)) {
				continue;
			}
			final CBuff buff = (CBuff) ability;
			if (!buff.isIconShowing() || buff.isTimedLifeBar()) {
				continue;
			}
			final String group = buff.getVisibilityGroup();
			if ((group != null) && this.buffVisibleGroups.contains(group)) {
				continue;
			}
			final BuffUI buffUI = this.ui.war3MapViewer.getAbilityDataUI().getBuffUI(buff.getAlias());
			final IconUI iconUI = buffUI == null ? null : buffUI.getOnIconUI();
			final Texture icon = iconUI == null ? null : iconUI.getIcon();
			if (icon == null) {
				continue;
			}
			if (group != null) {
				this.buffVisibleGroups.add(group);
			}
			final float x = startX + (index * step);
			if (this.shownBuffCount < MAX_SHOWN_BUFFS) {
				this.buffX[this.shownBuffCount] = x;
				this.buffY[this.shownBuffCount] = y;
				this.buffRefs[this.shownBuffCount] = buff;
				this.shownBuffCount++;
			}
			if (buff.isPositive()) {
				batch.setColor(0.32f, 0.85f, 0.45f, 0.9f);
			}
			else {
				batch.setColor(0.9f, 0.28f, 0.25f, 0.9f);
			}
			rect(batch, x - border, y - border, size + (2 * border), size + (2 * border));
			batch.setColor(1, 1, 1, 1);
			batch.draw(icon, x, y, size, size);
			final float rem = buff.getDurationRemaining(game, hero);
			final float max = buff.getDurationMax();
			if ((rem > 0) && (max > 0)) {
				final float elapsed = Math.max(0f, Math.min(1f, 1f - (rem / max)));
				batch.setColor(0, 0, 0, 0.55f);
				rect(batch, x, y + (size * (1f - elapsed)), size, size * elapsed);
				queueText(formatCooldown(rem), x + (size / 2), y + (size / 2), size * 0.36f, 1, 1, 1, 1);
			}
			else if (buff.isLeveled() && (buff.getLevel() > 1)) {
				queueText(Integer.toString(buff.getLevel()), x + (size / 2), y + (size / 2), size * 0.34f, 1, 0.92f,
						0.6f, 1);
			}
			index++;
			if (index >= count) {
				break;
			}
		}
	}

	/** Shows ability, item, or status tooltip info on press/long-press unless the player swipes away. */
	private void drawInfoTooltip(final SpriteBatch batch, final CUnit driven) {
		final long now = System.nanoTime();
		String title = null;
		String body = null;
		if ((this.buttonPointer != Integer.MIN_VALUE) && (this.buttonKind == Kind.BUFF)
				&& !this.infoSuppressed && (this.buttonIndex >= 0) && (this.buttonIndex < this.shownBuffCount)) {
			final CBuff buff = this.buffRefs[this.buttonIndex];
			if ((buff != null) && (driven != null)) {
				final BuffUI buffUI = this.ui.war3MapViewer.getAbilityDataUI().getBuffUI(buff.getAlias());
				final IconUI iconUI = buffUI == null ? null : buffUI.getOnIconUI();
				if (iconUI != null) {
					title = plain(iconUI.getToolTip());
					body = plain(iconUI.getUberTip());
					final float rem = buff.getDurationRemaining(this.ui.war3MapViewer.simulation, driven);
					if (rem > 0) {
						final String remText = "Duration left: " + formatCooldown(rem) + "s";
						body = body.isEmpty() ? remText : (remText + "\n" + body);
					}
				}
			}
		}
		else if ((this.buttonPointer != Integer.MIN_VALUE) && !this.carrying && !this.infoSuppressed
				&& ((now - this.buttonDownAt) >= INFO_HOLD_NANOS) && (aimOffset() == null)) {
			if (this.buttonKind == Kind.SKILL) {
				final CommandCardIcon btn = this.moba.skillButton(this.moba.localHero(), this.buttonIndex);
				if (btn != null) {
					title = plain(btn.getToolTip());
					body = plain(btn.getUberTip());
				}
			}
			else if (this.buttonKind == Kind.PASSIVE) {
				final CUnit hero = this.moba.localHero();
				final War3ID skillId = this.moba.skillAt(hero, this.buttonIndex);
				if (skillId != null) {
					final AbilityUI abilityUI = this.ui.war3MapViewer.getAbilityDataUI().getUI(skillId);
					if (abilityUI != null) {
						final int lvl = this.moba.skillLevel(hero, this.buttonIndex);
						IconUI iconUI = lvl > 0 ? abilityUI.getOnIconUI(lvl - 1) : abilityUI.getLearnIconUI();
						if (iconUI == null) {
							iconUI = abilityUI.getLearnIconUI();
						}
						if (iconUI != null) {
							title = plain(iconUI.getToolTip());
							body = plain(iconUI.getUberTip());
						}
					}
				}
			}
			else if (this.buttonKind == Kind.EXTRA) {
				final CommandCardIcon btn = (this.buttonIndex >= 0) && (this.buttonIndex < EXTRAS)
						? this.extraButtons[this.buttonIndex]
						: null;
				if (btn != null) {
					title = plain(btn.getToolTip());
					body = plain(btn.getUberTip());
				}
			}
			else if (this.buttonKind == Kind.UNIT_SKILL) {
				final CommandCardIcon btn = (this.buttonIndex >= 0) && (this.buttonIndex < SKILLS)
						? this.unitButtons[this.buttonIndex]
						: null;
				if (btn != null) {
					title = plain(btn.getToolTip());
					body = plain(btn.getUberTip());
				}
			}
			else if (this.buttonKind == Kind.ITEM) {
				final CItem item = heldItem(driven, this.buttonIndex);
				if (item != null) {
					final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(item.getTypeId());
					final IconUI iconUI = itemUI == null ? null : itemUI.getIconUI();
					if (iconUI != null) {
						title = plain(iconUI.getToolTip());
						body = plain(iconUI.getUberTip());
					}
				}
			}
			if ((title != null) && !title.isEmpty()) {
				this.infoHeldShown = true;
			}
		}
		if ((title == null) || title.isEmpty()) {
			return;
		}
		final float maxBoxW = Math.min(this.unit * 0.45f, this.layoutWidth * 0.44f);
		final float minBoxW = this.unit * 0.2f;
		final float pad = this.unit * 0.014f;
		final float titleH = this.unit * 0.022f;
		final float bodyH = this.unit * 0.017f;
		final float maxTextW = maxBoxW - (2 * pad);
		final String safeBody = body == null ? "" : body.trim();
		float contentW = this.unit * 0.14f;
		float bodyHeight = 0f;
		if (this.font != null) {
			this.font.getData().setScale(titleH / this.fontCapHeight);
			this.textColor.set(1f, 1f, 1f, 1f);
			this.glyphs.setText(this.font, title, 0, title.length(), this.textColor, maxTextW,
					com.badlogic.gdx.utils.Align.left, false, "...");
			contentW = Math.max(contentW, this.glyphs.width);
			if (!safeBody.isEmpty()) {
				this.font.getData().setScale(bodyH / this.fontCapHeight);
				this.glyphs.setText(this.font, safeBody, this.textColor, maxTextW,
						com.badlogic.gdx.utils.Align.left, true);
				contentW = Math.max(contentW, this.glyphs.width);
				bodyHeight = this.glyphs.height;
			}
		}
		final float boxW = Math.min(maxBoxW, Math.max(minBoxW, contentW + (2 * pad)));
		final float titleGap = safeBody.isEmpty() ? 0f : (titleH * 0.45f);
		final float maxBoxH = this.unit * 0.22f;
		final float boxH = Math.min(maxBoxH, Math.max(this.unit * 0.052f, (2 * pad) + titleH + titleGap + bodyHeight));
		final float boxX = Math.max(this.unit * 0.04f,
				Math.min(this.layoutWidth - boxW - (this.unit * 0.04f), (this.layoutWidth - boxW) / 2f));
		final float boxY = this.unit * 0.27f;
		batch.setColor(0.05f, 0.07f, 0.1f, 0.92f);
		rect(batch, boxX, boxY, boxW, boxH);
		final float border = Math.max(1.5f, this.unit * 0.003f);
		batch.setColor(0.85f, 0.72f, 0.42f, 0.9f);
		rect(batch, boxX, boxY + boxH - border, boxW, border);
		rect(batch, boxX, boxY, boxW, border);
		rect(batch, boxX, boxY, border, boxH);
		rect(batch, boxX + boxW - border, boxY, border, boxH);
		final float textX = boxX + pad;
		final float textW = boxW - (2 * pad);
		final float titleY = (boxY + boxH) - pad - (titleH / 2f);
		textClipped(batch, title, textX, titleY, titleH, textW, 1f, 0.88f, 0.52f, 1f);
		if (!safeBody.isEmpty()) {
			textWrapped(batch, safeBody, textX, titleY - (titleH * 0.75f), textW, bodyH, 0.92f, 0.94f, 0.96f, 1f,
					boxY + pad);
		}
	}

	private void drawQuickAndTeleportBack(final SpriteBatch batch) {
		final CUnit hero = controlled();
		for (int i = 0; i < QUICKS; i++) {
			final Control control = QUICK_CONTROLS[i];
			if (!control.visible) {
				continue;
			}
			drawItemCircleBack(batch, control, hero, this.quickSlots[i]);
		}
		if (Control.TP.visible) {
			drawItemCircleBack(batch, Control.TP, hero, this.tpSlot);
		}
	}

	private void drawQuickAndTeleportFront(final SpriteBatch batch) {
		final CUnit hero = controlled();
		for (int i = 0; i < QUICKS; i++) {
			final Control control = QUICK_CONTROLS[i];
			if (!control.visible) {
				continue;
			}
			drawItemCircleFront(batch, control, hero, this.quickSlots[i], null);
		}
		if (Control.TP.visible) {
			drawItemCircleFront(batch, Control.TP, hero, this.tpSlot, "TP");
		}
	}

	private void drawItemCircleBack(final SpriteBatch batch, final Control control, final CUnit hero, final int slot) {
		final int c = control.ordinal();
		final float r = fr(c, control);
		final CItem item = slot < 0 ? null : heldItem(hero, slot);
		final Texture icon = itemIcon(item);
		if (icon == null) {
			batch.setColor(0, 0, 0, 0.35f);
			circle(batch, this.disc, this.cx[c], this.cy[c], r);
			return;
		}
		final boolean pressed = (this.buttonKind == Kind.ITEM) && (this.buttonIndex == slot);
		batch.setColor(0, 0, 0, 0.55f);
		circle(batch, this.disc, this.cx[c], this.cy[c], r);
		final float shade = pressed ? 0.7f : 1f;
		queueRoundIcon(icon, this.cx[c], this.cy[c], r * 0.93f, itemCooldown(slot), shade, shade, shade, 1);
	}

	/** Foreground ring, label or charge badge for a round item button. */
	private void drawItemCircleFront(final SpriteBatch batch, final Control control, final CUnit hero, final int slot,
			final String label) {
		final int c = control.ordinal();
		final float r = fr(c, control);
		final CItem item = slot < 0 ? null : heldItem(hero, slot);
		if (itemIcon(item) == null) {
			batch.setColor(1, 1, 1, 0.3f);
			circle(batch, this.ring, this.cx[c], this.cy[c], r);
			if (label != null) {
				queueText(label, this.cx[c], this.cy[c], r * 0.55f, 1, 1, 1, 0.45f);
			}
			return;
		}
		batch.setColor(1f, 0.85f, 0.55f, 0.9f);
		circle(batch, this.ring, this.cx[c], this.cy[c], r);
		if (slot >= 0) {
			queueCooldownText(this.moba.itemButton(slot), this.cx[c], this.cy[c], r * 0.72f);
		}
		drawCharges(batch, item, this.cx[c] + (r * 0.55f), this.cy[c] - (r * 0.55f), r * 0.32f);
	}

	private void queueCooldownText(final CommandCardIcon button, final float x, final float y, final float capHeight) {
		if (button == null) {
			return;
		}
		final float remaining = button.getCooldownRemainingSeconds();
		if (remaining <= 0f) {
			return;
		}
		queueText(formatCooldown(remaining), x, y, capHeight, 1f, 0.96f, 0.82f, 1f);
	}

	private static String formatCooldown(final float seconds) {
		if (seconds >= 10f) {
			return Integer.toString((int) Math.ceil(seconds));
		}
		final int tenths = Math.max(1, (int) Math.ceil(seconds * 10f));
		if (tenths >= 100) {
			return "10";
		}
		return (tenths / 10) + "." + (tenths % 10);
	}

	/** The item in a slot of the unit's inventory, or null. */
	static CItem heldItem(final CUnit hero, final int slot) {
		final CAbilityInventory inventory = hero == null ? null : hero.getInventoryData();
		if ((inventory == null) || (slot < 0) || (slot >= inventory.getItemCapacity())) {
			return null;
		}
		return inventory.getItemInSlot(slot);
	}

	Texture itemIcon(final CItem item) {
		if (item == null) {
			return null;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI itemUI = this.ui.war3MapViewer
				.getAbilityDataUI().getItemUI(item.getTypeId());
		return (itemUI == null) || (itemUI.getIconUI() == null) ? null : itemUI.getIconUI().getIcon();
	}

	/** The cooldown of the item in a slot, from the inventory button the console keeps for it; 0 without one. */
	private float itemCooldown(final int slot) {
		final CommandCardIcon button = this.moba.itemButton(slot);
		return button == null ? 0 : button.getCooldownFraction();
	}

	private void drawCharges(final SpriteBatch batch, final CItem item, final float x, final float y, final float r) {
		if ((item == null) || (item.getCharges() <= 0)) {
			return;
		}
		batch.setColor(0, 0, 0, 0.8f);
		circle(batch, this.disc, x, y, r);
		queueText(Integer.toString(item.getCharges()), x, y, r * 0.9f, 1, 1, 1, 1);
	}

	/**
	 * While the hero is dead: how long until it revives, read from DotA's revive queue, or "Dead" when the map keeps
	 * no such queue.
	 */
	private void drawRespawn(final SpriteBatch batch, final CUnit hero) {
		if ((hero == null) || !hero.isDead()) {
			return;
		}
		final float seconds = reviveSeconds(hero);
		final String label = seconds < 0 ? "Dead" : "Respawn in " + (int) Math.ceil(seconds);
		final float w = this.unit * 0.42f;
		final float h = this.unit * 0.075f;
		final float x = (this.layoutWidth - w) / 2;
		final int top = Control.TOPBAR.ordinal();
		final float y = Control.TOPBAR.visible ? this.cy[top] - (this.ch[top] / 2) - (this.unit * 0.02f) - h
				: this.layoutHeight - (this.unit * 0.12f) - h;
		batch.setColor(0.25f, 0.04f, 0.04f, 0.8f);
		rect(batch, x, y, w, h);
		queueText(label, x + (w / 2), y + (h / 2), h * 0.42f, 1, 0.85f, 0.8f, 1);
	}

	/** Seconds until the map's script revives the hero; -1 when that is not known. */
	private float reviveSeconds(final CUnit hero) {
		if (this.reviveQueueMissing) {
			return -1;
		}
		try {
			final CSimulation game = this.ui.war3MapViewer.simulation;
			final com.etheller.interpreter.ast.scope.GlobalScope scope = game.getGlobalScope();
			final com.etheller.interpreter.ast.value.JassValue heroes = scope.getGlobal(REVIVE_HEROES);
			final com.etheller.interpreter.ast.value.JassValue times = scope.getGlobal(REVIVE_TIMES);
			final com.etheller.interpreter.ast.value.JassValue clock = scope.getGlobal(REVIVE_CLOCK);
			if (!(heroes instanceof com.etheller.interpreter.ast.value.ArrayJassValue)
					|| !(times instanceof com.etheller.interpreter.ast.value.ArrayJassValue) || (clock == null)) {
				this.reviveQueueMissing = true;
				return -1;
			}
			final Object timer = clock
					.visit(com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor.getInstance());
			if (!(timer instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer)) {
				this.reviveQueueMissing = true;
				return -1;
			}
			final float now = ((com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer) timer)
					.getElapsed(game);
			final com.etheller.interpreter.ast.value.ArrayJassValue heroArray = (com.etheller.interpreter.ast.value.ArrayJassValue) heroes;
			final com.etheller.interpreter.ast.value.ArrayJassValue timeArray = (com.etheller.interpreter.ast.value.ArrayJassValue) times;
			final int count = Math.min(heroArray.storedLength(), timeArray.storedLength());
			for (int i = 0; i < count; i++) {
				final com.etheller.interpreter.ast.value.JassValue unitValue = heroArray.get(i);
				final com.etheller.interpreter.ast.value.JassValue timeValue = timeArray.get(i);
				if ((unitValue == null)
						|| !(timeValue instanceof com.etheller.interpreter.ast.value.RealJassValue)) {
					continue;
				}
				final Object unit;
				try {
					unit = unitValue
							.visit(com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor.getInstance());
				}
				catch (final RuntimeException e) {
					continue;
				}
				final double at = ((com.etheller.interpreter.ast.value.RealJassValue) timeValue).getValue();
				if ((unit == hero) && (at != 0)) {
					return (float) Math.max(0, at - now);
				}
			}
			return -1;
		}
		catch (final RuntimeException e) {
			// Another map or version: its script keeps no such queue.
			this.reviveQueueMissing = true;
			return -1;
		}
	}

	private void drawBars(final SpriteBatch batch, final CUnit hero) {
		if (!Control.BARS.visible || (hero == null)) {
			return;
		}
		final int c = Control.BARS.ordinal();
		final float w = this.cw[c];
		final float h = this.ch[c];
		final float x = this.cx[c] - (w / 2);
		final float gap = h * 0.08f;
		final float barHeight = (h - gap) / 2;
		final float top = (this.cy[c] + (h / 2)) - barHeight;
		final float life = hero.getLife();
		final int maxLife = Math.max(1, hero.getMaximumLife());
		final float mana = hero.getMana();
		final int maxMana = hero.getMaximumMana();

		batch.setColor(0, 0, 0, 0.65f);
		rect(batch, x, top, w, barHeight);
		batch.setColor(0.25f, 0.68f, 0.3f, 0.95f);
		rect(batch, x, top, w * Math.max(0, Math.min(1, life / maxLife)), barHeight);
		if (maxMana > 0) {
			batch.setColor(0, 0, 0, 0.65f);
			rect(batch, x, top - gap - barHeight, w, barHeight);
			batch.setColor(0.23f, 0.44f, 0.85f, 0.95f);
			rect(batch, x, top - gap - barHeight, w * Math.max(0, Math.min(1, mana / maxMana)), barHeight);
		}

		queueText(Math.round(life) + " / " + maxLife, x + (w / 2), top + (barHeight / 2), barHeight * 0.5f, 1, 1, 1,
				1);
		if (maxMana > 0) {
			queueText(Math.round(mana) + " / " + maxMana, x + (w / 2), top - gap - (barHeight / 2), barHeight * 0.5f,
					1, 1, 1, 1);
		}
	}

	private void drawLevel(final SpriteBatch batch, final CUnit hero) {
		if (!Control.LEVEL.visible || (hero == null) || (hero.getHeroData() == null)) {
			return;
		}
		final int c = Control.LEVEL.ordinal();
		final float r = radius(Control.LEVEL);
		batch.setColor(0, 0, 0, 0.6f);
		circle(batch, this.disc, this.cx[c], this.cy[c], r);
		drawXpRing(batch, hero, this.cx[c], this.cy[c], r);
		queueText(Integer.toString(hero.getHeroData().getHeroLevel()), this.cx[c], this.cy[c], r * 0.7f, 1, 1, 1, 1);
	}

	private void drawGold(final SpriteBatch batch) {
		if (!Control.GOLD.visible) {
			return;
		}
		final int c = Control.GOLD.ordinal();
		final float w = this.cw[c];
		final float h = this.ch[c];
		batch.setColor(0, 0, 0, 0.55f);
		rect(batch, this.cx[c] - (w / 2), this.cy[c] - (h / 2), w, h);
		final float coin = h * 0.32f;
		final float coinX = (this.cx[c] - (w / 2)) + (h * 0.55f);
		batch.setColor(0.89f, 0.7f, 0.25f, 1);
		circle(batch, this.disc, coinX, this.cy[c], coin);
		queueText(Integer.toString(this.ui.localPlayer.getGold()), (coinX + (this.cx[c] + (w / 2))) / 2, this.cy[c],
				h * 0.42f, 1, 0.93f, 0.7f, 1);
	}

	private void drawTopBar(final SpriteBatch batch) {
		if (!Control.TOPBAR.visible) {
			return;
		}
		final int c = Control.TOPBAR.ordinal();
		final float w = this.cw[c];
		final float h = this.ch[c];
		final float left = this.cx[c] - (w / 2);
		batch.setColor(0, 0, 0, 0.5f);
		rect(batch, left, this.cy[c] - (h / 2), w, h);
		// Five places a side, the clock between them.
		final float clockWidth = w * 0.16f;
		final float side = (w - clockWidth) / 2;
		final float cell = side / 5;
		final float icon = Math.min(cell * 0.88f, h * 0.86f);
		drawDayNight(batch, this.cx[c], this.cy[c] - (h * 0.5f) - (h * 0.3f), h * 0.27f);
		drawHeroRow(batch, this.allyHeroes, left, cell, icon, this.cy[c], 0.25f, 0.68f, 0.3f);
		drawHeroRow(batch, this.enemyHeroes, left + side + clockWidth, cell, icon, this.cy[c], 0.85f, 0.3f, 0.25f);
		final int seconds = (int) (this.ui.war3MapViewer.simulation.getGameTurnTick()
				* WarsmashConstants.SIMULATION_STEP_TIME);
		final String clock = (seconds / 60) + ":" + ((seconds % 60) < 10 ? "0" : "") + (seconds % 60);
		queueText(clock, this.cx[c], this.cy[c], h * 0.36f, 1, 1, 1, 1);
	}

	/** The sun by day, the moon (a crescent) by night, on a dark disc. */
	private void drawDayNight(final SpriteBatch batch, final float x, final float y, final float r) {
		batch.setColor(0, 0, 0, 0.6f);
		circle(batch, this.disc, x, y, r * 1.25f);
		if (this.ui.war3MapViewer.simulation.isDay()) {
			batch.setColor(1f, 0.82f, 0.25f, 1);
			circle(batch, this.disc, x, y, r * 0.62f);
			batch.setColor(1f, 0.65f, 0.15f, 0.9f);
			circle(batch, this.ring, x, y, r * 0.95f);
		}
		else {
			batch.setColor(0.82f, 0.86f, 1f, 1);
			circle(batch, this.disc, x, y, r * 0.75f);
			// The dark disc that leaves a crescent.
			batch.setColor(0.04f, 0.05f, 0.09f, 1);
			circle(batch, this.disc, x + (r * 0.32f), y + (r * 0.22f), r * 0.62f);
		}
		batch.setColor(0.85f, 0.72f, 0.45f, 0.7f);
		circle(batch, this.ring, x, y, r * 1.25f);
	}

	private void drawHeroRow(final SpriteBatch batch, final List<CUnit> heroes, final float left, final float cell,
			final float icon, final float middleY, final float r, final float g, final float b) {
		final int count = Math.min(heroes.size(), 5);
		batch.setColor(r, g, b, 1);
		for (int i = 0; i < count; i++) {
			final float x = left + (i * cell) + ((cell - icon) / 2);
			final float y = middleY - (icon / 2);
			rect(batch, x - 1, y - 2, icon + 2, 2);
		}
		for (int i = 0; i < count; i++) {
			final CUnit hero = heroes.get(i);
			final float x = left + (i * cell) + ((cell - icon) / 2);
			final float y = middleY - (icon / 2);
			final UnitIconUI ui = this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(hero.getTypeId());
			final Texture texture = ui == null ? null : ui.getIcon();
			if (texture != null) {
				final float shade = hero.isDead() ? 0.3f : 1f;
				batch.setColor(shade, shade, shade, 1);
				batch.draw(texture, x, y, icon, icon);
			}
		}
	}

	private void drawMinimapFrame(final SpriteBatch batch) {
		if (!Control.MINIMAP.visible) {
			return;
		}
		final int c = Control.MINIMAP.ordinal();
		final float w = this.cw[c];
		final float h = this.ch[c];
		final float x = this.cx[c] - (w / 2);
		final float y = this.cy[c] - (h / 2);
		final float t = Math.max(1, this.unit * 0.003f);
		batch.setColor(0.85f, 0.75f, 0.5f, 0.6f);
		rect(batch, x - t, y - t, w + (2 * t), t);
		rect(batch, x - t, y + h, w + (2 * t), t);
		rect(batch, x - t, y, t, h);
		rect(batch, x + w, y, t, h);
	}

	private void drawButtonsBack(final SpriteBatch batch) {
		for (final Control control : ROUND_BUTTONS) {
			if (!controlShown(control)) {
				continue;
			}
			final int c = control.ordinal();
			final float r = fr(c, control);
			final boolean pressed = (this.buttonKind == Kind.BUTTON) && (this.buttonIndex == c);
			batch.setColor(0.06f, 0.08f, 0.1f, pressed ? 0.85f : 0.65f);
			circle(batch, this.disc, this.cx[c], this.cy[c], r);
			if (control == Control.COURIER) {
				final CUnit courier = findCourier();
				final UnitIconUI icon = courier == null ? null
						: this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(courier.getTypeId());
				if ((icon != null) && (icon.getIcon() != null)) {
					queueRoundIcon(icon.getIcon(), this.cx[c], this.cy[c], r * 0.88f, 0, 1, 1, 1, 1);
				}
			}
		}
	}

	private void drawButtonsFront(final SpriteBatch batch) {
		for (final Control control : ROUND_BUTTONS) {
			if (!controlShown(control)) {
				continue;
			}
			final int c = control.ordinal();
			final float r = fr(c, control);
			batch.setColor(0.85f, 0.75f, 0.5f, 0.85f);
			circle(batch, this.ring, this.cx[c], this.cy[c], r);
			switch (control) {
			case SHOP:
				queueText("$", this.cx[c], this.cy[c], r * 0.75f, 0.95f, 0.8f, 0.3f, 1);
				break;
			case SETTINGS: {
				batch.setColor(0.9f, 0.9f, 0.9f, 1);
				final float bar = r * 0.9f;
				final float thick = r * 0.14f;
				for (int line = -1; line <= 1; line++) {
					rect(batch, this.cx[c] - (bar / 2), (this.cy[c] + (line * r * 0.32f)) - (thick / 2), bar, thick);
				}
				break;
			}
			case COURIER: {
				final CUnit courier = findCourier();
				if (courierMode()) {
					batch.setColor(1f, 0.85f, 0.4f, 1);
					circle(batch, this.ring, this.cx[c], this.cy[c], r * 1.12f);
				}
				final UnitIconUI icon = courier == null ? null
						: this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(courier.getTypeId());
				if ((icon == null) || (icon.getIcon() == null)) {
					queueText("C", this.cx[c], this.cy[c], r * 0.7f, 0.9f, 0.9f, 0.9f, 1);
				}
				if (this.couriers.size() > 1) {
					final float badge = r * 0.42f;
					batch.setColor(0.15f, 0.15f, 0.2f, 0.95f);
					circle(batch, this.disc, this.cx[c] + (r * 0.72f), this.cy[c] - (r * 0.72f), badge);
					queueText(Integer.toString(this.couriers.size()), this.cx[c] + (r * 0.72f),
							this.cy[c] - (r * 0.72f), badge * 0.9f, 1, 1, 1, 1);
				}
				break;
			}
			case PING:
				queueText("!", this.cx[c], this.cy[c], r * 0.8f, this.ui.minimapSignalTargeting ? 1f : 0.9f,
						this.ui.minimapSignalTargeting ? 0.8f : 0.9f, this.ui.minimapSignalTargeting ? 0.2f : 0.9f, 1);
				break;
			case CHAT:
				queueText("...", this.cx[c], this.cy[c], r * 0.5f, 0.9f, 0.9f, 0.9f, 1);
				break;
			case LAYOUT: {
				// Four tiles: the HUD being arranged.
				batch.setColor(0.92f, 0.92f, 0.96f, 1);
				final float cell = r * 0.34f;
				final float step = cell + (r * 0.15f);
				for (int ix = -1; ix <= 1; ix += 2) {
					for (int iy = -1; iy <= 1; iy += 2) {
						rect(batch, this.cx[c] + ((ix * step) / 2) - (cell / 2),
								this.cy[c] + ((iy * step) / 2) - (cell / 2), cell, cell);
					}
				}
				break;
			}
			default:
				break;
			}
		}
	}

	/** The layout editor's outline of every control, with Done and Reset above the top bar. */
	private void drawLayoutEditor(final SpriteBatch batch) {
		if (!this.editingLayout) {
			return;
		}
		final float line = Math.max(2f, this.unit * 0.004f);
		for (final Control control : CONTROLS) {
			final int i = control.ordinal();
			final boolean dragged = control == this.editControl;
			final float x = this.cx[i];
			final float y = this.cy[i];
			final float w = this.cw[i];
			final float h = this.ch[i];
			if (control.w == control.h) {
				batch.setColor(0.25f, 0.7f, 1f, 0.16f);
				circle(batch, this.disc, x, y, w / 2);
				batch.setColor(dragged ? 1f : 0.55f, dragged ? 0.85f : 0.85f, dragged ? 0.25f : 1f,
						dragged ? 1f : 0.75f);
				circle(batch, this.ring, x, y, (w / 2) * 1.04f);
			}
			else {
				batch.setColor(0.25f, 0.7f, 1f, 0.12f);
				rect(batch, x - (w / 2), y - (h / 2), w, h);
				batch.setColor(dragged ? 1f : 0.55f, dragged ? 0.85f : 0.85f, dragged ? 0.25f : 1f,
						dragged ? 1f : 0.75f);
				outlineRect(batch, x - (w / 2), y - (h / 2), w, h, line);
			}
			queueText(control.name(), x, y, Math.min(this.unit * 0.018f, w * 0.2f), dragged ? 1f : 0.92f,
					dragged ? 0.9f : 0.95f, dragged ? 0.45f : 1f, 1);
		}
		final float r = editButtonRadius();
		final float y = editButtonY();
		drawEditorButton(batch, editButtonX(false), y, r, 0.55f, 0.16f, 0.12f, "Reset");
		drawEditorButton(batch, editButtonX(true), y, r, 0.12f, 0.48f, 0.22f, "Done");
		queueText("Drag any control to move it", this.layoutWidth / 2f, this.layoutHeight - (this.unit * 0.245f),
				this.unit * 0.026f, 1f, 1f, 1f, 0.95f);
		flushQueuedTexts(batch);
	}

	private void drawEditorButton(final SpriteBatch batch, final float x, final float y, final float r, final float red,
			final float green, final float blue, final String label) {
		batch.setColor(red, green, blue, 0.94f);
		circle(batch, this.disc, x, y, r);
		batch.setColor(0.95f, 0.95f, 0.95f, 0.9f);
		circle(batch, this.ring, x, y, r);
		queueText(label, x, y, r * 0.62f, 1f, 1f, 1f, 1f);
	}

	private void outlineRect(final SpriteBatch batch, final float x, final float y, final float w, final float h,
			final float thickness) {
		rect(batch, x - thickness, y - thickness, w + (2 * thickness), thickness);
		rect(batch, x - thickness, y + h, w + (2 * thickness), thickness);
		rect(batch, x - thickness, y, thickness, h);
		rect(batch, x + w, y, thickness, h);
	}

	/** Where a dragged skill or item will land, drawn on the ground as the skill's own shape, plus a mini joystick. */
	private void drawAim(final SpriteBatch batch) {
		if (!isAimKind(this.buttonKind) || (this.buttonPointer == Integer.MIN_VALUE) || this.carrying) {
			return;
		}
		if (this.buttonKind != Kind.ITEM) {
			drawSkillJoystick(batch);
		}
		final float[] aim = aimOffset();
		if (aim != null) {
			drawCancelMark(batch);
			if (overCancel()) {
				return;
			}
		}
		final CUnit caster = controlled();
		if (caster == null) {
			return;
		}
		if (this.aimAbility == null) {
			// Nothing known of it (an item): a marker where the drag points.
			final float[] heroScreen = aim == null ? null : heroScreen();
			if (heroScreen != null) {
				batch.setColor(0.6f, 0.9f, 1f, 0.9f);
				circle(batch, this.ring, heroScreen[0] + aim[0], heroScreen[1] + aim[1], this.unit * 0.05f);
			}
			return;
		}
		final float thin = Math.max(1.5f, this.unit * 0.004f);
		final float thick = Math.max(2.5f, this.unit * 0.007f);
		final MobileAimShape shape = this.aimShape;
		switch (shape.shape) {
		case AROUND:
			batch.setColor(1f, 0.85f, 0.35f, 0.85f);
			groundRing(batch, caster.getX(), caster.getY(), shape.area, thick);
			break;
		case FRONT: {
			final double facing = Math.toRadians(caster.getFacing());
			final float x = caster.getX() + (float) (Math.cos(facing) * shape.front);
			final float y = caster.getY() + (float) (Math.sin(facing) * shape.front);
			batch.setColor(1f, 0.45f, 0.3f, 0.9f);
			groundRing(batch, x, y, shape.area, thick);
			break;
		}
		case UNIT:
		case POINT:
		case AREA:
		case LINE: {
			final float displayRange = Math.min(shape.range, MAX_DRAG_AIM_RANGE);
			if (displayRange > 0) {
				batch.setColor(0.6f, 0.9f, 1f, 0.45f);
				groundRing(batch, caster.getX(), caster.getY(), displayRange, thin);
			}
			if (!this.aimWorldValid) {
				break;
			}
			final float toX = this.aimWorld[0];
			final float toY = this.aimWorld[1];
			if (shape.shape == MobileAimShape.Shape.LINE) {
				batch.setColor(1f, 0.6f, 0.35f, 0.85f);
				groundBand(batch, caster.getX(), caster.getY(), toX, toY, shape.area, thick);
				break;
			}
			batch.setColor(0.7f, 0.92f, 1f, 0.7f);
			groundDots(batch, caster.getX(), caster.getY(), toX, toY);
			if (shape.shape == MobileAimShape.Shape.UNIT) {
				if (this.aimTarget == null) {
					// (A target found gets the lock-on mark.)
					batch.setColor(0.7f, 0.7f, 0.7f, 0.7f);
					groundRing(batch, toX, toY, 45, thin);
				}
			}
			else if (shape.shape == MobileAimShape.Shape.AREA) {
				batch.setColor(1f, 0.75f, 0.35f, 0.9f);
				groundRing(batch, toX, toY, shape.area, thick);
			}
			else {
				batch.setColor(0.6f, 0.9f, 1f, 0.9f);
				groundRing(batch, toX, toY, 45, thick);
			}
			break;
		}
		default:
			break;
		}
	}

	/** While the attack button is held: how far the hero (or courier) hits. */
	private void drawAttackRange(final SpriteBatch batch) {
		if ((this.buttonKind != Kind.ATTACK) || (this.buttonPointer == Integer.MIN_VALUE)) {
			return;
		}
		final CUnit unit = controlled();
		if (unit == null) {
			return;
		}
		int range = 0;
		for (final com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack attack : unit
				.getCurrentAttacks()) {
			range = Math.max(range, attack.getRange());
		}
		if (range <= 0) {
			return;
		}
		batch.setColor(1f, 0.4f, 0.32f, 0.75f);
		groundRing(batch, unit.getX(), unit.getY(), range, Math.max(2.5f, this.unit * 0.006f));
	}

	/** The hero's progress to its next level, a ring filling clockwise from the top around the level circle. */
	private void drawXpRing(final SpriteBatch batch, final CUnit hero, final float x, final float y, final float r) {
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero heroData = hero
				.getHeroData();
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants constants = this.ui.war3MapViewer.simulation
				.getGameplayConstants();
		final int level = heroData.getHeroLevel();
		final int needed = constants.getNeedHeroXP(level);
		final float progress = needed <= 0 ? 1f
				: Math.max(0, Math.min(1,
						(heroData.getXp() - constants.getNeedHeroXPSum(level - 1)) / (float) needed));
		final float thickness = r * 0.16f;
		final float ringRadius = r - (thickness / 2);
		batch.setColor(0.18f, 0.12f, 0.28f, 0.95f);
		arc(batch, x, y, ringRadius, thickness, 90, -360, 48);
		if (progress > 0) {
			batch.setColor(0.72f, 0.55f, 1f, 1);
			arc(batch, x, y, ringRadius, thickness, 90, -360 * progress, Math.max(2, (int) (48 * progress)));
		}
	}

	/** A skill's levels: one mark each in an arc over its top left, the learned ones lit. */
	private void drawLevelPips(final SpriteBatch batch, final float x, final float y, final float r, final int level,
			final int levels) {
		final int count = Math.min(levels, 10);
		if (count <= 0) {
			return;
		}
		final float from = 170;
		final float to = 75;
		final float step = (from - to) / count;
		final float gap = step * 0.28f;
		final float radius = r * 1.13f;
		final float thickness = Math.max(2, r * 0.11f);
		for (int i = 0; i < count; i++) {
			final float start = from - (i * step) - (gap / 2);
			if (i < level) {
				batch.setColor(1f, 0.82f, 0.3f, 1);
			}
			else {
				batch.setColor(0.16f, 0.16f, 0.2f, 0.9f);
			}
			arc(batch, x, y, radius, thickness, start, -(step - gap), 4);
		}
	}

	// ---------------------------------------------------------------------------------------------- strokes

	/** An arc of a circle on the screen, from an angle (degrees, counterclockwise from the right) through a sweep. */
	private void arc(final SpriteBatch batch, final float x, final float y, final float radius, final float thickness,
			final float startDegrees, final float sweepDegrees, final int segments) {
		float lastX = x + (radius * cosDeg(startDegrees));
		float lastY = y + (radius * sinDeg(startDegrees));
		for (int i = 1; i <= segments; i++) {
			final float angle = startDegrees + ((sweepDegrees * i) / segments);
			final float nextX = x + (radius * cosDeg(angle));
			final float nextY = y + (radius * sinDeg(angle));
			segment(batch, lastX, lastY, nextX, nextY, thickness);
			lastX = nextX;
			lastY = nextY;
		}
	}

	private static float cosDeg(final float degrees) {
		return (float) Math.cos(Math.toRadians(degrees));
	}

	private static float sinDeg(final float degrees) {
		return (float) Math.sin(Math.toRadians(degrees));
	}

	/** A straight stroke on the screen. */
	private void segment(final SpriteBatch batch, final float x1, final float y1, final float x2, final float y2,
			final float thickness) {
		final float dx = x2 - x1;
		final float dy = y2 - y1;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if ((length < 0.01f) || (this.whiteRegion == null)) {
			return;
		}
		// A little longer, so the strokes of a curve meet without gaps.
		final float overlap = thickness * 0.5f;
		final float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
		batch.draw(this.whiteRegion, x1 - ((dx / length) * overlap * 0.5f), y1 - (thickness / 2), 0, thickness / 2,
				length + overlap, thickness, 1, 1, angle);
	}

	private final float[] groundScreen = new float[2];
	private final float[] groundScreenLast = new float[2];

	/** A point on the ground (at the terrain's height there) on the screen, in pixels with y up. */
	private void toScreen(final float x, final float y, final float[] out) {
		this.worldHeap[0] = x;
		this.worldHeap[1] = y;
		this.worldHeap[2] = this.ui.war3MapViewer.terrain.getGroundHeight(x, y);
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		out[0] = this.screenHeap[0];
		out[1] = this.layoutHeight - this.screenHeap[1];
	}

	/** A circle on the ground, as the camera sees it (an ellipse that follows the slopes). */
	private void groundRing(final SpriteBatch batch, final float x, final float y, final float radius,
			final float thickness) {
		if (radius <= 0) {
			return;
		}
		final int segments = Math.max(24, Math.min(72, (int) (radius / 20)));
		toScreen(x + radius, y, this.groundScreenLast);
		for (int i = 1; i <= segments; i++) {
			final double angle = (Math.PI * 2 * i) / segments;
			toScreen(x + (float) (Math.cos(angle) * radius), y + (float) (Math.sin(angle) * radius),
					this.groundScreen);
			segment(batch, this.groundScreenLast[0], this.groundScreenLast[1], this.groundScreen[0],
					this.groundScreen[1], thickness);
			this.groundScreenLast[0] = this.groundScreen[0];
			this.groundScreenLast[1] = this.groundScreen[1];
		}
	}

	/** Dots along the ground from one point to another. */
	private void groundDots(final SpriteBatch batch, final float fromX, final float fromY, final float toX,
			final float toY) {
		final float dx = toX - fromX;
		final float dy = toY - fromY;
		final int dots = Math.max(1, (int) (Math.sqrt((dx * dx) + (dy * dy)) / 60));
		for (int dot = 1; dot < dots; dot++) {
			final float t = dot / (float) dots;
			toScreen(fromX + (dx * t), fromY + (dy * t), this.groundScreen);
			circle(batch, this.disc, this.groundScreen[0], this.groundScreen[1], this.unit * 0.006f);
		}
	}

	/** A band on the ground from the caster along a line, as wide as a wave skill's area. */
	private void groundBand(final SpriteBatch batch, final float fromX, final float fromY, final float toX,
			final float toY, final float width, final float thickness) {
		final float dx = toX - fromX;
		final float dy = toY - fromY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length < 1) {
			return;
		}
		final float sideX = (-dy / length) * (width / 2);
		final float sideY = (dx / length) * (width / 2);
		final float[][] corners = { { fromX + sideX, fromY + sideY }, { toX + sideX, toY + sideY },
				{ toX - sideX, toY - sideY }, { fromX - sideX, fromY - sideY } };
		for (int i = 0; i < 4; i++) {
			final float[] a = corners[i];
			final float[] b = corners[(i + 1) % 4];
			// Each edge in a few pieces, so it follows the ground.
			for (int piece = 0; piece < 6; piece++) {
				final float t0 = piece / 6f;
				final float t1 = (piece + 1) / 6f;
				toScreen(a[0] + ((b[0] - a[0]) * t0), a[1] + ((b[1] - a[1]) * t0), this.groundScreenLast);
				toScreen(a[0] + ((b[0] - a[0]) * t1), a[1] + ((b[1] - a[1]) * t1), this.groundScreen);
				segment(batch, this.groundScreenLast[0], this.groundScreenLast[1], this.groundScreen[0],
						this.groundScreen[1], thickness);
			}
		}
		groundDots(batch, fromX, fromY, toX, toY);
	}

	// ---------------------------------------------------------------------------------------------- aiming

	/** Mini joystick halo around a held skill/item button while aiming. */
	private void drawSkillJoystick(final SpriteBatch batch) {
		final float r = radius(Control.SKILL1) * 1.45f;
		final float cx = this.buttonDownX;
		final float cy = this.buttonDownY;
		float dx = this.buttonX - cx;
		float dy = this.buttonY - cy;
		final float len = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (len > r) {
			dx *= r / len;
			dy *= r / len;
		}
		final boolean cancel = overCancel();
		batch.setColor(0f, 0f, 0f, 0.32f);
		circle(batch, this.disc, cx, cy, r);
		batch.setColor(cancel ? 0.95f : 0.6f, cancel ? 0.3f : 0.9f, cancel ? 0.25f : 1f, 0.78f);
		circle(batch, this.ring, cx, cy, r);
		batch.setColor(cancel ? 1f : 0.85f, cancel ? 0.45f : 0.96f, cancel ? 0.4f : 1f, 0.92f);
		circle(batch, this.disc, cx + dx, cy + dy, radius(Control.SKILL1) * 0.42f);
	}

	/** Reads the held skill's (or item's) shape on the ground from its ability. */
	private void describeAim(final Kind kind, final int index) {
		this.aimAbility = null;
		this.aimOrderId = 0;
		this.aimTarget = null;
		this.aimWorldValid = false;
		final CUnit caster = controlled();
		CommandCardIcon button = null;
		switch (kind) {
		case SKILL:
			button = this.moba.skillButton(this.moba.localHero(), index);
			break;
		case EXTRA:
			button = this.extraButtons[index];
			break;
		case UNIT_SKILL:
			button = this.unitButtons[index];
			break;
		case ITEM:
			button = this.moba.itemButton(index);
			break;
		default:
			break;
		}
		if ((button != null) && (caster != null)) {
			this.aimOrderId = button.getOrderId();
			for (final CAbility ability : caster.getAbilities()) {
				if (ability.getHandleId() == button.getAbilityHandleId()) {
					this.aimAbility = ability;
					break;
				}
			}
		}
		try {
			this.aimShape.describe(this.ui.war3MapViewer.simulation, caster, this.ui.localPlayer.getId(),
					this.aimAbility, this.aimOrderId);
		}
		catch (final RuntimeException e) {
			// An ability that cannot answer: aimed as before, by the drag alone.
			this.aimAbility = null;
		}
	}

	/** The drag of a held button as a direction on the screen and how far along its reach (0 to 1); false for a tap. */
	private boolean aimDrag(final float[] out) {
		final float originX = this.buttonKind == Kind.ATTACK ? this.touchDownX : this.buttonDownX;
		final float originY = this.buttonKind == Kind.ATTACK ? this.touchDownY : this.buttonDownY;
		final float dx = this.buttonX - originX;
		final float dy = this.buttonY - originY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		final float buttonRadius = radius(Control.SKILL1);
		final float deadZone = this.buttonKind == Kind.ATTACK ? buttonRadius * 0.72f : buttonRadius * 0.8f;
		if (length < deadZone) {
			return false;
		}
		if (this.buttonKind != Kind.ATTACK) {
			final float sdx = this.buttonX - this.touchDownX;
			final float sdy = this.buttonY - this.touchDownY;
			final float slideMin = buttonRadius * 0.35f;
			if (((sdx * sdx) + (sdy * sdy)) < (slideMin * slideMin)) {
				return false;
			}
		}
		final float maxDrag = buttonRadius * 3.5f;
		out[0] = dx / length;
		out[1] = dy / length;
		out[2] = Math.min(1, (length - deadZone) / (maxDrag - deadZone));
		return true;
	}

	private final float[] dragHeap = new float[3];

	/**
	 * Where the held skill lands in the world now: along the drag's direction on the ground, as far along the
	 * skill's range as the drag along its own; a target skill picks what it can be cast on nearest that point.
	 */
	private void updateAimWorld() {
		this.aimWorldValid = false;
		this.aimTarget = null;
		final CUnit caster = controlled();
		if ((caster == null) || (this.aimAbility == null) || !aimDrag(this.dragHeap)) {
			return;
		}
		if (!screenDirectionOnGround(this.dragHeap[0], this.dragHeap[1], this.aimDir)) {
			return;
		}
		final float rawReach = this.aimShape.range > 0 ? this.aimShape.range : 600;
		final float reach = Math.min(rawReach, MAX_DRAG_AIM_RANGE);
		float distance = this.aimShape.shape == MobileAimShape.Shape.LINE ? reach : this.dragHeap[2] * reach;
		if (this.aimAbility instanceof CAbilityBlink) {
			final float minBlink = ((CAbilityBlink) this.aimAbility).getMinimumRange();
			if ((minBlink > 0f) && (reach > (minBlink + 16f))) {
				distance = Math.max(distance, minBlink + 16f);
			}
		}
		this.aimWorld[0] = caster.getX() + (this.aimDir[0] * distance);
		this.aimWorld[1] = caster.getY() + (this.aimDir[1] * distance);
		this.aimWorldValid = true;
		if (this.aimShape.shape == MobileAimShape.Shape.UNIT) {
			final CSimulation game = this.ui.war3MapViewer.simulation;
			final int playerIndex = this.ui.localPlayer.getId();
			final float reachSquared = (reach + 100) * (reach + 100);
			float best = Float.MAX_VALUE;
			for (final CUnit unit : game.getUnits()) {
				if (unit.isDead() || unit.isHidden() || !unit.isVisible(game, playerIndex)) {
					continue;
				}
				final float fromCasterX = unit.getX() - caster.getX();
				final float fromCasterY = unit.getY() - caster.getY();
				if (((fromCasterX * fromCasterX) + (fromCasterY * fromCasterY)) > reachSquared) {
					continue;
				}
				final float fromAimX = unit.getX() - this.aimWorld[0];
				final float fromAimY = unit.getY() - this.aimWorld[1];
				final float fromAim = (fromAimX * fromAimX) + (fromAimY * fromAimY);
				if ((fromAim < best) && MobileAimShape.canTarget(game, caster, playerIndex, this.aimAbility,
						this.aimOrderId, unit)) {
					best = fromAim;
					this.aimTarget = unit;
				}
			}
		}
	}

	/** A direction on the screen as one on the ground, from the middle of the screen; false when it has none. */
	private boolean screenDirectionOnGround(final float screenDirX, final float screenDirY, final float[] out) {
		final float ahead = WALK_REACH * this.unit;
		final float middleX = this.layoutWidth / 2f;
		final float middleY = this.layoutHeight / 2f;
		final float planeZ = this.ui.getCameraManager().target.z;
		if (!screenPointOnPlane(middleX, middleY, planeZ, this.planeFrom)
				|| !screenPointOnPlane(middleX + (screenDirX * ahead), middleY + (screenDirY * ahead), planeZ,
						this.planeTo)) {
			return false;
		}
		final float dx = this.planeTo[0] - this.planeFrom[0];
		final float dy = this.planeTo[1] - this.planeFrom[1];
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length < 1e-3f) {
			return false;
		}
		out[0] = dx / length;
		out[1] = dy / length;
		return true;
	}

	/** Gives the waiting skill a point (or the unit standing there) in the world, as a tap there would. */
	private void castAtWorld(final float x, final float y) {
		if (this.moba.castAtWorldPoint(x, y)) {
			return;
		}
		this.worldHeap[0] = x;
		this.worldHeap[1] = y;
		this.worldHeap[2] = this.ui.war3MapViewer.terrain.getGroundHeight(x, y);
		this.ui.worldToScreen(this.worldHeap, this.screenHeap);
		this.moba.castAt(Math.round(this.screenHeap[0]), Math.round(this.screenHeap[1]));
	}

	/** A learned passive skill: nothing to press, so its icon is greyed out under a flat, dim ring. */
	private void drawPassiveBack(final SpriteBatch batch, final Texture icon, final float x, final float y,
			final float r) {
		batch.setColor(0, 0, 0, 0.62f);
		circle(batch, this.disc, x, y, r);
		if (icon != null) {
			queueRoundIcon(icon, x, y, r * 0.93f, 0, 0.36f, 0.36f, 0.4f, 1);
		}
	}

	private void drawPassiveFront(final SpriteBatch batch, final float x, final float y, final float r) {
		batch.setColor(0.3f, 0.3f, 0.34f, 0.85f);
		circle(batch, this.ring, x, y, r);
	}

	/** @param unlearnedIcon for a skill not learned yet, its icon, drawn dark */
	private void drawButtonBack(final SpriteBatch batch, final CommandCardIcon button, final Texture unlearnedIcon,
			final float x, final float y, final float r, final boolean pressed) {
		batch.setColor(0, 0, 0, 0.55f);
		circle(batch, this.disc, x, y, r);
		final float iconRadius = r * 0.93f;
		if ((button != null) && (button.getIconTexture() != null)) {
			final float shade = pressed ? 0.7f : 1f;
			if (button.isManaShort()) {
				queueRoundIcon(button.getIconTexture(), x, y, iconRadius, button.getCooldownFraction(),
						0.35f * shade, 0.5f * shade, 1f * shade, 1);
			}
			else {
				queueRoundIcon(button.getIconTexture(), x, y, iconRadius, button.getCooldownFraction(), shade, shade,
						shade, 1);
			}
		}
		else if (unlearnedIcon != null) {
			queueRoundIcon(unlearnedIcon, x, y, iconRadius, 0, 0.35f, 0.35f, 0.35f, 1);
		}
	}

	private void drawButtonFront(final SpriteBatch batch, final CommandCardIcon button, final float x, final float y,
			final float r) {
		final boolean notLearned = button == null;
		batch.setColor(notLearned ? 0.5f : 1f, notLearned ? 0.5f : 0.85f, notLearned ? 0.5f : 0.55f, 0.9f);
		circle(batch, this.ring, x, y, r);
	}

	/** An item icon with its cooldown (a dark part shrinking from the top) and a blue tint when the mana is short. */
	private void drawIcon(final SpriteBatch batch, final CommandCardIcon icon, final float x, final float y,
			final float side, final boolean pressed) {
		final float shade = pressed ? 0.7f : 1f;
		if (icon.isManaShort()) {
			batch.setColor(0.35f * shade, 0.5f * shade, 1f * shade, 1);
		}
		else {
			batch.setColor(shade, shade, shade, 1);
		}
		batch.draw(icon.getIconTexture(), x, y, side, side);
		final float cooldown = icon.getCooldownFraction();
		if (cooldown > 0) {
			batch.setColor(0, 0, 0, 0.6f);
			rect(batch, x, y, side, side * cooldown);
		}
	}

	private static final String ROUND_VERTEX = "attribute vec4 " + ShaderProgram.POSITION_ATTRIBUTE + ";\n"
			+ "attribute vec4 " + ShaderProgram.COLOR_ATTRIBUTE + ";\n" //
			+ "attribute vec2 " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
			+ "uniform mat4 u_projTrans;\n" //
			+ "varying vec4 v_color;\n" //
			+ "varying vec2 v_uv;\n" //
			+ "void main() {\n" //
			+ "  v_color = " + ShaderProgram.COLOR_ATTRIBUTE + ";\n" //
			+ "  v_color.a = v_color.a * (255.0/254.0);\n" //
			+ "  v_uv = " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
			+ "  gl_Position = u_projTrans * " + ShaderProgram.POSITION_ATTRIBUTE + ";\n" //
			+ "}\n";
	/**
	 * An icon cut to a circle (u_circle: the middle in texture coordinates, the radius and the soft edge's width),
	 * darkened over the part of a turn its cooldown still has (u_cooldown, 0 to 1, clockwise from the top).
	 */
	private static final String ROUND_FRAGMENT = "#ifdef GL_ES\n" //
			+ "precision mediump float;\n" //
			+ "#endif\n" //
			+ "varying vec4 v_color;\n" //
			+ "varying vec2 v_uv;\n" //
			+ "uniform sampler2D u_texture;\n" //
			+ "uniform vec4 u_circle;\n" //
			+ "uniform float u_cooldown;\n" //
			+ "void main() {\n" //
			+ "  vec4 c = texture2D(u_texture, v_uv) * v_color;\n" //
			+ "  vec2 d = v_uv - u_circle.xy;\n" //
			+ "  float inside = clamp((u_circle.z - length(d)) / u_circle.w, 0.0, 1.0);\n" //
			+ "  if (u_cooldown > 0.0) {\n" //
			// Texture coordinates grow downwards on the screen, so up is -d.y.
			+ "    float turn = atan(d.x, -d.y) / 6.2831853;\n" //
			+ "    if (turn < 0.0) turn += 1.0;\n" //
			+ "    if (turn >= 1.0 - u_cooldown) c.rgb *= 0.3;\n" //
			+ "  }\n" //
			+ "  gl_FragColor = vec4(c.rgb, c.a * inside);\n" //
			+ "}\n";

	private ShaderProgram roundShader() {
		if ((this.roundShader == null) && !this.roundShaderFailed) {
			final ShaderProgram shader = new ShaderProgram(ROUND_VERTEX, ROUND_FRAGMENT);
			if (shader.isCompiled()) {
				this.roundShader = shader;
			}
			else {
				Gdx.app.error("MeleeUIMobile", "round icon shader: " + shader.getLog());
				shader.dispose();
				this.roundShaderFailed = true;
			}
		}
		return this.roundShader;
	}

	private void queueRoundIcon(final Texture texture, final float x, final float y, final float radius,
			final float cooldown, final float r, final float g, final float b, final float a) {
		if ((texture == null) || (this.queuedIconCount >= MAX_QUEUED_ICONS)) {
			return;
		}
		final int i = this.queuedIconCount++;
		this.iconQueueTex[i] = texture;
		this.iconQueueX[i] = x;
		this.iconQueueY[i] = y;
		this.iconQueueR[i] = radius;
		this.iconQueueCooldown[i] = cooldown;
		final int ci = i * 4;
		this.iconQueueColor[ci] = r;
		this.iconQueueColor[ci + 1] = g;
		this.iconQueueColor[ci + 2] = b;
		this.iconQueueColor[ci + 3] = a;
	}

	private void flushRoundIcons(final SpriteBatch batch) {
		if (this.queuedIconCount == 0) {
			return;
		}
		final ShaderProgram shader = roundShader();
		final float crop = ICON_CROP;
		if (shader == null) {
			for (int i = 0; i < this.queuedIconCount; i++) {
				final int ci = i * 4;
				batch.setColor(this.iconQueueColor[ci], this.iconQueueColor[ci + 1], this.iconQueueColor[ci + 2],
						this.iconQueueColor[ci + 3]);
				final float square = this.iconQueueR[i] * 1.42f;
				batch.draw(this.iconQueueTex[i], this.iconQueueX[i] - (square / 2),
						this.iconQueueY[i] - (square / 2), square, square);
			}
			this.queuedIconCount = 0;
			return;
		}
		final ShaderProgram previous = batch.getShader();
		batch.setShader(shader);
		final float uvRadius = 0.5f - crop;
		float lastFeather = -1f;
		float lastCooldown = -1f;
		for (int i = 0; i < this.queuedIconCount; i++) {
			final float radius = this.iconQueueR[i];
			final float feather = Math.max(0.004f, (uvRadius * 1.5f) / radius);
			final float cooldown = this.iconQueueCooldown[i];
			if ((feather != lastFeather) || (cooldown != lastCooldown)) {
				batch.flush();
				if (feather != lastFeather) {
					shader.setUniformf("u_circle", 0.5f, 0.5f, uvRadius, feather);
					lastFeather = feather;
				}
				if (cooldown != lastCooldown) {
					shader.setUniformf("u_cooldown", cooldown);
					lastCooldown = cooldown;
				}
			}
			final int ci = i * 4;
			batch.setColor(this.iconQueueColor[ci], this.iconQueueColor[ci + 1], this.iconQueueColor[ci + 2],
					this.iconQueueColor[ci + 3]);
			// Texture rows run down the screen: the top of the icon is at v = crop.
			batch.draw(this.iconQueueTex[i], this.iconQueueX[i] - radius, this.iconQueueY[i] - radius, radius * 2,
					radius * 2, crop, 1 - crop, 1 - crop, crop);
		}
		batch.setShader(previous);
		this.queuedIconCount = 0;
	}

	private void queueText(final String text, final float x, final float y, final float capHeight, final float r,
			final float g, final float b, final float a) {
		if ((this.font == null) || (text == null) || (this.queuedTextCount >= MAX_QUEUED_TEXTS)) {
			return;
		}
		final int i = this.queuedTextCount++;
		this.textQueueStr[i] = text;
		this.textQueueX[i] = x;
		this.textQueueY[i] = y;
		this.textQueueSize[i] = capHeight;
		final int ci = i * 4;
		this.textQueueColor[ci] = r;
		this.textQueueColor[ci + 1] = g;
		this.textQueueColor[ci + 2] = b;
		this.textQueueColor[ci + 3] = a;
	}

	private void flushQueuedTexts(final SpriteBatch batch) {
		for (int i = 0; i < this.queuedTextCount; i++) {
			final int ci = i * 4;
			text(batch, this.textQueueStr[i], this.textQueueX[i], this.textQueueY[i], this.textQueueSize[i],
					this.textQueueColor[ci], this.textQueueColor[ci + 1], this.textQueueColor[ci + 2],
					this.textQueueColor[ci + 3]);
			this.textQueueStr[i] = null;
		}
		this.queuedTextCount = 0;
	}

	/** A plain sword, point up, for the attack button. */
	private void drawSword(final SpriteBatch batch, final float x, final float y, final float size) {
		batch.setColor(0.95f, 0.92f, 0.85f, 1);
		final float blade = size * 0.16f;
		rect(batch, x - (blade / 2), y - (size * 0.25f), blade, size * 1.05f);
		batch.setColor(0.85f, 0.65f, 0.25f, 1);
		rect(batch, x - (size * 0.4f), y - (size * 0.32f), size * 0.8f, blade);
		rect(batch, x - (blade / 2), y - (size * 0.75f), blade, size * 0.43f);
	}

	void dispose() {
		if (this.controlsTexture != null) {
			this.controlsTexture.dispose();
			this.controlsTexture = null;
			this.disc = null;
			this.ring = null;
			this.whiteRegion = null;
		}
		if (this.roundShader != null) {
			this.roundShader.dispose();
			this.roundShader = null;
		}
		if (this.font != null) {
			this.font.dispose();
			this.font = null;
		}
	}
}
