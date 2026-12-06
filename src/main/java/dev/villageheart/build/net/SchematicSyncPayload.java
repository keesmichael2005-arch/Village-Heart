package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: the placed plans to draw while schematics are on. At most {@link #MAX} sites. */
public record SchematicSyncPayload(List<SchematicSyncPayload.Site> sites) implements CustomPacketPayload {
	public static final int MAX = 256;

	/** The box of one site, both corners inclusive. The server works it out, so the client needs no copy of the plan. */
	public record Site(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

	public static final CustomPacketPayload.Type<SchematicSyncPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "schematic_sync"));
	private static final StreamCodec<ByteBuf, Site> SITE = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Site::minX,
			ByteBufCodecs.VAR_INT, Site::minY,
			ByteBufCodecs.VAR_INT, Site::minZ,
			ByteBufCodecs.VAR_INT, Site::maxX,
			ByteBufCodecs.VAR_INT, Site::maxY,
			ByteBufCodecs.VAR_INT, Site::maxZ,
			Site::new);
	public static final StreamCodec<ByteBuf, SchematicSyncPayload> CODEC = StreamCodec.composite(
			SITE.apply(ByteBufCodecs.list(MAX)), SchematicSyncPayload::sites,
			SchematicSyncPayload::new);

	public SchematicSyncPayload {
		sites = List.copyOf(sites);
	}

	@Override public CustomPacketPayload.Type<SchematicSyncPayload> type() { return TYPE; }
}
