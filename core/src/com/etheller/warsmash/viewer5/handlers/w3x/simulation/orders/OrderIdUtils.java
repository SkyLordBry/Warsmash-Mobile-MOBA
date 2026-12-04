package com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders;

import java.util.Locale;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.Log;

public class OrderIdUtils {
	private static final Map<Integer, String> orderIdToString = new HashMap<>();
	private static final Map<String, Integer> stringToOrderId = new HashMap<>();
	// Measured on 1.29: OrderId2String gives null for these, OrderId("stunned") is 0.
	private static final Set<Integer> NO_STRING = new HashSet<>(
			Arrays.asList(OrderIds.stunned, OrderIds.skillmenu, OrderIds.smartvariant));

	static {
		for (final Field field : OrderIds.class.getDeclaredFields()) {
			final String name = field.getName();
			try {
				final Object value = field.get(null);
				if ((value instanceof Integer) && !NO_STRING.contains(value)) {
					final Integer orderId = (Integer) value;
					orderIdToString.put(orderId, name);
					stringToOrderId.put(name, orderId);
				}
			}
			catch (final IllegalArgumentException e) {
				Log.error(e);
			}
			catch (final IllegalAccessException e) {
				Log.error(e);
			}
		}
	}

	public static int getOrderId(final String orderIdString) {
		final Integer orderId = stringToOrderId.get(orderIdString.toLowerCase(Locale.ROOT));
		if (orderId == null) {
			return 0;
		}
		return orderId;
	}

	/** A name the game has no built-in order id for; the lookup is exact apart from the case, as for the built-in names. */
	public static boolean isBuiltInName(final String orderString) {
		return (orderString != null) && stringToOrderId.containsKey(orderString.toLowerCase(Locale.ROOT));
	}

	/**
	 * The name of a map's own order (an ability's order string field), or null when the field is empty or holds a
	 * built-in name. Field values come out of text files and may carry line ends.
	 */
	public static String customOrderName(final String fieldValue) {
		if (fieldValue == null) {
			return null;
		}
		final String name = fieldValue.trim().toLowerCase(Locale.ROOT);
		if (name.isEmpty() || stringToOrderId.containsKey(name)) {
			return null;
		}
		return name;
	}

	/**
	 * The id a map's own order name has in every game, so that an ability can know its id from its data alone. It
	 * stays above the built-in ids.
	 */
	public static int customOrderId(final String customOrderName) {
		int hash = 0x811C9DC5;
		for (int i = 0; i < customOrderName.length(); i++) {
			hash = (hash ^ customOrderName.charAt(i)) * 0x01000193;
		}
		return 0x40000000 | (hash & 0x3FFFFFFF);
	}

	public static String getStringFromOrderId(final Integer orderId) {
		final String name = orderIdToString.get(orderId);
		// "_" names are placeholders for ids the game has no string for (1.29 OrderId2String gives null)
		if ((name != null) && name.startsWith("_")) {
			return null;
		}
		return name;
	}
}
