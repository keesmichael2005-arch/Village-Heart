package dev.villageheart.client.talk;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import org.jetbrains.annotations.Nullable;

/**
 * How a talking villager moves (#162), added to the pose it has: the head nods and sways, the brow lifts, the mouth opens, the arms rise, all
 * by the loudness of its voice. Parts the model does not have are left out: Minecraft's own villager has no mouth and no brow.
 */
@Environment(EnvType.CLIENT)
public final class TalkMoves {
	/** How far the head was last nodded for each villager, in radians, and when (client tests read it). */
	private static final Map<UUID, Float> NODDED = new HashMap<>();
	/** Tests: keep {@link #NODDED}. */
	public static boolean record;

	private TalkMoves() {}

	/** The head's last nod for the villager while {@link #record} was on; 0 for one that was never moved. */
	public static float nodded(UUID villager) { return NODDED.getOrDefault(villager, 0F); }

	/** Poses the parts (by their names) for a villager whose voice is {@code l} loud, 0 to 1. */
	static void apply(Function<String, @Nullable ModelPart> parts, UUID villager, float l) {
		if (l <= 0) return;
		float side = (villager.getLeastSignificantBits() & 1) == 0 ? 1 : -1;
		float sway = (float) Math.sin(ClientTalk.seconds() * 5.0) * Math.min(1, l * 2);
		ModelPart head = parts.apply("head"), mouth = parts.apply("mouth"), brow = parts.apply("brow"), nose = parts.apply("nose2"),
				arms = parts.apply("arms"), body = parts.apply("body");
		if (head != null) {
			head.xRot -= 0.22F * l;
			head.zRot += 0.10F * sway * side;
			head.yRot += 0.12F * sway;
			head.y -= 0.5F * l;
			if (record) NODDED.put(villager, 0.22F * l);
		}
		if (mouth != null) {
			mouth.yScale *= 1 + 2.2F * l;
			mouth.xScale *= 1 - 0.25F * l;
		}
		if (brow != null) brow.y -= 0.45F * l;
		if (nose != null) nose.zRot += 0.18F * sway * side;
		if (arms != null) arms.xRot -= 0.35F * l;
		if (body != null) body.zRot += 0.02F * sway;
	}
}
