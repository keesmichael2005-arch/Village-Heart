package dev.villageheart.appeal;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomContents;
import dev.villageheart.core.room.RoomScan;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * A House's appeal facts (#134), read from the room scan of its House check: the floor cells and their block light, the beds, the
 * {@code #villageheart:decor} blocks in the room or its walls, the {@code #villageheart:decor} entities inside it and the
 * {@code #villageheart:window} blocks in its walls. The rules are in {@code core.appeal}. Server thread only.
 */
public final class HouseAppeal {
	public static final TagKey<Block> DECOR = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "decor"));
	public static final TagKey<Block> WINDOW = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "window"));
	public static final TagKey<EntityType<?>> DECOR_ENTITY = TagKey.create(Registries.ENTITY_TYPE,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "decor"));

	private HouseAppeal() {}

	/**
	 * Called after every House check that was not deferred: a valid House gets its facts from {@code scan}, an invalid one (scan null) loses
	 * its score. Writes the village only when something changed.
	 */
	public static void checked(ServerLevel level, HeartLocation marker, @Nullable RoomScan scan) {
		MinecraftServer server = level.getServer();
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		HouseFacts facts = scan == null || !scan.enclosed() ? null : facts(level, scan);
		AppealBook book = village.get().appeal();
		AppealBook next = facts == null ? book.withoutHouse(marker) : book.withHouse(marker, facts);
		if (next == book) return;
		VillageClaims.data(server).update(v -> {
			if (facts == null) return v.withAppeal(v.appeal().withoutHouse(marker));
			return v.building(marker).isPresent() ? v.withAppeal(v.appeal().withHouse(marker, facts)) : v;
		});
	}

	/** The facts of an enclosed room scan, read from the world now. */
	public static HouseFacts facts(ServerLevel level, RoomScan scan) {
		Set<Long> interior = scan.interior();
		int floor = 0, lit = 0;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (long k : interior) {
			Pos p = Pos.unpack(k);
			minX = Math.min(minX, p.x());
			minY = Math.min(minY, p.y());
			minZ = Math.min(minZ, p.z());
			maxX = Math.max(maxX, p.x());
			maxY = Math.max(maxY, p.y());
			maxZ = Math.max(maxZ, p.z());
			// a floor cell stands on a solid block: the cell below is a wall/floor cell of the room, never another air cell of it
			if (interior.contains(Pos.pack(p.x(), p.y() - 1, p.z()))) continue;
			floor++;
			if (level.getBrightness(LightLayer.BLOCK, at.set(p.x(), p.y(), p.z())) >= Balance.APPEAL_LIT_LEVEL) lit++;
		}
		int beds = scan.count(RoomContents.BED);
		int decor = 0, windows = 0;
		for (Map.Entry<String, List<Pos>> e : scan.contents().entrySet()) {
			Block block = blockOf(e.getKey());
			if (block == null) continue;
			if (block.defaultBlockState().is(DECOR)) decor += e.getValue().size();
			if (block.defaultBlockState().is(WINDOW)) {
				for (Pos p : e.getValue()) if (scan.shell().contains(p.pack()) && besideInterior(interior, p)) windows++;
			}
		}
		if (!interior.isEmpty()) {
			AABB box = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
			for (Entity entity : level.getEntities((Entity) null, box, en -> en.getType().is(DECOR_ENTITY))) {
				if (interior.contains(entity.blockPosition().asLong())) decor++;
			}
		}
		return new HouseFacts(floor, lit, beds, decor, windows);
	}

	/** A wall cell: a horizontal neighbour is an air cell of the room (a floor or roof block has its air cell above or below only). */
	private static boolean besideInterior(Set<Long> interior, Pos p) {
		return interior.contains(Pos.pack(p.x() + 1, p.y(), p.z())) || interior.contains(Pos.pack(p.x() - 1, p.y(), p.z()))
				|| interior.contains(Pos.pack(p.x(), p.y(), p.z() + 1)) || interior.contains(Pos.pack(p.x(), p.y(), p.z() - 1));
	}

	@Nullable
	private static Block blockOf(String contentKey) {
		if (contentKey.startsWith("#")) return null; // a group key (RoomContents), not a block id
		Identifier id = Identifier.tryParse(contentKey);
		return id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
	}
}
