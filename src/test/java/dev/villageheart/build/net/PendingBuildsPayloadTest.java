package dev.villageheart.build.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.villageheart.core.blueprint.PendingBuilds;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.Test;

class PendingBuildsPayloadTest {
	@Test
	void roundTrips() {
		var payload = new PendingBuildsPayload(List.of(new PendingBuilds.Entry("player:hut", -12, 70, 400, 3), new PendingBuilds.Entry("player:inn", 5, -60, 0, 0)));
		ByteBuf buf = Unpooled.buffer();
		PendingBuildsPayload.CODEC.encode(buf, payload);
		assertEquals(payload, PendingBuildsPayload.CODEC.decode(buf));
		ByteBuf empty = Unpooled.buffer();
		PendingBuildsPayload.CODEC.encode(empty, new PendingBuildsPayload(List.of()));
		assertEquals(List.of(), PendingBuildsPayload.CODEC.decode(empty).builds());
	}

	@Test
	void hostileInputIsRefused() {
		ByteBuf tooMany = Unpooled.buffer();
		ByteBufCodecs.VAR_INT.encode(tooMany, PendingBuilds.MAX + 1);
		assertThrows(RuntimeException.class, () -> PendingBuildsPayload.CODEC.decode(tooMany));
		ByteBuf negative = Unpooled.buffer();
		ByteBufCodecs.VAR_INT.encode(negative, -1);
		assertThrows(RuntimeException.class, () -> PendingBuildsPayload.CODEC.decode(negative));
		ByteBuf badRotation = Unpooled.buffer();
		ByteBufCodecs.VAR_INT.encode(badRotation, 1);
		ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).encode(badRotation, "player:hut");
		for (int n : new int[] {0, 0, 0, 9}) ByteBufCodecs.VAR_INT.encode(badRotation, n);
		assertThrows(RuntimeException.class, () -> PendingBuildsPayload.CODEC.decode(badRotation));
		ByteBuf longId = Unpooled.buffer();
		ByteBufCodecs.VAR_INT.encode(longId, 1);
		ByteBufCodecs.stringUtf8(1000).encode(longId, "j".repeat(HeartLimits.MAX_ID + 1));
		assertThrows(RuntimeException.class, () -> PendingBuildsPayload.CODEC.decode(longId));
	}

	@Test
	void theLargestPacketIsSmall() {
		List<PendingBuilds.Entry> all = new ArrayList<>();
		for (int i = 0; i < PendingBuilds.MAX; i++) all.add(new PendingBuilds.Entry("player:" + "x".repeat(40), Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, 3));
		ByteBuf buf = Unpooled.buffer();
		PendingBuildsPayload.CODEC.encode(buf, new PendingBuildsPayload(all));
		assertEquals(true, buf.readableBytes() < 4096, "packet bytes: " + buf.readableBytes());
	}
}
