package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.blueprint.PendingBuilds;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: the placed-but-unfinished village plans to draw as faint holograms while the Blueprint Book is held. At most 32. */
public record PendingBuildsPayload(List<PendingBuilds.Entry> builds) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PendingBuildsPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "pending_builds"));

	public static final StreamCodec<ByteBuf, PendingBuildsPayload> CODEC = StreamCodec.of(PendingBuildsPayload::write, PendingBuildsPayload::read);

	public PendingBuildsPayload {
		builds = List.copyOf(builds);
	}

	private static void write(ByteBuf buf, PendingBuildsPayload p) {
		ByteBufCodecs.VAR_INT.encode(buf, p.builds().size());
		for (PendingBuilds.Entry e : p.builds()) {
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).encode(buf, e.planId());
			ByteBufCodecs.VAR_INT.encode(buf, e.x());
			ByteBufCodecs.VAR_INT.encode(buf, e.y());
			ByteBufCodecs.VAR_INT.encode(buf, e.z());
			ByteBufCodecs.VAR_INT.encode(buf, e.rotation());
		}
	}

	private static PendingBuildsPayload read(ByteBuf buf) {
		int n = ByteBufCodecs.VAR_INT.decode(buf);
		if (n < 0 || n > PendingBuilds.MAX) throw new IllegalArgumentException("too many pending builds: " + n);
		List<PendingBuilds.Entry> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			String id = ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).decode(buf);
			int x = ByteBufCodecs.VAR_INT.decode(buf), y = ByteBufCodecs.VAR_INT.decode(buf), z = ByteBufCodecs.VAR_INT.decode(buf);
			out.add(new PendingBuilds.Entry(id, x, y, z, ByteBufCodecs.VAR_INT.decode(buf)));
		}
		return new PendingBuildsPayload(out);
	}

	@Override public CustomPacketPayload.Type<PendingBuildsPayload> type() { return TYPE; }
}
