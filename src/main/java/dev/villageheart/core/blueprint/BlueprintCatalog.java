package dev.villageheart.core.blueprint;

import java.util.ArrayList;
import java.util.List;

/**
 * Which plans the Blueprint Book and the Builder's Table show. Stock fixtures stay in {@link Blueprints} for tests and
 * in-progress jobs on old saves; players only see the village's own plans.
 */
public final class BlueprintCatalog {
	private BlueprintCatalog() {}

	public static BlueprintGroup groupOf(Blueprint bp) {
		return switch (bp.id()) {
			case "farm_plot", "hunting_grove" -> BlueprintGroup.PRODUCTION;
			case "wall_segment", "gate", "lamp_post", "watchtower" -> BlueprintGroup.DEFENCE;
			default -> BlueprintGroup.BUILDINGS;
		};
	}

	/** Empty: a new village has no plans until someone saves one. */
	public static List<Blueprint> in(BlueprintGroup group) {
		return in(group, List.of());
	}

	public static List<Blueprint> in(BlueprintGroup group, List<Blueprint> villagePlans) {
		List<Blueprint> out = new ArrayList<>();
		for (Blueprint bp : villagePlans) if (groupOf(bp) == group) out.add(bp);
		return List.copyOf(out);
	}

	public static List<Blueprint> visible(List<PlayerPlan> saved) {
		List<Blueprint> out = new ArrayList<>();
		for (PlayerPlan p : saved) out.add(PlayerBlueprintCapture.toBlueprint(p));
		return List.copyOf(out);
	}
}
