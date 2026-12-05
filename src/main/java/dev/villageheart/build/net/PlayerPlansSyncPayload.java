package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.blueprint.TableSnapshot;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: the village's saved plans for the Blueprint Book. */
public record PlayerPlansSyncPayload(List<Entry> plans) implements CustomPacketPayload {
	public record Entry(String id, String spec) {}

	public static final CustomPacketPayload.Type<PlayerPlansSyncPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "player_plans"));

	private static final StreamCodec<ByteBuf, Entry> ENTRY = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID), Entry::id,
			ByteBufCodecs.stringUtf8(250_000), Entry::spec,
			Entry::new);

	public static final StreamCodec<ByteBuf, PlayerPlansSyncPayload> CODEC = StreamCodec.composite(
			ENTRY.apply(ByteBufCodecs.list(TableSnapshot.MAX_BLUEPRINTS)), PlayerPlansSyncPayload::plans,
			PlayerPlansSyncPayload::new);

	@Override public CustomPacketPayload.Type<PlayerPlansSyncPayload> type() { return TYPE; }
}
