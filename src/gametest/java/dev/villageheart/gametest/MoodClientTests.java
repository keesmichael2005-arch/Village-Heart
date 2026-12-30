package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.heart.AlertCode;
import dev.villageheart.core.heart.AppealLines;
import dev.villageheart.core.heart.CaravanLines;
import dev.villageheart.core.heart.HeartBook;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.MoodLines;
import dev.villageheart.core.heart.MoodView;
import dev.villageheart.core.heart.Overview;
import dev.villageheart.core.heart.RowStatus;
import dev.villageheart.core.job.WorkSpeed;
import dev.villageheart.core.mood.Home;
import dev.villageheart.core.mood.MoodBook;
import dev.villageheart.core.mood.MoodEvent;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodRecord;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.mood.MoodSwitch;
import dev.villageheart.mood.Moods;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.people.PeopleSwitch;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4 for mood in the Heart book (#133), in the scene of {@link AppealClientTests} with a Farmhouse and five villagers whose moods are
 * written into the save. The Village page with its appeal and its mood ({@code mood_village}); Ada's page with seven reasons, two of them bad
 * ({@code mood_person}), scrolled to its end; a baby's page; a remembered villager's, with no mood; then two buildings turn invalid and the
 * mood moves under the word Today ({@code mood_village_alerts}), and with a third alert the two scores share the line of Today
 * ({@code mood_village_full}). Every number written is the server's. Run alone with {@code -Dvillageheart.l4.only=mood}.
 */
final class MoodClientTests {
	private MoodClientTests() {}

	private static final UUID ADA = new UUID(0x1330, 1), BRAM = new UUID(0x1330, 2), MARA = new UUID(0x1330, 3), OS = new UUID(0x1330, 4),
			PIP = new UUID(0x1330, 5), GONE = new UUID(0x1330, 6);
	private static final String MEAT = "minecraft:cooked_beef", BREAD = "minecraft:bread", POTATO = "minecraft:baked_potato";

	static void mood(ClientGameTestContext context) {
		boolean peopleLive = PeopleSwitch.live, moodLive = MoodSwitch.live;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 3000");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			PeopleSwitch.live = true;
			MoodSwitch.live = true;
			HeartScreen.recordLayout = true;
			try {
				AppealClientTests.build(context, srv, y);
				BlockPos storage = AppealClientTests.storage(y), house = AppealClientTests.house(y), farm = new BlockPos(9, y + 2, 12);
				PopulationClientTests.farmhouse(srv, 6, y, 1);
				String state = "";
				for (int i = 0; i < 250 && !state.equals("VALID"); i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), farm));
					context.waitTicks(1);
				}
				if (!state.equals("VALID")) throw new AssertionError("expected a green Farmhouse, got " + state);
				HeartScreenClientTests.summon(srv, ADA, "Ada", 0, y, 3);
				HeartScreenClientTests.summon(srv, BRAM, "Bram", 2, y, 3);
				HeartScreenClientTests.summon(srv, MARA, "Mara", 4, y, 3);
				HeartScreenClientTests.summon(srv, OS, "Os", 5, y, 4);
				srv.runCommand("summon minecraft:villager 3 " + y + " 4 {NoAI:1b,PersistenceRequired:1b,Age:-24000,UUID:" + HeartScreenClientTests.uuid(PIP)
						+ ",CustomName:\"Pip\"}");
				context.waitTicks(20);
				srv.computeOnServer(server -> {
					write(server, house);
					return null;
				});
				AppealClientTests.openHeart(context, srv, y);

				// ---- the Village: no alerts, so the appeal's section, the average beside the word Today and the complaint under it
				AppealClientTests.survey(context, srv);
				AppealClientTests.await(context, "the village's mood", s -> s.overview().mood().average().isPresent());
				Overview o = HeartScreenClientTests.snapshot(context).overview();
				VillageMood server = srv.computeOnServer(sv -> Moods.village(sv, VillageClaims.current(sv).orElseThrow()));
				if (!o.mood().equals(server)) throw new AssertionError("the client has " + o.mood() + ", the server " + server);
				if (!o.alerts().isEmpty()) throw new AssertionError("the first page should have no alerts: " + o.alerts());
				AppealClientTests.written(context, "Mood 63 (Happy)", true);
				AppealClientTests.written(context, "3 complain: no home", true);
				AppealClientTests.written(context, AppealLines.village(o.appeal()).english(), true);
				for (CaravanLines.Text part : AppealLines.villageParts(o.appeal())) AppealClientTests.written(context, part.english(), true);
				HeartScreenClientTests.assertClean(context, "the Village with its appeal and its mood");
				HeartScreenClientTests.bookShot(context, "mood_village");

				// ---- Ada's page: the score, then the reasons, strongest first
				HeartScreenClientTests.openTab(context, HeartScreen.TAB_POPULATION);
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).personRowCentre(ADA)));
				MoodView ada = page(context, srv, ADA);
				if (ada.reasons().size() != 7) throw new AssertionError("Ada should have seven reasons: " + ada);
				// Pip is a friend too: a child starts at +40 with its parents, and +30 is a friend
				List<String> read = readPage(context); // the page at every stop, its writing joined, so a wrapped reason is found whole
				for (String want : new String[] {"Mood 72 (Happy)", "-25 Grieving Wil (family)", "-15 Grieving Bramda", "+10 Varied food: 3 kinds",
						"+10 Tavern last night", "+12 Friends: Bram, Pip, Mara", "+5 Cooked dinner"}) {
					if (read.stream().noneMatch(stop -> stop.contains(want))) throw new AssertionError("\"" + want + "\" should be on Ada's page: " + read);
				}
				for (MoodReason r : ada.reasons()) {
					String line = MoodLines.points(r.points()) + " " + MoodLines.reason(r).english();
					if (read.stream().noneMatch(stop -> stop.contains(line))) throw new AssertionError("\"" + line + "\" should be on Ada's page: " + read);
				}
				for (String want : new String[] {"Traits", "Friends", "Dislikes", "Family", "Child: Pip", "Life story"}) {
					if (read.stream().noneMatch(stop -> stop.contains(want))) throw new AssertionError("\"" + want + "\" should be on Ada's page: " + read);
				}

				// ---- from its top again, for the picture
				open(context, PIP);
				page(context, srv, PIP);
				AppealClientTests.written(context, "Mood 85 (Joyful)", true);
				HeartScreenClientTests.assertClean(context, "a baby's page");
				open(context, ADA);
				page(context, srv, ADA);
				AppealClientTests.written(context, "Mood 72 (Happy)", true);
				HeartScreenClientTests.assertClean(context, "Ada's page");
				HeartScreenClientTests.bookShot(context, "mood_person");

				// ---- the remembered have no mood
				open(context, GONE);
				awaitPage(context);
				if (context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).shownPage()).mood().isPresent()) throw new AssertionError("the dead have no mood");
				AppealClientTests.written(context, "Mood", false);
				HeartScreenClientTests.assertClean(context, "a remembered villager's page");

				// ---- two invalid buildings: the alerts take the appeal's section, so its score stands beside Today and the mood under it
				srv.runCommand("setblock 2 " + y + " 10 minecraft:air");
				srv.runCommand("setblock -8 " + y + " 7 minecraft:air");
				AppealClientTests.await(context, "two invalid buildings", s -> status(s, house) == RowStatus.INVALID && status(s, storage) == RowStatus.INVALID
						&& s.overview().alerts().size() == 2);
				HeartScreenClientTests.openTab(context, HeartBook.TAB_OVERVIEW);
				context.waitTicks(3);
				o = HeartScreenClientTests.snapshot(context).overview();
				for (var alert : o.alerts()) AppealClientTests.written(context, alert.text().english(), true);
				AppealClientTests.written(context, "more)", false);
				AppealClientTests.written(context, AppealLines.village(o.appeal()).english(), true);
				AppealClientTests.written(context, "Roads", false);
				AppealClientTests.written(context, "Mood 63 (Happy) 3 complain: no home", true);
				HeartScreenClientTests.assertClean(context, "the Village with two alerts");
				HeartScreenClientTests.bookShot(context, "mood_village_alerts");

				// ---- and a worker with no workstation: no line is left, so the two scores stand beside Today and the rest is in their tooltips
				String hired = srv.computeOnServer(sv -> Workers.hire(sv.overworld(), sv.overworld().getEntity(OS), JobType.FARMER, Optional.empty()).toString());
				if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
				srv.runCommand("setblock " + farm.getX() + " " + farm.getY() + " " + farm.getZ() + " minecraft:air");
				AppealClientTests.await(context, "a worker with no workstation",
						s -> s.overview().alerts().stream().anyMatch(a -> a.code() == AlertCode.WORKPLACE_INVALID));
				o = HeartScreenClientTests.snapshot(context).overview();
				AppealClientTests.written(context, "Appeal " + o.appeal().village(), true);
				AppealClientTests.written(context, "Mood 63", true);
				AppealClientTests.written(context, "Mood 63 (", false);
				AppealClientTests.written(context, "complain", false);
				HeartScreenClientTests.assertClean(context, "the Village full of alerts");
				HeartScreenClientTests.bookShot(context, "mood_village_full");

				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
			} finally {
				HeartScreen.recordLayout = false;
				PeopleSwitch.live = peopleLive;
				MoodSwitch.live = moodLive;
			}
		}
	}

	/** The people and their moods, as days of play would have left them; three of them have no home. The average is 63. */
	private static void write(net.minecraft.server.MinecraftServer server, BlockPos house) {
		long day = PeopleBook.day(server), dawn = Math.floorDiv(server.overworld().getDayTime(), 24000L);
		PeopleBook.update(server, p -> {
			People b = p.start(day - 6);
			b = b.see(ADA, "Ada", day - 6, true).see(BRAM, "Bram", day - 6, true).see(MARA, "Mara", day - 6, true).see(OS, "Os", day - 3, false)
					.see(GONE, "Wil", day - 6, true);
			b = b.born(PIP, "Pip", List.of(ADA, BRAM), day - 2);
			for (UUID id : List.of(ADA, BRAM, MARA, OS, PIP)) b = b.withTraits(id, Traits.of(Trait.QUICK_LEARNER, Trait.SHY)); // neither changes a mood
			b = b.withScore(ADA, BRAM, 42, day).withScore(ADA, MARA, 31, day).withScore(ADA, OS, -35, day);
			b = b.tell(ADA, StoryEntry.of(StoryKind.NEW_FRIEND, day - 5, "Bram")).tell(ADA, StoryEntry.of(StoryKind.SURVIVED_RAID, day - 4));
			return b.died(GONE, "lumberjack", "minecraft:zombie", day - 1);
		});
		Optional<dev.villageheart.core.HeartLocation> home = Optional.of(AppealClientTests.at(server, house));
		VillageClaims.data(server).setMood(new MoodBook(Map.of(
				ADA, new MoodRecord(72, List.of(List.of(MEAT, BREAD, POTATO)), Home.HOUSE, home, dawn - 1,
						List.of(new MoodEvent(MoodKind.FAMILY_DIED, dawn, "Wil"), new MoodEvent(MoodKind.FRIEND_DIED, dawn, "Bramda")), dawn),
				BRAM, homeless(35, List.of(List.of(), List.of()), dawn),
				MARA, homeless(66, List.of(List.of(BREAD)), dawn),
				OS, homeless(57, List.of(List.of(BREAD)), dawn),
				PIP, new MoodRecord(85, List.of(List.of(BREAD)), Home.HOUSE, home, WorkSpeed.NEVER_AT_TAVERN, List.of(), dawn))));
	}

	private static MoodRecord homeless(int score, List<List<String>> dinners, long dawn) {
		return new MoodRecord(score, dinners, Home.NONE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN, List.of(), dawn);
	}

	private static RowStatus status(HeartSnapshot s, BlockPos marker) {
		return s.buildings().stream().filter(b -> b.x() == marker.getX() && b.y() == marker.getY() && b.z() == marker.getZ()).findFirst()
				.orElseThrow(() -> new AssertionError("no building at " + marker + ": " + s.buildings())).status();
	}

	private static void open(ClientGameTestContext context, UUID id) { context.runOnClient(mc -> HeartScreenClientTests.screen(mc).openPerson(id)); }

	private static void awaitPage(ClientGameTestContext context) {
		for (int i = 0; i < 200; i++) {
			if (context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).shownPage() != null)) {
				context.waitTicks(3);
				return;
			}
			context.waitTicks(1);
		}
		throw new AssertionError("the villager's page never came");
	}

	/** The mood on the open page of {@code id}, once it came: the server's own. */
	private static MoodView page(ClientGameTestContext context, TestServerContext srv, UUID id) {
		awaitPage(context);
		Optional<MoodView> shown = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).shownPage().mood());
		MoodView want = srv.computeOnServer(sv -> MoodView.of(Moods.of(sv, VillageClaims.current(sv).orElseThrow(), id)));
		if (!shown.equals(Optional.of(want))) throw new AssertionError("the page shows " + shown + ", the server has " + want);
		return want;
	}

	/** The open villager's page scrolled line by line to its end: what was written at each stop. Every stop is checked with {@code assertClean}. */
	private static List<String> readPage(ClientGameTestContext context) {
		int[] px = context.computeOnClient(mc -> new int[] {mc.getWindow().getScreenWidth() * 68 / 100, mc.getWindow().getScreenHeight() * 45 / 100});
		context.getInput().setCursorPos(px[0], px[1]);
		context.waitTicks(2);
		List<String> read = new ArrayList<>();
		List<String> before = List.of();
		for (int i = 0; i < 60; i++) {
			HeartScreenClientTests.assertClean(context, "the villager's page scrolled by " + i);
			List<String> now = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).textsShown());
			if (now.equals(before)) return read;
			read.add(String.join(" ", now.stream().map(String::strip).toList()));
			before = now;
			context.getInput().scroll(-1);
			context.waitTicks(2);
		}
		throw new AssertionError("the page never came to its end: " + before);
	}
}
