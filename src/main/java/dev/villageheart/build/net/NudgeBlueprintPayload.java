package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;

/** Client to server: lock or nudge the pending site to {@code ground}. */
public record NudgeBlueprintPayload(int hand, BlockPos ground) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<NudgeBlueprintPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "nudge_blueprint"));
	public static final StreamCodec<ByteBuf, NudgeBlueprintPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, NudgeBlueprintPayload::hand,
			BlockPos.STREAM_CODEC, NudgeBlueprintPayload::ground,
			NudgeBlueprintPayload::new);

	@Override public CustomPacketPayload.Type<NudgeBlueprintPayload> type() { return TYPE; }

	public InteractionHand interactionHand() {
		return hand == InteractionHand.OFF_HAND.ordinal() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}
}
