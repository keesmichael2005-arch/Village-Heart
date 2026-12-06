package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.blueprint.PaletteEntry;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture.Packed;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture.PaletteState;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: one whole plan, so the client can draw it. At most a 32×50×32 box: well under the packet limit. */
public record PlanDataPayload(PlayerPlan plan, int rev) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PlanDataPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "plan_data"));

	private static final int MAX_STATE = 512;
	private static final int MAX_STATES = 4096;
	private static final int MAX_CELLS = PlayerBlueprintCapture.SIZE * PlayerBlueprintCapture.SIZE * PlayerBlueprintCapture.HEIGHT;

	public static final StreamCodec<ByteBuf, PlanDataPayload> CODEC = StreamCodec.of(PlanDataPayload::write, PlanDataPayload::read);

	private static void text(ByteBuf buf, String s, int max) { ByteBufCodecs.stringUtf8(max).encode(buf, s); }

	private static String text(ByteBuf buf, int max) { return ByteBufCodecs.stringUtf8(max).decode(buf); }

	private static void number(ByteBuf buf, int n) { ByteBufCodecs.VAR_INT.encode(buf, n); }

	private static int number(ByteBuf buf) { return ByteBufCodecs.VAR_INT.decode(buf); }

	private static int count(ByteBuf buf, int max) {
		int n = number(buf);
		if (n < 0 || n > max) throw new IllegalArgumentException("plan too large: " + n);
		return n;
	}

	private static void write(ByteBuf buf, PlanDataPayload payload) {
		PlayerPlan p = payload.plan();
		text(buf, p.id(), HeartLimits.MAX_ID);
		text(buf, p.name(), HeartLimits.MAX_NAME);
		buf.writeInt(payload.rev());
		for (int n : new int[] {p.base(), p.width(), p.height(), p.depth(), p.anchorX(), p.anchorZ()}) number(buf, n);
		Packed packed = PlayerBlueprintCapture.pack(p);
		number(buf, packed.palette().size());
		for (PaletteState s : packed.palette()) {
			text(buf, s.state(), MAX_STATE);
			buf.writeBoolean(s.kind() != null);
			if (s.kind() != null) {
				text(buf, s.kind().item(), HeartLimits.MAX_ID * 2);
				number(buf, s.kind().pass().ordinal());
				number(buf, s.kind().units());
			}
		}
		number(buf, packed.cells().length);
		for (int cell : packed.cells()) buf.writeInt(cell);
	}

	private static PlanDataPayload read(ByteBuf buf) {
		String id = text(buf, HeartLimits.MAX_ID);
		String name = text(buf, HeartLimits.MAX_NAME);
		int rev = buf.readInt();
		int base = number(buf), width = number(buf), height = number(buf), depth = number(buf), anchorX = number(buf), anchorZ = number(buf);
		int states = count(buf, MAX_STATES);
		List<PaletteState> palette = new ArrayList<>(states);
		PaletteEntry.Pass[] passes = PaletteEntry.Pass.values();
		for (int i = 0; i < states; i++) {
			String state = text(buf, MAX_STATE);
			PlayerPlan.BlockKind kind = null;
			if (buf.readBoolean()) {
				String item = text(buf, HeartLimits.MAX_ID * 2);
				int pass = count(buf, passes.length - 1);
				kind = new PlayerPlan.BlockKind(item, passes[pass], Math.max(1, number(buf)));
			}
			palette.add(new PaletteState(state, kind));
		}
		int[] cells = new int[count(buf, MAX_CELLS)];
		for (int i = 0; i < cells.length; i++) cells[i] = buf.readInt();
		return new PlanDataPayload(
				PlayerBlueprintCapture.unpack(id, name, base, width, height, depth, anchorX, anchorZ, new Packed(palette, cells)), rev);
	}

	@Override public CustomPacketPayload.Type<PlanDataPayload> type() { return TYPE; }
}
