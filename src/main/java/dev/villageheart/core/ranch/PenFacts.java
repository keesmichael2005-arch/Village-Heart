package dev.villageheart.core.ranch;

import java.util.EnumMap;
import java.util.Map;

/**
 * What a Pen survey found (#61).
 *
 * @param fencedIn the ground fill from the pen's fence closed without a gap, within {@code Balance.PEN_MAX_AREA} floor blocks
 * @param area     floor blocks of the pen (0 when it is not fenced in)
 * @param animals  animals standing in the pen, per kind, babies included
 */
public record PenFacts(boolean fencedIn, int area, Map<AnimalKind, Integer> animals) {
	public PenFacts {
		EnumMap<AnimalKind, Integer> copy = new EnumMap<>(AnimalKind.class);
		for (Map.Entry<AnimalKind, Integer> e : animals.entrySet()) if (e.getValue() > 0) copy.put(e.getKey(), e.getValue());
		animals = Map.copyOf(copy);
	}

	public static PenFacts notFenced() { return new PenFacts(false, 0, Map.of()); }

	public int count(AnimalKind k) { return animals.getOrDefault(k, 0); }
}
