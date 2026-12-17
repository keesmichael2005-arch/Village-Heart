package dev.villageheart.core.mine;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.job.ToolTier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The tables against literal numbers copied from DESIGN section 5.3 (not derived from the code under test). */
class HaulTableTest {
	// M26 H4: the stone counts are 1.5x DESIGN 5.3's first numbers (HIGH 16 -> 24, MID 12 -> 18, DEEP 12 -> 18): a 10-worker payroll needs more to sell.
	private static HaulEntry e(String id, int n, double p) { return new HaulEntry("minecraft:" + id, n, p, Optional.empty()); }

	@Test
	void highTableMatchesDesign() {
		assertEquals(List.of(e("cobblestone", 24, 1), e("coal", 2, 1), e("raw_copper", 1, 1), e("raw_iron", 1, 0.30)),
				HaulTable.entries(DepthBand.HIGH));
	}

	@Test
	void midTableMatchesDesign() {
		assertEquals(List.of(e("cobblestone", 18, 1), e("coal", 2, 1), e("raw_copper", 2, 1), e("raw_iron", 2, 1),
				e("redstone", 4, 0.20), e("lapis_lazuli", 4, 0.10)), HaulTable.entries(DepthBand.MID));
	}

	@Test
	void deepTableMatchesDesign() {
		assertEquals(List.of(e("cobbled_deepslate", 18, 1), e("coal", 1, 1), e("raw_iron", 3, 1), e("redstone", 4, 0.30),
				e("lapis_lazuli", 4, 0.20), e("raw_gold", 1, 0.20),
				new HaulEntry("minecraft:diamond", 1, 0.02, Optional.of(ToolTier.IRON))), HaulTable.entries(DepthBand.DEEP));
	}

	@Test
	void aRollAlwaysHoldsEveryFixedEntryWithItsCount() {
		for (DepthBand b : DepthBand.values()) {
			for (ToolTier t : ToolTier.values()) {
				for (int i = 0; i < 200; i++) {
					Map<String, Integer> roll = HaulTable.roll(b, t, HaulRng.forHaul(7, UUID.randomUUID(), i));
					for (HaulEntry en : HaulTable.entries(b)) {
						// #37: a wooden pickaxe does not get the fixed copper and iron; every entry a pickaxe may get is there in full
						if (en.fixed() && HaulTable.allows(en, t)) assertEquals(en.count(), roll.get(en.itemId()), b + " " + t + " " + en.itemId());
						if (en.fixed() && !HaulTable.allows(en, t)) assertNull(roll.get(en.itemId()), b + " " + t + " " + en.itemId());
					}
					roll.values().forEach(n -> assertTrue(n > 0, "zero counts are left out"));
				}
			}
		}
	}

	@Test
	void expectedIsFixedPlusChanceTimesCount() {
		Map<String, Double> high = HaulTable.expected(DepthBand.HIGH, ToolTier.STONE);
		assertEquals(Map.of("minecraft:cobblestone", 24.0, "minecraft:coal", 2.0, "minecraft:raw_copper", 1.0, "minecraft:raw_iron", 0.3), high);
		Map<String, Double> deepStone = HaulTable.expected(DepthBand.DEEP, ToolTier.STONE);
		assertEquals(0.0, deepStone.get("minecraft:diamond"));
		assertEquals(1.2, deepStone.get("minecraft:redstone"), 1e-12);
		assertEquals(0.8, deepStone.get("minecraft:lapis_lazuli"), 1e-12);
		assertEquals(0.02, HaulTable.expected(DepthBand.DEEP, ToolTier.IRON).get("minecraft:diamond"), 1e-12);
		assertEquals(0.02, HaulTable.expected(DepthBand.DEEP, ToolTier.NETHERITE).get("minecraft:diamond"), 1e-12);
		assertEquals(0.0, HaulTable.expected(DepthBand.DEEP, ToolTier.GOLD).get("minecraft:diamond"));
	}

	@Test
	void expectedKeepsTheTableOrder() {
		assertEquals(List.of("minecraft:cobblestone", "minecraft:coal", "minecraft:raw_copper", "minecraft:raw_iron"),
				new ArrayList<>(HaulTable.expected(DepthBand.HIGH, ToolTier.WOOD).keySet()));
	}

	// ---- #37 (Kees, 2026-12-18): a wooden pickaxe mines only the stone and coal bands ----

	private static final java.util.Set<String> STONE_AND_COAL = java.util.Set.of("minecraft:cobblestone", "minecraft:cobbled_deepslate", "minecraft:coal");

	@Test
	void aWoodenPickaxeGetsOnlyStoneAndCoal() {
		for (DepthBand b : DepthBand.values()) {
			for (long seed = 0; seed < 300; seed++) {
				Map<String, Integer> got = HaulTable.roll(b, ToolTier.WOOD, new java.util.Random(seed));
				for (String id : got.keySet()) assertTrue(STONE_AND_COAL.contains(id), b + " gave a wooden pickaxe " + id);
				assertFalse(got.isEmpty(), "the stone is still there");
			}
			for (var e : HaulTable.expected(b, ToolTier.WOOD).entrySet()) {
				if (!STONE_AND_COAL.contains(e.getKey())) assertEquals(0.0, e.getValue(), b + " expects " + e.getKey() + " from wood");
			}
		}
		assertEquals(24.0, HaulTable.expected(DepthBand.HIGH, ToolTier.WOOD).get("minecraft:cobblestone"));
		assertEquals(2.0, HaulTable.expected(DepthBand.HIGH, ToolTier.WOOD).get("minecraft:coal"));
	}

	@Test
	void aStonePickaxeStillGetsTheOres() {
		assertEquals(2.0, HaulTable.expected(DepthBand.MID, ToolTier.STONE).get("minecraft:raw_iron"));
		assertEquals(1.0, HaulTable.expected(DepthBand.HIGH, ToolTier.STONE).get("minecraft:raw_copper"));
	}

	@Test
	void woodDrawsTheSameNumbersAsStone() {
		// every chance entry still draws one number, so the n-th haul of a wooden and a stone pickaxe share their stone and coal
		for (DepthBand b : DepthBand.values()) {
			var wood = new java.util.Random(7);
			var stone = new java.util.Random(7);
			HaulTable.roll(b, ToolTier.WOOD, wood);
			HaulTable.roll(b, ToolTier.STONE, stone);
			assertEquals(stone.nextLong(), wood.nextLong(), b + ": the generators are in step");
		}
	}
}
