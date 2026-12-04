package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Collections;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * The lobby's script phase runs a map's global initializers before there is a game. The natives that need no game
 * (pools, tables, game caches, the window size) are bound there as in the game; one that needs a game reads as
 * nothing instead of failing the initializers, which would leave every later global unset.
 */
class LobbyNativesTest {
	private static final String[] HANDLE_TYPES = { "agent", "event", "player", "widget", "unit", "destructable",
			"item", "ability", "force", "group", "trigger", "triggercondition", "triggeraction", "timer", "location",
			"region", "rect", "boolexpr", "sound", "unitpool", "itempool", "effect", "fogstate", "fogmodifier",
			"dialog", "button", "quest", "questitem", "defeatcondition", "timerdialog", "leaderboard", "multiboard",
			"multiboarditem", "trackable", "texttag", "lightning", "image", "ubersplat", "hashtable", "framehandle",
			"gamecache" };

	private static final String SCRIPT = String.join("\n", //
			"native CreateItemPool takes nothing returns itempool", //
			"native CreateUnitPool takes nothing returns unitpool", //
			"native UnitPoolAddUnitType takes unitpool whichPool, integer unitId, real weight returns nothing", //
			"native InitGameCache takes string campaignFile returns gamecache", //
			"native StoreInteger takes gamecache cache, string missionKey, string key, integer value returns nothing", //
			"native GetStoredInteger takes gamecache cache, string missionKey, string key returns integer", //
			"native InitHashtable takes nothing returns hashtable", //
			"native SaveInteger takes hashtable table, integer parentKey, integer childKey, integer value returns nothing", //
			"native LoadInteger takes hashtable table, integer parentKey, integer childKey returns integer", //
			"native BlzGetLocalClientWidth takes nothing returns integer", //
			"native BlzGetLocalClientHeight takes nothing returns integer", //
			"native GetUnitX takes unit whichUnit returns real", //
			"globals", //
			"    itempool itemPool = CreateItemPool()", //
			"    unitpool unitPool = CreateUnitPool()", //
			"    gamecache cache = InitGameCache(\"lobby.w3v\")", //
			"    hashtable table = InitHashtable()", //
			"    integer width = BlzGetLocalClientWidth()", //
			"    integer height = BlzGetLocalClientHeight()", //
			"    real x = GetUnitX(null)", //
			"    boolean handlesMade = itemPool != null and unitPool != null and cache != null and table != null", //
			"    integer stored = 0", //
			"    integer loaded = 0", //
			"endglobals", //
			"function roundTrip takes nothing returns nothing", //
			"    call StoreInteger(cache, \"m\", \"k\", 7)", //
			"    set stored = GetStoredInteger(cache, \"m\", \"k\")", //
			"    call SaveInteger(table, 1, 2, 9)", //
			"    set loaded = LoadInteger(table, 1, 2)", //
			"endfunction", //
			"");

	@BeforeEach
	void memoryDisk() {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
		CGameCache.reloadAllFromDisk();
	}

	@AfterEach
	void profileDisk() {
		CGameCache.dropUnsaved();
		CGameCache.setDisk(null);
	}

	private static JassProgram lobbyProgram() throws Exception {
		final JassProgram program = new JassProgram();
		for (final String type : HANDLE_TYPES) {
			program.getGlobalScope().registerHandleType(type);
		}
		final HandleIdAllocator handleIds = new HandleIdAllocator();
		new HashtableNatives(program, handleIds).register();
		new PoolNatives(program, handleIds).register();
		CampaignNatives.registerGameCacheStore(program);
		ReforgedInputNatives.registerClientSize(program);
		program.getJassNativeManager().setNoGame(true);
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("lobby.j", program);
		program.initialize();
		return program;
	}

	@Test
	void globalInitializersFindEveryNativeThatNeedsNoGame() throws Exception {
		final JassProgram program = lobbyProgram();
		assertTrue(program.getGlobalScope().getGlobal("handlesMade").visit(BooleanJassValueVisitor.getInstance()));
		assertTrue(program.getGlobalScope().getGlobal("width").visit(IntegerJassValueVisitor.getInstance()) >= 0);
		final Set<String> readAsNothing = program.getJassNativeManager().getNativesCalledWithoutGame();
		assertEquals(Set.of("GetUnitX"), readAsNothing);
		final JassThread thread = program.getGlobalScope().createThread("roundTrip", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		assertEquals(7, program.getGlobalScope().getGlobal("stored").visit(IntegerJassValueVisitor.getInstance()));
		assertEquals(9, program.getGlobalScope().getGlobal("loaded").visit(IntegerJassValueVisitor.getInstance()));
	}
}
