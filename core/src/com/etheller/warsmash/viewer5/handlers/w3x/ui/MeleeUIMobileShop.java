package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * The shop of the mobile controls, laid out as mobile MOBAs do, over DotA's shops:
 * <ul>
 * <li>on the left, the shops of the player's base, one entry each, then the shops away from it (the secret and side
 * shops) greyed out;</li>
 * <li>in the middle, the items of the chosen shop with their prices;</li>
 * <li>on the right, the chosen item and what it is built from: its components, found from the item's own
 * description ("Requires ..."), each with its price, the shop that sells it and a mark when the hero already carries
 * it. A tap on a component shows that one; Back goes up again.</li>
 * </ul>
 * Buying goes through the shop's own order, so the game's rules hold: the hero has to be near the shop that sells the
 * item, and the gold and the stock have to be there. DotA combines a recipe by itself once the hero holds every part.
 */
final class MeleeUIMobileShop {
	private static final int COLUMNS = 4;
	private static final int ROWS = 3;
	/** Shops this close together are one group: a base's shops stand together, a secret or side shop alone. */
	private static final float SHOP_GROUP_LINK = 1600f;
	/** A group of at least this many shops is a base. */
	private static final int BASE_SHOPS = 4;
	/** Buildings this close to a group of shops say whose base it is. */
	private static final float BASE_REACH = 3500f;
	private static final int MAX_COMPONENTS = 6;
	/** How far a build path follows parts of parts. */
	private static final int MAX_BUILD_DEPTH = 5;
	/** Most nodes one build tree may have: a long description must not turn into a wall of icons. */
	private static final int MAX_TREE_NODES = 24;
	/** A second tap on the same part of the build path within this many milliseconds opens it. */
	private static final long DOUBLE_TAP_MILLIS = 400;
	/** How long a purchase counts as on its way before the game would have had to show it in the inventory. */
	private static final long PENDING_MILLIS = 2500;

	/** One entry of the left list: a kind of shop, the place it stands nearest the hero, whether it is home. */
	private static final class Category {
		final String name;
		final List<CUnit> shops = new ArrayList<>();
		final List<War3ID> items = new ArrayList<>();
		boolean home;

		Category(final String name) {
			this.name = name;
		}
	}

	/**
	 * Something a shop sells and where: an item, or (as DotA sells all of its items) a stand-in unit named after the
	 * item, which the map's script turns into that item once bought.
	 */
	private final class Source {
		final Category category;
		/** What the shop's order names: the item type, or the stand-in unit's type. */
		final War3ID id;
		final boolean unit;
		/** The item it is or becomes; null when no item has its name. */
		final War3ID itemId;
		final String name;
		final String matchKey;
		final int cost;
		/**
		 * How the ware's picture is read, the first time it is drawn: a shop shows a dozen of its wares at a time, and
		 * reading every ware's picture as the panel opened froze a phone for seconds.
		 */
		private final java.util.function.Supplier<Texture> iconSource;
		private Texture icon;
		private boolean iconLoaded;
		final String description;
		final String fullDescription;

		Source(final Category category, final War3ID id, final boolean unit, final War3ID itemId, final String name,
				final int cost, final java.util.function.Supplier<Texture> icon, final String description,
				final String fullDescription) {
			this.category = category;
			this.id = id;
			this.unit = unit;
			this.itemId = itemId;
			this.name = name;
			this.matchKey = key(name);
			this.cost = cost;
			this.iconSource = icon;
			this.description = description;
			this.fullDescription = fullDescription;
		}

		/** This ware's icon, read once on the frame it first shows; null when the game data has no picture for it. */
		Texture icon() {
			if (!this.iconLoaded) {
				if (iconLoadsLeft <= 0) {
					// Read on a later frame: the slot keeps its dark backing until then.
					return null;
				}
				iconLoadsLeft--;
				this.iconLoaded = true;
				this.icon = this.iconSource == null ? null : this.iconSource.get();
			}
			return this.icon;
		}
	}
	/**
	 * Ware pictures read per frame. A shop panel can list hundreds of wares, and reading them all in the frame it first
	 * opened stopped a phone for 1.35 seconds (measured with warsmash.perf, after the pictures became lazy). They now
	 * fill in over the next second instead.
	 */
	private static final int ICON_LOADS_PER_FRAME = 6;
	private int iconLoadsLeft = ICON_LOADS_PER_FRAME;

	/** One node of an item's build tree: the item, a part of it, or a part of a part. */
	private static final class PathNode {
		final War3ID id;
		final List<PathNode> kids = new ArrayList<>();
		/** How many of it the build needs: a description can ask for the same part twice. */
		int need = 1;
		/** How many of those the hero already carries. */
		int have;
		/** A part that is only a combine of its brothers: drawn as a recipe, whatever it is called. */
		boolean recipe;
		boolean held;
		boolean onPath;
		boolean isNext;
		int depth;
		/** Where the path drawing put it, so that a tap can find it again. */
		float x;
		float y;
		float side;

		PathNode(final War3ID id) {
			this.id = id;
		}
	}

	/** One item's answers for a frame: what to buy and in which order, its build tree, and whether Buy goes through. */
	private static final class Build {
		War3ID item;
		Source source;
		final List<War3ID> order = new ArrayList<>();
		War3ID next;
		Source nextSource;
		CUnit nextShop;
		PathNode tree;
		final List<PathNode> nodes = new ArrayList<>();
		int owned;
		int partCount;
		int gold;
		boolean canBuy;
		/** Whether Buy buys a part the player tapped, rather than the next piece of the build order. */
		boolean hovered;
		String why;
		float treeBottom;
	}

	private final MeleeUIMobile hud;
	private final MeleeUI ui;
	private boolean open;
	private int pointer = Integer.MIN_VALUE;
	private final List<Category> categories = new ArrayList<>();
	private final Map<War3ID, Source> sources = new HashMap<>();
	private final Map<War3ID, List<War3ID>> components = new HashMap<>();
	private int shopCount = -1;
	private int rescanCountdown;
	/** Every shop of the map, as the last scan found them. */
	private final List<CUnit> mapShops = new ArrayList<>();
	/** The shops the unit being driven can buy from now: the panel lists these, and only their wares. */
	private final List<CUnit> nearShops = new ArrayList<>();
	private long shopFrame = Long.MIN_VALUE;
	/** The shops the listed categories were built from, so that walking on does not rebuild them every frame. */
	private final List<CUnit> listedShops = new ArrayList<>();
	private final List<Category> nearCategories = new ArrayList<>();
	/** Every item of the map by its name, to know which units a shop sells stand in for items. */
	private Map<String, War3ID> itemsByName;
	private Category category;
	private War3ID selected;
	private final Deque<War3ID> history = new ArrayDeque<>();
	/** The item followed on the side of the screen while the shop is closed; null when nothing is followed. */
	private War3ID tracked;
	/** The part of the build path last tapped: Buy buys it until another item is picked or the shop closes. */
	private War3ID hover;
	/** The part tapped last and when, so that a second quick tap on it opens it instead. */
	private War3ID tapId;
	private long tapAt;
	private float tapX;
	private float tapY;
	private final Status status = new Status();
	private float listScroll;
	private float gridScroll;
	private float dragStartX;
	private float dragStartY;
	private float dragStartScroll;
	private boolean draggingList;
	private boolean draggingGrid;

	// Layout, in screen pixels with y up.
	private float px;
	private float py;
	private float pw;
	private float ph;
	private float headerH;
	private float bodyTop;
	private float listX;
	private float listW;
	private float rowH;
	private float gridX;
	private float cell;
	private float detailX;
	private float detailW;
	private float buyX;
	private float buyY;
	private float buyW;
	private float buyH;
	private float closeX;
	private float closeY;
	private float closeR;
	private float backX;
	private float backY;
	private float backR;
	private float pathCell;
	/** The screen scale of the last layout, so the build tree can be placed before it is drawn. */
	private float scale;
	private float trackX;
	private float trackY;
	private float trackW;
	private float trackH;
	private float trackerX;
	private float trackerY;
	private float trackerW;
	private float trackerH;
	private float trackerCloseX;
	private float trackerCloseY;
	private float trackerCloseR;

	/** Items ordered but not yet in the hero's inventory: the game applies a shop order when the turn ends. */
	private final Map<String, Integer> pending = new HashMap<>();
	private long pendingAt;

	// What the panel and the side tracker share: a frame's worth of answers, so that neither the game's units nor the
	// build tree are worked out again for every question the drawing asks.
	private final Map<String, Integer> frameHeld = new HashMap<>();
	private long heldFrame = Long.MIN_VALUE;
	private final Map<String, Integer> walkHeld = new HashMap<>();
	private final Map<String, Integer> treeHeld = new HashMap<>();
	private final Set<War3ID> visiting = new HashSet<>();
	private final Set<War3ID> visitingTree = new HashSet<>();
	private int treeBudget = 0;
	private final Build build = new Build();
	private long buildFrame = Long.MIN_VALUE;
	private boolean stale = true;
	private final List<CUnit> patronShops = new ArrayList<>();
	private final List<CUnit> patronFound = new ArrayList<>();
	private long patronFrame = Long.MIN_VALUE;

	MeleeUIMobileShop(final MeleeUIMobile hud, final MeleeUI ui) {
		this.hud = hud;
		this.ui = ui;
	}

	boolean isOpen() {
		return this.open;
	}

	void toggle(final CUnit unit) {
		if (this.open) {
			close();
			return;
		}
		this.open = true;
		refresh(unit);
		select(this.category == null ? null : this.category.name);
	}

	void close() {
		this.open = false;
		this.pointer = Integer.MIN_VALUE;
		this.draggingList = false;
		this.draggingGrid = false;
		this.hover = null;
		this.tapId = null;
	}

	// ---------------------------------------------------------------------------------------------- the shops

	private void refresh(final CUnit hero) {
		final long frame = Gdx.graphics.getFrameId();
		if (this.shopFrame == frame) {
			return;
		}
		this.shopFrame = frame;
		findShops(hero);
		findNearby(hero);
	}

