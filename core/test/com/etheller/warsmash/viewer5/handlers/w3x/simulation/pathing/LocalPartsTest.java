package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.IntRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.LocalParts;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.Reachability;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.SharedGraph;

/**
 * The parts a question finds without keeping them (when the heap has no room for the cache) must be the parts the
 * cache holds: the answers of a game may not depend on the memory of the device it runs on.
 */
class LocalPartsTest {
	private static final int SIZE = 72;
	private static final float[] COLLISIONS = { 0f, 16f, 32f, 48f };

	private static PathingGrid grid(final Random random, final double density) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		final short[] pathing = new short[SIZE * SIZE];
		for (int i = 0; i < pathing.length; i++) {
			if (random.nextDouble() < density) {
				pathing[i] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
			}
		}
		for (int wall = 0; wall < 3; wall++) {
			final boolean vertical = random.nextBoolean();
			final int at = 8 + random.nextInt(SIZE - 16);
			final int gap = random.nextInt(SIZE - 6);
			for (int i = 0; i < SIZE; i++) {
				if ((i < gap) || (i >= (gap + 2))) {
					pathing[vertical ? ((i * SIZE) + at) : ((at * SIZE) + i)] = (short) (PathingFlags.UNWALKABLE
							| PathingFlags.UNBUILDABLE);
				}
			}
		}
		wpm.setPathing(pathing);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	@Test
	void partsFoundForOneQuestionAreTheParts() throws IOException {
		final Random random = new Random(7);
		final IntRing queue = new IntRing();
		for (int round = 0; round < 24; round++) {
			final PathingGrid grid = grid(random, 0.05 + (random.nextDouble() * 0.2));
			final float collision = COLLISIONS[random.nextInt(COLLISIONS.length)];
			final boolean corners = random.nextBoolean();
			final SharedGraph graph = new SharedGraph();
			final Reachability kept = new Reachability(grid, MovementType.FOOT, collision, corners);
			for (int sample = 0; sample < 6; sample++) {
				final int startX = random.nextInt(kept.width);
				final int startY = random.nextInt(kept.height);
				final int startPart = kept.part(graph, grid, startX, startY);
				final LocalParts local = new LocalParts(grid, MovementType.FOOT, collision, corners);
				assertEquals(startPart != 0, local.open(grid, startX, startY), "open at " + startX + "," + startY);
				if (startPart == 0) {
					continue;
				}
				assertEquals(false, local.flood(grid, queue, startX, startY, -1, -1, -1, -1));
				for (int y = 0; y < kept.height; y++) {
					for (int x = 0; x < kept.width; x++) {
						assertEquals(startPart == kept.part(graph, grid, x, y), local.visited(x, y),
								"in the part of " + startX + "," + startY + " at " + x + "," + y);
					}
				}
				// stopping at a point inside a range gives the same answer as looking after the whole fill
				final int minX = random.nextInt(kept.width);
				final int minY = random.nextInt(kept.height);
				final int maxX = Math.min(kept.width - 1, minX + random.nextInt(4));
				final int maxY = Math.min(kept.height - 1, minY + random.nextInt(4));
				boolean expected = false;
				for (int y = minY; y <= maxY; y++) {
					for (int x = minX; x <= maxX; x++) {
						expected |= startPart == kept.part(graph, grid, x, y);
					}
				}
				final LocalParts stopping = new LocalParts(grid, MovementType.FOOT, collision, corners);
				assertEquals(expected, stopping.flood(grid, queue, startX, startY, minX, maxX, minY, maxY));
			}
		}
	}

	@Test
	void theQueueGrowsPastItsStartAndKeepsItsOrder() {
		final IntRing queue = new IntRing();
		for (int round = 0; round < 3; round++) {
			int next = 0;
			int expected = 0;
			for (int i = 0; i < 20000; i++) {
				queue.add(next++);
				if ((i % 3) == 2) {
					assertEquals(expected++, queue.poll());
				}
			}
			while (!queue.isEmpty()) {
				assertEquals(expected++, queue.poll());
			}
			assertEquals(next, expected);
		}
	}
}
