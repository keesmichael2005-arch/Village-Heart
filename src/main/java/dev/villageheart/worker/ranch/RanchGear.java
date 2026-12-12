package dev.villageheart.worker.ranch;

import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.job.CampContainers;
import dev.villageheart.worker.pocket.Pockets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The rancher's gear in the Barn chest (#61). The weapon is the job's tool (an axe or a sword, {@code CampTools}); the shears stay in the
 * chest and are worn there, like a camp tool. A cull hits with the weapon's own damage, as a player's hit would (1 + the item's attack
 * damage), and the animal dies and drops its vanilla loot.
 */
public final class RanchGear {
	private RanchGear() {}

	/** A pair of shears in a chest slot. */
	public record Shears(Container container, int slot, ItemStack stack) {}

	/** The rancher's own chest first, else the Barn's chests (a rancher with no chest paired yet). */
	private static List<Container> chests(MinecraftServer server, Villager v) {
		List<Container> own = Pockets.ownContainers(server, v);
		if (!own.isEmpty()) return own;
		Optional<WorkerData> data = WorkerAttachments.get(v);
		if (data.isEmpty()) return List.of();
		List<Container> out = new ArrayList<>();
		CampContainers.of(server, data.get().building()).ifPresent(cs -> cs.forEach(c -> out.add(c.container())));
		return out;
	}

	/** The most worn pair of shears (it is used up first), or empty. */
	public static Optional<Shears> shears(MinecraftServer server, Villager v) {
		Shears best = null;
		for (Container c : chests(server, v)) {
			for (int i = 0; i < c.getContainerSize(); i++) {
				ItemStack s = c.getItem(i);
				if (!s.is(Items.SHEARS)) continue;
				if (best == null || s.getDamageValue() > best.stack().getDamageValue()) best = new Shears(c, i, s);
			}
		}
		return Optional.ofNullable(best);
	}

	/** Wears the shears in place; a pair that breaks leaves the slot empty. */
	public static void wear(ServerLevel level, Shears shears, int damage) {
		ItemStack now = shears.container().getItem(shears.slot());
		if (now.isEmpty() || !now.is(Items.SHEARS)) return;
		now.hurtAndBreak(damage, level, null, item -> { });
		if (now.isEmpty()) shears.container().setItem(shears.slot(), ItemStack.EMPTY);
		shears.container().setChanged();
	}

	/** A player's hit with {@code weapon}: 1 plus the item's main-hand attack damage. */
	public static float damage(ItemStack weapon) {
		double[] sum = {1.0};
		weapon.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> {
			if (mod.operation() == AttributeModifier.Operation.ADD_VALUE && attr.is(Attributes.ATTACK_DAMAGE)) sum[0] += mod.amount();
		});
		return (float) sum[0];
	}
}
