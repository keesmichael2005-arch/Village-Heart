package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;

/** Client to server: an arrow key moved the locked site one block along x or z. The server checks the new place. */
public record NudgeBlueprintPayload(int hand, int dx, int dz) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<NudgeBlueprintPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "nudge_blueprint"));
	public static final StreamCodec<ByteBuf, NudgeBlueprintPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, NudgeBlueprintPayload::hand,
			ByteBufCodecs.INT, NudgeBlueprintPayload::dx,
			ByteBufCodecs.INT, NudgeBlueprintPayload::dz,
			NudgeBlueprintPayload::new);

	@Override public CustomPacketPayload.Type<NudgeBlueprintPayload> type() { return TYPE; }

	public InteractionHand interactionHand() {
		return hand == InteractionHand.OFF_HAND.ordinal() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}
}
