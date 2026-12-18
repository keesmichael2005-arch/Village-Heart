package dev.villageheart.core.food;

import dev.villageheart.core.Balance;
import java.util.UUID;

/**
 * One villager at dinner. {@code workerIndex} is the hiring order, -1 for a villager without a job. {@code appetite} is its traits' food
 * factor (#132: Glutton x1.2, Light Eater x0.8).
 */
public record Eater(UUID id, boolean child, int hungryDays, int workerIndex, double appetite) {
	public Eater(UUID id, boolean child, int hungryDays, int workerIndex) { this(id, child, hungryDays, workerIndex, 1.0); }

	public int need() { return (int) Math.round((child ? Balance.CHILD_NUTRITION : Balance.ADULT_NUTRITION) * appetite); }
}
