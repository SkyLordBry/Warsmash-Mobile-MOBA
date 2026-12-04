package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.triggers.CItemPool;
import com.etheller.warsmash.parsers.jass.triggers.CUnitPool;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/**
 * The unit and item pool natives that only keep a list of types and weights. Picking from a pool needs a game and is
 * registered with the unit and item natives.
 */
final class PoolNatives extends CommonNatives {
	PoolNatives(final CommonEnvironment environment) {
		super(environment);
	}

	PoolNatives(final JassProgram program, final HandleIdAllocator handleIds) {
		super(program, handleIds);
	}

	@Override
	void register() {
		final HandleJassType unitpoolType = type("unitpool");
		final HandleJassType itempoolType = type("itempool");
		jassProgramVisitor.getJassNativeManager().createNative("CreateUnitPool",
				(arguments, globalScope, triggerScope) -> newHandle(unitpoolType, new CUnitPool()));
		jassProgramVisitor.getJassNativeManager().createNative("DestroyUnitPool",
				(arguments, globalScope, triggerScope) -> {
					release(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitPoolAddUnitType",
				(arguments, globalScope, triggerScope) -> {
					final CUnitPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (pool != null) {
						pool.add(new War3ID(intArg(arguments, 1)), realArg(arguments, 2));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitPoolRemoveUnitType",
				(arguments, globalScope, triggerScope) -> {
					final CUnitPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (pool != null) {
						pool.remove(new War3ID(intArg(arguments, 1)));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateItemPool",
				(arguments, globalScope, triggerScope) -> newHandle(itempoolType, new CItemPool()));
		jassProgramVisitor.getJassNativeManager().createNative("DestroyItemPool",
				(arguments, globalScope, triggerScope) -> {
					release(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ItemPoolAddItemType",
				(arguments, globalScope, triggerScope) -> {
					final CItemPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (pool != null) {
						pool.add(new War3ID(intArg(arguments, 1)), realArg(arguments, 2));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ItemPoolRemoveItemType",
				(arguments, globalScope, triggerScope) -> {
					final CItemPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (pool != null) {
						pool.remove(new War3ID(intArg(arguments, 1)));
					}
					return null;
				});
	}
}
