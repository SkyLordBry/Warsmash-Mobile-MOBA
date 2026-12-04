package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;

public class MeleeUIMobileShopTest {
	private static final War3ID MAXIMILLIAN = War3ID.fromString("I001");
	private static final War3ID HEART_OF_BOUNT = War3ID.fromString("I002");
	private static final War3ID ELBAFS_REAVER = War3ID.fromString("I003");
	private static final War3ID VITALITY_BOOSTER = War3ID.fromString("I004");
	private static final War3ID ERO_STATUE = War3ID.fromString("I005");
	private static final War3ID BRACER = War3ID.fromString("I006");
	private static final War3ID CIRCLET = War3ID.fromString("I007");
	private static final War3ID GAUNTLETS = War3ID.fromString("I008");
	private static final War3ID ORB_OF_LIGHTNING = War3ID.fromString("I009");
	private static final War3ID JIDANBO_MAUL = War3ID.fromString("I010");
	private static final War3ID CLAWS_OF_ATTACK = War3ID.fromString("I011");
	private static final War3ID SHIHOIN_BOOTS = War3ID.fromString("I012");
	private static final War3ID BOOTS_OF_SPEED = War3ID.fromString("I013");
	private static final War3ID GLOVES_OF_HASTE = War3ID.fromString("I014");
	private static final War3ID QUINCY_BOOTS = War3ID.fromString("I015");
	private static final War3ID ROBE_OF_MAGI = War3ID.fromString("I016");
	private static final War3ID BELT_OF_STR = War3ID.fromString("I017");
	private static final War3ID BRACER_RECIPE = War3ID.fromString("I018");
	private static final War3ID PERSEVERANCE = War3ID.fromString("I019");
	private static final War3ID RING_OF_HEALTH = War3ID.fromString("I020");
	private static final War3ID VOID_STONE = War3ID.fromString("I021");

	private static List<MeleeUIMobileShop.Candidate> candidatesFrom(final Map<War3ID, String> names) {
		final List<MeleeUIMobileShop.Candidate> out = new ArrayList<>();
		for (final Map.Entry<War3ID, String> entry : names.entrySet()) {
			out.add(new MeleeUIMobileShop.Candidate(entry.getKey(), MeleeUIMobileShop.key(entry.getValue())));
		}
		out.sort(Comparator.comparingInt((MeleeUIMobileShop.Candidate c) -> c.matchKey.length()).reversed());
		return out;
	}

	@Test
	public void canonicalNameStripsShopAndPriceTagsPreservingPlus() {
		assertEquals("Ring of Health", MeleeUIMobileShop.canonicalName("Ring of Health (shop)"));
		assertEquals("Heart of the Bount", MeleeUIMobileShop.canonicalName("Heart of the Bount - 2500"));
		assertEquals("Hell Crusher", MeleeUIMobileShop.canonicalName("|cffffcc00Hell Crusher|r -17500"));
		assertEquals("Tome of Strength +2", MeleeUIMobileShop.canonicalName("Tome of Strength +2"));
		assertEquals(MeleeUIMobileShop.key("Bracer (shop)"), MeleeUIMobileShop.key("Bracer"));
	}

	@Test
	public void matchComponentsHandlesBleachVsOnePieceAndDotaTips() {
		final Map<War3ID, String> names = new HashMap<>();
		names.put(MAXIMILLIAN, "Maximillian - 11400");
		names.put(HEART_OF_BOUNT, "Heart of the Bount - 2500");
		names.put(ELBAFS_REAVER, "Elbaf's Reaver (shop)");
		names.put(VITALITY_BOOSTER, "Vitality Booster (shop)");
		names.put(ERO_STATUE, "Ero Statue (shop)");
		names.put(BRACER, "Bracer (shop)");
		names.put(CIRCLET, "Circlet of Nobility (shop)");
		names.put(GAUNTLETS, "Gauntlets of Strength (shop)");
		names.put(ORB_OF_LIGHTNING, "Orb of Lightning - 1100");
		names.put(JIDANBO_MAUL, "Jidanbo's Maul (shop)");
		names.put(CLAWS_OF_ATTACK, "Claws of Attack (shop)");
		names.put(SHIHOIN_BOOTS, "Shihoin's Boots (shop)");
		names.put(BOOTS_OF_SPEED, "Boots of Speed (shop)");
		names.put(GLOVES_OF_HASTE, "Gloves of Haste (shop)");
		names.put(QUINCY_BOOTS, "Boots of the Quincy (shop)");
		names.put(ROBE_OF_MAGI, "Robe of the Magi (shop)");
		names.put(BELT_OF_STR, "Belt of Giant Strength (shop)");
		names.put(BRACER_RECIPE, "Bracer Recipe");
		final List<MeleeUIMobileShop.Candidate> candidates = candidatesFrom(names);

		assertEquals(Arrays.asList(HEART_OF_BOUNT, ERO_STATUE),
				MeleeUIMobileShop.matchComponents("Gives stats.\n\nRequires:\nHeart of the Bount (level 4 shop)\nEro Statue",
						MAXIMILLIAN, MeleeUIMobileShop.key(names.get(MAXIMILLIAN)), candidates));

		assertEquals(Arrays.asList(CIRCLET, GAUNTLETS),
				MeleeUIMobileShop.matchComponents("Requires:\nCirclet of Nobility\nGauntlet of Strength", BRACER,
						MeleeUIMobileShop.key(names.get(BRACER)), candidates));

		assertEquals(Arrays.asList(JIDANBO_MAUL, CLAWS_OF_ATTACK),
				MeleeUIMobileShop.matchComponents("Requires:\n Jidanbou's Maul \n Claws of Attack", ORB_OF_LIGHTNING,
						MeleeUIMobileShop.key(names.get(ORB_OF_LIGHTNING)), candidates));

		assertEquals(Arrays.asList(BOOTS_OF_SPEED, GLOVES_OF_HASTE, QUINCY_BOOTS),
				MeleeUIMobileShop.matchComponents(
						"Gives move speed.\nDoes not stack with Boots of Speed\n\nRequires:\nBoots of Speed\n"
								+ "Gloves of Haste\n Boots of the Quincy\n  |c00fffc01or|r\n Robe of the Magi\n"
								+ "  |c00fffc01or|r\n Belt of Giant Strength\n",
						SHIHOIN_BOOTS, MeleeUIMobileShop.key(names.get(SHIHOIN_BOOTS)), candidates));

		assertEquals(Arrays.asList(GAUNTLETS, GAUNTLETS, BRACER_RECIPE),
				MeleeUIMobileShop.matchComponents("Requires:\n2x Gauntlets of Strength\nBracer Recipe", BRACER,
						MeleeUIMobileShop.key(names.get(BRACER)), candidates));
	}

