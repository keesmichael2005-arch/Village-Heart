package dev.villageheart.building;

import dev.villageheart.core.Balance;
import dev.villageheart.core.building.AreaCounter;
import dev.villageheart.core.building.AreaCounter.AreaCount;
import dev.villageheart.core.building.BuildingRequirements;
import dev.villageheart.core.building.BuildingRules.SiteFacts;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.building.ShaftScanner;
import dev.villageheart.core.building.ShaftScanner.ShaftSurvey;
import dev.villageheart.core.ranch.PenFacts;
import dev.villageheart.core.ranch.PenScanner;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.Pos;
import dev.villageheart.room.LevelBlockView;
import dev.villageheart.worker.ranch.PenAnimals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Glue for the outdoor site surveys: the pure scanners run over a {@link LevelBlockView}; armor stands and penned animals are entities. */
final class SiteSurveys {
	private SiteSurveys() {}

	/** @param notLoaded the survey reached an unloaded area (no verdict this time) */
	record Survey(SiteFacts facts, @Nullable Pos notLoaded, @Nullable ShaftScanner.ShaftDepth depth, @Nullable PenScanner.PenScan pen) {
		Survey(SiteFacts facts, @Nullable Pos notLoaded) { this(facts, notLoaded, null, null); }
	}

	static Survey survey(ServerLevel level, BuildingType type, Pos here, Direction facing) {
		LevelBlockView view = new LevelBlockView(level);
		switch (type) {
			case MINESHAFT -> {
				ShaftSurvey s = ShaftScanner.scan(view, here);
				return new Survey(new SiteFacts(s.depth(), s.rails(), s.lights(), 0, 0, 0), s.notLoaded(), s.shaftDepth(), null);
			}
			case CHOPPING_FLAG -> {
				return new Survey(new SiteFacts(0, 0, 0, 0, 0, 0), null);
			}
			case TRAINING_YARD -> {
				AreaCount c = AreaCounter.count(view, here, Balance.TRAINING_YARD_RADIUS, BuildingRequirements.TARGET);
				return new Survey(new SiteFacts(0, 0, 0, 0, c.n(), armorStands(level, here)), c.notLoaded());
			}
			case PEN -> {
				PenScanner.PenScan scan = PenScanner.scan(view, here, Dir.valueOf(facing.name()));
				if (scan.notLoaded() != null) return new Survey(SiteFacts.ofPen(PenFacts.notFenced()), scan.notLoaded());
				PenFacts facts = scan.fencedIn() ? new PenFacts(true, scan.area(), PenAnimals.count(level, scan)) : PenFacts.notFenced();
				return new Survey(SiteFacts.ofPen(facts), null, null, scan);
			}
			default -> throw new IllegalArgumentException(type + " is not an outdoor site");
		}
	}

	/** Armor stands within the yard radius of the marker block centre. */
	static int armorStands(ServerLevel level, Pos here) {
		BlockPos pos = new BlockPos(here.x(), here.y(), here.z());
		Vec3 centre = Vec3.atCenterOf(pos);
		double r2 = (double) Balance.TRAINING_YARD_RADIUS * Balance.TRAINING_YARD_RADIUS;
		return level.getEntitiesOfClass(ArmorStand.class, new AABB(pos).inflate(Balance.TRAINING_YARD_RADIUS),
				e -> e.distanceToSqr(centre) <= r2).size();
	}
}
