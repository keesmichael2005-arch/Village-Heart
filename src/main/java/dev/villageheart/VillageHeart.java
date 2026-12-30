package dev.villageheart;

import dev.villageheart.block.ModBlocks;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VillageHeart implements ModInitializer {
	public static final String MOD_ID = "villageheart";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		dev.villageheart.build.ModComponents.register();
		ModBlocks.register();
		dev.villageheart.item.ModItems.register();
		dev.villageheart.block.MarkerBlocks.register();
		dev.villageheart.block.JobBlocks.register();
		dev.villageheart.item.ModCreativeTab.register();
		dev.villageheart.worker.ModProfessions.register();
		dev.villageheart.worker.WorkerAttachments.register();
		dev.villageheart.tavern.TavernAttachments.register();
		dev.villageheart.worker.CleanOut.register();
		dev.villageheart.food.DietAttachments.register();
		dev.villageheart.worker.WorkerBrain.register();
		dev.villageheart.worker.guard.Guards.register();
		dev.villageheart.worker.WorkerCommands.register();
		dev.villageheart.market.MarketCommands.register();
		dev.villageheart.market.ItemValueBook.register();
		dev.villageheart.market.Caravans.register();
		dev.villageheart.room.RoomCells.register();
		dev.villageheart.heart.ModMenus.register();
		dev.villageheart.heart.net.HeartNetwork.register();
		dev.villageheart.build.net.BuildNetwork.register();
		dev.villageheart.rank.ContainerProtection.register();
		dev.villageheart.heart.HeartMoves.register(); // #146
		dev.villageheart.heart.HeartMoveCommands.register();
		dev.villageheart.rank.Members.register();
		dev.villageheart.rank.RankCommands.register();
		dev.villageheart.build.BuildCommands.register();
		dev.villageheart.build.Sandbox.register();
		dev.villageheart.build.LegacyBlueprints.register();
		dev.villageheart.build.PendingBuildsSync.register();
		dev.villageheart.world.VillageTicker.register();
		dev.villageheart.world.VillageSystems.register("villageheart:buildings", dev.villageheart.building.BuildingSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:job_reservations", dev.villageheart.worker.JobSiteReservations.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:workers", dev.villageheart.worker.WorkerSystem.INSTANCE);
		dev.villageheart.death.DeathLogSystem.register();
		dev.villageheart.worker.WorkerSystem.register();
		dev.villageheart.worker.Celebrations.register();
		dev.villageheart.world.VillageSystems.register("villageheart:lumber", dev.villageheart.worker.lumber.LumberSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:stockpile", dev.villageheart.stock.StockpileSystem.INSTANCE);
		dev.villageheart.worker.job.AwayTrips.register();
		dev.villageheart.world.VillageSystems.register("villageheart:miner", dev.villageheart.worker.mine.MinerSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:self_craft", dev.villageheart.worker.gear.SelfCraftSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:builds", dev.villageheart.build.BuildSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:dinner", dev.villageheart.food.DinnerSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:tavern_music", dev.villageheart.tavern.TavernMusicSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:people", dev.villageheart.people.PeopleSystem.INSTANCE); // #132
		dev.villageheart.people.PeopleHooks.register();
		dev.villageheart.world.VillageSystems.register("villageheart:needs", dev.villageheart.needs.NeedsSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:wages", dev.villageheart.economy.WageSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:kitchen", dev.villageheart.worker.cook.KitchenSystem.INSTANCE);
		dev.villageheart.tier.Tiers.register();
		dev.villageheart.appeal.VillageAppeal.register(); // #134: Houses scored again at dawn, the outdoors surveyed
		dev.villageheart.mood.Moods.register(); // #133: after pay and appeal
		dev.villageheart.growth.Growth.register(); // M23: after the tiers' dawn listener and the needs system, and after the moods that choose the parents
		dev.villageheart.history.HistorySystem.register(); // #139: the dawn's row for the Charts, after every other dawn listener
		dev.villageheart.siege.SiegeSystem.register();
		dev.villageheart.world.VillageSystems.register("villageheart:siege", dev.villageheart.siege.SiegeSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:defences", dev.villageheart.defence.DefenceSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:guards", dev.villageheart.worker.guard.GuardSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:gates", dev.villageheart.defence.GateKeeper.INSTANCE);
		dev.villageheart.worker.gear.SmithService.CURRENT.set(dev.villageheart.worker.smith.SmithServiceImpl.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:smithy", dev.villageheart.worker.smith.SmithySystem.INSTANCE);
		dev.villageheart.siege.SiegeGamerules.register();
		dev.villageheart.siege.ThreatChunks.register();
		dev.villageheart.siege.SiegeGoals.register();
		dev.villageheart.world.VillageSystems.register("villageheart:raids", dev.villageheart.raid.VillageRaids.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:threats", dev.villageheart.raid.ThreatScheduler.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:unhired_shelter", dev.villageheart.worker.shelter.UnhiredShelter.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:stuck_raiders", dev.villageheart.raid.StuckRaiderSystem.INSTANCE);
		dev.villageheart.world.VillageSystems.register("villageheart:walk_map", dev.villageheart.worker.walk.WalkMapSystem.INSTANCE);
		dev.villageheart.worker.walk.WalkMaps.register();
		dev.villageheart.world.VillageSystems.register("villageheart:guide", dev.villageheart.guide.GuideSystem.INSTANCE);
		dev.villageheart.raid.VillageThreats.install();
		dev.villageheart.raid.RaiderKills.register();
		dev.villageheart.talk.Talks.register(); // #162: villagers speak to the player and to each other
		LOG.info("Village Heart loaded");
	}
}
