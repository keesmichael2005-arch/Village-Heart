package dev.villageheart.worker.guard;

import dev.villageheart.core.Balance;
import dev.villageheart.core.guard.GearItem;
import dev.villageheart.core.guard.GearSlot;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.stock.StackKey;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.job.CampContainers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * A guard's gear (M18 3.7): reading the numbers of an item from its own components, listing what a guard may take (the Barracks chest and
 * the stockpile), equipping, handing in. Gear is worn on the villager with a guaranteed drop, so a guard that dies drops it intact.
 */
public final class GuardGear {
	public static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Barracks chest slots promised to a guard for its trip: "chestPos#slot" -> guard (two guards never walk for one chestplate). */
	static final Map<String, UUID> CLAIMS = new HashMap<>();

	private GuardGear() {}

	public static void resetForTests() { CLAIMS.clear(); }

	/** True when a guard has already claimed this Barracks slot for the trip it is on. */
	public static boolean isClaimed(net.minecraft.core.BlockPos chest, int slot) {
		return CLAIMS.containsKey(chest.asLong() + "#" + slot);
	}

	/** One thing a guard could take: the planner's numbers and where it really is. */
	record Candidate(GearItem item, StackKey key, BlockPos chest, int chestSlot, Container container) {}

	static EquipmentSlot slotOf(GearSlot s) {
		return switch (s) {
			case WEAPON -> EquipmentSlot.MAINHAND;
			case HEAD -> EquipmentSlot.HEAD;
			case CHEST -> EquipmentSlot.CHEST;
			case LEGS -> EquipmentSlot.LEGS;
			case FEET -> EquipmentSlot.FEET;
		};
	}

	static GearSlot gearSlotOf(EquipmentSlot s) {
		return switch (s) {
			case MAINHAND -> GearSlot.WEAPON;
			case HEAD -> GearSlot.HEAD;
			case CHEST -> GearSlot.CHEST;
			case LEGS -> GearSlot.LEGS;
			case FEET -> GearSlot.FEET;
			default -> null;
		};
	}

	/** #52: a bow's numbers for an archer: it ranks above every sword (an archer takes a bow over a sword), better bows by their enchantments. */
	static final double BOW_BASE = 1000.0;

	/** The gear numbers of a stack, or null when it is no guard gear (swords and head/chest/legs/feet armour only; BODY is for horses). */
	public static GearItem read(ItemStack s, GearItem.Source source, int order) { return read(s, source, order, false); }

	/** As {@link #read(ItemStack, GearItem.Source, int)}; for an {@code archer} a bow is its weapon too (#52), ranked by {@code ArcherRules.bowScore}. */
	public static GearItem read(ItemStack s, GearItem.Source source, int order, boolean archer) {
		if (s.isEmpty()) return null;
		if (s.is(net.minecraft.world.item.Items.BOW)) {
			if (!archer) return null;
			String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
			return new GearItem(id, GearSlot.WEAPON, 0, 0, BOW_BASE + dev.villageheart.core.guard.ArcherRules.bowScore(bow(s, 0)), s.getDamageValue(), s.getMaxDamage(), source, order);
		}
		GearSlot slot = null;
		EquipmentSlot es = null;
		var eq = s.get(DataComponents.EQUIPPABLE);
		if (eq != null) {
			slot = gearSlotOf(eq.slot());
			es = eq.slot();
			if (slot == GearSlot.WEAPON) slot = null;
		}
		if (slot == null && s.is(ItemTags.SWORDS)) {
			slot = GearSlot.WEAPON;
			es = EquipmentSlot.MAINHAND;
		}
		if (slot == null) return null;
		double[] sum = new double[3]; // armor, toughness, attack damage
		s.forEachModifier(es, (attr, mod) -> {
			if (mod.operation() != AttributeModifier.Operation.ADD_VALUE) return;
			if (attr.is(Attributes.ARMOR)) sum[0] += mod.amount();
			else if (attr.is(Attributes.ARMOR_TOUGHNESS)) sum[1] += mod.amount();
			else if (attr.is(Attributes.ATTACK_DAMAGE)) sum[2] += mod.amount();
		});
		String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
		return new GearItem(id, slot, sum[0], sum[1], sum[2], s.getDamageValue(), s.getMaxDamage(), source, order);
	}

	/** #52: a bow's enchantments for {@code ArcherRules}. */
	static dev.villageheart.core.guard.ArcherRules.Bow bow(ItemStack s, int order) {
		int power = 0, punch = 0, flame = 0, other = 0;
		for (var e : s.getEnchantments().entrySet()) {
			var h = e.getKey();
			int lvl = e.getIntValue();
			if (h.is(net.minecraft.world.item.enchantment.Enchantments.POWER)) power += lvl;
			else if (h.is(net.minecraft.world.item.enchantment.Enchantments.PUNCH)) punch += lvl;
			else if (h.is(net.minecraft.world.item.enchantment.Enchantments.FLAME)) flame += lvl;
			else other += lvl;
		}
		double dur = s.getMaxDamage() <= 0 ? 1.0 : Math.max(0.0, 1.0 - (double) s.getDamageValue() / s.getMaxDamage());
		return new dev.villageheart.core.guard.ArcherRules.Bow(power, punch, flame, other, dur, order);
	}

