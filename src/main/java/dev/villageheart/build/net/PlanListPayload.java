package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the village's saved plans, without their blocks. The client asks for the blocks of one plan when it needs them
 * ({@link RequestPlanPayload}); {@code rev} says whether what it kept is still that plan.
 */
public record PlanListPayload(List<Summary> plans) implements CustomPacketPayload {
	public static final int MAX_LINES = 48;
	private static final int MAX_LINE = 64;

	public record Summary(String id, String name, int width, int height, int depth, int rev, List<String> materials) {}

	public static final CustomPacketPayload.Type<PlanListPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "plan_list"));

	private static final StreamCodec<ByteBuf, List<String>> LINES = ByteBufCodecs.stringUtf8(MAX_LINE).apply(ByteBufCodecs.list(MAX_LINES));

	private static final StreamCodec<ByteBuf, Summary> SUMMARY = StreamCodec.of((buf, s) -> {
		ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).encode(buf, s.id());
		ByteBufCodecs.stringUtf8(HeartLimits.MAX_NAME).encode(buf, s.name());
		ByteBufCodecs.VAR_INT.encode(buf, s.width());
		ByteBufCodecs.VAR_INT.encode(buf, s.height());
		ByteBufCodecs.VAR_INT.encode(buf, s.depth());
		ByteBufCodecs.INT.encode(buf, s.rev());
		LINES.encode(buf, s.materials());
	}, buf -> new Summary(ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).decode(buf), ByteBufCodecs.stringUtf8(HeartLimits.MAX_NAME).decode(buf),
			ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
			ByteBufCodecs.INT.decode(buf), LINES.decode(buf)));

	public static final StreamCodec<ByteBuf, PlanListPayload> CODEC = StreamCodec.composite(
			SUMMARY.apply(ByteBufCodecs.list(PlayerBlueprintCapture.MAX_PLANS)), PlanListPayload::plans,
			PlanListPayload::new);

	@Override public CustomPacketPayload.Type<PlanListPayload> type() { return TYPE; }
}
