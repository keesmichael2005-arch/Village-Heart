package dev.villageheart.tools;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.worker.JobType;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class GeneratedAssetsTest {
	private static Path root() {
		String dir = System.getProperty("villageheart.resourcesDir");
		assertNotNull(dir, "system property villageheart.resourcesDir must be set (build.gradle test task)");
		Path p = Path.of(dir);
		assertTrue(Files.isDirectory(p), "villageheart.resourcesDir is not a directory: " + dir);
		return p;
	}

	@Test
	void committedFilesMatchGenerator() throws IOException {
		Path root = root();
		Map<String, byte[]> generated = AssetGenerator.generate();
		for (Map.Entry<String, byte[]> e : generated.entrySet()) {
			Path f = root.resolve(e.getKey());
			assertTrue(Files.isRegularFile(f), "missing generated file (run ./gradlew genAssets): " + e.getKey());
			byte[] actual = Files.readAllBytes(f);
			if (e.getKey().endsWith(".png")) {
				BufferedImage a = ImageIO.read(new ByteArrayInputStream(actual)), b = ImageIO.read(new ByteArrayInputStream(e.getValue()));
				assertEquals(b.getWidth(), a.getWidth(), e.getKey());
				assertEquals(b.getHeight(), a.getHeight(), e.getKey());
				for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) {
					assertEquals(b.getRGB(x, y), a.getRGB(x, y), e.getKey() + " pixel " + x + "," + y + " (run ./gradlew genAssets)");
				}
			} else {
				assertArrayEquals(e.getValue(), actual, "stale generated file (run ./gradlew genAssets): " + e.getKey());
			}
		}
		for (String owned : AssetGenerator.ownedExisting(root)) {
			assertTrue(generated.containsKey(owned), "orphan generator-owned file (run ./gradlew genAssets): " + owned);
		}
	}

	/** #148: the Heart book and one ribbon per bookmark (and a grey one for a locked bookmark), at the sizes the screen draws them. */
	@Test
	void heartBookArt() throws IOException {
		Path root = root();
		BufferedImage book = ImageIO.read(root.resolve("assets/villageheart/textures/gui/heart_book.png").toFile());
		assertEquals(dev.villageheart.core.heart.HeartBook.BOOK_W, book.getWidth());
		assertEquals(dev.villageheart.core.heart.HeartBook.BOOK_H, book.getHeight());
		// the pages are paper where the screen writes: opaque and light
		var l = dev.villageheart.core.heart.HeartBook.layout(dev.villageheart.core.heart.HeartBook.NEED_W, dev.villageheart.core.heart.HeartBook.NEED_H);
		for (var page : java.util.List.of(l.leftPage(), l.rightPage())) {
			for (int y = page.y(); y < page.bottom(); y += 7) for (int x = page.x(); x < page.right(); x += 7) {
				int argb = book.getRGB(x - l.bookX(), y - l.bookY());
				assertEquals(0xFF, argb >>> 24, "paper at " + x + "," + y);
				assertTrue(((argb >> 16) & 0xFF) > 0xC0, "light paper at " + x + "," + y);
			}
		}
		java.util.List<String> names = new java.util.ArrayList<>();
		for (var b : dev.villageheart.core.heart.HeartBook.Bookmark.values()) names.add(b.id());
		names.add("locked");
		Map<String, Integer> colours = new java.util.LinkedHashMap<>();
		for (String n : names) {
			BufferedImage r = ImageIO.read(root.resolve("assets/villageheart/textures/gui/sprites/heart/ribbon_" + n + ".png").toFile());
			assertEquals(30, r.getWidth(), n);
			assertEquals(dev.villageheart.core.heart.HeartBook.RIBBON_H, r.getHeight(), n);
			colours.put(n, ribbonColour(r));
		}
		// #155: each ribbon's cloth is its bookmark's colour (the screen fills the illuminated letter's box with it)
		for (var b : dev.villageheart.core.heart.HeartBook.Bookmark.values()) {
			assertEquals(hex(b.colour()), hex(colours.get(b.id())), "the " + b.id() + " ribbon's cloth is its bookmark's colour");
		}
		assertEquals(hex(dev.villageheart.core.heart.HeartBook.LOCKED_COLOUR), hex(colours.get("locked")));
		// each ribbon has its own colour; grey means locked, so only the locked ribbon is grey
		for (var a : colours.entrySet()) {
			for (var b : colours.entrySet()) {
				if (a.getKey().compareTo(b.getKey()) >= 0) continue;
				assertTrue(distance(a.getValue(), b.getValue()) >= 40, "ribbons " + a.getKey() + " and " + b.getKey() + " share a colour: "
						+ hex(a.getValue()) + " and " + hex(b.getValue()));
			}
			boolean grey = saturation(a.getValue()) < 40;
			if (a.getKey().equals("locked")) assertTrue(grey, "the locked ribbon is grey: " + hex(a.getValue()));
			else assertFalse(grey, "the " + a.getKey() + " ribbon is grey like a locked one: " + hex(a.getValue()));
		}
		// each open ribbon carries its icon, and the icon shows on the ribbon's colour (at least 12 of its pixels stand out from it)
		for (var b : dev.villageheart.core.heart.HeartBook.Bookmark.values()) {
			Path p = root.resolve("assets/villageheart/textures/gui/sprites/heart/" + b.icon() + ".png");
			assertTrue(Files.isRegularFile(p), "the " + b.id() + " ribbon has no icon: " + p);
			BufferedImage icon = ImageIO.read(p.toFile());
			assertEquals(8, icon.getWidth(), b.icon());
			assertEquals(8, icon.getHeight(), b.icon());
			int shows = 0;
			for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
				int argb = icon.getRGB(x, y);
				if ((argb >>> 24) >= 0x80 && distance(argb, colours.get(b.id())) >= 64) shows++;
			}
			assertTrue(shows >= 12, "the " + b.id() + " ribbon's icon " + b.icon() + " does not show on " + hex(colours.get(b.id())) + ": " + shows + " pixels");
		}
	}

	/**
	 * #155: the ornate book. Gold corner pieces on the cover's four corners, a red wax seal, a village map scrap with a red X, a small sketch
	 * per bookmark (a bigger one for an empty People, Buildings and Members page), the illuminated letter's frame and the title's divider,
	 * each at the size the screen draws it, drawn in ink that shows on the page.
	 */
	@Test
	void heartBookOrnaments() throws IOException {
		Path root = root();
		Path gui = root.resolve("assets/villageheart/textures/gui");
		BufferedImage book = ImageIO.read(gui.resolve("heart_book.png").toFile());
		int w = book.getWidth(), h = book.getHeight();
		for (int[] corner : new int[][] {{0, 0}, {w - 16, 0}, {0, h - 16}, {w - 16, h - 16}}) {
			int gold = 0;
			for (int y = corner[1]; y < corner[1] + 16; y++) for (int x = corner[0]; x < corner[0] + 16; x++) if (gold(book.getRGB(x, y))) gold++;
			assertTrue(gold >= 25, "a gold corner piece at " + corner[0] + "," + corner[1] + ": " + gold + " gold pixels");
		}
		// the stitched spine: a dark leather strip between the pages, light thread crossing it
		int thread = 0, leather = 0;
		for (int y = 12; y < h - 12; y++) for (int x = 158; x < 162; x++) {
			double lum = luminance(book.getRGB(x, y));
			if (lum > 0.55) thread++;
			else if (lum < 0.3) leather++;
		}
		assertTrue(thread >= 40, "thread crosses the spine: " + thread + " pixels");
		assertTrue(leather >= 300, "the spine is dark leather: " + leather + " pixels");

		BufferedImage seal = ImageIO.read(gui.resolve("heart_seal.png").toFile());
		assertEquals(dev.villageheart.core.heart.HeartBook.SEAL_W, seal.getWidth());
		assertEquals(dev.villageheart.core.heart.HeartBook.SEAL_H, seal.getHeight());
		int wax = commonest(seal);
		assertTrue(red(wax), "the seal is red wax: " + hex(wax));

		BufferedImage scrap = ImageIO.read(gui.resolve("heart_map_scrap.png").toFile());
		assertEquals(dev.villageheart.core.heart.HeartBook.SCRAP_W, scrap.getWidth());
		assertEquals(dev.villageheart.core.heart.HeartBook.SCRAP_H, scrap.getHeight());
		assertTrue(luminance(commonest(scrap)) > 0.6, "the scrap is paper: " + hex(commonest(scrap)));
		int x = 0, ink = 0;
		for (int y = 0; y < scrap.getHeight(); y++) for (int xx = 0; xx < scrap.getWidth(); xx++) {
			int argb = scrap.getRGB(xx, y);
			if ((argb >>> 24) < 0x80) continue;
			if (red(argb)) x++;
			if (MarkerArt.contrast(argb, PAPER) >= 3.0) ink++;
		}
		assertTrue(x >= 5, "an X marks the Heart on the map: " + x + " red pixels");
		assertTrue(ink >= 40, "the map is drawn in ink: " + ink + " pixels");

		Path sprites = gui.resolve("sprites/heart");
		for (var b : dev.villageheart.core.heart.HeartBook.Bookmark.values()) {
			sketch(sprites.resolve(b.sketch() + ".png"), dev.villageheart.core.heart.HeartBook.SKETCH_W, dev.villageheart.core.heart.HeartBook.SKETCH_H, 30);
			Path big = sprites.resolve(b.sketch() + "_big.png");
			if (b.bigSketch()) sketch(big, dev.villageheart.core.heart.HeartBook.BIG_SKETCH_W, dev.villageheart.core.heart.HeartBook.BIG_SKETCH_H, 80);
			else assertFalse(Files.exists(big), "no big sketch for " + b.id());
		}
		BufferedImage frame = ImageIO.read(sprites.resolve("initial_frame.png").toFile());
		int n = dev.villageheart.core.heart.HeartBook.INITIAL;
		assertEquals(n, frame.getWidth());
		assertEquals(n, frame.getHeight());
		for (int y = 4; y < n - 4; y++) for (int xx = 4; xx < n - 4; xx++) assertEquals(0, frame.getRGB(xx, y) >>> 24, "the letter's box is open in the middle");
		BufferedImage divider = ImageIO.read(sprites.resolve("divider.png").toFile());
		assertEquals(dev.villageheart.core.heart.HeartBook.PAGE_W, divider.getWidth());
		assertEquals(dev.villageheart.core.heart.HeartBook.DIVIDER_H, divider.getHeight());
	}

	/** The dark brown ink of the Heart book's icons (#155). */
	static final int BROWN_INK = 0xFF3B2A1A;

	/**
	 * #155: the Heart screen's icons are brown ink drawings on its parchment: each has an outline of brown ink and enough pixels that read on
	 * the page. Status keeps its meaning colours (a tick green, a cross and a stop red, a warning amber), so meaning never rests on shape alone.
	 */
	@Test
	void heartIconsAreInkOnParchment() throws IOException {
		Path dir = root().resolve("assets/villageheart/textures/gui/sprites/heart");
		java.util.List<Path> icons = new java.util.ArrayList<>();
		try (var files = Files.list(dir)) {
			files.filter(p -> !AssetGenerator.HAND_DRAWN.matcher("assets/villageheart/textures/gui/sprites/heart/" + p.getFileName()).matches())
					.sorted().forEach(icons::add);
		}
		assertTrue(icons.size() >= 40, "the Heart's icons: " + icons.size());
		for (Path p : icons) {
			BufferedImage img = ImageIO.read(p.toFile());
			int ink = 0, reads = 0;
			for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
				int argb = img.getRGB(x, y);
				if ((argb >>> 24) < 0x80) continue;
				if (argb == BROWN_INK) ink++;
				if (MarkerArt.contrast(argb | 0xFF000000, PAPER) >= 3.0) reads++;
			}
			String n = p.getFileName().toString();
			assertTrue(ink >= 4, n + " is not drawn in brown ink: " + ink + " pixels of it");
			int need = img.getWidth() >= 16 ? 24 : 10;
			assertTrue(reads >= need, n + " does not read on the parchment: " + reads + " pixels");
		}
		Map<String, java.util.function.IntPredicate> meaning = new java.util.LinkedHashMap<>();
		java.util.function.IntPredicate green = c -> ((c >> 8) & 0xFF) > ((c >> 16) & 0xFF) + 30 && ((c >> 8) & 0xFF) > (c & 0xFF) + 20;
		java.util.function.IntPredicate amber = c -> {
			int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
			return r >= 0xB0 && g >= 0x70 && g <= 0xC8 && b < 0x60 && r - g >= 25;
		};
		meaning.put("status_valid", green);
		meaning.put("goal_met", green);
		meaning.put("status_invalid", GeneratedAssetsTest::red);
		meaning.put("status_blocked", GeneratedAssetsTest::red);
		meaning.put("alert_danger", GeneratedAssetsTest::red);
		meaning.put("alert_warning", amber);
		for (var e : meaning.entrySet()) {
			BufferedImage img = ImageIO.read(dir.resolve(e.getKey() + ".png").toFile());
			int n = 0;
			for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
				int argb = img.getRGB(x, y);
				if ((argb >>> 24) == 0xFF && e.getValue().test(argb)) n++;
			}
			assertTrue(n >= 6, e.getKey() + " keeps its meaning colour: " + n + " pixels");
		}
	}

	/** The parchment of the pages. */
	static final int PAPER = 0xFFF4ECD4;

	/** A sketch: its size, a clear background, and at least {@code minInk} pixels of ink that read on the page. */
	private static void sketch(Path p, int w, int h, int minInk) throws IOException {
		assertTrue(Files.isRegularFile(p), "missing sketch " + p);
		BufferedImage img = ImageIO.read(p.toFile());
		assertEquals(w, img.getWidth(), p.toString());
		assertEquals(h, img.getHeight(), p.toString());
		int ink = 0, clear = 0;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int argb = img.getRGB(x, y);
			if ((argb >>> 24) == 0) clear++;
			else if (MarkerArt.contrast(argb | 0xFF000000, PAPER) >= 3.0) ink++;
		}
		assertTrue(ink >= minInk, p.getFileName() + ": " + ink + " pixels of ink");
		assertTrue(clear >= w * h / 3, p.getFileName() + " is drawn on the page, not a filled box: " + clear + " clear pixels");
	}

	private static int commonest(BufferedImage img) {
		Map<Integer, Integer> count = new java.util.HashMap<>();
		for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
			int argb = img.getRGB(x, y);
			if ((argb >>> 24) == 0xFF) count.merge(argb & 0xFFFFFF, 1, Integer::sum);
		}
		return count.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
	}

	static boolean red(int rgb) {
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		return r > g + 60 && r > b + 50;
	}

	static boolean gold(int rgb) {
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		return (rgb >>> 24) == 0xFF && r > b + 70 && g > b + 35 && r >= g && r - g < 80 && r > 0x70;
	}

	static double luminance(int rgb) {
		return (0.2126 * ((rgb >> 16) & 0xFF) + 0.7152 * ((rgb >> 8) & 0xFF) + 0.0722 * (rgb & 0xFF)) / 255.0;
	}

	/** A ribbon's colour: its commonest opaque pixel. */
	private static int ribbonColour(BufferedImage r) {
		Map<Integer, Integer> count = new java.util.HashMap<>();
		for (int y = 0; y < r.getHeight(); y++) for (int x = 0; x < r.getWidth(); x++) {
			int argb = r.getRGB(x, y);
			if ((argb >>> 24) == 0xFF) count.merge(argb & 0xFFFFFF, 1, Integer::sum);
		}
		return count.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
	}

	private static double distance(int a, int b) {
		int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF), dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF), db = (a & 0xFF) - (b & 0xFF);
		return Math.sqrt(dr * dr + dg * dg + db * db);
	}

	private static int saturation(int rgb) {
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
	}

	private static String hex(int rgb) { return String.format("#%06x", rgb & 0xFFFFFF); }

	/** The nine textures no model uses live in docs/art-staging, and match the generator. */
	@Test
	void stagedFilesMatchGenerator() throws IOException {
		Path staging = root().getParent().getParent().getParent().resolve("docs/art-staging");
		Map<String, byte[]> staged = AssetGenerator.staged();
		assertEquals(9, staged.size());
		for (Map.Entry<String, byte[]> e : staged.entrySet()) {
			Path f = staging.resolve(e.getKey());
			assertTrue(Files.isRegularFile(f), "missing staged file (run ./gradlew genAssets): " + e.getKey());
			BufferedImage a = ImageIO.read(f.toFile());
			BufferedImage b = ImageIO.read(new ByteArrayInputStream(e.getValue()));
			assertEquals(b.getWidth(), a.getWidth(), e.getKey());
			assertEquals(b.getHeight(), a.getHeight(), e.getKey());
			for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) {
				assertEquals(b.getRGB(x, y), a.getRGB(x, y), e.getKey() + " pixel " + x + "," + y);
			}
		}
		try (var stream = Files.walk(staging)) {
			for (Path p : (Iterable<Path>) stream.filter(Files::isRegularFile)::iterator) {
				String rel = staging.relativize(p).toString().replace('\\', '/');
				assertTrue(staged.containsKey(rel), "staged file the generator does not claim: " + rel);
			}
		}
	}

	@Test
	void guiOutlinesAreLightAndFoodIsALoaf() {
		for (Map<String, BufferedImage> sprites : java.util.List.of(GuiArt.sprites(), GuiArt.stagedSprites())) {
			for (Map.Entry<String, BufferedImage> e : sprites.entrySet()) {
				BufferedImage img = e.getValue();
				for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
					assertNotEquals(ArtKit.INK, img.getRGB(x, y), e.getKey() + " still uses ink at " + x + "," + y);
				}
			}
		}
		BufferedImage food = InkArt.sprites().get("textures/gui/sprites/heart/need_food.png");
		int minX = food.getWidth(), maxX = 0, minY = food.getHeight(), maxY = 0;
		for (int y = 0; y < food.getHeight(); y++) for (int x = 0; x < food.getWidth(); x++) {
			if ((food.getRGB(x, y) >>> 24) == 0) continue;
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minY = Math.min(minY, y);
			maxY = Math.max(maxY, y);
		}
		assertTrue(maxX - minX >= (maxY - minY) + 4, "food need should be a wide loaf, not a coin");
	}

	private static boolean[][] mirror(boolean[][] b) {
		boolean[][] m = new boolean[10][10];
		for (int y = 0; y < 10; y++) for (int x = 0; x < 10; x++) m[y][x] = b[y][9 - x];
		return m;
	}

	private static int diff(boolean[][] a, boolean[][] b) {
		int n = 0;
		for (int y = 0; y < 10; y++) for (int x = 0; x < 10; x++) if (a[y][x] != b[y][x]) n++;
		return n;
	}

	@Test
	void professionOverlaysExistAndAreReadable() throws IOException {
		JobType[] jobs = JobType.values();
		for (int i = 0; i < jobs.length; i++) {
			Path f = root().resolve(AssetGenerator.PROFESSION_DIR + jobs[i].id() + ".png");
			assertTrue(Files.isRegularFile(f), "missing profession texture " + f);
			BufferedImage img = ImageIO.read(f.toFile());
			assertEquals(64, img.getWidth(), jobs[i].id());
			assertEquals(64, img.getHeight(), jobs[i].id());
			assertTrue(img.getColorModel().hasAlpha(), jobs[i].id() + " has an alpha channel");
			int opaque = 0, transparent = 0;
			for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
				int a = img.getRGB(x, y) >>> 24;
				assertTrue(a == 0 || a == 255, jobs[i].id() + " pixel alpha " + a);
				if (a == 255) opaque++; else transparent++;
			}
			assertTrue(opaque > 300 && transparent > 2000, jobs[i].id() + " opaque=" + opaque + " transparent=" + transparent);
			ProfessionArt.Art art = ProfessionArt.ART.get(jobs[i]);
			assertTrue(MarkerArt.contrast(art.glyph(), art.apron()) >= 3.0, jobs[i] + " glyph contrast " + MarkerArt.contrast(art.glyph(), art.apron()));
			assertTrue(MarkerArt.contrast(art.sash(), art.apron()) >= 1.5, jobs[i] + " sash contrast");
			for (int j = i + 1; j < jobs.length; j++) {
				assertNotEquals(art.apron(), ProfessionArt.ART.get(jobs[j]).apron(), jobs[i] + " and " + jobs[j] + " share an apron colour");
				int d = 0;
				boolean[][] a = ProfessionArt.bitmap(jobs[i]), b = ProfessionArt.bitmap(jobs[j]);
				for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++) if (a[y][x] != b[y][x]) d++;
				assertTrue(d >= 6, jobs[i] + " vs " + jobs[j] + " glyph distance " + d);
			}
		}
	}

	@Test
	void texturesReadable() {
		BuildingType[] types = BuildingType.values();
		for (int i = 0; i < types.length; i++) {
			MarkerArt.Art art = MarkerArt.ART.get(types[i]);
			assertTrue(MarkerArt.contrast(art.main(), art.bg()) >= 3.0, types[i] + " glyph contrast " + MarkerArt.contrast(art.main(), art.bg()));
			assertTrue(MarkerArt.contrast(art.second(), art.bg()) >= 3.0, types[i] + " secondary contrast " + MarkerArt.contrast(art.second(), art.bg()));
			for (int j = 0; j < types.length; j++) {
				if (i == j) continue;
				boolean[][] a = MarkerArt.bitmap(types[i]), b = MarkerArt.bitmap(types[j]);
				assertTrue(diff(a, b) >= 15, types[i] + " vs " + types[j] + ": " + diff(a, b));
				assertTrue(diff(a, mirror(b)) >= 15, types[i] + " vs mirror of " + types[j] + ": " + diff(a, mirror(b)));
			}
			BufferedImage base = MarkerArt.render(types[i], "unchecked");
			for (int s = 0; s < 3; s++) {
				BufferedImage img = MarkerArt.render(types[i], MarkerArt.STATUSES[s]);
				assertEquals(16, img.getWidth());
				assertEquals(16, img.getHeight());
				for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
					int argb = img.getRGB(x, y);
					boolean margin = x == 0 || x == 15 || y == 0 || y == 15;
					boolean frame = !margin && (x == 1 || x == 14 || y == 1 || y == 14);
					if (margin) assertEquals(0, argb >>> 24, "margin transparent " + types[i] + " " + x + "," + y);
					else assertEquals(255, argb >>> 24, "opaque " + types[i] + " " + x + "," + y);
					if (frame) assertEquals(MarkerArt.FRAMES[s], argb, "frame colour");
					else assertEquals(base.getRGB(x, y), argb, "icon changed with status: " + types[i] + " " + x + "," + y);
				}
			}
		}
		Set<Integer> frames = new HashSet<>();
		for (int f : MarkerArt.FRAMES) frames.add(f);
		assertEquals(3, frames.size());
		for (Map.Entry<String, BufferedImage> e : JobBlockArt.textures().entrySet()) {
			BufferedImage img = e.getValue();
			assertEquals(16, img.getWidth(), e.getKey());
			assertEquals(16, img.getHeight(), e.getKey());
			for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) assertEquals(255, img.getRGB(x, y) >>> 24, e.getKey() + " opaque");
		}
	}
}
