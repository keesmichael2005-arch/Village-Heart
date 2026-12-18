package dev.villageheart.core.stock;

import static dev.villageheart.core.stock.FakeInventory.site;
import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.room.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M20 (A7): the Storage a builder walks to is the nearest one that holds the item. */
class StockpileNearestHoldingTest {
	private static final Pos ORIGIN = new Pos(0, 0, 0);

	@Test
	void nearestSiteThatHoldsTheItem() {
		FakeInventory near = new FakeInventory().set(0, "bread", 5);
		FakeInventory far = new FakeInventory().set(0, "oak_planks", 40);
		Stockpile<String> s = new Stockpile<>(List.of(site(1, 2, near), site(2, 30, far)));
		assertEquals(new Pos(2, 0, 0), s.nearestHolding(ORIGIN, k -> k.equals("bread")).orElseThrow().anchor());
		assertEquals(new Pos(30, 0, 0), s.nearestHolding(ORIGIN, k -> k.endsWith("_planks")).orElseThrow().anchor());
		assertEquals(new Pos(2, 0, 0), s.nearestHolding(new Pos(100, 0, 0), k -> k.equals("bread")).orElseThrow().anchor(),
				"the only site that holds bread, however far the worker is");
		assertTrue(s.nearestHolding(ORIGIN, k -> k.equals("diamond")).isEmpty());
	}

	@Test
	void nearestWinsWhenBothHold() {
		FakeInventory a = new FakeInventory().set(0, "oak_planks", 1);
		FakeInventory b = new FakeInventory().set(3, "oak_planks", 64);
		Stockpile<String> s = new Stockpile<>(List.of(site(1, 40, a), site(2, 6, b)));
		assertEquals(new Pos(6, 0, 0), s.nearestHolding(ORIGIN, k -> true).orElseThrow().anchor());
		assertEquals(new Pos(40, 0, 0), s.nearestHolding(new Pos(50, 0, 0), k -> true).orElseThrow().anchor());
	}

	@Test
	void emptyStockpileHoldsNothing() {
		assertTrue(new Stockpile<String>(List.of()).nearestHolding(ORIGIN, k -> true).isEmpty());
		assertTrue(new Stockpile<>(List.of(site(1, 1, new FakeInventory()))).nearestHolding(ORIGIN, k -> true).isEmpty());
	}

	/** #113: the chest a guard walks to for its ration is the nearest container (by its own position) that holds food. */
	@Test
	void nearestContainerHoldingIsTheChestNotTheStorage() {
		FakeInventory empty = new FakeInventory();
		FakeInventory bread = new FakeInventory().set(2, "bread", 3);
		Stockpile<String> s = new Stockpile<>(List.of(site(1, 1, empty, bread)));
		assertEquals(new Pos(101, 0, 0), s.nearestContainerHolding(ORIGIN, k -> k.equals("bread"), null).orElseThrow(), "the second chest, not the first");
		assertTrue(s.nearestContainerHolding(ORIGIN, k -> k.equals("diamond"), null).isEmpty());
	}

	/** #113: taking from one container takes from that one only, and never what another holder reserved. */
	@Test
	void withdrawFirstFromTakesFromThatContainerOnly() {
		FakeInventory a = new FakeInventory().set(0, "bread", 5);
		FakeInventory b = new FakeInventory().set(0, "bread", 5);
		Reservations<String> res = new Reservations<>();
		Stockpile<String> s = new Stockpile<>(List.of(site(1, 1, a, b)), res);
		var got = s.withdrawFirstFrom(new Pos(101, 0, 0), k -> k.equals("bread"), k -> 64, 2, null).orElseThrow();
		assertEquals(2, got.count());
		assertEquals(5, a.count(0), "the other chest is untouched");
		assertEquals(3, b.count(0));
		res.set(new java.util.UUID(0, 1), "bread", 8);
		assertTrue(s.withdrawFirstFrom(new Pos(101, 0, 0), k -> k.equals("bread"), k -> 64, 1, new java.util.UUID(0, 2)).isEmpty(), "all reserved by someone else");
	}
}