	@Test
	public void collectMissingQueuesPaidCombineOnlyAfterIngredientsAreHeld() {
		final Map<War3ID, String> rawNames = new HashMap<>();
		rawNames.put(MAXIMILLIAN, "Maximillian - 11400");
		rawNames.put(HEART_OF_BOUNT, "Heart of the Bount - 2500");
		rawNames.put(ELBAFS_REAVER, "Elbaf's Reaver (shop)");
		rawNames.put(VITALITY_BOOSTER, "Vitality Booster (shop)");
		rawNames.put(ERO_STATUE, "Ero Statue (shop)");

		final Map<War3ID, Integer> costs = new HashMap<>();
		costs.put(MAXIMILLIAN, 11400);
		costs.put(HEART_OF_BOUNT, 2500);
		costs.put(ELBAFS_REAVER, 4200);
		costs.put(VITALITY_BOOSTER, 1100);
		costs.put(ERO_STATUE, 2400);

		final Map<War3ID, List<War3ID>> components = new HashMap<>();
		components.put(MAXIMILLIAN, Arrays.asList(HEART_OF_BOUNT, ERO_STATUE));
		components.put(HEART_OF_BOUNT, Arrays.asList(ELBAFS_REAVER, VITALITY_BOOSTER));

		final Set<War3ID> visiting = new HashSet<>();
		final List<War3ID> orderEmpty = new ArrayList<>();
		MeleeUIMobileShop.collectMissing(MAXIMILLIAN, new HashMap<String, Integer>(), orderEmpty, visiting, 0, null,
				components, ware -> MeleeUIMobileShop.key(rawNames.get(ware)), ware -> false,
				(ware, parts) -> MeleeUIMobileShop.needsCombinePurchase(rawNames.get(ware), costs.get(ware), parts,
						part -> false));
		assertEquals(Arrays.asList(ELBAFS_REAVER, VITALITY_BOOSTER, ERO_STATUE), orderEmpty);

		final Map<String, Integer> heldIngredients = new HashMap<>();
		heldIngredients.put(MeleeUIMobileShop.key("Elbaf's Reaver"), 1);
		heldIngredients.put(MeleeUIMobileShop.key("Vitality Booster"), 1);
		final List<War3ID> orderReadyCombine = new ArrayList<>();
		MeleeUIMobileShop.collectMissing(MAXIMILLIAN, heldIngredients, orderReadyCombine, visiting, 0, null, components,
				ware -> MeleeUIMobileShop.key(rawNames.get(ware)), ware -> false,
				(ware, parts) -> MeleeUIMobileShop.needsCombinePurchase(rawNames.get(ware), costs.get(ware), parts,
						part -> false));
		assertEquals(Arrays.asList(HEART_OF_BOUNT, ERO_STATUE), orderReadyCombine);

		final Map<String, Integer> heldCombined = new HashMap<>();
		heldCombined.put(MeleeUIMobileShop.key("Heart of the Bount"), 1);
		heldCombined.put(MeleeUIMobileShop.key("Ero Statue"), 1);
		final List<War3ID> orderComplete = new ArrayList<>();
		MeleeUIMobileShop.collectMissing(MAXIMILLIAN, heldCombined, orderComplete, visiting, 0, null, components,
				ware -> MeleeUIMobileShop.key(rawNames.get(ware)), ware -> false,
				(ware, parts) -> MeleeUIMobileShop.needsCombinePurchase(rawNames.get(ware), costs.get(ware), parts,
						part -> false));
		assertTrue(orderComplete.isEmpty());
	}

	@Test
	public void needsCombinePurchaseSkipsDotaAutoCombineAndExplicitRecipeChildren() {
		assertTrue(MeleeUIMobileShop.needsCombinePurchase("Perseverance (shop)", 0,
				Arrays.asList(RING_OF_HEALTH, VOID_STONE), ware -> false));
		assertFalse(MeleeUIMobileShop.needsCombinePurchase("Perseverance", 1750,
				Arrays.asList(RING_OF_HEALTH, VOID_STONE), ware -> false));
		assertFalse(MeleeUIMobileShop.needsCombinePurchase("Bracer", 525,
				Arrays.asList(CIRCLET, GAUNTLETS, BRACER_RECIPE), ware -> BRACER_RECIPE.equals(ware)));
	}
}
