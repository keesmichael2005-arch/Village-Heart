package dev.villageheart.client.talk;

import dev.villageheart.VillageHeart;
import dev.villageheart.client.mixin.ModelPartChildren;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.parts.EMFModelPartCustom;

/**
 * The talking on top of a resource pack's own villager animation (#162; Fresh Animations): after Entity Model Features has posed a model, the
 * parts named as in that pack are moved on by {@link TalkMoves}. Loaded only when Entity Model Features is there.
 */
@Environment(EnvType.CLIENT)
public final class EmfTalk {
	private EmfTalk() {}

	static void register() {
		try {
			EMFAnimationApi.registerAnimationHook(new Hook());
		} catch (Exception | LinkageError e) {
			VillageHeart.LOG.error("[talk] Entity Model Features takes no animation hook: with an animation pack villagers talk without moving", e);
		}
	}

	/** Whether a resource pack animates this model: then the hook moves it, and the plain movement stays away. */
	public static boolean animates(EntityModel<?> model) { return EMFAnimationApi.isModelAnimatedByEMF(model); }

	private static final class Hook extends EMFAnimationApi.EMFAnimationHook {
		@Override
		public void onAnimationEnd(AnimationContext c, boolean cancelled) {
			if (c.activeState() == null || c.error() != null) return;
			UUID id = c.activeState().uuid();
			float l = id == null ? 0 : ClientTalk.loudness(id);
			if (l <= 0) return;
			Map<String, ModelPart> parts = new HashMap<>();
			collect(c.animatingModelRoot(), parts, 0);
			TalkMoves.apply(parts::get, id, l);
		}
	}

	/** Every part under {@code part} by its name in the pack, the outermost one of a name first. */
	private static void collect(ModelPart part, Map<String, ModelPart> out, int depth) {
		((ModelPartChildren) (Object) part).villageheart$children().forEach((key, child) -> {
			String name = child instanceof EMFModelPartCustom custom ? custom.id : key;
			out.putIfAbsent(name.startsWith("EMF_") ? name.substring(4) : name, child);
			if (depth < 8) collect(child, out, depth + 1);
		});
	}
}
