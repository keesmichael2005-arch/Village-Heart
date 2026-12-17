package dev.villageheart.tavern;

import dev.villageheart.core.Balance;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * What a goer shows at the tavern (#116). Dinner itself is the abstract meal from Storage at {@link Balance#DINNER_TICK}; at the tavern the
 * goer holds one item it ate for {@link Balance#TAVERN_EAT_TICKS}, with the eating sound and crumbs, then puts it away (the hand gets back
 * what it held). Runtime only.
 */
public final class TavernShow {
	private TavernShow() {}

	private record Eating(ItemStack food, ItemStack before, long until) {}

	private static final Map<Villager, Eating> EATING = new WeakHashMap<>();

	static void resetForTests() {
		synchronized (EATING) {
			EATING.clear();
		}
	}

	/** Starts the eating show: the food in the hand. A show already running keeps going. */
	public static void startEating(Villager v, ItemStack food, long now) {
		if (food.isEmpty()) return;
		synchronized (EATING) {
			if (EATING.containsKey(v)) return;
			EATING.put(v, new Eating(food.copyWithCount(1), v.getItemBySlot(EquipmentSlot.MAINHAND).copy(), now + Balance.TAVERN_EAT_TICKS));
		}
		v.setItemSlot(EquipmentSlot.MAINHAND, food.copyWithCount(1));
	}

	/** True while the villager shows eating (tests read it). */
	public static boolean eating(Villager v) {
		synchronized (EATING) {
			return EATING.containsKey(v);
		}
	}

	/** One tick of the show: a bite every few ticks; at the end the food is put away. */
	public static void tick(ServerLevel level, Villager v, long now) {
		Eating e;
		synchronized (EATING) {
			e = EATING.get(v);
		}
		if (e == null) return;
		if (now >= e.until()) {
			stop(v);
			return;
		}
		if ((now + v.getId()) % 4 == 0) {
			level.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.5F,
					0.9F + level.getRandom().nextFloat() * 0.2F);
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, e.food()), v.getX(), v.getEyeY() - 0.2, v.getZ(), 4, 0.15, 0.1, 0.15, 0.05);
		}
	}

	/** Ends the show at once, if one runs: the hand gets back what it held. */
	public static void stop(Villager v) {
		Eating e;
		synchronized (EATING) {
			e = EATING.remove(v);
		}
		if (e != null) v.setItemSlot(EquipmentSlot.MAINHAND, e.before());
	}
}
