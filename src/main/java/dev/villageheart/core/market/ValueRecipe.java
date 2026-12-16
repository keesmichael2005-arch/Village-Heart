package dev.villageheart.core.market;

import java.util.List;
import java.util.Objects;

/**
 * One recipe as the valuer sees it (caravans #91): what it makes, how many, and one list of acceptable items per ingredient slot. The glue
 * reads these from the server's recipes; tests write them by hand.
 */
public record ValueRecipe(Kind kind, String output, int count, List<List<String>> slots) {
	/** CRAFT: crafting table and smithing (a craft bonus). SMELT: any furnace or campfire (adds fuel). CUT: the stonecutter (no bonus). */
	public enum Kind { CRAFT, SMELT, CUT }

	public ValueRecipe {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(output, "output");
		if (count < 1) throw new IllegalArgumentException("count must be >= 1: " + count);
		slots = slots.stream().map(List::copyOf).toList();
	}

	/** 2x2 or 3x3 of one single item (an iron block, sandstone, a hay bale): storing goods compactly is not crafting work. */
	public boolean packing() {
		if (kind != Kind.CRAFT || (slots.size() != 4 && slots.size() != 9)) return false;
		String first = null;
		for (List<String> s : slots) {
			if (s.size() != 1) return false;
			if (first == null) first = s.get(0);
			else if (!first.equals(s.get(0))) return false;
		}
		return true;
	}
}
