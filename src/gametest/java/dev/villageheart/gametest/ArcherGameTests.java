package dev.villageheart.gametest;

import static dev.villageheart.gametest.GuardTestSupport.*;
import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.core.guard.GuardRole;
import dev.villageheart.core.guard.Shift;
import dev.villageheart.worker.guard.GuardCombat;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Layer 2: archers (#52, Kees 2026-12-18). An archer is a guard with role Bow. Rules: docs/TESTING.md "Guard tests (M18+)": own environment per
 * test ({@code guards_archer_<name>}, natural spawning off), the {@code yard} structure, {@code WorkerTestSupport.begin} first,
 * {@code VillageTestSupport.done} + {@code WorkerTestSupport.end} last. The mobs a test spawns are discarded when it ends (the next test's
 * village is a few dozen blocks away).
 */
public class ArcherGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	static void makeArcher(GameTestHelper h, Villager g) {
		VillageClaims.data(h.getLevel().getServer()).update(s -> s.withGuardRole(g.getUUID(), GuardRole.BOW));
		h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().guardRole(g.getUUID()) == GuardRole.BOW, "the role is Bow");
	}

	private static Villager still(GameTestHelper h, BlockPos rel) {
		Villager v = WorkerTestSupport.spawnVillager(h, rel);
		v.setNoAi(true);
		return v;
	}

	private static void finish(GameTestHelper h, net.minecraft.world.entity.Entity... mobs) {
		for (var m : mobs) if (m != null) m.discard();
		VillageTestSupport.done(h);
		end(h);
	}

	/** An archer shoots the zombie attacking a villager, and never picks the creeper standing beside it (owner rule). */
	@GameTest(environment = "villageheart-gametest:guards_archer_shoots", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void archerShootsTheZombieAttackingAVillagerNotTheCreeper(GameTestHelper h) {
		begin(h);
		installRecorders();
		Villager[] g = new Villager[1];
		Zombie[] z = new Zombie[1];
		Creeper[] c = new Creeper[1];
		boolean[] creeperTargeted = new boolean[1];
		h.onEachTick(() -> {
			if (g[0] != null && c[0] != null && GuardCombat.targetOf(g[0].getUUID()).filter(c[0].getUUID()::equals).isPresent()) creeperTargeted[0] = true;
		});
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			setTime(h, 6000);
			g[0] = hireGuard(h, new BlockPos(8, 0, 20), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			arm(g[0], Items.BOW);
			Villager victim = still(h, new BlockPos(22, 0, 20));
			z[0] = zombie(h, new BlockPos(19, 0, 20));
			z[0].setTarget(victim);
			c[0] = h.spawn(EntityType.CREEPER, new BlockPos(19, 0, 24));
			c[0].setPersistenceRequired();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 600, "the archer's arrows hit the zombie", () -> {
			h.assertTrue(GuardCombat.shots(g[0].getUUID()) > 0, "no arrow shot yet; target " + GuardCombat.targetOf(g[0].getUUID()));
			h.assertTrue(damaged(z[0], g[0]), "the zombie was not hit by the archer yet");
		});
		seq.thenExecute(() -> {
			h.assertTrue(!creeperTargeted[0], "the archer took the creeper as its target");
			h.assertTrue(c[0].isAlive() && !damaged(c[0], g[0]), "the creeper was shot");
			h.assertTrue(g[0].getMainHandItem().is(Items.BOW), "it fought with the bow");
			finish(h, z[0], c[0]);
		});
	}

	/** With a villager standing in the line of fire the archer holds its arrows. */
	@GameTest(environment = "villageheart-gametest:guards_archer_hold", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void archerHoldsFireWithAVillagerInTheLine(GameTestHelper h) {
		begin(h);
		installRecorders();
		Villager[] g = new Villager[1], friend = new Villager[1];
		Zombie[] z = new Zombie[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			setTime(h, 6000);
			g[0] = hireGuard(h, new BlockPos(8, 0, 20), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			arm(g[0], Items.BOW);
			// #125: the friend stands one block in front of the zombie, not halfway. A fresh guard walks for up to 20 ticks before its first
			// scan (the scan tick follows the entity id), and a halfway friend leaves the line once the guard has stepped about 2 blocks aside;
			// right in front of the target it stays in the line with the guard 5 blocks off.
			friend[0] = still(h, new BlockPos(18, 0, 20));
			Villager victim = still(h, new BlockPos(21, 0, 20));
			z[0] = zombie(h, new BlockPos(19, 0, 20));
			z[0].setNoAi(true); // it stays behind the friend: the test is about the line, not the chase
			z[0].setTarget(victim);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 300, "the archer takes the zombie as its target", () ->
				h.assertTrue(GuardCombat.targetOf(g[0].getUUID()).filter(z[0].getUUID()::equals).isPresent(), "target " + GuardCombat.targetOf(g[0].getUUID())));
		seq = seq.thenIdle(200).thenExecute(() -> {
			h.assertValueEqual(0, GuardCombat.shots(g[0].getUUID()), "arrows shot past the villager (archer at " + h.relativeVec(g[0].position())
					+ ", villager at " + h.relativeVec(friend[0].position()) + ", zombie at " + h.relativeVec(z[0].position()) + ")");
			h.assertTrue(GuardCombat.heldFire(g[0].getUUID()) > 0, "it held fire");
			h.assertTrue(!damaged(friend[0], g[0]), "the villager in the line was hurt");
			finish(h, z[0]);
		});
	}

	/** An archer on duty takes a bow from Storage, and the bow leaves Storage. */
	@GameTest(environment = "villageheart-gametest:guards_archer_bow", structure = YARD, skyAccess = true, maxTicks = 1500)
	public void archerTakesABowFromStorage(GameTestHelper h) {
		begin(h);
		Villager[] g = new Villager[1];
		BlockPos chest = BuildingTestSupport.inside(STORE, 0, 0, 3);
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			BuildingTestSupport.room(h, STORE, 5, 4);
			h.setBlock(chest, net.minecraft.world.level.block.Blocks.CHEST);
			h.setBlock(BuildingTestSupport.inside(STORE, 4, 0, 3), net.minecraft.world.level.block.Blocks.CHEST);
			BuildingTestSupport.placeMarker(h, dev.villageheart.core.building.BuildingType.STORAGE, storeMarker(), net.minecraft.core.Direction.NORTH);
		}).thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, storeMarker(), dev.villageheart.block.MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			LumberTestSupport.putInChest(h, chest, 0, new ItemStack(Items.BOW));
			setTime(h, 2000);
			g[0] = hireGuard(h, spawnSpot(), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			h.assertTrue(!g[0].getMainHandItem().is(Items.BOW), "it starts without a bow");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1200, "the archer holds the bow", () ->
				h.assertTrue(g[0].getMainHandItem().is(Items.BOW), "main hand " + g[0].getMainHandItem()));
		seq.thenExecute(() -> {
			h.assertTrue(StockpileTestSupport.container(h, chest).getItem(0).isEmpty(), "the bow left Storage");
			finish(h);
		});
	}

	/** On duty an archer mans the village's Watchtower first, before the rounds of the other guards. */
	@GameTest(environment = "villageheart-gametest:guards_archer_tower", structure = YARD, skyAccess = true, maxTicks = 3200)
	public void archerMansAWatchtower(GameTestHelper h) {
		begin(h);
		Villager[] g = new Villager[1];
		BlockPos[] post = new BlockPos[1];
		java.util.List<BlockPos> targets = new java.util.ArrayList<>();
		h.onEachTick(() -> {
			if (g[0] == null) return;
			var t = dev.villageheart.worker.guard.GuardRuntime.patrolTarget(g[0].getUUID());
			if (t.isPresent() && (targets.isEmpty() || !targets.get(targets.size() - 1).equals(t.get()))) targets.add(t.get());
		});
		GameTestSequence seq = BuildTestSupport.layout(h, BuildTestSupport.With.GRID).thenExecute(() -> {
			BuildingTestSupport.setTier(h, dev.villageheart.core.Tier.TOWN);
			BuildTestSupport.stock(h, DefenceTestSupport.towerMaterials(1));
			BuildTestSupport.startBuild(h, dev.villageheart.core.blueprint.Blueprints.WATCHTOWER, BuildTestSupport.GROUND, dev.villageheart.core.blueprint.Rotation4.NONE);
			DefenceTestSupport.advanceAll(h);
			var points = dev.villageheart.defence.Defences.patrolPoints(h.getLevel().getServer());
			h.assertTrue(points.size() == 1, "the tower has its patrol point: " + points);
			post[0] = points.get(0);
			buildBarracks(h, 1);
			placeBarracks(h);
		}).thenWaitUntil(() -> assertBarracksValid(h));
		seq = seq.thenExecute(() -> {
			setTime(h, 2000);
			g[0] = hireGuard(h, spawnSpot(), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			arm(g[0], Items.BOW);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1800, "the archer stands on the tower", () -> {
			h.assertTrue(!targets.isEmpty() && targets.get(0).equals(post[0]), "the tower is its first patrol point, it went to " + targets);
			h.assertTrue(g[0].position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(post[0])) <= 1.6,
					"archer at " + g[0].position() + ", the tower's post at " + post[0]);
		});
		seq = seq.thenIdle(Math.min(600, dev.villageheart.core.Balance.ARCHER_MAN_TICKS - 100)).thenExecute(() -> {
			h.assertTrue(targets.stream().allMatch(post[0]::equals), "it stays on the tower it mans, went to " + targets);
			finish(h);
		});
	}

	/** An archer with no bow fights with its sword, and the Villagers tab says "No bow" while it has none. */
	@GameTest(environment = "villageheart-gametest:guards_archer_sword", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void archerWithNoBowFightsWithASword(GameTestHelper h) {
		begin(h);
		installRecorders();
		Villager[] g = new Villager[1];
		Zombie[] z = new Zombie[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			setTime(h, 6000);
			g[0] = hireGuard(h, new BlockPos(8, 0, 20), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			h.assertTrue(g[0].getMainHandItem().is(Items.WOODEN_SWORD), "a new guard's wooden sword: " + g[0].getMainHandItem());
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "on duty, the tab says No bow", () -> {
			h.assertTrue(g[0].getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.DUTY), "on duty");
			h.assertTrue(dev.villageheart.heart.HeartFacts.activityOf(g[0]) == dev.villageheart.core.heart.ActivityKind.NO_BOW,
					"activity " + dev.villageheart.heart.HeartFacts.activityOf(g[0]));
		});
		seq = seq.thenExecute(() -> {
			Villager victim = still(h, new BlockPos(16, 0, 20));
			z[0] = zombie(h, new BlockPos(18, 0, 20));
			z[0].setTarget(victim);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 700, "the archer hits the zombie with its sword", () ->
				h.assertTrue(damaged(z[0], g[0]), "not hit yet; target " + GuardCombat.targetOf(g[0].getUUID())));
		seq.thenExecute(() -> {
			h.assertValueEqual(0, GuardCombat.shots(g[0].getUUID()), "arrows with no bow");
			h.assertTrue(g[0].getMainHandItem().is(Items.WOODEN_SWORD), "the sword in hand");
			finish(h, z[0]);
		});
	}

	/** An archer's arrow that hits a villager does not hurt it; the same arrow hurts a zombie. */
	@GameTest(environment = "villageheart-gametest:guards_archer_friendly", structure = YARD, skyAccess = true, maxTicks = 600)
	public void archerArrowDoesNotHurtAVillager(GameTestHelper h) {
		begin(h);
		Villager[] g = new Villager[1], friend = new Villager[1];
		Zombie[] z = new Zombie[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			setTime(h, 6000);
			g[0] = hireGuard(h, spawnSpot(), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			g[0].setNoAi(true);
			friend[0] = still(h, new BlockPos(16, 0, 20));
			z[0] = zombie(h, new BlockPos(16, 0, 26));
			z[0].setNoAi(true);
			for (var target : new net.minecraft.world.entity.LivingEntity[] {friend[0], z[0]}) {
				Arrow a = new Arrow(h.getLevel(), g[0], new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
				a.setPos(target.getX() - 3.0, target.getY() + 1.0, target.getZ());
				a.shoot(1.0, 0.0, 0.0, 2.0F, 0.0F);
				h.getLevel().addFreshEntity(a);
			}
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 60, "the zombie was hit", () -> h.assertTrue(z[0].getHealth() < z[0].getMaxHealth(), "zombie health " + z[0].getHealth()));
		seq.thenIdle(20).thenExecute(() -> {
			h.assertTrue(friend[0].getHealth() == friend[0].getMaxHealth(), "the villager was hurt: " + friend[0].getHealth());
			h.assertTrue(!friend[0].isOnFire(), "the villager burns");
			finish(h, z[0]);
		});
	}

	/**
	 * #132: a raider an archer kills with an arrow counts in its story as a sword guard's kill does (once each); a zombie is no raider. The kills
	 * are dealt with the damage sources the game uses (the arrow's owner, and a mob's attack), so no fight is needed.
	 */
	@GameTest(environment = "villageheart-gametest:guards_archer_kill_story", structure = YARD, skyAccess = true, maxTicks = 600)
	public void anArchersArrowKillCountsForItsStory(GameTestHelper h) {
		begin(h);
		Villager[] g = new Villager[1];
		scene(h, 1).thenExecute(() -> {
			setTime(h, 6000);
			g[0] = hireGuard(h, spawnSpot(), Optional.of(Shift.DAY));
			makeArcher(h, g[0]);
			g[0].setNoAi(true);
			var level = h.getLevel();
			int before = dev.villageheart.people.PeopleHooks.raidKills(g[0].getUUID());
			var shot = h.spawn(EntityType.PILLAGER, new BlockPos(16, 0, 26));
			var struck = h.spawn(EntityType.PILLAGER, new BlockPos(18, 0, 26));
			Zombie z = zombie(h, new BlockPos(20, 0, 26));
			for (var m : new net.minecraft.world.entity.Mob[] {shot, struck, z}) m.setNoAi(true);
			Arrow a = new Arrow(level, g[0], new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
			shot.hurtServer(level, level.damageSources().arrow(a, g[0]), 1000.0F);
			struck.hurtServer(level, level.damageSources().mobAttack(g[0]), 1000.0F);
			z.hurtServer(level, level.damageSources().arrow(a, g[0]), 1000.0F);
			h.assertTrue(shot.isDeadOrDying() && struck.isDeadOrDying() && z.isDeadOrDying(), "the three mobs died");
			h.assertValueEqual(2, dev.villageheart.people.PeopleHooks.raidKills(g[0].getUUID()) - before, "raiders killed by the archer (arrow and blade)");
			a.discard();
			finish(h, shot, struck, z);
		});
	}
}