	/** What the guard wears now (WORN). */
	static List<GearItem> worn(Villager g) {
		boolean archer = Guards.isArcher(g);
		List<GearItem> out = new ArrayList<>();
		for (EquipmentSlot es : SLOTS) {
			GearItem it = read(g.getItemBySlot(es), GearItem.Source.WORN, 0, archer);
			if (it != null && it.slot() == gearSlotOf(es)) out.add(it);
		}
		return out;
	}

	static boolean wearsAnything(Villager g) {
		for (EquipmentSlot es : SLOTS) if (!g.getItemBySlot(es).isEmpty()) return true;
		return false;
	}

	/** This guard's own chest only. Another guard's chest is never opened. */
	static List<CampContainers.Chest> chests(MinecraftServer server, Villager g) {
		List<CampContainers.Chest> out = new ArrayList<>();
		for (var owned : dev.villageheart.worker.pocket.Pockets.ownChests(server, g)) {
			out.add(new CampContainers.Chest(owned.pos(), owned.container()));
		}
		return out;
	}

	/** Everything this guard could take: unclaimed Barracks chest slots, then the stockpile minus what others reserved. Orders are unique indexes. */
	static List<Candidate> available(ServerLevel level, Villager g) {
		MinecraftServer server = level.getServer();
		boolean archer = Guards.isArcher(g);
		List<Candidate> out = new ArrayList<>();
		for (var chest : chests(server, g)) {
			Container c = chest.container();
			for (int i = 0; i < c.getContainerSize(); i++) {
				UUID claimed = CLAIMS.get(chest.pos().asLong() + "#" + i);
				if (claimed != null && !claimed.equals(g.getUUID())) continue;
				GearItem it = read(c.getItem(i), GearItem.Source.BARRACKS, out.size(), archer);
				if (it != null) out.add(new Candidate(it, null, chest.pos(), i, c));
			}
		}
		var reservations = Stockpiles.reservations(server);
		for (var total : Stockpiles.snapshot(server).totals()) {
			StackKey key = total.key();
			long others = reservations.reserved(key) - reservations.reservedBy(g.getUUID(), key);
			if (total.count() - others <= 0) continue;
			GearItem it = read(key.toStack(1), GearItem.Source.STOCKPILE, out.size(), archer);
			if (it != null) out.add(new Candidate(it, key, null, -1, null));
		}
		return out;
	}

	/** Puts the stack on the guard (guaranteed drop). The stack it replaces is returned (may be empty). */
	static ItemStack equip(Villager g, EquipmentSlot slot, ItemStack stack) {
		ItemStack old = g.getItemBySlot(slot).copy();
		g.setItemSlot(slot, stack);
		g.setGuaranteedDrop(slot);
		return old;
	}

	/** Moves a stack into the first free slot of the guard's building chests; true when it fit. */
	static boolean putInBarracks(MinecraftServer server, Villager g, ItemStack stack) {
		for (var chest : chests(server, g)) {
			Container c = chest.container();
			for (int i = 0; i < c.getContainerSize(); i++) {
				if (c.getItem(i).isEmpty()) {
					c.setItem(i, stack.copy());
					c.setChanged();
					stack.setCount(0);
					return true;
				}
			}
		}
		return false;
	}

	/** Moves all equipment and carried gear out of the guard: Barracks chest, else Storage, else the ground. */
	public static void returnAll(ServerLevel level, Villager guard) {
		for (EquipmentSlot es : SLOTS) {
			ItemStack s = guard.getItemBySlot(es).copy();
			if (s.isEmpty()) continue;
			guard.setItemSlot(es, ItemStack.EMPTY);
			handIn(level, guard, s);
		}
		var inv = guard.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (read(s, GearItem.Source.WORN, 0, true) == null) continue;
			ItemStack copy = s.copy();
			inv.setItem(i, ItemStack.EMPTY);
			handIn(level, guard, copy);
		}
	}

	/** Barracks chest, else Storage, else dropped at the guard's feet. */
	static void handIn(ServerLevel level, Villager guard, ItemStack s) {
		if (putInBarracks(level.getServer(), guard, s)) return;
		Stockpiles.deposit(level, guard.blockPosition(), s);
		if (!s.isEmpty()) guard.spawnAtLocation(level, s);
	}

	static Optional<BlockPos> nothing() { return Optional.empty(); }

	static boolean lowGear(GearItem it) { return it.durabilityFraction() < Balance.GEAR_MIN_DURABILITY; }
}