	/** Groups the map's shops (again when their number changed): the base's by kind, then those away from it. */
	private void findShops(final CUnit hero) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		if ((this.shopCount >= 0) && (--this.rescanCountdown > 0)) {
			return;
		}
		this.rescanCountdown = 90;
		final List<CUnit> shops = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			if (isShop(unit)) {
				shops.add(unit);
			}
		}
		this.mapShops.clear();
		this.mapShops.addAll(shops);
		if (shops.size() == this.shopCount) {
			return;
		}
		this.shopCount = shops.size();
		// The list of sellers near the unit is built from these again, on the next frame.
		this.listedShops.clear();
		final String keep = this.category == null ? null : this.category.name;
		this.categories.clear();
		this.sources.clear();
		this.components.clear();
		this.category = null;
		this.selected = null;
		this.history.clear();

		// Groups of shops standing together.
		final int count = shops.size();
		final int[] group = new int[count];
		for (int i = 0; i < count; i++) {
			group[i] = i;
		}
		for (int i = 0; i < count; i++) {
			for (int j = i + 1; j < count; j++) {
				if (distance(shops.get(i), shops.get(j)) <= SHOP_GROUP_LINK) {
					join(group, i, j);
				}
			}
		}
		final Map<Integer, List<CUnit>> groups = new HashMap<>();
		for (int i = 0; i < count; i++) {
			groups.computeIfAbsent(find(group, i), key -> new ArrayList<>()).add(shops.get(i));
		}
		// The player's base is the big group with the player's side's buildings around it, else the one nearest
		// the hero; another big group is the enemy's and is left out.
		List<CUnit> home = null;
		int homeScore = Integer.MIN_VALUE;
		final List<List<CUnit>> bases = new ArrayList<>();
		final List<List<CUnit>> away = new ArrayList<>();
		for (final List<CUnit> members : groups.values()) {
			if (members.size() < BASE_SHOPS) {
				away.add(members);
				continue;
			}
			bases.add(members);
			final int score = sideScore(game, members, hero);
			if (score > homeScore) {
				homeScore = score;
				home = members;
			}
		}
		final Map<String, Category> byName = new HashMap<>();
		if (home != null) {
			addShops(home, true, byName);
		}
		for (final List<CUnit> members : away) {
			addShops(members, false, byName);
		}
		for (final Category kind : this.categories) {
			if (hero != null) {
				kind.shops.sort(Comparator.comparingDouble(shop -> distance(shop, hero)));
			}
		}
		for (final Category kind : this.categories) {
			if (kind.name.equals(keep)) {
				this.category = kind;
			}
		}
		findComponents();
		if ((this.tracked != null) && !this.sources.containsKey(this.tracked)) {
			this.tracked = null;
		}
	}

	/**
	 * Finds the shops within reach of the unit being driven (a courier or the hero), which are the only sellers the
	 * panel lists: standing at the side shop shows the side shop's wares, not every shop of the map. The list is
	 * rebuilt only when the set changes, which is when the unit walks into or out of a shop's reach.
	 */
	private void findNearby(final CUnit unit) {
		this.nearShops.clear();
		if (unit != null) {
			for (final CUnit shop : this.mapShops) {
				if (!shop.isDead() && shop.canReach(unit, CAbilityNeutralBuilding.shopReach(shop))) {
					this.nearShops.add(shop);
				}
			}
		}
		if (sameShops(this.nearShops, this.listedShops)) {
			return;
		}
		final String keep = this.category == null ? null : this.category.name;
		this.listedShops.clear();
		this.listedShops.addAll(this.nearShops);
		buildNearCategories();
		select(keep);
	}

	private static boolean sameShops(final List<CUnit> a, final List<CUnit> b) {
		return (a.size() == b.size()) && a.containsAll(b);
	}

	/**
	 * A category for each kind of shop near the unit, with the wares of those shops only: two shops of one kind (a
	 * base's and the same-named one of another place) can sell different things.
	 */
	private void buildNearCategories() {
		this.nearCategories.clear();
		final List<CUnit> sorted = new ArrayList<>(this.nearShops);
		sorted.sort(Comparator.comparing(shop -> shop.getUnitType().getName()));
		for (final CUnit shop : sorted) {
			final String name = MeleeUIMobile.plain(shop.getUnitType().getName());
			Category kind = null;
			for (final Category known : this.nearCategories) {
				if (known.name.equals(name)) {
					kind = known;
					break;
				}
			}
			if (kind == null) {
				kind = new Category(name);
				kind.home = isHome(shop);
				this.nearCategories.add(kind);
			}
			for (final Source ware : waresOf(shop, kind)) {
				if (kind.items.contains(ware.id)) {
					continue;
				}
				kind.items.add(ware.id);
				// A shop of a kind already listed was scanned before: its wares may not be in the map's sources.
				if (!this.sources.containsKey(ware.id)) {
					this.sources.put(ware.id, ware);
				}
			}
		}
	}

	/** Whether a shop stands in the player's base, as the left list tells its shops from the ones away from it. */
	private boolean isHome(final CUnit shop) {
		for (final Category kind : this.categories) {
			if (kind.home && kind.shops.contains(shop)) {
				return true;
			}
		}
		return false;
	}

	/** The categories the panel lists: those with a shop near the unit being driven, else every shop of the map. */
	private List<Category> list() {
		return this.nearCategories.isEmpty() ? this.categories : this.nearCategories;
	}

	/** Points the panel at the category of that name in the list it shows now, else at the first. */
	private void select(final String name) {
		final List<Category> list = list();
		this.category = null;
		if (name != null) {
			for (final Category kind : list) {
				if (kind.name.equals(name)) {
					this.category = kind;
					this.gridScroll = 0;
					return;
				}
			}
		}
		if (!list.isEmpty()) {
			this.category = list().get(0);
		}
		this.gridScroll = 0;
	}

	/** How much a group of shops is the player's: the player's side's buildings near it less the others'. */
	private int sideScore(final CSimulation game, final List<CUnit> members, final CUnit hero) {
		float x = 0;
		float y = 0;
		for (final CUnit shop : members) {
			x += shop.getX();
			y += shop.getY();
		}
		x /= members.size();
		y /= members.size();
		final CPlayer local = this.ui.localPlayer;
		int score = 0;
		for (final CUnit unit : game.getUnits()) {
			if (!unit.isBuilding() || unit.isDead() || game.isNeutralPlayer(unit.getPlayerIndex())) {
				continue;
			}
			final float dx = unit.getX() - x;
			final float dy = unit.getY() - y;
			if (((dx * dx) + (dy * dy)) > (BASE_REACH * BASE_REACH)) {
				continue;
			}
			if ((unit.getPlayerIndex() == local.getId())
					|| local.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
				score += 1000;
			}
			else {
				score -= 1000;
			}
		}
		if (hero != null) {
			// Between bases with no buildings, the nearer one.
			final float dx = hero.getX() - x;
			final float dy = hero.getY() - y;
			score -= (int) (Math.sqrt((dx * dx) + (dy * dy)) / 100);
		}
		return score;
	}

	private void addShops(final List<CUnit> members, final boolean home, final Map<String, Category> byName) {
		members.sort(Comparator.comparing(shop -> shop.getUnitType().getName()));
		for (final CUnit shop : members) {
			final String name = MeleeUIMobile.plain(shop.getUnitType().getName());
			Category kind = byName.get(name);
			if (kind == null) {
				kind = new Category(name);
				kind.home = home;
				byName.put(name, kind);
				this.categories.add(kind);
				final List<Source> wares = waresOf(shop, kind);
				for (final Source ware : wares) {
					kind.items.add(ware.id);
					final Source known = this.sources.get(ware.id);
					// An item the base sells is bought there, not at a shop away from it.
					if ((known == null) || (!known.category.home && home)) {
						this.sources.put(ware.id, ware);
					}
				}
			}
			kind.shops.add(shop);
		}
	}

	/** What a shop sells, in the order of its buttons. */
	private List<Source> waresOf(final CUnit shop, final Category kind) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final List<Source> wares = new ArrayList<>();
		final CAbilitySellItems sellItems = shop.getFirstAbilityOfType(CAbilitySellItems.class);
		if (sellItems != null) {
			for (final War3ID item : sellItems.getItemsSold()) {
				final CItemType type = game.getItemData().getItemType(item);
				final IconUI icon = iconOf(item);
				if (type != null) {
					final java.util.function.Supplier<Texture> iconSource = icon == null ? null : icon::getIcon;
					final String tip = icon == null ? null : icon.getUberTip();
					wares.add(new Source(kind, item, false, item, nameOf(item), type.getGoldCost(), iconSource, tip,
							tip));
				}
			}
			wares.sort(Comparator.comparingInt(ware -> {
				final int slot = sellItems.getScriptStockSlot(ware.id);
				if (slot >= 0) {
					return slot;
				}
				final IconUI icon = iconOf(ware.id);
				return icon == null ? 99 : (icon.getButtonPositionY() * COLUMNS) + icon.getButtonPositionX();
			}));
		}
		final CAbilitySellUnits sellUnits = shop.getFirstAbilityOfType(CAbilitySellUnits.class);
		if ((sellUnits != null) && sellsItemUnits(sellUnits)) {
			final List<Source> unitWares = new ArrayList<>();
			for (final War3ID sold : sellUnits.getUnitsSold()) {
				final CUnitType type = game.getUnitData().getUnitType(sold);
				if ((type == null) || type.isHero()) {
					continue;
				}
				final War3ID item = itemsByName().get(key(type.getName()));
				final UnitIconUI unitUI = this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(sold);
				final IconUI itemIcon = item == null ? null : iconOf(item);
				final java.util.function.Supplier<Texture> texture = () -> {
					Texture read = unitUI == null ? null : unitUI.getIcon();
					if ((read == null) && (itemIcon != null)) {
						read = itemIcon.getIcon();
					}
					return read;
				};
				final String unitTip = unitUI == null ? null : unitUI.getUberTip();
				final String itemTip = itemIcon == null ? null : itemIcon.getUberTip();
				final String description = ((unitTip != null) && !unitTip.isEmpty()) ? unitTip : itemTip;
				final String fullDescription = combineItemDescriptions(unitTip, itemTip);
				unitWares.add(new Source(kind, sold, true, item, MeleeUIMobile.plain(type.getName()).trim(),
						CAbilitySellUnits.getGoldCost(this.ui.localPlayer, type), texture, description,
						fullDescription));
			}
			unitWares.sort(Comparator.comparingInt(ware -> {
				final int slot = sellUnits.getScriptStockSlot(ware.id);
				if (slot >= 0) {
					return slot;
				}
				final UnitIconUI icon = this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(ware.id);
				return icon == null ? 99 : (icon.getButtonPositionY() * COLUMNS) + icon.getButtonPositionX();
			}));
			wares.addAll(unitWares);
		}
		return wares;
	}

	/** Whether a unit sells anything the shop shows: items, or (DotA) units standing in for items. */
	private boolean isShop(final CUnit unit) {
		if (unit.isDead()) {
			return false;
		}
		final CAbilitySellItems sellItems = unit.getFirstAbilityOfType(CAbilitySellItems.class);
		if ((sellItems != null) && !sellItems.getItemsSold().isEmpty()) {
			return true;
		}
		final CAbilitySellUnits sellUnits = unit.getFirstAbilityOfType(CAbilitySellUnits.class);
		return (sellUnits != null) && sellsItemUnits(sellUnits);
	}

	/** Whether some unit it sells is named after an item: a DotA item shop, not a tavern. */
	private boolean sellsItemUnits(final CAbilitySellUnits sellUnits) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		for (final War3ID sold : sellUnits.getUnitsSold()) {
			final CUnitType type = game.getUnitData().getUnitType(sold);
			if ((type != null) && !type.isHero() && itemsByName().containsKey(key(type.getName()))) {
				return true;
			}
		}
		return false;
	}

	private Map<String, War3ID> itemsByName() {
		if (this.itemsByName == null) {
			this.itemsByName = new HashMap<>();
			for (final CItemType type : this.ui.war3MapViewer.simulation.getItemData().getAllItemTypes()) {
				final String name = key(nameOf(type.getTypeId()));
				if (!name.isEmpty()) {
					this.itemsByName.putIfAbsent(name, type.getTypeId());
				}
			}
		}
		return this.itemsByName;
	}

	static String canonicalName(final String name) {
		String plain = MeleeUIMobile.plain(name).trim();
		boolean stripped = true;
		while (stripped && !plain.isEmpty()) {
			stripped = false;
			if ((plain.length() >= 6) && plain.regionMatches(true, plain.length() - 6, "(shop)", 0, 6)) {
				plain = plain.substring(0, plain.length() - 6).trim();
				stripped = true;
				continue;
			}
			final int end = plain.length();
			int digits = end;
			while ((digits > 0) && Character.isDigit(plain.charAt(digits - 1))) {
				digits--;
			}
			if (digits < end) {
				int dash = digits;
				while ((dash > 0) && Character.isWhitespace(plain.charAt(dash - 1))) {
					dash--;
				}
				if ((dash > 0) && (plain.charAt(dash - 1) == '-')) {
					final int beforeDash = dash - 1;
					if ((beforeDash > 0) && Character.isWhitespace(plain.charAt(beforeDash - 1))) {
						plain = plain.substring(0, beforeDash).trim();
						stripped = true;
					}
				}
			}
		}
		return plain;
	}

	static String key(final String name) {
		return canonicalName(name).toLowerCase(Locale.ROOT);
	}

	private static boolean hasCombineTag(final String rawName) {
		final String plain = MeleeUIMobile.plain(rawName).trim();
		return !canonicalName(plain).equalsIgnoreCase(plain);
	}

	/**
	 * What each ware is built from, read from its description: the other wares it names ("Requires Perseverance,
	 * Claymore and Broadsword"), the longest names first so "Ring of Health" is not also read as a shorter name.
	 */
	private void findComponents() {
		final List<Candidate> candidates = new ArrayList<>(this.sources.size());
		for (final Source other : this.sources.values()) {
			candidates.add(new Candidate(other.id, other.matchKey));
		}
		candidates.sort(Comparator.comparingInt((Candidate cand) -> cand.matchKey.length()).reversed());
		for (final Source source : this.sources.values()) {
			if (source.description == null) {
				continue;
			}
			final List<War3ID> parts = matchComponents(source.description, source.id, source.matchKey, candidates);
			if ((parts != null) && !parts.isEmpty()) {
				this.components.put(source.id, parts);
			}
		}
	}

	static final class Candidate {
		final War3ID id;
		final String matchKey;
		final String relaxedKey;

		Candidate(final War3ID id, final String matchKey) {
			this.id = id;
			this.matchKey = matchKey;
			this.relaxedKey = relaxWithOffsets(matchKey.toCharArray()).text;
		}
	}

	private static final class MatchHit {
		final War3ID id;
		final int pos;

		MatchHit(final War3ID id, final int pos) {
			this.id = id;
			this.pos = pos;
		}
	}

	private static final class RelaxedText {
		final String text;
		final int[] starts;
		final int[] ends;

		RelaxedText(final String text, final int[] starts, final int[] ends) {
			this.text = text;
			this.starts = starts;
			this.ends = ends;
		}
	}

	static String extractRequirementsText(final String description) {
		if (description == null) {
			return null;
		}
		final String original = MeleeUIMobile.plain(description).toLowerCase(Locale.ROOT);
		if (!original.contains("require") && !original.contains("recipe") && !original.contains("consist")
				&& !original.contains("combin")) {
			return null;
		}
		final String[] lines = original.split("\\r?\\n");
		int startLine = -1;
		for (int i = 0; i < lines.length; i++) {
			final String line = lines[i];
			if (line.contains("require") || line.contains("recipe") || line.contains("consist")
					|| line.contains("combin")) {
				startLine = i;
				break;
			}
		}
		if (startLine < 0) {
			return original;
		}
		final StringBuilder out = new StringBuilder(original.length());
		boolean skipAlternative = false;
		for (int i = startLine; i < lines.length; i++) {
			final String trimmed = lines[i].trim();
			if (trimmed.isEmpty()) {
				continue;
			}
			if (skipAlternative) {
				skipAlternative = false;
				continue;
			}
			if ("or".equals(trimmed)) {
				skipAlternative = true;
				continue;
			}
			if (trimmed.contains("does not stack") || trimmed.contains("doesn't stack")
					|| trimmed.contains("cannot stack")) {
				continue;
			}
			out.append(trimmed).append('\n');
		}
		return out.toString();
	}

	static List<War3ID> matchComponents(final String description, final War3ID ownerId, final String ownerKey,
			final List<Candidate> candidates) {
		final String req = extractRequirementsText(description);
		if ((req == null) || req.isEmpty()) {
			return null;
		}
		final char[] masked = req.toCharArray();
		final List<MatchHit> hits = new ArrayList<>();
		for (final Candidate cand : candidates) {
			if (cand.id.equals(ownerId) || cand.matchKey.equals(ownerKey) || (cand.matchKey.length() < 4)) {
				continue;
			}
			int from = 0;
			int at = indexOf(masked, cand.matchKey, from);
			while ((at >= 0) && (hits.size() < MAX_COMPONENTS)) {
				// "2x Gauntlets of Strength" asks for two: the text says so instead of naming it twice.
				final int count = Math.max(1,
						Math.min(MAX_COMPONENTS - hits.size(), multiplier(req, at, cand.matchKey.length())));
				for (int i = 0; i < count; i++) {
					hits.add(new MatchHit(cand.id, at));
				}
				Arrays.fill(masked, at, at + cand.matchKey.length(), '~');
				from = at + cand.matchKey.length();
				at = indexOf(masked, cand.matchKey, from);
			}
			if (hits.size() >= MAX_COMPONENTS) {
				break;
			}
		}
		if (hits.size() < MAX_COMPONENTS) {
			RelaxedText relaxed = relaxWithOffsets(masked);
			for (final Candidate cand : candidates) {
				if (cand.id.equals(ownerId) || cand.matchKey.equals(ownerKey) || (cand.relaxedKey.length() < 6)) {
					continue;
				}
				int from = 0;
				while (hits.size() < MAX_COMPONENTS) {
					final int at = relaxed.text.indexOf(cand.relaxedKey, from);
					if (at < 0) {
						break;
					}
					final int after = at + cand.relaxedKey.length();
					final boolean startOk = (at == 0) || !Character.isLetterOrDigit(relaxed.text.charAt(at - 1));
					final boolean endOk = (after >= relaxed.text.length())
							|| !Character.isLetterOrDigit(relaxed.text.charAt(after));
					if (!startOk || !endOk) {
						from = at + 1;
						continue;
					}
					final int origAt = relaxed.starts[at];
					final int origEnd = relaxed.ends[after - 1];
					final int count = Math.max(1,
							Math.min(MAX_COMPONENTS - hits.size(), multiplier(req, origAt, origEnd - origAt)));
					for (int i = 0; i < count; i++) {
						hits.add(new MatchHit(cand.id, origAt));
					}
					Arrays.fill(masked, origAt, origEnd, '~');
					relaxed = relaxWithOffsets(masked);
					from = 0;
				}
				if (hits.size() >= MAX_COMPONENTS) {
					break;
				}
			}
		}
		if (hits.isEmpty()) {
			return null;
		}
		// In the order the description names them.
		hits.sort(Comparator.comparingInt(hit -> hit.pos));
		final List<War3ID> parts = new ArrayList<>(hits.size());
		for (final MatchHit hit : hits) {
			parts.add(hit.id);
		}
		return parts;
	}

	private static int indexOf(final char[] haystack, final String needle, final int fromIndex) {
		final int needleLen = needle.length();
		final int limit = haystack.length - needleLen;
		if (limit < fromIndex) {
			return -1;
		}
		final char first = needle.charAt(0);
		for (int i = Math.max(0, fromIndex); i <= limit; i++) {
			if (haystack[i] != first) {
				continue;
			}
			int j = 1;
			while ((j < needleLen) && (haystack[i + j] == needle.charAt(j))) {
				j++;
			}
			if (j == needleLen) {
				return i;
			}
		}
		return -1;
	}

	private static RelaxedText relaxWithOffsets(final char[] src) {
		final StringBuilder sb = new StringBuilder(src.length);
		final int[] starts = new int[src.length];
		final int[] ends = new int[src.length];
		int outLen = 0;
		int i = 0;
		while (i < src.length) {
			final char c = src[i];
			if ((c >= 'a') && (c <= 'z')) {
				int j = i + 1;
				while ((j < src.length) && (src[j] >= 'a') && (src[j] <= 'z')) {
					j++;
				}
				final int wordLen = j - i;
				final int limit = ((wordLen >= 4) && (src[j - 1] == 's')) ? j - 1 : j;
				for (int k = i; k < limit; k++) {
					final char ch = src[k];
					if ((ch == 'o') && ((k + 1) < limit) && (src[k + 1] == 'u')) {
						starts[outLen] = k;
						ends[outLen] = k + 2;
						sb.append('o');
						outLen++;
						k++;
					}
					else {
						starts[outLen] = k;
						ends[outLen] = k + 1;
						sb.append(ch);
						outLen++;
					}
				}
				if ((limit < j) && (outLen > 0)) {
					ends[outLen - 1] = j;
				}
				i = j;
			}
			else {
				starts[outLen] = i;
				ends[outLen] = i + 1;
				sb.append(c);
				outLen++;
				i++;
			}
		}
		return new RelaxedText(sb.toString(), starts, ends);
	}

	/** How many of a part a description asks for where it names it: "2x Name", "Name x2", "Name (2)", else one. */
	private static int multiplier(final String text, final int at, final int nameLength) {
		int before = at;
		while ((before > 0) && (text.charAt(before - 1) == ' ')) {
			before--;
		}
		int mark = before;
		if ((mark > 0) && ((text.charAt(mark - 1) == 'x') || (text.charAt(mark - 1) == '*'))) {
			mark--;
		}
		final int digitsEnd = mark;
		while ((mark > 0) && Character.isDigit(text.charAt(mark - 1))) {
			mark--;
		}
		if (mark < digitsEnd) {
			return Integer.parseInt(text.substring(mark, digitsEnd));
		}
		int after = at + nameLength;
		while ((after < text.length()) && (text.charAt(after) == ' ')) {
			after++;
		}
		if ((after < text.length()) && (text.charAt(after) == 'x')) {
			after++;
			while ((after < text.length()) && (text.charAt(after) == ' ')) {
				after++;
			}
			int end = after;
			while ((end < text.length()) && Character.isDigit(text.charAt(end))) {
				end++;
			}
			if (end > after) {
				return Integer.parseInt(text.substring(after, end));
			}
		}
		if ((after < text.length()) && (text.charAt(after) == '(')) {
			int end = after + 1;
			while ((end < text.length()) && Character.isDigit(text.charAt(end))) {
				end++;
			}
			if ((end > (after + 1)) && (end < text.length()) && (text.charAt(end) == ')')) {
				return Integer.parseInt(text.substring(after + 1, end));
			}
		}
		return 1;
	}

	private static int find(final int[] group, final int i) {
		int root = i;
		while (group[root] != root) {
			root = group[root];
		}
		return root;
	}

	private static void join(final int[] group, final int a, final int b) {
		group[find(group, a)] = find(group, b);
	}

	private static float distance(final CUnit a, final CUnit b) {
		final float dx = a.getX() - b.getX();
		final float dy = a.getY() - b.getY();
		return (float) Math.sqrt((dx * dx) + (dy * dy));
	}

	private IconUI iconOf(final War3ID item) {
		final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(item);
		return itemUI == null ? null : itemUI.getIconUI();
	}

	private Texture textureOf(final War3ID item) {
		final IconUI icon = iconOf(item);
		return icon == null ? null : icon.getIcon();
	}

	private String nameOf(final War3ID item) {
		final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(item);
		final String name = itemUI == null ? null : MeleeUIMobile.plain(itemUI.getName()).trim();
		// A name is how the shop tells items apart: one with none goes by its code rather than matching every other.
		return ((name == null) || name.isEmpty()) ? item.asStringValue() : name;
	}

	/** Whether the hero carries the item a ware is or becomes. */
	private boolean carries(final CUnit hero, final Source source) {
		return (source != null) && heldNow(hero).containsKey(source.matchKey);
	}

	/**
	 * Counts of the items the hero carries, once a frame, by name: a map holds several item types of one name (the one
	 * a shop sells, the one its stand-in unit becomes, a muted copy), so the type alone does not say what is carried.
	 */
	private Map<String, Integer> heldNow(final CUnit hero) {
		final long frame = Gdx.graphics.getFrameId();
		if (this.heldFrame != frame) {
			this.heldFrame = frame;
			this.frameHeld.clear();
			final CAbilityInventory inventory = hero == null ? null : hero.getInventoryData();
			if (inventory != null) {
				for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
					final CItem held = inventory.getItemInSlot(slot);
					if (held != null) {
						this.frameHeld.merge(key(nameOf(held.getTypeId())), 1, Integer::sum);
					}
				}
			}
		}
		return this.frameHeld;
	}

	/** Uses up to {@code want} of a ware the hero holds; answers how many it used. */
	private static int takeHeld(final Map<String, Integer> held, final String ware, final int want) {
		final Integer count = held.get(ware);
		if ((count == null) || (count <= 0)) {
			return 0;
		}
		final int used = Math.min(count, want);
		held.put(ware, count - used);
		return used;
	}

	/** The name a ware is known by, which is what the hero's inventory says he carries of it. */
	private String wareKey(final War3ID ware) {
		final Source source = this.sources.get(ware);
		return source == null ? key(nameOf(ware)) : source.matchKey;
	}

	/** A recipe is bought after the parts it turns into the item, never before them. */
	private static boolean isRecipe(final Source source) {
		if ((source == null) || (source.name == null)) {
			return false;
		}
		final String name = source.name.toLowerCase(Locale.ROOT);
		return name.contains("recipe");
	}

	private int costOf(final War3ID ware) {
		final Source source = this.sources.get(ware);
		return source == null ? Integer.MAX_VALUE : source.cost;
	}

	// ------------------------------------------------------------------------------------------ one frame

	/**
	 * What the panel and the side tracker ask about one item: what is still to buy and in which order, the tree it is
	 * built from, what the hero carries and whether Buy would go through. Worked out once a frame, so a frame of
	 * drawing scans the game's units once instead of once per question, and its buffers carry over frame to frame.
	 */
	private void compute(final Build build, final War3ID item, final CUnit hero) {
		build.item = item;
		build.source = this.sources.get(item);
		build.gold = this.ui.localPlayer.getGold();
		build.order.clear();
		final Map<String, Integer> held = heldNow(hero);
		settlePending(held);
		this.walkHeld.clear();
		this.walkHeld.putAll(held);
		addPending(this.walkHeld);
		collectMissing(item, this.walkHeld, build.order, this.visiting, 0, null);
		// The cheapest part first, so the hero gets some of the item's worth early, and a recipe last.
		build.order.sort(Comparator.comparingInt((War3ID ware) -> isRecipe(this.sources.get(ware)) ? 1 : 0)
				.thenComparingInt(this::costOf));
		this.treeHeld.clear();
		this.treeHeld.putAll(held);
		addPending(this.treeHeld);
		this.visitingTree.clear();
		this.treeBudget = MAX_TREE_NODES;
		build.tree = buildTree(item, 0, 1, null);
		placeTree(build, this.scale);
		build.partCount = 0;
		build.owned = 0;
		for (final PathNode part : build.tree.kids) {
			build.partCount += part.need;
			build.owned += part.have;
		}
		// A part tapped last stays what Buy buys until it is held; then Buy moves on to the next piece.
		if (this.hover != null) {
			final PathNode taken = findNode(build.tree, this.hover);
			if ((taken == null) || taken.held) {
				this.hover = null;
			}
		}
		build.next = this.hover != null ? this.hover : plannedPurchase(build);
		build.hovered = (this.hover != null) && this.hover.equals(build.next);
		build.nextSource = this.sources.get(build.next);
		build.nextShop = shopFor(build.next);
		this.status.reset();
		check(build.nextShop, build.next, this.status);
		build.canBuy = this.status.ok;
		build.why = reason(this.status, build.nextSource);
	}

	/** The item's answers for this frame, worked out the first time the drawing asks for them. */
	private Build plan(final War3ID item) {
		final long frame = Gdx.graphics.getFrameId();
		if (this.stale || (this.buildFrame != frame) || (this.build.item == null) || !this.build.item.equals(item)) {
			this.buildFrame = frame;
			this.stale = false;
			compute(this.build, item, this.hud.drivenUnit());
		}
		return this.build;
	}

	/** What the hero holds or what Buy buys changed (a purchase, a tap): answer afresh, in this frame too. */
	private void invalidate() {
		this.stale = true;
		this.heldFrame = Long.MIN_VALUE;
		this.patronFrame = Long.MIN_VALUE;
	}

	/**
	 * The wares still to buy for an item, in the order a mobile MOBA buys them. Parts of parts are followed, so a
	 * Perseverance shows as the Ring of Health and Void Stone it is built from.
	 */
	private void collectMissing(final War3ID item, final Map<String, Integer> held, final List<War3ID> order,
			final Set<War3ID> visiting, final int depth, final List<War3ID> parentParts) {
		collectMissing(item, held, order, visiting, depth, parentParts, this.components, this::wareKey,
				ware -> isRecipe(this.sources.get(ware)),
				(ware, parts) -> needsCombinePurchase(this.sources.get(ware), parts,
						part -> isRecipe(this.sources.get(part))));
	}

	static void collectMissing(final War3ID item, final Map<String, Integer> held, final List<War3ID> order,
			final Set<War3ID> visiting, final int depth, final List<War3ID> parentParts,
			final Map<War3ID, List<War3ID>> componentMap, final java.util.function.Function<War3ID, String> keyFn,
			final java.util.function.Predicate<War3ID> recipeFn,
			final java.util.function.BiPredicate<War3ID, List<War3ID>> combinePurchaseFn) {
		if (takeHeld(held, keyFn.apply(item), 1) > 0) {
			return;
		}
		final List<War3ID> parts = partsToBuy(item, depth, visiting, parentParts, componentMap, recipeFn);
		if (parts == null) {
			order.add(item);
			return;
		}
		final int missingBefore = order.size();
		visiting.add(item);
		for (final War3ID part : parts) {
			collectMissing(part, held, order, visiting, depth + 1, parts, componentMap, keyFn, recipeFn,
					combinePurchaseFn);
		}
		visiting.remove(item);
		if ((depth > 0) && (order.size() == missingBefore) && combinePurchaseFn.test(item, parts)) {
			order.add(item);
		}
	}

	private static boolean needsCombinePurchase(final Source source, final List<War3ID> parts,
			final java.util.function.Predicate<War3ID> recipeFn) {
		if ((source == null) || source.unit || isRecipe(source)) {
			return false;
		}
		return needsCombinePurchase(source.name, source.cost, parts, recipeFn);
	}

	static boolean needsCombinePurchase(final String rawName, final int cost, final List<War3ID> parts,
			final java.util.function.Predicate<War3ID> recipeFn) {
		if ((parts == null) || parts.isEmpty()) {
			return false;
		}
		for (final War3ID part : parts) {
			if (recipeFn.test(part)) {
				return false;
			}
		}
		return hasCombineTag(rawName) || (cost == 0);
	}

	/**
	 * What an item is built from, as a tree: the item, the parts it is built from, and their parts. A recipe is a leaf
	 * wherever it stands, and so is a part the hero carries. An item that is only merged from parts, with no recipe to
	 * buy, has those parts as its leaves and is bought on its own once they are all held.
	 */
	private PathNode buildTree(final War3ID item, final int depth, final int need, final List<War3ID> parentParts) {
		final PathNode node = new PathNode(item);
		node.depth = depth;
		node.need = need;
		if (depth > 0) {
			node.have = takeHeld(this.treeHeld, wareKey(item), need);
			node.held = node.have >= need;
			if (node.held) {
				return node;
			}
		}
		final List<War3ID> parts = partsToBuy(item, depth, this.visitingTree, parentParts);
		if (parts == null) {
			node.recipe = isRecipe(this.sources.get(item)) || repeatsParent(this.components.get(item), parentParts);
			return node;
		}
		this.visitingTree.add(item);
		final Map<War3ID, Integer> counts = new LinkedHashMap<>();
		for (final War3ID part : parts) {
			counts.merge(part, 1, Integer::sum);
		}
		for (final Map.Entry<War3ID, Integer> count : counts.entrySet()) {
			if (this.treeBudget <= 0) {
				break;
			}
			this.treeBudget--;
			node.kids.add(buildTree(count.getKey(), depth + 1, count.getValue(), parts));
		}
		this.visitingTree.remove(item);
		return node;
	}

	/**
	 * The parts to buy for an item, or null when it is a leaf: an item with no parts of its own, a recipe (buying it
	 * is what combines its brothers, and its description names them again, which would queue each of them twice), a
	 * part built only from its own brothers, too deep to follow, or already being read.
	 */
	private List<War3ID> partsToBuy(final War3ID item, final int depth, final Set<War3ID> visiting,
			final List<War3ID> parentParts) {
		return partsToBuy(item, depth, visiting, parentParts, this.components,
				ware -> isRecipe(this.sources.get(ware)));
	}

	private static List<War3ID> partsToBuy(final War3ID item, final int depth, final Set<War3ID> visiting,
			final List<War3ID> parentParts, final Map<War3ID, List<War3ID>> componentMap,
			final java.util.function.Predicate<War3ID> recipeFn) {
		final List<War3ID> parts = componentMap.get(item);
		if ((parts == null) || parts.isEmpty() || (depth >= MAX_BUILD_DEPTH) || visiting.contains(item)
				|| recipeFn.test(item) || repeatsParent(parts, parentParts)) {
			return null;
		}
		return parts;
	}

	/** Whether a part's own description only names the parts its parent already lists: a combine, not a part. */
	private static boolean repeatsParent(final List<War3ID> parts, final List<War3ID> parentParts) {
		return (parts != null) && !parts.isEmpty() && (parentParts != null) && !parentParts.isEmpty()
				&& parentParts.containsAll(parts);
	}

	/** The node of an item in a build tree, or null when it is not there. */
	private static PathNode findNode(final PathNode node, final War3ID id) {
		if ((node == null) || (id == null)) {
			return null;
		}
		if (node.id.equals(id)) {
			return node;
		}
		for (final PathNode kid : node.kids) {
			final PathNode found = findNode(kid, id);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/**
	 * Drops the purchases that arrived. The game applies a shop order when the turn ends, so a part bought a moment ago
	 * is not in the inventory yet: without this the next click would buy the same part again.
	 */
	private void settlePending(final Map<String, Integer> held) {
		if (this.pending.isEmpty()) {
			return;
		}
		if ((TimeUtils.millis() - this.pendingAt) > PENDING_MILLIS) {
			this.pending.clear();
			return;
		}
		for (final Iterator<Map.Entry<String, Integer>> it = this.pending.entrySet().iterator(); it.hasNext();) {
			final Integer have = held.get(it.next().getKey());
			if ((have != null) && (have > 0)) {
				it.remove();
			}
		}
	}

	/** Counts the purchases on their way as held, so the plan moves on to the parts after them. */
	private void addPending(final Map<String, Integer> held) {
		for (final Map.Entry<String, Integer> entry : this.pending.entrySet()) {
			held.merge(entry.getKey(), entry.getValue(), Integer::sum);
		}
	}

	/** Buys what the Buy button buys without automatically following items. */
	private void buyPlanned(final War3ID item) {
		final War3ID buying = plan(item).next;
		if (buying == null) {
			return;
		}
		buy(buying);
		invalidate();
	}

	/** What Buy buys: the item whole when nothing of it is missing, else the next part of its build path. */
	private War3ID plannedPurchase(final Build build) {
		final List<War3ID> order = build.order;
		final War3ID item = build.item;
		if (order.isEmpty() || ((order.size() == 1) && order.get(0).equals(item))) {
			return item;
		}
		// The first part whose shop the hero stands at, so a base part is not held up by a secret shop part.
		for (final War3ID ware : order) {
			if (buyableHere(ware)) {
				return ware;
			}
		}
		return order.get(0);
	}

	/** Whether the hero, or a courier of his, stands at a shop that sells a ware. */
	private boolean buyableHere(final War3ID ware) {
		final CUnit shop = shopFor(ware);
		return (shop != null) && (patronAt(shop) != null);
	}

	/**
	 * The player's unit buying at a shop, measured as the game measures it (one of his units within the shop's reach,
	 * his hero first), and asked once a frame for each shop: a shop he can buy from is not found again per part.
	 */
	private CUnit patronAt(final CUnit shop) {
		if (shop == null) {
			return null;
		}
		final long frame = Gdx.graphics.getFrameId();
		if (this.patronFrame != frame) {
			this.patronFrame = frame;
			this.patronShops.clear();
			this.patronFound.clear();
		}
		for (int i = 0; i < this.patronShops.size(); i++) {
			if (this.patronShops.get(i) == shop) {
				return this.patronFound.get(i);
			}
		}
		final CUnit patron = CAbilityNeutralBuilding.patronAt(this.ui.war3MapViewer.simulation, shop,
				this.ui.localPlayer.getId(), true);
		this.patronShops.add(shop);
		this.patronFound.add(patron);
		return patron;
	}

	// ---------------------------------------------------------------------------------------------- following

	/** Whether the side panel shows an item while the shop is closed. */
	private boolean trackerShown() {
		return (this.tracked != null) && !this.open;
	}

	/** Opens the shop at the item the side panel follows. */
	private void openAt(final CUnit unit) {
		if (this.tracked == null) {
			return;
		}
		refresh(unit);
		final Source source = this.sources.get(this.tracked);
		if (source == null) {
			this.tracked = null;
			return;
		}
		this.open = true;
		select(source.category.name);
		this.selected = this.tracked;
		this.history.clear();
		this.draggingList = false;
		this.draggingGrid = false;
		this.listScroll = 0;
		this.gridScroll = 0;
	}

	/** A touch on the side panel: the mark clears it, the rest opens the shop at the item. */
	boolean trackerPointerDown(final int pointer, final float x, final float y) {
		if (!trackerShown() || (this.trackerW <= 0)) {
			return false;
		}
		if ((x < this.trackerX) || (x > (this.trackerX + this.trackerW)) || (y < this.trackerY)
				|| (y > (this.trackerY + this.trackerH))) {
			return false;
		}
		if (near(x, y, this.trackerCloseX, this.trackerCloseY, this.trackerCloseR * 1.8f)) {
			this.tracked = null;
			return true;
		}
		this.pointer = pointer;
		openAt(this.hud.drivenUnit());
		return true;
	}

	/** The item followed on the side of the screen: its icon, how much of it is held and the next piece to buy. */
	void renderTracker(final SpriteBatch batch, final int width, final int height, final float s) {
		if (!trackerShown()) {
			return;
		}
		final CUnit hero = this.hud.drivenUnit();
		refresh(hero);
		if (this.tracked == null) {
			return;
		}
		final Build build = plan(this.tracked);
		final Source source = build.source;
		if (source == null) {
			return;
		}
		layout(width, height, s);
		final MeleeUIMobile hud = this.hud;
		final List<War3ID> order = build.order;
		final Source nextSource = build.nextSource;
		final int owned = build.owned;
		final int partCount = build.partCount;
		final int gold = build.gold;
		final int need = nextSource == null ? 0 : nextSource.cost;
		final float progress = order.isEmpty() ? 1f
				: Math.max(0f, Math.min(1f, gold / (float) Math.max(1, need)));
		final float h = this.trackerH;
		final float iconSide = h * 0.68f;
		final float iconX = this.trackerX + (h * 0.14f);
		final float iconY = this.trackerY + ((h - iconSide) / 2f);
		final float textX = iconX + iconSide + (h * 0.12f);
		final float textW = (this.trackerCloseX - this.trackerCloseR - (h * 0.08f)) - textX;
		batch.setColor(0.04f, 0.06f, 0.09f, 0.9f);
		hud.rect(batch, this.trackerX, this.trackerY, this.trackerW, h);
		batch.setColor(0.85f, 0.72f, 0.45f, 0.55f);
		final float line = Math.max(1, s * 0.002f);
		hud.rect(batch, this.trackerX, (this.trackerY + h) - line, this.trackerW, line);
		final Texture trackerIcon = source.icon();
		if (trackerIcon != null) {
			final boolean ready = order.isEmpty() || (gold >= need);
			final float shade = ready ? 1f : 0.72f;
			batch.setColor(shade, shade, shade, 1);
			batch.draw(trackerIcon, iconX, iconY, iconSide, iconSide);
		}
		batch.setColor(0, 0, 0, 0.72f);
		hud.rect(batch, iconX, iconY, iconSide, iconSide * 0.3f);
		hud.text(batch, owned + "/" + partCount, iconX + (iconSide / 2f),
				iconY + (iconSide * 0.15f), iconSide * 0.16f, 1, 1, 1, 1);
		hud.textClipped(batch, source.name, textX, this.trackerY + (h * 0.77f), h * 0.21f, textW, 1, 0.9f, 0.6f, 1);
		final float fullTextW = (this.trackerX + this.trackerW) - (h * 0.14f) - textX;
		final String statusLine = order.isEmpty()
				? (source.cost + "g  ·  Ready to buy")
				: (source.cost + "g  ·  " + gold + "/" + need + "g"
						+ (((nextSource != null) && !nextSource.category.home) ? " · secret" : ""));
		hud.textClipped(batch, statusLine, textX, this.trackerY + (h * 0.48f), h * 0.165f, fullTextW,
				order.isEmpty() ? 0.5f : 0.95f, order.isEmpty() ? 0.92f : 0.82f, order.isEmpty() ? 0.5f : 0.38f, 1);
		final float barY = this.trackerY + (h * 0.18f);
		final float barH = Math.max(2f, h * 0.09f);
		batch.setColor(0, 0, 0, 0.68f);
		hud.rect(batch, textX, barY, fullTextW, barH);
		batch.setColor(order.isEmpty() ? 0.28f : 0.24f, order.isEmpty() ? 0.75f : 0.62f, 0.3f, 1);
		hud.rect(batch, textX, barY, fullTextW * progress, barH);
		batch.setColor(0.5f, 0.15f, 0.12f, 0.95f);
		hud.circle(batch, hud.disc(), this.trackerCloseX, this.trackerCloseY, this.trackerCloseR);
		hud.text(batch, "X", this.trackerCloseX, this.trackerCloseY, this.trackerCloseR * 0.9f, 1, 1, 1, 1);
	}

	// ---------------------------------------------------------------------------------------------- layout

	private void layout(final int width, final int height, final float s) {
		this.scale = s;
		this.pw = Math.min(width - (0.06f * s), 1.6f * s);
		this.ph = Math.min(height - (0.1f * s), 0.86f * s);
		this.px = (width - this.pw) / 2;
		this.py = (height - this.ph) / 2;
		this.headerH = 0.075f * s;
		final float pad = 0.02f * s;
		this.bodyTop = (this.py + this.ph) - this.headerH - pad;
		this.listX = this.px + pad;
		this.listW = Math.min(0.36f * s, this.pw * 0.24f);
		this.rowH = 0.062f * s;
		this.gridX = this.listX + this.listW + pad;
		this.cell = Math.min(0.12f * s, (this.bodyTop - this.py - pad) / ROWS);
		this.detailX = this.gridX + (COLUMNS * this.cell) + (2 * pad);
		this.detailW = (this.px + this.pw) - pad - this.detailX;
		this.buyW = Math.min(this.detailW * 0.45f, 0.26f * s);
		this.buyH = 0.07f * s;
		this.buyX = (this.detailX + this.detailW) - this.buyW;
		this.buyY = this.py + pad;
		this.closeR = 0.028f * s;
		this.closeX = (this.px + this.pw) - pad - this.closeR;
		this.closeY = (this.py + this.ph) - (this.headerH / 2);
		this.backR = 0.024f * s;
		this.backX = this.detailX + this.backR;
		this.backY = this.bodyTop - this.backR;
		this.pathCell = Math.min(0.056f * s, this.detailW / (MAX_COMPONENTS + 0.6f));
		this.trackH = this.buyH;
		this.trackW = Math.min(this.detailW * 0.34f, 0.2f * s);
		this.trackX = this.buyX - (0.014f * s) - this.trackW;
		this.trackY = this.buyY;
		// Compact side tracker showing icon, name, item price, and gold progress.
		this.trackerW = Math.min(0.24f * s, width * 0.36f);
		this.trackerH = 0.082f * s;
		this.trackerX = 0.012f * s;
		this.trackerY = (height / 2f) - (this.trackerH / 2f);
		this.trackerCloseR = this.trackerH * 0.145f;
		this.trackerCloseX = (this.trackerX + this.trackerW) - (this.trackerH * 0.17f);
		this.trackerCloseY = (this.trackerY + this.trackerH) - (this.trackerH * 0.17f);
	}

	private boolean inPanel(final float x, final float y) {
		return (x >= this.px) && (x <= (this.px + this.pw)) && (y >= this.py) && (y <= (this.py + this.ph));
	}

	private float listHeight() {
		return this.bodyTop - this.py;
	}

	private float maxScroll() {
		return Math.max(0, (list().size() * this.rowH) - listHeight());
	}

	private float maxGridScroll() {
		final int count = (this.category == null) ? 0 : this.category.items.size();
		final int rows = (count + COLUMNS - 1) / COLUMNS;
		return Math.max(0, (rows * this.cell) - (ROWS * this.cell));
	}

	// ---------------------------------------------------------------------------------------------- touches

	/** A touch on the open shop, in screen pixels with y up; true when the shop took it. */
	boolean pointerDown(final int pointer, final float x, final float y, final CUnit hero) {
		if (!this.open || !inPanel(x, y)) {
			return false;
		}
		this.pointer = pointer;
		if (near(x, y, this.closeX, this.closeY, this.closeR * 1.6f)) {
			close();
			return true;
		}
		if ((x >= this.listX) && (x <= (this.listX + this.listW)) && (y <= this.bodyTop)) {
			// A tap picks a shop; a drag scrolls the list.
			this.draggingList = true;
			this.dragStartX = x;
			this.dragStartY = y;
			this.dragStartScroll = this.listScroll;
			return true;
		}
		final int column = (int) Math.floor((x - this.gridX) / this.cell);
		final float gridBottom = this.bodyTop - (ROWS * this.cell);
		if ((this.category != null) && (x >= this.gridX) && (x < (this.gridX + (COLUMNS * this.cell)))
				&& (y <= this.bodyTop) && (y >= gridBottom) && (column >= 0) && (column < COLUMNS)) {
			// A tap picks/buys an item; a drag scrolls the grid when there are more items than one screen.
			this.draggingGrid = true;
			this.dragStartX = x;
			this.dragStartY = y;
			this.dragStartScroll = this.gridScroll;
			return true;
		}
		if (this.selected != null) {
			if (!this.history.isEmpty() && near(x, y, this.backX, this.backY, this.backR * 1.6f)) {
				this.selected = this.history.pop();
				clearHover();
				return true;
			}
			if ((this.trackW > 0) && (x >= this.trackX) && (x <= (this.trackX + this.trackW)) && (y >= this.trackY)
					&& (y <= (this.trackY + this.trackH))) {
				this.tracked = this.selected.equals(this.tracked) ? null : this.selected;
				return true;
			}
					// A tap on a part of the build tree takes that part: Buy buys it, and nothing else changes. A second tap on
			// the same part opens it, so that its own build path shows.
			final Build build = plan(this.selected);
			for (int i = 0; i < build.nodes.size(); i++) {
				final PathNode node = build.nodes.get(i);
				if ((node.side <= 0)
						|| !near(x, y, node.x, node.y, Math.max(node.side * 0.7f, this.pathCell * 0.45f))) {
					continue;
				}
				final long now = TimeUtils.millis();
				final boolean again = node.id.equals(this.tapId) && ((now - this.tapAt) <= DOUBLE_TAP_MILLIS)
						&& near(x, y, this.tapX, this.tapY, Math.max(node.side, this.pathCell * 0.5f));
				this.tapId = node.id;
				this.tapAt = now;
				this.tapX = x;
				this.tapY = y;
				if (again) {
					this.history.push(this.selected);
					this.selected = node.id;
					clearHover();
				}
				else {
					this.hover = node.id;
				}
				invalidate();
				return true;
			}
			if ((x >= this.buyX) && (x <= (this.buyX + this.buyW)) && (y >= this.buyY) && (y <= (this.buyY + this.buyH))) {
				buyPlanned(this.selected);
				return true;
			}
			// A tap anywhere else in the item's half drops the part that was taken.
			clearHover();
		}
		return true;
	}

	/** Forgets the part of the build path that was tapped, so Buy goes back to the next piece to buy. */
	private void clearHover() {
		this.hover = null;
		this.tapId = null;
		invalidate();
	}

	void pointerMoved(final int pointer, final float y) {
		if (pointer != this.pointer) {
			return;
		}
		if (this.draggingList) {
			this.listScroll = Math.max(0, Math.min(maxScroll(), this.dragStartScroll + (y - this.dragStartY)));
		}
		else if (this.draggingGrid) {
			this.gridScroll = Math.max(0, Math.min(maxGridScroll(), this.dragStartScroll + (y - this.dragStartY)));
		}
	}

	private static boolean near(final float x, final float y, final float cx, final float cy, final float r) {
		final float dx = x - cx;
		final float dy = y - cy;
		return ((dx * dx) + (dy * dy)) <= (r * r);
	}

	boolean owns(final int pointer) {
		return this.pointer == pointer;
	}

	void release(final int pointer, final float y) {
		if (this.pointer != pointer) {
			return;
		}
		if (this.draggingList && (Math.abs(y - this.dragStartY) < (this.rowH * 0.3f))) {
			final int row = (int) ((this.bodyTop - y + this.listScroll) / this.rowH);
			if ((row >= 0) && (row < list().size())) {
				this.category = list().get(row);
				this.gridScroll = 0;
			}
		}
		else if (this.draggingGrid && (Math.abs(y - this.dragStartY) < (this.rowH * 0.3f))) {
			final int column = (int) Math.floor((this.dragStartX - this.gridX) / this.cell);
			final int row = (int) Math.floor((this.bodyTop - this.dragStartY + this.gridScroll) / this.cell);
			if ((this.category != null) && (column >= 0) && (column < COLUMNS) && (row >= 0)) {
				final int index = (row * COLUMNS) + column;
				if (index < this.category.items.size()) {
					final War3ID item = this.category.items.get(index);
					// An item tapped in the grid is the item itself, not the part that was taken from its tree.
					clearHover();
					if (item.equals(this.selected) && this.history.isEmpty()) {
						buyPlanned(item);
					}
					else {
						this.history.clear();
						this.selected = item;
					}
				}
			}
		}
		this.draggingList = false;
		this.draggingGrid = false;
		this.pointer = Integer.MIN_VALUE;
	}

	/** Buys an item from the nearest shop that sells it. */
	private void buy(final War3ID item) {
		final CUnit shop = shopFor(item);
		if (shop == null) {
			return;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility sell = sellerOf(shop, item);
		// Already on its way (the game applies orders when the turn ends): ordering it again would buy it twice.
		if (this.pending.containsKey(wareKey(item))) {
			return;
		}
		check(shop, item, this.status);
		if (!this.status.ok) {
			// The shop says why (too far, not enough gold); the panel shows it too.
			if ((this.status.error != null) && !this.status.error.isEmpty()) {
				this.ui.showInterfaceError(this.ui.localPlayer.getId(), this.status.error);
			}
			return;
		}
		this.ui.unitOrderListener.issueImmediateOrder(shop.getHandleId(), sell.getHandleId(), item.getValue(), false);
		this.pending.merge(wareKey(item), 1, Integer::sum);
		this.pendingAt = TimeUtils.millis();
		invalidate();
	}

	/** The shop to buy an item from: the nearest of the kind that sells it. */
	private CUnit shopFor(final War3ID item) {
		final Source source = this.sources.get(item);
		if ((source == null) || source.category.shops.isEmpty()) {
			return null;
		}
		final CUnit hero = this.hud.drivenUnit();
		CUnit best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit shop : source.category.shops) {
			if (shop.isDead()) {
				continue;
			}
			final float distance = hero == null ? 0 : distance(shop, hero);
			if (distance < bestDistance) {
				best = shop;
				bestDistance = distance;
			}
		}
		return best;
	}

	/**
	 * The ability a shop sells a ware by, found among what the shop really lists: a ware it lists as an item comes from
	 * its item stock, one it lists as a unit (DotA stands a unit in for each item) from its unit stock. A shop that
	 * lists neither is asked by the kind the ware was recorded as.
	 */
	private com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility sellerOf(final CUnit shop,
			final War3ID ware) {
		if (shop == null) {
			return null;
		}
		final CAbilitySellItems items = shop.getFirstAbilityOfType(CAbilitySellItems.class);
		if ((items != null) && items.getItemsSold().contains(ware)) {
			return items;
		}
		final CAbilitySellUnits units = shop.getFirstAbilityOfType(CAbilitySellUnits.class);
		if ((units != null) && units.getUnitsSold().contains(ware)) {
			return units;
		}
		final Source source = this.sources.get(ware);
		if (source == null) {
			return null;
		}
		return source.unit ? units : items;
	}

	private Status check(final CUnit shop, final War3ID item, final Status status) {
		status.reset();
		if (shop == null) {
			return status;
		}
		if (patronAt(shop) == null) {
			status.error = CommandStringErrorKeys.A_VALID_PATRON_MUST_BE_NEARBY;
			return status;
		}
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility sell = sellerOf(shop, item);
		if (sell == null) {
			return status;
		}
		sell.checkCanUse(this.ui.war3MapViewer.simulation, shop, this.ui.localPlayer.getId(), item.getValue(), false,
				status);
		return status;
	}

	// ---------------------------------------------------------------------------------------------- drawing

	void render(final SpriteBatch batch, final int width, final int height, final float s) {
		if (!this.open) {
			return;
		}
		iconLoadsLeft = ICON_LOADS_PER_FRAME;
		refresh(this.hud.drivenUnit());
		if ((this.category == null) && !list().isEmpty()) {
			this.category = list().get(0);
		}
		layout(width, height, s);
		final MeleeUIMobile hud = this.hud;
		batch.setColor(0.05f, 0.07f, 0.1f, 0.94f);
		hud.rect(batch, this.px, this.py, this.pw, this.ph);
		batch.setColor(0.85f, 0.72f, 0.45f, 0.75f);
		final float line = Math.max(1, s * 0.003f);
		hud.rect(batch, this.px, (this.py + this.ph) - this.headerH, this.pw, line);
		final float headerMid = (this.py + this.ph) - (this.headerH / 2);
		hud.textLeft(batch, "Shop", this.listX, headerMid, this.headerH * 0.32f, 1, 0.9f, 0.65f, 1);
		batch.setColor(0.89f, 0.7f, 0.25f, 1);
		final float coinX = this.listX + (0.16f * s);
		hud.circle(batch, hud.disc(), coinX, headerMid, this.headerH * 0.2f);
		hud.textLeft(batch, Integer.toString(this.ui.localPlayer.getGold()), coinX + (this.headerH * 0.32f),
				headerMid, this.headerH * 0.3f, 1, 0.93f, 0.7f, 1);
		batch.setColor(0.5f, 0.15f, 0.12f, 0.95f);
		hud.circle(batch, hud.disc(), this.closeX, this.closeY, this.closeR);
		hud.text(batch, "X", this.closeX, this.closeY, this.closeR * 0.8f, 1, 1, 1, 1);

		drawCategories(batch, s);
		drawItems(batch);
		drawPath(batch, s);
		drawInventory(batch, s);
	}

	/**
	 * The driven unit's own items along the bottom of the panel (a courier's while it is the one being driven), so that
	 * what is carried can be told from what is being bought.
	 */
	private void drawInventory(final SpriteBatch batch, final float s) {
		final MeleeUIMobile hud = this.hud;
		final CUnit unit = hud.drivenUnit();
		final float width = COLUMNS * this.cell;
		final float side = Math.min(width / 6.4f, this.cell * 0.8f);
		if (side < 4) {
			return;
		}
		final float gap = (width - (6 * side)) / 5f;
		final float y = this.py + (0.016f * s);
		hud.textLeft(batch, "Your items", this.gridX, y + side + (side * 0.55f), side * 0.36f, 0.78f, 0.78f,
				0.7f, 0.9f);
		for (int i = 0; i < 6; i++) {
			final float x = this.gridX + (i * (side + gap));
			batch.setColor(0.85f, 0.75f, 0.5f, 0.45f);
			hud.rect(batch, x, y, side, side);
			batch.setColor(0, 0, 0, 0.7f);
			hud.rect(batch, x + 1, y + 1, side - 2, side - 2);
			final CItem item = MeleeUIMobile.heldItem(unit, i);
			final Texture icon = hud.itemIcon(item);
			if (icon == null) {
				continue;
			}
			batch.setColor(1, 1, 1, 1);
			batch.draw(icon, x + 1, y + 1, side - 2, side - 2);
			if (item.getCharges() > 0) {
				batch.setColor(0, 0, 0, 0.75f);
				hud.rect(batch, x + 1, y + 1, side - 2, side * 0.3f);
				hud.text(batch, Integer.toString(item.getCharges()), x + (side / 2), y + (side * 0.15f), side * 0.16f, 1,
						1, 1, 1);
			}
		}
	}

	private void drawCategories(final SpriteBatch batch, final float s) {
		final MeleeUIMobile hud = this.hud;
		batch.setColor(0, 0, 0, 0.35f);
		hud.rect(batch, this.listX, this.py + (s * 0.02f), this.listW, this.bodyTop - this.py - (s * 0.02f));
		if (list().isEmpty()) {
			hud.textWrapped(batch, "This map has no shops.", this.listX + (s * 0.01f), this.bodyTop - (s * 0.01f),
					this.listW - (s * 0.02f), s * 0.02f, 0.8f, 0.8f, 0.8f, 1);
			return;
		}
		final float bottom = this.py + (s * 0.02f);
		boolean awayLabel = false;
		for (int i = 0; i < list().size(); i++) {
			final Category kind = list().get(i);
			final float top = (this.bodyTop - (i * this.rowH)) + this.listScroll;
			final float y = top - this.rowH;
			if ((y < bottom) || (top > this.bodyTop)) {
				continue;
			}
			if (kind == this.category) {
				batch.setColor(0.25f, 0.42f, 0.6f, 0.55f);
				hud.rect(batch, this.listX, y + 1, this.listW, this.rowH - 2);
				batch.setColor(1f, 0.8f, 0.35f, 1);
				hud.rect(batch, this.listX, y + 1, Math.max(2, s * 0.005f), this.rowH - 2);
			}
			if (!kind.home && !awayLabel) {
				awayLabel = true;
				batch.setColor(0.85f, 0.72f, 0.45f, 0.4f);
				hud.rect(batch, this.listX, top - 1, this.listW, 1);
			}
			final float shade = kind.home ? 0.95f : 0.5f;
			hud.textClipped(batch, kind.name, this.listX + (s * 0.014f), y + (this.rowH / 2), this.rowH * 0.3f,
					this.listW - (s * 0.024f), shade, shade, kind.home ? 0.9f : 0.5f, 1);
		}
	}

	private void drawItems(final SpriteBatch batch) {
		final MeleeUIMobile hud = this.hud;
		final float gap = this.cell * 0.08f;
		final CUnit hero = this.hud.drivenUnit();
		final int gold = this.ui.localPlayer.getGold();
		final int count = (this.category == null) ? 0 : this.category.items.size();
		final int totalRows = Math.max(ROWS, (count + COLUMNS - 1) / COLUMNS);
		final float gridBottom = this.bodyTop - (ROWS * this.cell);
		this.gridScroll = Math.max(0, Math.min(maxGridScroll(), this.gridScroll));
		for (int i = 0; i < (totalRows * COLUMNS); i++) {
			final float x = this.gridX + ((i % COLUMNS) * this.cell) + (gap / 2);
			final float y = (this.bodyTop - (((i / COLUMNS) + 1) * this.cell)) + (gap / 2) + this.gridScroll;
			final float side = this.cell - gap;
			if ((y + side) <= gridBottom || y >= this.bodyTop) {
				continue;
			}
			batch.setColor(0, 0, 0, 0.5f);
			hud.rect(batch, x, y, side, side);
			if (i >= count) {
				continue;
			}
			final War3ID item = this.category.items.get(i);
			final Source source = this.sources.get(item);
			final int cost = source == null ? 0 : source.cost;
			final boolean affordable = gold >= cost;
			final Texture texture = source == null ? null : source.icon();
			if (texture != null) {
				final float shade = this.category.home ? (affordable ? 1f : 0.55f) : 0.4f;
				batch.setColor(shade, shade, shade, 1);
				batch.draw(texture, x, y, side, side);
			}
			if (carries(hero, source)) {
				drawCheck(batch, x + (side * 0.82f), y + (side * 0.82f), side * 0.14f);
			}
			if (item.equals(this.selected) || ((this.selected != null) && this.history.contains(item))
					|| item.equals(this.tracked)) {
				outline(batch, x, y, side, item.equals(this.selected) ? 1f : 0.5f);
			}
			batch.setColor(0, 0, 0, 0.72f);
			final float priceH = side * 0.26f;
			hud.rect(batch, x, y, side, priceH);
			hud.text(batch, Integer.toString(cost), x + (side / 2), y + (priceH / 2), priceH * 0.58f, 1,
					affordable ? 0.86f : 0.45f, affordable ? 0.4f : 0.35f, 1);
		}
	}

	private void drawPath(final SpriteBatch batch, final float s) {
		final MeleeUIMobile hud = this.hud;
		if (this.detailW < (0.2f * s)) {
			return;
		}
		final float top = this.bodyTop;
		if (this.selected == null) {
			hud.textWrapped(batch,
					"Pick a shop on the left and an item. Its build path shows here, in the order to buy its parts "
							+ "(cheapest first, recipe last), with where each is sold. Tap the item again, or Buy, to buy it.",
					this.detailX, top - (s * 0.01f), this.detailW, s * 0.021f, 0.75f, 0.75f, 0.75f, 1);
			return;
		}
		final Build build = plan(this.selected);
		final Source source = build.source;

		// The item: icon, name, price and where it is sold.
		float titleX = this.detailX;
		if (!this.history.isEmpty()) {
			batch.setColor(0.2f, 0.3f, 0.42f, 0.95f);
			hud.circle(batch, hud.disc(), this.backX, this.backY, this.backR);
			hud.text(batch, "<", this.backX, this.backY, this.backR * 0.9f, 1, 1, 1, 1);
			titleX += this.backR * 2.6f;
		}
		final float icon = s * 0.07f;
		final Texture texture = source == null ? null : source.icon();
		if (texture != null) {
			batch.setColor(1, 1, 1, 1);
			batch.draw(texture, titleX, top - icon, icon, icon);
		}
		final float textX = titleX + icon + (s * 0.012f);
		final float textW = (this.detailX + this.detailW) - textX;
		hud.textClipped(batch, source == null ? nameOf(this.selected) : source.name, textX, top - (icon * 0.2f),
				s * 0.022f, textW, 1, 0.9f, 0.6f, 1);
		if (source != null) {
			hud.textLeft(batch, source.cost + " gold", textX, top - (icon * 0.52f), s * 0.0175f, 0.95f,
					0.8f, 0.35f, 1);
			hud.textClipped(batch, (source.category.home ? "Sold by " : "Away from base: ") + source.category.name,
					textX, top - (icon * 0.84f), s * 0.015f, textW, source.category.home ? 0.7f : 1f,
					source.category.home ? 0.75f : 0.6f, source.category.home ? 0.8f : 0.45f, 1);
		}

		// What it is built from, as a tree: the item above the parts it is built from, their parts under them, and a
		// recipe beside the parts it combines. Everything the hero carries is ticked, and what still stands between
		// him and the next purchase is outlined.
		float below = top - icon - (s * 0.014f);
		if ((build.tree != null) && !build.tree.kids.isEmpty()) {
			hud.textLeft(batch, "Build path", this.detailX, below - (s * 0.01f), s * 0.016f, 0.8f, 0.8f, 0.8f, 1);
			drawTree(batch, build, s);
			below = build.treeBottom - (s * 0.008f);
			if (build.hovered) {
				final Source taken = build.nextSource;
				hud.textClipped(batch,
						(taken == null ? nameOf(build.next) : taken.name) + "  " + (taken == null ? 0 : taken.cost)
								+ " gold   ·   tap it again to open it",
						this.detailX, below, s * 0.016f, this.detailW, 0.6f, 0.92f, 1, 1);
			}
			else if (build.order.isEmpty()) {
				hud.textLeft(batch, "Every part held: buy it to combine", this.detailX, below, s * 0.016f, 0.5f, 0.9f,
						0.5f, 1);
			}
			else {
				int still = 0;
				for (final War3ID ware : build.order) {
					final Source wareSource = this.sources.get(ware);
					if (wareSource != null) {
						still += wareSource.cost;
					}
				}
				hud.textLeft(batch, "Still to buy: " + still + " gold in " + build.order.size() + " pieces",
						this.detailX, below, s * 0.016f, 0.95f, 0.8f, 0.35f, 1);
			}
			below -= s * 0.02f;
		}

		// What it does.
		if ((source != null) && (source.fullDescription != null) && !source.fullDescription.isEmpty()) {
			hud.textWrappedFit(batch, MeleeUIMobile.plain(source.fullDescription), this.detailX, below, this.detailW,
					s * 0.0155f, s * 0.0115f, 0.84f, 0.84f, 0.84f, 1, this.buyY + this.buyH + (s * 0.01f));
		}

		// Buy: the item when nothing of it is missing (a merge, for an item that has no recipe), else the next part.
		final War3ID buying = build.next;
		final Source buyingSource = build.nextSource;
		final boolean ok = build.canBuy;
		final boolean whole = buying.equals(this.selected);
		batch.setColor(ok ? 0.2f : 0.22f, ok ? 0.5f : 0.24f, ok ? 0.26f : 0.27f, 0.95f);
		hud.rect(batch, this.buyX, this.buyY, this.buyW, this.buyH);
		final String buyLabel;
		if (whole || build.hovered) {
			buyLabel = (buyingSource == null) ? "Buy" : "Buy  " + buyingSource.cost;
		}
		else {
			buyLabel = "Buy next  " + (buyingSource == null ? 0 : buyingSource.cost);
		}
		hud.text(batch, buyLabel, this.buyX + (this.buyW / 2), this.buyY + (this.buyH / 2),
				this.buyH * (whole ? 0.34f : 0.29f), 1, 1, 1, ok ? 1 : 0.55f);
		if (this.trackW > (s * 0.05f)) {
			// Follow the item: its progress then shows on the side of the screen while the shop is closed.
			final boolean following = this.selected.equals(this.tracked);
			batch.setColor(following ? 0.24f : 0.16f, following ? 0.42f : 0.22f, following ? 0.6f : 0.28f, 0.95f);
			hud.rect(batch, this.trackX, this.trackY, this.trackW, this.trackH);
			hud.text(batch, following ? "Following" : "Follow", this.trackX + (this.trackW / 2),
					this.trackY + (this.trackH / 2), this.trackH * 0.26f, 1, 1, 1, 1);
		}
		if (!ok) {
			final String why = build.why;
			if (why != null) {
				hud.textWrapped(batch, why, this.detailX, this.buyY + (this.buyH * 0.75f),
						this.buyX - this.detailX - (s * 0.015f), s * 0.016f, 1, 0.55f, 0.45f, 1);
			}
		}
	}

	/** Lays the build tree out under the item and draws it: parents above the parts they are built from. */
	private void drawTree(final SpriteBatch batch, final Build build, final float s) {
		placeTree(build, s);
		final PathNode root = build.tree;
		for (final PathNode node : build.nodes) {
			node.onPath = false;
			node.isNext = false;
		}
		markPath(root, build.next);
		batch.setColor(0.85f, 0.72f, 0.45f, 0.5f);
		linkTree(batch, root, s);
		for (final PathNode node : build.nodes) {
			drawNode(batch, node, s);
		}
	}

	/**
	 * Gives every node of the build tree its place under the item's title. Done with the tree, not with the drawing, so
	 * that a tap can find a part on the frame that rebuilt the tree, before it has been drawn again.
	 */
	private void placeTree(final Build build, final float s) {
		build.nodes.clear();
		build.treeBottom = 0;
		final PathNode root = build.tree;
		if ((root == null) || root.kids.isEmpty() || (s <= 0) || (this.detailW < (0.2f * s))) {
			return;
		}
		final float top = this.bodyTop - (s * 0.125f);
		final int leaves = Math.max(1, leafCount(root));
		final float column = Math.min(this.pathCell, (this.detailW / leaves) * 0.98f);
		final float rowGap = column * 1.12f;
		final float width = Math.min(this.detailW, column * leaves);
		final float left = this.detailX + ((this.detailW - width) / 2);
		place(root, left, width, 0, top, rowGap, column);
		build.treeBottom = top - (treeDepth(root) * rowGap) - (column * 0.54f) - (s * 0.032f);
		flatten(root, build.nodes);
	}

	private static String combineItemDescriptions(final String unitTip, final String itemTip) {
		final String cleanUnit = unitTip == null ? "" : unitTip.trim();
		final String cleanItem = itemTip == null ? "" : itemTip.trim();
		if (cleanItem.isEmpty()) {
			return unitTip;
		}
		if (cleanUnit.isEmpty()) {
			return itemTip;
		}
		final String plainUnit = MeleeUIMobile.plain(cleanUnit).trim();
		final String plainItem = MeleeUIMobile.plain(cleanItem).trim();
		if (plainItem.equals(plainUnit) || plainItem.contains(plainUnit)) {
			return itemTip;
		}
		if (plainUnit.contains(plainItem)) {
			return unitTip;
		}
		return cleanItem + "|n|n" + cleanUnit;
	}

	private static int leafCount(final PathNode node) {
		if (node.kids.isEmpty()) {
			return 1;
		}
		int count = 0;
		for (final PathNode kid : node.kids) {
			count += leafCount(kid);
		}
		return count;
	}

	private static int treeDepth(final PathNode node) {
		int depth = node.depth;
		for (final PathNode kid : node.kids) {
			depth = Math.max(depth, treeDepth(kid));
		}
		return depth;
	}

	/** Gives every node its place: a part stands over the parts it is built from, in the space they need. */
	private static void place(final PathNode node, final float left, final float width, final int depth,
			final float top, final float rowGap, final float column) {
		node.depth = depth;
		node.x = left + (width / 2);
		node.y = top - (depth * rowGap);
		node.side = Math.min(column * 0.78f, rowGap * 0.72f);
		if (node.kids.isEmpty()) {
			return;
		}
		int leaves = 0;
		for (final PathNode kid : node.kids) {
			leaves += leafCount(kid);
		}
		float x = left;
		for (final PathNode kid : node.kids) {
			final float share = width * (leafCount(kid) / (float) Math.max(1, leaves));
			place(kid, x, share, depth + 1, top, rowGap, column);
			x += share;
		}
	}

	private static void flatten(final PathNode node, final List<PathNode> nodes) {
		nodes.add(node);
		for (final PathNode kid : node.kids) {
			flatten(kid, nodes);
		}
	}

	/** Marks the parts on the way to what Buy buys next, so that the path reads as one line through the tree. */
	private static boolean markPath(final PathNode node, final War3ID next) {
		boolean found = (next != null) && node.id.equals(next);
		if (found) {
			node.isNext = true;
		}
		for (final PathNode kid : node.kids) {
			found |= markPath(kid, next);
		}
		node.onPath = found;
		return found;
	}

	private void linkTree(final SpriteBatch batch, final PathNode node, final float s) {
		if (node.kids.isEmpty()) {
			return;
		}
		final float line = Math.max(1f, s * 0.0022f);
		final float parentBottom = node.y - (node.side * 0.5f);
		for (final PathNode kid : node.kids) {
			final float kidTop = kid.y + (kid.side * 0.5f);
			final float corner = kidTop + ((parentBottom - kidTop) * 0.5f);
			this.hud.rect(batch, node.x - (line / 2), corner, line, parentBottom - corner);
			this.hud.rect(batch, Math.min(node.x, kid.x), corner - (line / 2), Math.abs(kid.x - node.x), line);
			this.hud.rect(batch, kid.x - (line / 2), kidTop, line, corner - kidTop);
			linkTree(batch, kid, s);
		}
	}

	private void drawNode(final SpriteBatch batch, final PathNode node, final float s) {
		final Source source = this.sources.get(node.id);
		final boolean home = (source != null) && source.category.home;
		final float side = node.side;
		final float x = node.x - (side / 2);
		final float y = node.y - (side / 2);
		batch.setColor(0, 0, 0, 0.5f);
		this.hud.rect(batch, x, y, side, side);
		final Texture nodeIcon = source == null ? null : source.icon();
		if (nodeIcon != null) {
			final float shade = node.held ? 0.55f : (home ? 1f : 0.45f);
			batch.setColor(shade, shade, shade, 1);
			batch.draw(nodeIcon, x, y, side, side);
		}
		if (node.held) {
			drawCheck(batch, x + (side * 0.82f), y + (side * 0.82f), side * 0.17f);
		}
		else if (node.onPath) {
			outline(batch, x, y, side, node.isNext ? 0.95f : 0.45f);
		}
		if (node.recipe || isRecipe(source)) {
			this.hud.text(batch, "R", x + (side * 0.2f), y + (side * 0.78f), side * 0.32f, 1, 0.86f, 0.45f, 1);
		}
		if (node.need > 1) {
			// Asked for twice or more: "x2" while none are held, then how many of them the hero has.
			final String count = node.have > 0 ? node.have + "/" + node.need : "x" + node.need;
			final float badgeW = side * 0.52f;
			final float badgeH = side * 0.34f;
			batch.setColor(0, 0, 0, 0.78f);
			this.hud.rect(batch, x, y, badgeW, badgeH);
			this.hud.text(batch, count, x + (badgeW / 2), y + (badgeH / 2), badgeH * 0.7f, 1, 0.95f, 0.75f, 1);
		}
		// Only a part that is bought needs its price: what is built from parts costs what they cost.
		if (node.kids.isEmpty() && (node.depth > 0)) {
			final String price = source == null ? "?" : Integer.toString(source.cost);
			this.hud.text(batch, price, node.x, y - (s * 0.013f), s * 0.013f, home ? 1f : 0.66f,
					home ? 0.86f : 0.66f, home ? 0.4f : 0.66f, 1);
			if (!home) {
				this.hud.text(batch, "away", node.x, y - (s * 0.031f), s * 0.0115f, 1, 0.55f, 0.45f, 1);
			}
		}
	}
	private void outline(final SpriteBatch batch, final float x, final float y, final float side, final float alpha) {
		batch.setColor(1, 0.85f, 0.4f, alpha);
		final float t = Math.max(2, side * 0.05f);
		this.hud.rect(batch, x, y, side, t);
		this.hud.rect(batch, x, (y + side) - t, side, t);
		this.hud.rect(batch, x, y, t, side);
		this.hud.rect(batch, (x + side) - t, y, t, side);
	}

	/** A green mark: the hero has it. */
	private void drawCheck(final SpriteBatch batch, final float x, final float y, final float r) {
		batch.setColor(0.15f, 0.65f, 0.3f, 1);
		this.hud.circle(batch, this.hud.disc(), x, y, r);
		this.hud.text(batch, "+", x, y, r * 1.1f, 1, 1, 1, 1);
	}

	private static String reason(final Status status, final Source source) {
		if (status.outOfStock) {
			return "Sold out for now";
		}
		if (CommandStringErrorKeys.A_VALID_PATRON_MUST_BE_NEARBY.equals(status.error)) {
			if ((source != null) && !source.category.home) {
				return "Sold away from your base, at " + source.category.name;
			}
			return "Walk your hero to the shop";
		}
		if (CommandStringErrorKeys.NOT_ENOUGH_GOLD.equals(status.error)) {
			return "Not enough gold";
		}
		return status.error == null ? null : "Can't buy now";
	}

	/** What a shop's check says about an item. */
	private static final class Status implements AbilityActivationReceiver {
		boolean ok;
		String error;
		boolean outOfStock;

		void reset() {
			this.ok = false;
			this.error = null;
			this.outOfStock = false;
		}

		@Override
		public void useOk() {
			this.ok = true;
		}

		@Override
		public void unknownReasonUseNotOk() {
			this.error = "";
		}

		@Override
		public void notAnActiveAbility() {
			this.error = "";
		}

		@Override
		public void missingRequirement(final War3ID type, final int level) {
			this.error = "";
		}

		@Override
		public void missingHeroLevelRequirement(final int level) {
			this.error = "";
		}

		@Override
		public void noHeroSkillPointsAvailable() {
			this.error = "";
		}

		@Override
		public void disabled() {
			this.error = "";
		}

		@Override
		public void techtreeMaximumReached() {
			this.error = "";
		}

		@Override
		public void techItemAlreadyInProgress() {
			this.error = "";
		}

		@Override
		public void cooldownNotYetReady(final float cooldownRemaining, final float cooldown) {
		}

		@Override
		public void noChargesRemaining() {
			this.outOfStock = true;
		}

		@Override
		public void activationCheckFailed(final String commandStringErrorKey) {
			this.error = commandStringErrorKey;
		}
	}
}
