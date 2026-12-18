package dev.villageheart.core.job;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ToolAllocationTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3), D = new UUID(0, 4);

	private static List<ToolAllocation.Tool<String>> tools() {
		return List.of(new ToolAllocation.Tool<>("iron@3", ToolTier.IRON, 3), new ToolAllocation.Tool<>("stone@0", ToolTier.STONE, 0),
				new ToolAllocation.Tool<>("stone@5", ToolTier.STONE, 5));
	}

	@Test
	void bestToolsGoToTheEarliestHired() {
		Map<UUID, String> m = ToolAllocation.assign(tools(), List.of(A, B, C, D));
		assertEquals("iron@3", m.get(A));
		assertEquals("stone@0", m.get(B));
		assertEquals("stone@5", m.get(C));
		assertNull(m.get(D));
		assertEquals(3, m.size());
	}

	private static ToolAllocation.Tool<String> t(String ref, ToolTier tier, int order, int remaining) {
		return new ToolAllocation.Tool<>(ref, tier, order, remaining);
	}

	@Test
	void aWornToolOfTheSameRankIsGivenOutFirst() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("fresh@0", ToolTier.STONE, 0, 131), t("worn@5", ToolTier.STONE, 5, 10)),
				List.of(A, B));
		assertEquals("worn@5", m.get(A));
		assertEquals("fresh@0", m.get(B));
	}

	@Test
	void aBetterWornToolStillBeatsAFreshLowerOne() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("stone", ToolTier.STONE, 0, 131), t("iron", ToolTier.IRON, 1, 20)), List.of(A, B));
		assertEquals("iron", m.get(A));
	}

	@Test
	void equalRemainingKeepsTheContainerAndSlotOrder() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("b", ToolTier.STONE, 1005, 50), t("a", ToolTier.STONE, 3, 50)), List.of(A, B));
		assertEquals("a", m.get(A));
	}

	@Test
	void theJobsOwnRankBeatsRemaining() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("worn sword", ToolTier.IRON, 0, 5), t("bow", ToolTier.WOOD, 1, 300)), List.of(A, B),
				x -> x.ref().equals("bow") ? 10 : 1);
		assertEquals("bow", m.get(A));
	}

	@Test
	void hugeDurabilityDoesNotOverflow() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("huge", ToolTier.STONE, 0, 2_000_000_000), t("small", ToolTier.STONE, 999_999, 3)),
				List.of(A, B));
		assertEquals("small", m.get(A));
	}

	@Test
	void removingTheFirstWorkerPromotesTheNext() {
		Map<UUID, String> m = ToolAllocation.assign(tools(), List.of(B, C, D));
		assertEquals("iron@3", m.get(B));
		assertEquals("stone@0", m.get(C));
		assertEquals("stone@5", m.get(D));
	}

	@Test
	void tiesAreOrderedByContainerThenSlotAndAreStable() {
		List<ToolAllocation.Tool<String>> a = List.of(new ToolAllocation.Tool<>("late", ToolTier.STONE, 40),
				new ToolAllocation.Tool<>("early", ToolTier.STONE, 4));
		for (int i = 0; i < 5; i++) {
			Map<UUID, String> m = ToolAllocation.assign(a, List.of(A, B));
			assertEquals("early", m.get(A));
			assertEquals("late", m.get(B));
		}
	}

	@Test
	void aHigherRankBeatsAnyTierAndTheOldAssignIsRankedByTier() {
		List<ToolAllocation.Tool<String>> t = List.of(new ToolAllocation.Tool<>("netherite", ToolTier.NETHERITE, 0),
				new ToolAllocation.Tool<>("bow", ToolTier.WOOD, 9), new ToolAllocation.Tool<>("bow2", ToolTier.WOOD, 3));
		Map<UUID, String> ranked = ToolAllocation.assign(t, List.of(A, B, C), tool -> tool.ref().startsWith("bow") ? 100 : tool.tier().ordinal());
		assertEquals("bow2", ranked.get(A)); // equal ranks keep container/slot order
		assertEquals("bow", ranked.get(B));
		assertEquals("netherite", ranked.get(C));
		assertEquals("netherite", ToolAllocation.assign(t, List.of(A)).get(A));
		assertEquals(ToolAllocation.assign(t, List.of(A, B, C)), ToolAllocation.assign(t, List.of(A, B, C), tool -> tool.tier().ordinal()));
	}

	@Test
	void noToolsMeansNoAssignment() {
		assertTrue(ToolAllocation.assign(List.<ToolAllocation.Tool<String>>of(), List.of(A)).isEmpty());
	}

	// ---- #37 (Kees, 2026-12-18): by work speed, gold only when there is nothing else ----

	@Test
	void toolsRankByWorkSpeed() {
		ToolTier[] slowToFast = {ToolTier.WOOD, ToolTier.STONE, ToolTier.COPPER, ToolTier.IRON, ToolTier.DIAMOND, ToolTier.NETHERITE};
		for (int i = 1; i < slowToFast.length; i++) {
			assertTrue(ToolRules.rank(slowToFast[i]) > ToolRules.rank(slowToFast[i - 1]), slowToFast[i] + " ranks above " + slowToFast[i - 1]);
		}
	}

	@Test
	void goldRanksBelowEveryOtherToolAlthoughItIsTheFastest() {
		assertEquals(6.0, ToolRules.multiplier(ToolTier.GOLD), "gold is the fastest tool");
		for (ToolTier t : ToolTier.values()) if (t != ToolTier.GOLD) assertTrue(ToolRules.rank(ToolTier.GOLD) < ToolRules.rank(t), "gold below " + t);
	}

	@Test
	void aWorkerTakesGoldOnlyWhenNoOtherToolIsLeft() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("gold", ToolTier.GOLD, 0, 32), t("wood", ToolTier.WOOD, 1, 59), t("iron", ToolTier.IRON, 2, 250)),
				List.of(A, B, C));
		assertEquals("iron", m.get(A));
		assertEquals("wood", m.get(B), "a wooden tool before the golden one");
		assertEquals("gold", m.get(C), "gold for the one with no other tool");
		assertEquals("gold", ToolAllocation.assign(List.of(t("gold", ToolTier.GOLD, 0, 32)), List.of(A)).get(A), "gold is still a usable tool");
	}

	@Test
	void copperRanksBetweenStoneAndIron() {
		Map<UUID, String> m = ToolAllocation.assign(List.of(t("stone", ToolTier.STONE, 0, 131), t("iron", ToolTier.IRON, 1, 250), t("copper", ToolTier.COPPER, 2, 190)),
				List.of(A, B, C));
		assertEquals(List.of("iron", "copper", "stone"), List.of(m.get(A), m.get(B), m.get(C)));
	}
}
