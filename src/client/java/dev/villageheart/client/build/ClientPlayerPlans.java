package dev.villageheart.client.build;

import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class ClientPlayerPlans {
	private static List<Blueprint> plans = List.of();

	private ClientPlayerPlans() {}

	public static void accept(List<String> specs) {
		List<Blueprint> next = new ArrayList<>();
		for (String spec : specs) {
			try {
				next.add(PlayerBlueprintCapture.toBlueprint(PlayerBlueprintCapture.decode(spec)));
			} catch (RuntimeException ignored) {
			}
		}
		plans = List.copyOf(next);
	}

	public static List<Blueprint> all() { return plans; }
}
