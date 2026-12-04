package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.TimeZone;

/**
 * When a game started by the wall clock of the machine that started it, and how far that machine's local time was
 * ahead of UTC: the dates scripts read (Lua os.date and os.time) count on from it with the game's time. It is chosen
 * once, when the game starts, and then kept in the replay, sent to the other players of a LAN game and saved with the
 * game, so every machine and every replay of the game sees the same dates.
 */
public final class CGameStartTime {
	/** The start every game had before it was kept: 2023-11-14 22:13:20 UTC. */
	public static final CGameStartTime BEFORE_KEPT = new CGameStartTime(1_700_000_000L, 0);
	/** Fixes the start, so that test runs repeat: seconds since 1970, or a time like 2026-12-01T12:00:00Z. */
	public static final String START_PROPERTY = "warsmash.startTime";
	/** Fixes the local time's offset from UTC, in seconds; without it the offset is the machine's at the start. */
	public static final String ZONE_PROPERTY = "warsmash.timeZoneOffset";

	private final long seconds;
	private final int zoneOffsetSeconds;

	public CGameStartTime(final long seconds, final int zoneOffsetSeconds) {
		this.seconds = seconds;
		this.zoneOffsetSeconds = zoneOffsetSeconds;
	}

	/** The start of a game that starts now on this machine. */
	public static CGameStartTime now() {
		return at(System.currentTimeMillis(), TimeZone.getDefault());
	}

	public static CGameStartTime at(final long epochMillis, final TimeZone zone) {
		return new CGameStartTime(Math.floorDiv(epochMillis, 1000L), zone.getOffset(epochMillis) / 1000);
	}

	/** {@link #now()}, unless the properties fix the start or its zone. */
	public static CGameStartTime chosen() {
		final CGameStartTime now = now();
		final String start = System.getProperty(START_PROPERTY);
		final Integer zone = Integer.getInteger(ZONE_PROPERTY);
		final long seconds = (start == null) || start.isEmpty() ? now.seconds : parseSeconds(start);
		return new CGameStartTime(seconds, zone != null ? zone : now.zoneOffsetSeconds);
	}

	static long parseSeconds(final String text) {
		try {
			return Long.parseLong(text.trim());
		}
		catch (final NumberFormatException e) {
			try {
				return Instant.parse(text.trim()).getEpochSecond();
			}
			catch (final DateTimeParseException e2) {
				throw new IllegalArgumentException(START_PROPERTY + " is neither seconds nor a UTC time: " + text, e2);
			}
		}
	}

	/** Seconds since 1970, UTC. */
	public long getSeconds() {
		return this.seconds;
	}

	public int getZoneOffsetSeconds() {
		return this.zoneOffsetSeconds;
	}

	/** The wall clock of the game after this many seconds of game time, in seconds since 1970 (UTC). */
	public long secondsAfter(final double gameSeconds) {
		return this.seconds + (long) gameSeconds;
	}

	@Override
	public boolean equals(final Object obj) {
		if (!(obj instanceof CGameStartTime)) {
			return false;
		}
		final CGameStartTime other = (CGameStartTime) obj;
		return (this.seconds == other.seconds) && (this.zoneOffsetSeconds == other.zoneOffsetSeconds);
	}

	@Override
	public int hashCode() {
		return Long.hashCode(this.seconds) * 31 + this.zoneOffsetSeconds;
	}

	@Override
	public String toString() {
		return Instant.ofEpochSecond(this.seconds) + (this.zoneOffsetSeconds >= 0 ? " +" : " ")
				+ this.zoneOffsetSeconds + " s";
	}
}
