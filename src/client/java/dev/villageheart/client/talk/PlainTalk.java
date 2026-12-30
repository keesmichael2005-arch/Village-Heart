package dev.villageheart.client.talk;

import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.world.entity.npc.villager.Villager;

/** Talking on Minecraft's own villager model (#162), when no resource pack animates it: it nods, sways and lifts its arms. */
@Environment(EnvType.CLIENT)
public final class PlainTalk {
	private record Voice(UUID villager, float loud) {}

	private static final RenderStateDataKey<Voice> VOICE = RenderStateDataKey.create(() -> "villageheart:voice");
	private static final boolean EMF = FabricLoader.getInstance().isModLoaded("entity_model_features");

	private PlainTalk() {}

	public static void extract(Villager v, VillagerRenderState state) {
		float l = ClientTalk.loudness(v.getUUID());
		state.setData(VOICE, l > 0 ? new Voice(v.getUUID(), l) : null);
	}

	public static void pose(VillagerModel model, VillagerRenderState state) {
		Voice v = state.getData(VOICE);
		if (v == null || EMF && EmfTalk.animates(model)) return; // the hook in EmfTalk moves that one
		ModelPart root = model.root();
		TalkMoves.apply(name -> root.hasChild(name) ? root.getChild(name) : null, v.villager(), v.loud());
	}
}
