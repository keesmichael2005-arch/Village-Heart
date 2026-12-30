package dev.villageheart.client.heart;

import dev.villageheart.client.art.ModTextures;
import dev.villageheart.core.Balance;
import dev.villageheart.core.Rank;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.guide.GuideRecipes;
import dev.villageheart.core.guide.GuideTask;
import dev.villageheart.core.heart.AlertLine;
import dev.villageheart.core.heart.AppealLines;
import dev.villageheart.core.heart.AppealView;
import dev.villageheart.core.heart.MoodLines;
import dev.villageheart.core.heart.MoodView;
import dev.villageheart.core.heart.VillageRoom;
import dev.villageheart.core.heart.VillageRoom.MoodPlace;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.heart.BuildRow;
import dev.villageheart.core.heart.BuildingRow;
import dev.villageheart.core.heart.DeathCauseText;
import dev.villageheart.core.heart.DeathRow;
import dev.villageheart.core.heart.GoalLine;
import dev.villageheart.core.heart.HeartBook;
import dev.villageheart.core.heart.HeartBook.Bookmark;
import dev.villageheart.core.heart.HeartBook.Box;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.HeartTexts;
import dev.villageheart.core.heart.JobChoice;
import dev.villageheart.core.heart.MemberRow;
import dev.villageheart.core.heart.NeedsFlags;
import dev.villageheart.core.heart.Overview;
import dev.villageheart.core.heart.PeopleView;
import dev.villageheart.core.heart.PersonPage;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.core.heart.ScrollStops;
import dev.villageheart.core.heart.Severity;
import dev.villageheart.core.heart.Stock;
import dev.villageheart.core.heart.StockLine;
import dev.villageheart.core.heart.TextLine;
import dev.villageheart.core.heart.VillagerRow;
import dev.villageheart.core.rank.RankRules;
import dev.villageheart.core.stock.StorageAlert;
import dev.villageheart.heart.HeartMenu;
import dev.villageheart.heart.net.AssignJobPayload;
import dev.villageheart.heart.net.FireWorkerPayload;
import dev.villageheart.heart.net.HeartActionResultPayload;
import dev.villageheart.heart.net.RecheckBuildingPayload;
import dev.villageheart.heart.net.SetRankPayload;
import dev.villageheart.heart.net.TransferOwnershipPayload;
import dev.villageheart.heart.net.TreasuryActionPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Heart screen as a book (#148, DESIGN section 10): an open leather book with two parchment pages, and a coloured bookmark ribbon on the
 * right edge for each part (Village, People, Buildings, Stores, Market, Members, Guide). Each bookmark is a two-page spread; switching
 * bookmarks turns the page. Where everything sits comes from {@link HeartBook}; the book has a fixed size and is drawn scaled down on a
 * screen too small for it, with mouse positions mapped through the same scale. The data comes from {@link HeartMenu#snapshot()}; every write
 * is a payload the server checks again. Visitors get the Village only: the other parts are not even in their snapshot.
 *
 * <p>The old tab indexes stay (append-only): {@link #currentTab()} still returns one, and People shows both the old Villagers and Population
 * tabs. Client tests click through the public helpers here ({@link #tabButtonCentre}, the row and button centres): each one returns the
 * spot, in GUI pixels, where that thing is drawn.
 */
@Environment(EnvType.CLIENT)
public class HeartScreen extends Screen implements MenuAccess<HeartMenu> {
	/** Set by tests: record every drawn rectangle so {@link #layoutProblems()} can check them. */
	public static boolean recordLayout;

	public static final int TAB_RANKS = HeartBook.TAB_RANKS;
	/** The villagers' lives (#132): on the People bookmark with the Villagers tab. */
	public static final int TAB_POPULATION = HeartBook.TAB_POPULATION;
	public static final int TAB_GUIDE = HeartBook.TAB_GUIDE;
	/** The village's numbers over time (#139): the Charts bookmark. */
	public static final int TAB_CHARTS = HeartBook.TAB_CHARTS;
	/** The caravan (#91): the Market bookmark. */
	public static final int TAB_TRADE = HeartBook.TAB_TRADE;
	private static final int TAB_OVERVIEW = HeartBook.TAB_OVERVIEW, TAB_VILLAGERS = HeartBook.TAB_VILLAGERS, TAB_BUILDINGS = HeartBook.TAB_BUILDINGS,
			TAB_STOCKPILE = HeartBook.TAB_STOCKPILE;

	/** A line of writing (the vanilla book's line height), a heading with its rule, and the rows of the lists. */
	static final int LINE_H = 9, HEADING_H = 11, ROW_H = 12, MEMBER_ROW_H = 12, STOCK_ROW_H = 18, TRADE_ROW_H = 20, CONTRACT_ROW_H = 28,
			CONTRACT_HEADING_H = 11, PEOPLE_ROW_H = ROW_H;
	static final int SCROLLBAR_W = 3, BUTTON_GAP = 2;

	// Ink on parchment: today's colours made darker so they read on cream. Each keeps its meaning (green good, red bad, amber a warning).
	static final int INK = 0xFF3B2A1A;
	static final int INK2 = 0xFF6E5638;
	static final int FAINT = 0xFF9C8763;
	static final int GREEN = 0xFF2F7D1F;
	static final int RED = 0xFFA3261B;
	static final int YELLOW = 0xFF9A6400;
	static final int GOLD = 0xFF8C5A12;
	static final int LINK_BLUE = 0xFF2A5DA8;
	/** The XP bar of a worker whose next level waits for a bigger village (M15). */
	static final int LEVEL_CAPPED_GOLD = 0xFFC9A227;
	static final int XP_GREEN = 0xFF4F8F3A, BAR_BG = 0xFFD5C497, BAR_EDGE = 0xFF8A7550, RULE = 0xFFC9B688, SELECTED = 0xFFDCCB9C,
			HOVER = 0x268A6A3A, PAGE_NUMBER = 0xFFBFA87C;
	/** The status line under the book sits on the dimmed world: today's bright colours, with a shadow. */
	static final int STATUS_GREEN = 0xFF55FF55, STATUS_RED = 0xFFFF5555;

	private static final int AREA_RIBBONS = 0, AREA_BODY = 1, AREA_FOOTER = 2;

	private final HeartMenu menu;
	private HeartBook.Layout lay = HeartBook.layout(HeartBook.NEED_W, HeartBook.NEED_H);
	private int tab;
	private final int[] scroll = new int[HeartBook.TABS];
	/** The top of the buttons at the foot of the left and the right page (the page bottom when there are none). */
	private final int[] barTop = new int[2];
	private UUID selectedVillager;
	private BlockPos selectedBuilding;
	private UUID selectedMember;
	private int pendingTransferTicks;
	private int jobIndex;
	private boolean pendingConfirm;
	private boolean actionsDirty = true;
	private int seenVersion = -1;
	private final List<AbstractWidget> actionWidgets = new ArrayList<>();
	private Button doneButton;
	private Component status;
	private boolean statusOk;
	private int statusTicks;
	private final Map<String, ItemStack> stacks = new HashMap<>();
	private String selectedGuide;
	// #132: the people pages
	private boolean showRemembered;
	private UUID selectedPerson;
	private int hireJobIndexSeen = -1;
	private int placeIndex;
	private boolean moving;
	private int clientTicks;
	/** The chosen villager's page scrolls on the right page: how far, and how tall it was last frame. */
	private int personScroll, personContentH;
	/** Where the villager page may stop scrolling, from its last frame. */
	private ScrollStops personStops = ScrollStops.rows(0);
	/** Where the Living and Remembered switches were drawn. */
	private Box livingSwitch, rememberedSwitch;
	/** Pages by villager and job ("id|job"), as the server sent them; with the tick each was asked for. */
	private final Map<String, PersonPage> pages = new HashMap<>();
	private final Map<String, Integer> askedAt = new HashMap<>();
	/** Clickable names on a page (family, friends): {x, y, w, h} and who. */
	private record Link(int x, int y, int w, int h, UUID id) {}
	private final List<Link> links = new ArrayList<>();
	/** The mouse in screen GUI pixels, for tooltips (they are drawn after the book's scale is undone). */
	private int screenMouseX, screenMouseY;

	/** The Charts spread (#139). */
	private final ChartsPage charts = new ChartsPage(this);

	// test hooks
	private record Rect(int area, int group, int x, int y, int w, int h) {}

	private List<Rect> frame = new ArrayList<>();
	private List<Rect> lastFrame = List.of();
	/** What was drawn only in part: a line or an icon the edge of its scroll area or page cut through. */
	private List<Rect> cut = new ArrayList<>();
	private List<Rect> lastCut = List.of();
	private int clipped;
	private int lastClipped;
	/** The last text that was cut off (for test messages). */
	private String lastClippedText = "";

	public String lastClippedText() { return lastClippedText; }
	private int groupCounter;
	private int[] clip = {0, 0, 0, 0};
	/**
	 * A scroll area drawn this frame (for layoutProblems): its rectangle, how far it was scrolled, and the rows drawn in it, each {y, h} on
	 * screen. A list's rows are its whole entries; the villager page's rows are its lines.
	 */
	private record ScrollArea(String name, int x, int y, int w, int h, int offset, List<int[]> rows) {}

	private List<ScrollArea> areas = new ArrayList<>();
	private List<ScrollArea> lastAreas = List.of();
	/** The scroll area being drawn, or null. */
	private ScrollArea area;
	/** True while the area being drawn counts its lines as rows (the villager page): every whole() check is one of its lines. */
	private boolean lineRows;
	/** The villager page's lines, {top, bottom} from the top of its content, drawn or not: where it may stop scrolling. */
	private List<int[]> spans = new ArrayList<>();
	private int scrollbarRight;
	private int lastScrollbarRight;
	/** #155: the title row's art and the bigger sketch drawn this frame (writing must not run onto them), the title as written. */
	private List<Rect> decor = new ArrayList<>();
	private List<Rect> lastDecor = List.of();
	private String titleShown = "", lastTitleShown = "";
	private boolean bigSketch, lastBigSketch;
	/**
	 * Every piece of writing drawn this frame, as drawn, and every one wider than the room it was given (Kees, 2026-12-21: nothing in the
	 * book is cut off, so writing that does not fit is a layout problem, never shortened).
	 */
	private List<String> texts = new ArrayList<>(), lastTexts = List.of();
	private List<String> tooWide = new ArrayList<>(), lastTooWide = List.of();
	static final String ELLIPSIS = "…";

	public HeartScreen(HeartMenu menu, Inventory inventory, Component title) {
		super(title);
		this.menu = menu;
	}

	@Override
	public HeartMenu getMenu() { return menu; }

	// ---- Screen plumbing ----------------------------------------------------------------------

	/** Like vanilla container screens: the world keeps running (else a singleplayer server would pause and never refresh). */
	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public boolean isInGameUi() { return true; }

	@Override
	public void onClose() {
		if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
		else super.onClose();
	}

	@Override
	protected void init() {
		lay = HeartBook.layout(width, height);
		Box d = lay.done();
		doneButton = Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(d.x(), d.y(), d.w(), d.h()).build();
		addRenderableWidget(doneButton);
		actionWidgets.clear();
		barTop[0] = lay.leftPage().bottom();
		barTop[1] = lay.rightPage().bottom();
		actionsDirty = true;
	}

	@Override
	public void tick() {
		super.tick();
		clientTicks++;
		if (statusTicks > 0) statusTicks--;
		if (pendingTransferTicks > 0 && --pendingTransferTicks == 0) {
			pendingConfirm = false;
			actionsDirty = true;
		}
		if (menu.version() != seenVersion) {
			seenVersion = menu.version();
			onSnapshot();
		}
		if (actionsDirty) rebuildActions();
		if (tab == TAB_OVERVIEW) refreshTreasuryButtons();
		if (tab == TAB_STOCKPILE) refreshReserveButtons();
		if (tab == TAB_CHARTS) charts.tick();
	}

	private HeartSnapshot snap() { return menu.snapshot(); }

	private boolean allows(Permission p) { return Permissions.allows(snap().viewerRank(), p); }

	private boolean tabAllowed(int i) { return HeartBook.allowed(i, snap().viewerRank()); }

	/** The one place a tab is chosen: every route (click, key, rank change) ends here, so a locked tab can never be shown. */
	public void selectTab(int i) {
		int next = tabAllowed(i) ? i : TAB_OVERVIEW;
		if (next != tab) {
			tab = next;
			pendingConfirm = false;
			moving = false;
			actionsDirty = true;
			if (tab == TAB_CHARTS) charts.open();
		}
	}

	/** A click on a ribbon or Ctrl+number: a locked bookmark stays shut; a different bookmark turns the page, with the vanilla sound. */
	private void turnTo(int i) {
		if (!tabAllowed(i)) return;
		boolean turn = HeartBook.turnsPage(tab, i);
		selectTab(i);
		if (turn && minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
	}

	private int tab() {
		if (!tabAllowed(tab)) selectTab(TAB_OVERVIEW);
		return tab;
	}

	private boolean onPeople() { return tab == TAB_VILLAGERS || tab == TAB_POPULATION; }

	/** The scroll slot of the current tab: People keeps one list for both of its tabs. */
	private int slot() { return tab == TAB_POPULATION ? TAB_VILLAGERS : tab; }

	private void onSnapshot() {
		selectTab(tab); // a rank change may lock the current tab
		HeartSnapshot s = snap();
		if (selectedVillager != null && s.villagers().stream().noneMatch(v -> v.id().equals(selectedVillager))) {
			if (selectedVillager.equals(selectedPerson)) selectedPerson = null;
			selectedVillager = null;
		}
		if (selectedBuilding != null && s.buildings().stream().noneMatch(b -> pos(b).equals(selectedBuilding))) selectedBuilding = null;
		if (selectedMember != null && s.members().stream().noneMatch(m -> m.id().equals(selectedMember))) {
			selectedMember = null;
			pendingConfirm = false;
		}
		actionsDirty = true;
	}

	public void showResult(HeartActionResultPayload p) {
		Object[] args = p.args().toArray();
		status = Component.translatableWithFallback(p.key(), p.fallback(), args);
		statusOk = p.ok();
		statusTicks = 100;
	}

	private static BlockPos pos(BuildingRow b) { return new BlockPos(b.x(), b.y(), b.z()); }

	// ---- the book's coordinates -----------------------------------------------------------------

	/** The left page's writing: under its title row (#155). */
	private Box leftPage() { return lay.leftBody(); }

	Box rightPage() { return lay.rightPage(); }

	/** A layout position in GUI pixels (what the client tests click). */
	private int[] gui(int x, int y) { return new int[] {(int) Math.round(x * lay.scale()), (int) Math.round(y * lay.scale())}; }

	private int toLayout(int screen) { return (int) Math.floor(lay.toLayout(screen)); }

	private MouseButtonEvent toLayout(MouseButtonEvent ev) {
		if (lay.scale() == 1.0) return ev;
		return new MouseButtonEvent(lay.toLayout(ev.x()), lay.toLayout(ev.y()), ev.buttonInfo());
	}

	/** True for the right-hand page (everything right of the spine). */
	private boolean rightSide(double mx) { return mx >= lay.book().x() + HeartBook.BOOK_W / 2.0; }

	// ---- text helpers -------------------------------------------------------------------------

	static Component t(String suffix, Object... args) { return Component.translatable(HeartTexts.key(suffix), args); }

	private static Component workerSlotsLine(BuildingRow b) {
		String suffix = HeartTexts.workerSlotsSuffix(b.status(), b.workersHere());
		if (suffix.equals("detail.none")) return Component.empty();
		if (suffix.equals("detail.slots")) return t(suffix, b.workersHere(), b.detailCount());
		return t(suffix);
	}

	private void note(int area, int group, int x, int y, int w, int h) {
		if (!recordLayout) return;
		int x2 = Math.min(x + w, clip[2] > 0 ? clip[2] : Integer.MAX_VALUE);
		int y2 = Math.min(y + h, clip[3] > 0 ? clip[3] : Integer.MAX_VALUE);
		int x1 = Math.max(x, clip[0]), y1 = Math.max(y, clip[1]);
		if (x2 > x1 && y2 > y1) {
			frame.add(new Rect(area, group, x1, y1, x2 - x1, y2 - y1));
			// shown, but not whole: the clip cut through it (half a line at the foot of a scrolling page)
			if (x1 != x || y1 != y || x2 != x + w || y2 != y + h) cut.add(new Rect(area, group, x, y, w, h));
		}
	}

	/**
	 * Whether a thing {@code h} high at {@code y} shows whole in the area being drawn (a scrolling page, a list). Scroll areas draw whole
	 * lines, rows and icons only: never half a line at their foot.
	 */
	private boolean whole(int y, int h) {
		boolean whole = clip[3] <= 0 || y >= clip[1] && y + h <= clip[3];
		if (lineRows && area != null) {
			span(y, y + h);
			if (whole) area.rows().add(new int[] {y, h});
		}
		return whole;
	}

	/** On the villager page: content from {@code top} to {@code bottom} (on screen) that a scroll must not stop inside. */
	private void span(int top, int bottom) {
		if (!lineRows || area == null) return;
		int d = area.offset() - area.y();
		spans.add(new int[] {top + d, bottom + d});
	}

	/** A list entry drawn whole at {@code y}, {@code h} high, in the scroll area being drawn. */
	void row(int y, int h) {
		if (area != null) area.rows().add(new int[] {y, h});
	}

	/** Writing drawn this frame (for {@link #layoutProblems}). */
	private void wrote(String s) {
		if (recordLayout) texts.add(s);
	}

	private void wrote(FormattedCharSequence line) {
		if (!recordLayout) return;
		StringBuilder b = new StringBuilder();
		line.accept((i, style, cp) -> {
			b.appendCodePoint(cp);
			return true;
		});
		texts.add(b.toString());
	}

	/** Writing {@code w} px wide was given only {@code maxW}: a layout problem (counted). It is drawn whole all the same, never cut. */
	private void tooWide(String s, int w, int maxW) {
		clipped++;
		lastClippedText = "\"" + s + "\" is " + w + " px in " + maxW;
		if (recordLayout) tooWide.add(lastClippedText);
	}

	/**
	 * Draws {@code c} in ink (no shadow on paper), on one line and whole: nothing in the book is cut off (Kees, 2026-12-21). Writing wider
	 * than {@code maxW} is a layout problem ({@link #tooWide}): where it can be long, the caller wraps it or chooses a shorter designed
	 * wording. Returns the drawn width.
	 */
	private int text(GuiGraphics g, Component c, int x, int y, int maxW, int color, int area, int group) {
		String s = c.getString();
		int w = font.width(s);
		if (w > maxW) tooWide(s, w, maxW);
		if (!whole(y, LINE_H)) return w;
		g.drawString(font, s, x, y, color, area == AREA_FOOTER);
		note(area, group, x, y, w, LINE_H);
		wrote(s);
		return w;
	}

	int text(GuiGraphics g, Component c, int x, int y, int maxW, int color, int group) { return text(g, c, x, y, maxW, color, AREA_BODY, group); }

	void textRight(GuiGraphics g, Component c, int right, int y, int maxW, int color, int group) {
		String s = c.getString();
		int w = font.width(s);
		if (w > maxW) tooWide(s, w, maxW);
		if (!whole(y, LINE_H)) return;
		g.drawString(font, s, right - w, y, color, false);
		note(AREA_BODY, group, right - w, y, w, LINE_H);
		wrote(s);
	}

	/** Draws {@code c} on one line, whole, like {@link #text}; hovering it shows {@code tip} (when there is one). Returns the drawn width. */
	private int line(GuiGraphics g, Component c, Component tip, int x, int y, int maxW, int color, int group, int mx, int my) {
		int w = text(g, c, x, y, maxW, color, group);
		if (tip != null && whole(y, LINE_H) && inside(mx, my, x, y - 1, Math.max(w, maxW), LINE_H)) tip(g, tip);
		return w;
	}

	/** Writes {@code c} wrapped to {@code w}; returns the y under it. */
	int wrap(GuiGraphics g, Component c, int x, int y, int w, int color, int group) {
		for (FormattedCharSequence line : font.split(c, Math.max(10, w))) {
			if (whole(y, LINE_H)) {
				g.drawString(font, line, x, y, color, false);
				note(AREA_BODY, group, x, y, Math.min(w, font.width(line)), LINE_H);
				wrote(line);
			}
			y += LINE_H;
		}
		return y;
	}

	private int wrapHeight(Component c, int w) { return Math.max(1, font.split(c, Math.max(10, w)).size()) * LINE_H; }

	/**
	 * A row's name in lines (core {@link dev.villageheart.core.heart.BookWrap}): the first beside the row's right column ({@code columnW}:
	 * a count, a status icon), every later line the whole {@code nameW}.
	 */
	private List<String> rowLines(Component name, int nameW, int columnW) {
		return dev.villageheart.core.heart.BookWrap.beside(name.getString(), Math.max(10, nameW), columnW, font::width);
	}

	/** Writes {@code lines} one under another from {@code y}; returns the y under them. */
	private int drawLines(GuiGraphics g, List<String> lines, int x, int y, int color, int group) {
		for (String l : lines) {
			if (whole(y, LINE_H)) {
				g.drawString(font, l, x, y, color, false);
				note(AREA_BODY, group, x, y, font.width(l), LINE_H);
				wrote(l);
			}
			y += LINE_H;
		}
		return y;
	}

	/** A heading: the words (wrapped) and a thin rule under them; returns where the writing under it starts. */
	private int heading(GuiGraphics g, Component c, int x, int y, int w, int color) {
		int end = wrap(g, c, x, y, w, color, groupCounter++);
		span(y, end + HEADING_H - LINE_H); // a scroll never stops between a heading's words and its rule
		if (whole(end, 1)) g.fill(x, end, x + w, end + 1, RULE);
		return end + HEADING_H - LINE_H;
	}

	private int headingHeight(Component c, int w) { return wrapHeight(c, w) + HEADING_H - LINE_H; }

	private static Component text(TextLine l) {
		return Component.translatableWithFallback(l.key(), l.fallback(), l.args().toArray());
	}

	private static int severityColor(Severity s) { return s == Severity.DANGER ? RED : YELLOW; }

	private ItemStack stack(String id) {
		return stacks.computeIfAbsent(id, k -> {
			try {
				return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(k)));
			} catch (RuntimeException e) {
				return ItemStack.EMPTY;
			}
		});
	}

	/** An 8 x 8 (or {@code size}) icon on a page, drawn only when it shows whole. */
	void icon(GuiGraphics g, Identifier id, int x, int y, int size, int group) {
		if (!whole(y, size)) return;
		ModTextures.blit(g, id, x, y, size);
		note(AREA_BODY, group, x, y, size, size);
	}

	/** An item's 16 x 16 icon on a page, drawn only when it shows whole. */
	private void item(GuiGraphics g, ItemStack stack, int x, int y, int group) {
		if (!whole(y, 16)) return;
		if (!stack.isEmpty()) g.renderItem(stack, x, y);
		note(AREA_BODY, group, x, y, 16, 16);
	}

	/** A vanilla tooltip at the mouse, wrapped to a readable width. */
	void tip(GuiGraphics g, Component c) { g.setTooltipForNextFrame(font, font.split(c, 240), screenMouseX, screenMouseY); }

	static boolean inside(int mx, int my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	/** Draws within {x, y, w, h} only (and records only what shows there). */
	private void beginClip(GuiGraphics g, int[] r) {
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
	}

	private void endClip(GuiGraphics g) {
		g.disableScissor();
		clip = new int[] {0, 0, 0, 0};
	}

	/**
	 * Draws a scroll area: within {x, y, w, h} only, scrolled by {@code offset}. A list marks each entry it draws with {@link #row}; with
	 * {@code lines}, every line drawn is a row (the villager page).
	 */
	void beginScroll(GuiGraphics g, String name, int[] r, int offset, boolean lines) {
		beginClip(g, r);
		area = new ScrollArea(name, r[0], r[1], r[2], r[3], offset, new ArrayList<>());
		lineRows = lines;
		if (lines) spans = new ArrayList<>();
	}

	void endScroll(GuiGraphics g) {
		endClip(g);
		if (recordLayout && area != null) areas.add(area);
		area = null;
		lineRows = false;
	}

	// ---- the lists ------------------------------------------------------------------------------

	/** GUI coordinates of the middle of tab {@code i}'s ribbon (for tests): People's upper half is Villagers, its lower half Population. */
	public int[] tabButtonCentre(int i) {
		int[] c = lay.tabCentre(i);
		return gui(c[0], c[1]);
	}

	public int currentTab() { return tab; }

	public int clippedThisFrame() { return lastClipped; }

	/** Every piece of writing the last frame drew, line by line, as drawn (for tests). */
	public List<String> textsShown() { return List.copyOf(lastTexts); }

	/** The scrolling list's rectangle {x, y, w, h} on the current tab: on the left page, under its heading, above its buttons. */
	int[] listRect() {
		Box l = leftPage();
		int top = l.y(), bottom = Math.min(l.bottom(), barTop[0]);
		switch (tab) {
			case TAB_VILLAGERS, TAB_POPULATION -> top += HEADING_H + 2;
			case TAB_RANKS -> top += membersHeaderH();
			case TAB_GUIDE -> top += guideHeaderH();
			case TAB_TRADE -> top += HEADING_H + 1;
			default -> { }
		}
		return new int[] {l.x(), top, l.w(), Math.max(0, bottom - top)};
	}

	/** Rows leave room for the scrollbar at the list's right edge. */
	static int rowWidth(int[] r) { return r[2] - SCROLLBAR_W - 2; }

	private int contentHeight() {
		HeartSnapshot s = snap();
		return switch (tab) {
			case TAB_VILLAGERS, TAB_POPULATION -> peopleHeight();
			case TAB_BUILDINGS -> (s.buildings().size() + (s.moreBuildings() > 0 ? 1 : 0)) * ROW_H;
			case TAB_STOCKPILE -> sum(stockRowHeights());
			case TAB_RANKS -> (s.members().size() + (s.moreMembers() > 0 ? 1 : 0)) * MEMBER_ROW_H;
			case TAB_GUIDE -> guideContentHeight();
			case TAB_TRADE -> sum(priceRowHeights());
			case TAB_CHARTS -> dev.villageheart.core.history.Series.values().length * ChartsPage.ROW_H;
			default -> 0;
		};
	}

	private static int sum(int[] hs) {
		int h = 0;
		for (int x : hs) h += x;
		return h;
	}

	/**
	 * Where the current tab's list may stop scrolling: at the top of each of its rows, so the first row drawn starts at the list's top (a
	 * row partly outside the list is not drawn, and an offset inside one would leave a hole).
	 */
	private ScrollStops listStops() {
		HeartSnapshot s = snap();
		int viewH = listRect()[3];
		return switch (tab) {
			case TAB_VILLAGERS, TAB_POPULATION -> ScrollStops.rows(viewH, peopleEntries().stream().mapToInt(PeopleEntry::h).toArray());
			case TAB_BUILDINGS -> ScrollStops.uniform(viewH, s.buildings().size() + (s.moreBuildings() > 0 ? 1 : 0), ROW_H);
			case TAB_STOCKPILE -> ScrollStops.rows(viewH, stockRowHeights());
			case TAB_RANKS -> ScrollStops.uniform(viewH, s.members().size() + (s.moreMembers() > 0 ? 1 : 0), MEMBER_ROW_H);
			case TAB_GUIDE -> ScrollStops.rows(viewH, guideEntries().stream().mapToInt(GuideEntry::h).toArray());
			case TAB_TRADE -> ScrollStops.rows(viewH, priceRowHeights());
			case TAB_CHARTS -> ScrollStops.uniform(viewH, dev.villageheart.core.history.Series.values().length, ChartsPage.ROW_H);
			default -> ScrollStops.rows(viewH);
		};
	}

	/** Maximum scroll offset (pixels) of the current tab's list: the top of the row from which the rest of the list shows whole. */
	public int maxScrollAmount() { return listStops().max(); }

	public int scrollAmount() { return scroll[slot()]; }

	private void clampScroll() { scroll[slot()] = listStops().snap(scroll[slot()]); }

	/** Scrolls list offset {@code y} (height {@code h}) into view on the current list, stopping at a row's top; returns its top on screen. */
	private int scrollIntoView(int y, int h, int[] r) {
		int sl = slot();
		scroll[sl] = listStops().show(scroll[sl], y, h);
		return r[1] + y - scroll[sl];
	}

	/** Wheel notches as rows to move: down is positive, and a trackpad's part of a notch still moves one row. */
	private static int notches(double sy) {
		if (sy == 0) return 0;
		return (sy > 0 ? -1 : 1) * Math.max(1, (int) Math.round(Math.abs(sy)));
	}

	private VillagerRow selectedRow() {
		if (selectedVillager == null) return null;
		for (VillagerRow v : snap().villagers()) if (v.id().equals(selectedVillager)) return v;
		return null;
	}

	private MemberRow selectedMemberRow() {
		if (selectedMember == null) return null;
		for (MemberRow m : snap().members()) if (m.id().equals(selectedMember)) return m;
		return null;
	}

	/** GUI coordinates of the middle of the row of player {@code id} on the Members bookmark, scrolling it into view; null when not listed. */
	public int[] memberRowCentre(UUID id) {
		if (tab != TAB_RANKS) return null;
		List<MemberRow> rows = snap().members();
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).id().equals(id)) continue;
			int[] r = listRect();
			int top = scrollIntoView(i * MEMBER_ROW_H, MEMBER_ROW_H, r);
			return gui(r[0] + 60, top + MEMBER_ROW_H / 2);
		}
		return null;
	}

	/** GUI coordinates of the middle of the last button on the pages (the Transfer button on Members); null when none. */
	public int[] lastActionCentre() {
		if (actionWidgets.isEmpty()) return null;
		return centre(actionWidgets.get(actionWidgets.size() - 1));
	}

	/** The centre of the {@code i}-th button on the pages, in the order they were added (tests), or null. */
	public int[] actionCentre(int i) {
		if (i < 0 || i >= actionWidgets.size()) return null;
		return centre(actionWidgets.get(i));
	}

	/** GUI coordinates of the middle of the first button on the pages (the guard's Shift button on People); null when none. */
	public int[] firstActionCentre() {
		if (actionWidgets.isEmpty()) return null;
		return centre(actionWidgets.get(0));
	}

	private int[] centre(AbstractWidget w) { return gui(w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2); }

	/** The labels of the buttons on the pages, in the order they were added (for tests: the Village's treasury buttons). */
	public List<String> actionLabels() {
		List<String> out = new ArrayList<>();
		for (AbstractWidget w : actionWidgets) out.add(w.getMessage().getString());
		return out;
	}

	/** True while the Transfer button asks for its second click. */
	public boolean transferPending() { return pendingConfirm && tab == TAB_RANKS; }

	/** GUI coordinates of the middle of the row of villager {@code id} on People, scrolling it into view first; null when not listed. */
	public int[] villagerRowCentre(UUID id) {
		if (!onPeople()) return null;
		int[] r = listRect();
		int y = 0;
		for (PeopleEntry e : peopleEntries()) {
			if (e.kind() == ENTRY_ROW && e.villager() != null && e.id().equals(id)) {
				int top = scrollIntoView(y, e.h(), r);
				return gui(r[0] + 40, top + e.h() / 2);
			}
			y += e.h();
		}
		return null;
	}

	/** Index of the first People row that is at least partly visible (for scroll tests). */
	public int firstVisibleVillagerRow() { return scroll[TAB_VILLAGERS] / PEOPLE_ROW_H; }

	public List<String> layoutProblems() {
		List<String> out = new ArrayList<>();
		Box book = lay.book(), left = lay.leftPaper(), right = lay.rightPaper();
		Box ribbons = new Box(book.right() - HeartBook.RIBBON_TUCK, book.y(), HeartBook.RIBBON_TUCK + HeartBook.RIBBON_OPEN_OUT, book.h());
		Box footer = new Box(0, book.bottom(), lay.width(), lay.height() - book.bottom());
		Map<Integer, List<Rect>> groups = new HashMap<>();
		for (Rect r : lastFrame) {
			boolean ok = switch (r.area()) {
				case AREA_RIBBONS -> within(ribbons, r);
				case AREA_FOOTER -> within(footer, r);
				default -> within(left, r) || within(right, r);
			};
			if (!ok) out.add((r.area() == AREA_BODY ? "off its page: " : "outside its area: ") + r);
			if (r.x() < 0 || r.y() < 0 || r.x() + r.w() > lay.width() || r.y() + r.h() > lay.height()) out.add("outside the window: " + r);
			if (r.group() >= 0) groups.computeIfAbsent(r.group(), k -> new ArrayList<>()).add(r);
		}
		for (List<Rect> g : groups.values()) {
			for (int i = 0; i < g.size(); i++) for (int j = i + 1; j < g.size(); j++) {
				Rect a = g.get(i), b = g.get(j);
				if (a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h()) {
					out.add("overlap: " + a + " and " + b);
				}
			}
		}
		// every button on the pages sits on its page, not across the spine or off the paper
		for (AbstractWidget w : actionWidgets) {
			Rect r = new Rect(AREA_BODY, -1, w.getX(), w.getY(), w.getWidth(), w.getHeight());
			if (!within(leftPage(), r) && !within(rightPage(), r)) out.add("button off its page: " + w.getMessage().getString() + " " + r);
		}
		if (lastScrollbarRight > lay.width() - 2) out.add("scrollbar at " + lastScrollbarRight + " is outside the window");
		// #155: no writing, icon or button on the title row's art (the letter's box, the sketch, the divider) or on a bigger sketch
		for (Rect d : lastDecor) {
			for (Rect r : lastFrame) {
				if (r.area() != AREA_BODY || r.group() == d.group() && d.group() >= 0) continue;
				if (overlaps(d, r.x(), r.y(), r.w(), r.h())) out.add("on the art of its page: " + r + " on " + d);
			}
			for (AbstractWidget w : actionWidgets) {
				if (overlaps(d, w.getX(), w.getY(), w.getWidth(), w.getHeight())) out.add("a button on the art of its page: " + w.getMessage().getString() + " on " + d);
			}
		}
		// a line or an icon is drawn whole or not at all: the edge of a scroll area or a page never cuts through one
		for (Rect r : lastCut) out.add("cut by the edge of its area: " + r);
		// a scroll area shows no hole: scrolled, its first row starts at its top; and no gap taller than a line sits between its rows
		for (ScrollArea a : lastAreas) {
			if (a.rows().isEmpty()) continue;
			List<int[]> rows = new ArrayList<>(a.rows());
			rows.sort(Comparator.comparingInt(r -> r[0]));
			int first = rows.get(0)[0];
			if (a.offset() > 0 && first > a.y() + 1) {
				out.add("hole at the top of the scrolled " + a.name() + ": its first row starts " + (first - a.y()) + " px below the top (scrolled "
						+ a.offset() + ")");
			}
			int bottom = first + rows.get(0)[1];
			for (int[] r : rows) {
				if (r[0] - bottom > LINE_H) out.add("hole in the " + a.name() + ": " + (r[0] - bottom) + " px of blank paper between rows at y " + bottom + " and " + r[0]);
				bottom = Math.max(bottom, r[0] + r[1]);
			}
		}
		// every button's label fits inside the button whole: never shortened with "…" (Kees, 2026-12-21)
		for (AbstractWidget w : actionWidgets) {
			if (w instanceof PageButton pb) {
				String shown = pb.shownLabel(font), whole = pb.getMessage().getString();
				int lw = font.width(shown);
				if (lw > pb.innerWidth()) out.add("label wider than its button: \"" + shown + "\" is " + lw + " px in " + pb.innerWidth());
				if (!shown.equals(whole) || shown.endsWith(ELLIPSIS)) out.add("label cut off with \"" + ELLIPSIS + "\": \"" + whole + "\" shows as \"" + shown + "\"");
			}
		}
		// the search box's placeholder fits inside the box
		if (tradeSearch != null && actionWidgets.contains(tradeSearch) && tradeSearchHint != null) {
			if (font.width(tradeSearchHint.getString()) > tradeSearch.getInnerWidth()) {
				out.add("placeholder wider than its box: \"" + tradeSearchHint.getString() + "\" in " + tradeSearch.getInnerWidth());
			}
			if (tradeSearchHint.getString().endsWith(ELLIPSIS)) out.add("placeholder cut off with \"" + ELLIPSIS + "\": \"" + tradeSearchHint.getString() + "\"");
		}
		// nothing in the book is shown cut off (Kees, 2026-12-21, "the market one has words cut off"): no writing ends in "…", and none is
		// wider than its room (it would run off its page or into its neighbour)
		for (String t : lastTexts) if (t.stripTrailing().endsWith(ELLIPSIS)) out.add("writing cut off with \"" + ELLIPSIS + "\": \"" + t + "\"");
		for (String t : lastTooWide) out.add("writing wider than its room: " + t);
		return out;
	}

	private static boolean overlaps(Rect a, int x, int y, int w, int h) { return a.x() < x + w && x < a.x() + a.w() && a.y() < y + h && y < a.y() + a.h(); }

	private static boolean within(Box b, Rect r) { return r.x() >= b.x() && r.y() >= b.y() && r.x() + r.w() <= b.right() && r.y() + r.h() <= b.bottom(); }

	// ---- the buttons on the pages -----------------------------------------------------------------

	PageButton button(Component label, Button.OnPress onPress) {
		return new PageButton(label, Math.min(leftPage().w(), PageButton.widthFor(font, label)), onPress);
	}

	/** A page's main action (#155): a red ribbon banner instead of a parchment button. */
	private PageButton banner(Component label, Button.OnPress onPress) {
		return new BannerButton(label, Math.min(leftPage().w(), BannerButton.widthFor(font, label)), onPress);
	}

	/** The labels of the ribbon-banner buttons on the pages, in the order they were added (for tests). */
	public List<String> bannerLabels() {
		List<String> out = new ArrayList<>();
		for (AbstractWidget w : actionWidgets) if (w instanceof BannerButton) out.add(w.getMessage().getString());
		return out;
	}

	/**
	 * Lays {@code ws} out across {@code page}, left to right, a new row when one is full, the last row on the page's foot. Returns the
	 * top of the buttons (the writing on the page ends above it); the page's foot when there are none.
	 */
	private int flowUp(List<? extends AbstractWidget> ws, Box page) {
		if (ws.isEmpty()) return page.bottom();
		List<List<AbstractWidget>> rows = new ArrayList<>();
		List<AbstractWidget> row = new ArrayList<>();
		int used = 0;
		for (AbstractWidget w : ws) {
			w.setWidth(Math.min(page.w(), w.getWidth()));
			int need = (row.isEmpty() ? 0 : BUTTON_GAP) + w.getWidth();
			if (!row.isEmpty() && used + need > page.w()) {
				rows.add(row);
				row = new ArrayList<>();
				used = 0;
				need = w.getWidth();
			}
			row.add(w);
			used += need;
		}
		rows.add(row);
		int h = PageButton.H;
		int top = page.bottom() - rows.size() * h - (rows.size() - 1) * BUTTON_GAP;
		int y = top;
		for (List<AbstractWidget> r : rows) {
			int x = page.x();
			for (AbstractWidget w : r) {
				w.setX(x);
				w.setY(y);
				x += w.getWidth() + BUTTON_GAP;
			}
			y += h + BUTTON_GAP;
		}
		return top - 3;
	}

	private void rebuildActions() {
		actionsDirty = false;
		for (AbstractWidget w : actionWidgets) removeWidget(w);
		actionWidgets.clear();
		barTop[0] = leftPage().bottom();
		barTop[1] = rightPage().bottom();
		tradeSearch = null;
		switch (tab) {
			case TAB_OVERVIEW -> treasuryBar();
			case TAB_VILLAGERS, TAB_POPULATION -> peopleBar();
			case TAB_RANKS -> membersBar();
			case TAB_STOCKPILE -> reserveBar();
			case TAB_TRADE -> tradeBar();
			case TAB_CHARTS -> {
				for (PageButton b : charts.buttons()) addAction(b);
				barTop[1] = flowUp(actionWidgets, rightPage());
			}
			case TAB_BUILDINGS -> {
				if (allows(Permission.RECHECK_BUILDING) && selectedBuilding != null) {
					BlockPos p = selectedBuilding;
					barTop[1] = flowUp(List.of(addAction(banner(t("check_now"), b -> ClientPlayNetworking.send(new RecheckBuildingPayload(menu.containerId, p))))),
							rightPage());
				}
			}
			default -> { }
		}
	}

	/**
	 * A button's label, whole (Kees, 2026-12-21: nothing in the book is cut off): the first of {@code labels}, from the longest wording to
	 * the shortest designed one, that fits a button on a page.
	 */
	private Component label(boolean banner, Component... labels) { return PageButton.pick(font, rightPage().w(), banner, labels); }

	private <T extends AbstractWidget> T addAction(T w) {
		actionWidgets.add(w);
		addRenderableWidget(w);
		return w;
	}

	/** The chosen villager's buttons, at the foot of the right page: a worker's Shift, Role, Fire and Move; a jobless villager's hire. */
	private void peopleBar() {
		VillagerRow r = selectedRow();
		if (r == null) return;
		List<AbstractWidget> bar = new ArrayList<>();
		if (r.isWorker()) {
			// the guard's Shift button stays the first of the bar (tests click it as such), Role beside it, then Fire
			if (r.shift().isGuard() && allows(Permission.SET_GUARD_SHIFT)) {
				UUID sid = r.id();
				int next = r.shift().nextChoice();
				bar.add(addAction(button(Component.translatable(HeartTexts.key("shift.button"), Component.translatable(HeartTexts.key("shift.choice." + (r.shift().pinned()
						? (r.shift() == dev.villageheart.core.heart.GuardShiftView.DAY_PINNED ? 1 : 2) : 0)))),
						b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.SetGuardShiftPayload(menu.containerId, sid, next)))));
				// #52: Sword or Bow, beside the Shift button
				int nextRole = r.role().next().ordinal();
				bar.add(addAction(button(Component.translatable(HeartTexts.key("role.button"), Component.translatable(HeartTexts.key("role." + r.role().id()))),
						b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.SetGuardRolePayload(menu.containerId, sid, nextRole)))));
			}
			if (allows(Permission.FIRE)) {
				UUID id = r.id();
				bar.add(addAction(button(t("fire"), b -> ClientPlayNetworking.send(new FireWorkerPayload(menu.containerId, id)))));
			}
			if (allows(Permission.MOVE_WORKER)) moveButtons(r, bar);
		} else if (allows(Permission.HIRE) && !r.nitwit()) {
			List<JobChoice> choices = snap().jobChoices();
			if (choices.isEmpty()) return;
			jobIndex = Math.floorMod(jobIndex, choices.size());
			if (jobIndex != hireJobIndexSeen) {
				hireJobIndexSeen = jobIndex;
				placeIndex = 0;
			}
			JobChoice c = choices.get(jobIndex);
			Component jobName = jobName(c.jobId());
			bar.add(addAction(button(label(false, t("villagers.job", jobName, c.freeSlots()), t("villagers.job_short", jobName, c.freeSlots())), b -> {
				jobIndex++;
				pendingConfirm = false;
				actionsDirty = true;
			})));
			boolean usable = c.freeSlots() > 0 && !c.tierLocked();
			// #132: the building, each with how this villager would get on there
			PersonPage page = usable ? pageFor(r.id(), c.jobId()) : null;
			List<PersonPage.PlaceRow> places = page == null ? List.of() : page.places();
			PersonPage.PlaceRow place = places.isEmpty() ? null : places.get(Math.floorMod(placeIndex, places.size()));
			if (!pendingConfirm && usable) {
				Button where = button(place == null ? (page == null ? t("people.loading") : label(false, t("place.none"), t("place.none_short"))) : placeLabel(place),
						b -> {
							placeIndex++;
							actionsDirty = true;
						});
				where.active = places.size() > 1;
				if (place != null) where.setTooltip(Tooltip.create(placeTip(place)));
				else if (page != null) where.setTooltip(Tooltip.create(t("place.none")));
				bar.add(addAction(where));
			}
			Optional<BlockPos> at = place == null ? Optional.empty() : Optional.of(new BlockPos(place.x(), place.y(), place.z()));
			Component label = pendingConfirm ? label(true, t("confirm_trades"), t("confirm_trades_short")) : Component.translatable(HeartTexts.key("assign"));
			Button assign = banner(label, b -> {
				if (r.hasTraded() && !pendingConfirm) {
					pendingConfirm = true;
					actionsDirty = true;
					return;
				}
				pendingConfirm = false;
				ClientPlayNetworking.send(new AssignJobPayload(menu.containerId, r.id(), c.jobId(), at));
				forgetPages();
				actionsDirty = true;
			});
			assign.active = usable;
			if (!usable) assign.setTooltip(Tooltip.create(t(c.tierLocked() ? "assign.tier_locked" : "assign.no_slot")));
			else if (pendingConfirm) assign.setTooltip(Tooltip.create(t("confirm_trades")));
			bar.add(addAction(assign));
		}
		barTop[1] = flowUp(bar, rightPage());
	}

	/** The rank buttons and Transfer, under the chosen player on the right page. */
	private void membersBar() {
		if (!allows(Permission.MANAGE_RANKS)) return;
		MemberRow m = selectedMemberRow();
		if (m == null || m.rank() == Rank.OWNER) return;
		UUID id = m.id();
		Rank current = m.rank();
		List<AbstractWidget> bar = new ArrayList<>();
		bar.add(rankButton("ranks.make_steward", Rank.STEWARD, current, id));
		bar.add(rankButton("ranks.make_resident", Rank.RESIDENT, current, id));
		bar.add(rankButton("ranks.make_visitor", Rank.VISITOR, current, id));
		boolean member = current == Rank.STEWARD || current == Rank.RESIDENT;
		Component label = pendingConfirm ? label(true, t("ranks.transfer_confirm", m.name()), t("ranks.transfer_confirm_short")) : t("ranks.transfer");
		Button transfer = banner(label, b -> {
			if (!pendingConfirm) {
				pendingConfirm = true;
				pendingTransferTicks = 100;
				actionsDirty = true;
				return;
			}
			pendingConfirm = false;
			pendingTransferTicks = 0;
			ClientPlayNetworking.send(new TransferOwnershipPayload(menu.containerId, id, current.ordinal()));
			actionsDirty = true;
		});
		if (pendingConfirm) transfer.setTooltip(Tooltip.create(t("ranks.transfer_confirm_tip", m.name())));
		boolean mayTransfer = allows(Permission.TRANSFER_OWNERSHIP);
		transfer.active = mayTransfer && member;
		if (!mayTransfer) transfer.setTooltip(Tooltip.create(t("ranks.transfer_owner_only")));
		else if (!member) transfer.setTooltip(Tooltip.create(t("ranks.transfer_needs_member")));
		bar.add(addAction(transfer));
		barTop[1] = flowUp(bar, rightPage());
	}

	// ---- villager lives (#132): pages, the building choice, Move ----------------------------------------------

	private static String pageKey(UUID id, String job) { return id + "|" + job; }

	/** The page of a villager (with the buildings of {@code job}), asking the server for it when it has none or an old one. */
	private PersonPage pageFor(UUID id, String job) {
		String key = pageKey(id, job);
		Integer asked = askedAt.get(key);
		if (asked == null || clientTicks - asked > 200) {
			askedAt.put(key, clientTicks);
			ClientPlayNetworking.send(new dev.villageheart.heart.net.PersonRequestPayload(menu.containerId, id, job));
		}
		return pages.get(key);
	}

	/** A page arrived from the server. */
	public void showPage(dev.villageheart.heart.net.PersonPagePayload p) {
		pages.put(pageKey(p.page().id(), p.page().placesJob()), p.page());
		actionsDirty = true;
	}

	/** The village's history arrived from the server (#139). */
	public void showHistory(dev.villageheart.heart.net.HistoryPayload p) { charts.accept(p.rows()); }

	/** The buttons on the pages are made again on the next tick. */
	void actionsChanged() { actionsDirty = true; }

	/** A new group of things that must not overlap each other (for {@link #layoutProblems}). */
	int nextGroup() { return groupCounter++; }

	/** How many days of history the Charts have; -1 until the server answered (for tests). */
	public int chartDaysRecorded() { return charts.recorded(); }

	/** How many days the Charts show in the chosen range (for tests). */
	public int chartDaysShown() { return charts.daysShown(); }

	/** The numbers whose charts are shown, in their order (for tests). */
	public List<dev.villageheart.core.history.Series> chartsShown() { return charts.shownSeries(); }

	/** The day under the mouse on the Charts, or -1 (for tests). */
	public long chartHoveredDay() { return charts.hoveredDay(); }

	/** GUI coordinates of a number's row on the Charts' left page (for tests). */
	public int[] chartNameCentre(dev.villageheart.core.history.Series s) {
		int[] c = charts.nameCentre(s);
		return gui(c[0], c[1]);
	}

	/** Whether that row is wholly in view (for tests). */
	public boolean chartNameVisible(dev.villageheart.core.history.Series s) {
		int[] r = listRect(), c = charts.nameCentre(s);
		return c[1] - ChartsPage.ROW_H / 2 >= r[1] && c[1] + ChartsPage.ROW_H / 2 <= r[1] + r[3];
	}

	/** GUI coordinates of the middle of the Charts' left page (for tests). */
	public int[] chartListCentre() {
		int[] r = listRect();
		return gui(r[0] + r[2] / 2, r[1] + r[3] / 2);
	}

	/** GUI coordinates of the {@code i}-th day shown, in the first chart (for tests). */
	public int[] chartDayPoint(int i) {
		int[] c = charts.dayPoint(i);
		return gui(c[0], c[1]);
	}

	private void forgetPages() {
		pages.clear();
		askedAt.clear();
	}

	/** The page shown for the chosen villager on People, or null while it loads. */
	public PersonPage shownPage() { return selectedPerson == null ? null : pages.get(pageKey(selectedPerson, "")); }

	/** Test hook: choose a villager on People, as a click on its row does. */
	public void selectVillager(UUID id) { choose(id, true); }

	/** Test hook: pick the job the hire button shows, as clicking it round does. */
	public void selectJob(String jobId) {
		List<JobChoice> choices = snap().jobChoices();
		for (int i = 0; i < choices.size(); i++) if (choices.get(i).jobId().equals(jobId)) jobIndex = i;
		actionsDirty = true;
	}

	/** Opens a villager's page on People (a click on a name on a page; tests use it too). */
	public void openPerson(UUID id) {
		boolean listed = snap().villagers().stream().anyMatch(v -> v.id().equals(id));
		choose(id, listed);
	}

	/** Chooses the villager {@code id}: its page opens on the right; {@code villager} when it is in the snapshot (and so has buttons). */
	private void choose(UUID id, boolean villager) {
		if (!id.equals(selectedPerson) || villager != id.equals(selectedVillager)) {
			pendingConfirm = false;
			moving = false;
			placeIndex = 0;
			personScroll = 0;
		}
		selectedPerson = id;
		selectedVillager = villager ? id : null;
		pageFor(id, "");
		actionsDirty = true;
	}

	private static String buildingName(String typeId) {
		return BuildingType.byId(typeId).map(t -> HeartTexts.english("building." + t.id())).orElse(typeId);
	}

	private static Component signed(int n) { return Component.literal(n > 0 ? "+" + n : Integer.toString(n)); }

	private static Component teamText(int percent) {
		return dev.villageheart.core.heart.PeoplePages.teamText(percent).map(HeartScreen::text).orElse(Component.empty());
	}

	/**
	 * "Farmhouse at 12, -40" and, when there is one, the team effect ("Team +5%"), as long as the button fits on the page; else
	 * "Farmhouse 12, -40 Team +5%", else "Farmhouse Team +5%" (the tooltip has the place in full).
	 */
	private Component placeLabel(PersonPage.PlaceRow p) {
		String name = buildingName(p.typeId());
		List<Component> tries = List.of(t("place.button", name, p.x(), p.z()), t("place.button_short", name, p.x(), p.z()), Component.literal(name));
		Component out = null;
		for (Component c : tries) {
			out = p.team() == 0 ? c : c.copy().append(" ").append(teamText(p.team()).copy().withColor(p.team() > 0 ? GREEN : RED));
			if (PageButton.widthFor(font, out) <= rightPage().w()) break;
		}
		return out;
	}

	private static Component placeTip(PersonPage.PlaceRow p) {
		var c = t("place.button", buildingName(p.typeId()), p.x(), p.z()).copy().append(" (").append(t("place.free", p.free())).append(")");
		if (p.mates().isEmpty()) return c.append("\n").append(t("team.none"));
		for (var m : p.mates()) c.append("\n").append(t(m.score() > 0 ? "team.likes" : "team.dislikes", m.name(), signed(m.score())));
		return c.append("\n").append(t("place.tip"));
	}

	/** Move (#132): a worker goes to another building of its job with a free slot, keeping its level and pay. */
	private void moveButtons(VillagerRow r, List<AbstractWidget> bar) {
		if (!moving) {
			Button move = button(t("move"), b -> {
				moving = true;
				placeIndex = 0;
				actionsDirty = true;
			});
			move.setTooltip(Tooltip.create(t("move.tip")));
			bar.add(addAction(move));
			return;
		}
		PersonPage page = pageFor(r.id(), r.jobId());
		List<PersonPage.PlaceRow> places = page == null ? List.of() : page.places();
		PersonPage.PlaceRow place = places.isEmpty() ? null : places.get(Math.floorMod(placeIndex, places.size()));
		Button where = button(place == null ? (page == null ? t("people.loading") : label(false, t("move.none"), t("move.none_short"))) : placeLabel(place), b -> {
			placeIndex++;
			actionsDirty = true;
		});
		where.active = places.size() > 1;
		if (place != null) where.setTooltip(Tooltip.create(placeTip(place)));
		else if (page != null) where.setTooltip(Tooltip.create(t("move.none")));
		bar.add(addAction(where));
		Button go = banner(t("move.confirm"), b -> {
			ClientPlayNetworking.send(new dev.villageheart.heart.net.MoveWorkerPayload(menu.containerId, r.id(), new BlockPos(place.x(), place.y(), place.z())));
			moving = false;
			forgetPages();
			actionsDirty = true;
		});
		go.active = place != null;
		bar.add(addAction(go));
	}

	// ---- People: everyone on the left, the chosen villager on the right ------------------------------------

	private static final int ENTRY_HEADING = 0, ENTRY_ROW = 1, ENTRY_MORE = 2;

	/** One line of the People list: a heading, a villager (from the snapshot, or a child or the remembered from the lives) or "and N more". */
	private record PeopleEntry(int kind, Component label, UUID id, VillagerRow villager, PeopleView.PersonRow person, int h) {}

	/** The living, grouped: workers by job, then those with no job, then the children; or the remembered dead. */
	private List<PeopleEntry> peopleEntries() {
		List<PeopleEntry> out = new ArrayList<>();
		PeopleView view = menu.people();
		if (showRemembered) {
			for (PeopleView.PersonRow p : view.remembered()) out.add(new PeopleEntry(ENTRY_ROW, null, p.id(), null, p, personRowH(null, p)));
			return out;
		}
		HeartSnapshot s = snap();
		List<VillagerRow> workers = new ArrayList<>(), others = new ArrayList<>();
		Set<UUID> listed = new HashSet<>();
		for (VillagerRow v : s.villagers()) {
			(v.isWorker() ? workers : others).add(v);
			listed.add(v.id());
		}
		workers.sort(Comparator.comparing(VillagerRow::jobId)); // stable: within a job, the snapshot's order
		List<PeopleView.PersonRow> kids = new ArrayList<>();
		for (PeopleView.PersonRow p : view.living()) if (p.kind() == PeopleView.PersonRow.BABY && !listed.contains(p.id())) kids.add(p);
		if (!workers.isEmpty()) {
			out.add(new PeopleEntry(ENTRY_HEADING, t("people.workers").copy().append(" (" + workers.size() + ")"), null, null, null, HEADING_H + 1));
			for (VillagerRow v : workers) out.add(new PeopleEntry(ENTRY_ROW, null, v.id(), v, view.row(v.id()).orElse(null), personRowH(v, null)));
		}
		if (!others.isEmpty()) {
			out.add(new PeopleEntry(ENTRY_HEADING, t("people.no_job").copy().append(" (" + others.size() + ")"), null, null, null, HEADING_H + 1));
			for (VillagerRow v : others) out.add(new PeopleEntry(ENTRY_ROW, null, v.id(), v, view.row(v.id()).orElse(null), personRowH(v, null)));
		}
		if (!kids.isEmpty()) {
			out.add(new PeopleEntry(ENTRY_HEADING, t("people.children").copy().append(" (" + kids.size() + ")"), null, null, null, HEADING_H + 1));
			for (PeopleView.PersonRow p : kids) out.add(new PeopleEntry(ENTRY_ROW, null, p.id(), null, p, personRowH(null, p)));
		}
		if (s.moreVillagers() > 0) out.add(new PeopleEntry(ENTRY_MORE, t("villagers.more", s.moreVillagers()), null, null, null, PEOPLE_ROW_H));
		return out;
	}

	/** A People row's name: the villager's, else the person's. */
	private static String personName(VillagerRow v, PeopleView.PersonRow p) { return v != null ? v.name() : p != null ? p.name() : ""; }

	/**
	 * A People row's name in lines: after its job icon, its first line beside the status icon (a worker's), the later ones to the row's
	 * margin.
	 */
	private List<String> personLines(VillagerRow v, PeopleView.PersonRow p, int w) {
		return rowLines(Component.literal(personName(v, p)), w - 13, v != null && statusIcon(v) != null ? 11 : 0);
	}

	/**
	 * A People row is one line high; a name too long for it goes on to more lines and the row grows (Kees, 2026-12-21: nothing in the book
	 * is cut off).
	 */
	private int personRowH(VillagerRow v, PeopleView.PersonRow p) {
		return PEOPLE_ROW_H + (personLines(v, p, rowWidth(listRect())).size() - 1) * LINE_H;
	}

	private int peopleHeight() {
		int h = 0;
		for (PeopleEntry e : peopleEntries()) h += e.h();
		return h;
	}

	/** GUI coordinates of the middle of the People row of {@code id} (for tests), scrolling it into view; null when not listed. */
	public int[] personRowCentre(UUID id) {
		if (!onPeople()) return null;
		int[] r = listRect();
		int y = 0;
		for (PeopleEntry e : peopleEntries()) {
			if (e.kind() == ENTRY_ROW && e.id().equals(id)) {
				int top = scrollIntoView(y, e.h(), r);
				return gui(r[0] + 40, top + e.h() / 2);
			}
			y += e.h();
		}
		return null;
	}

	private boolean peopleClick(double mx, double my) {
		if (rightSide(mx)) {
			for (Link l : links) {
				if (mx >= l.x() && mx < l.x() + l.w() && my >= l.y() && my < l.y() + l.h()) {
					openPerson(l.id());
					return true;
				}
			}
			return false;
		}
		if (livingSwitch != null && livingSwitch.contains(mx, my) || rememberedSwitch != null && rememberedSwitch.contains(mx, my)) {
			boolean remembered = rememberedSwitch != null && rememberedSwitch.contains(mx, my);
			if (remembered != showRemembered) {
				showRemembered = remembered;
				scroll[TAB_VILLAGERS] = 0;
			}
			return true;
		}
		int[] r = listRect();
		if (mx < r[0] || mx >= r[0] + rowWidth(r) || my < r[1] || my >= r[1] + r[3]) return false;
		int at = (int) (my - r[1] + scroll[TAB_VILLAGERS]);
		int y = 0;
		for (PeopleEntry e : peopleEntries()) {
			if (at >= y && at < y + e.h()) {
				if (e.kind() != ENTRY_ROW || !wholeRow(r[1] + y - scroll[TAB_VILLAGERS], e.h(), r)) return false;
				if (e.id().equals(selectedPerson)) {
					// a second click on the open row closes the page
					selectedPerson = null;
					selectedVillager = null;
					pendingConfirm = false;
					moving = false;
					actionsDirty = true;
				} else {
					choose(e.id(), e.villager() != null);
				}
				return true;
			}
			y += e.h();
		}
		return false;
	}

	private Component traitName(int ordinal) {
		dev.villageheart.core.people.Trait t = dev.villageheart.core.people.Trait.byOrdinal(ordinal);
		return t == null ? Component.empty() : t("trait." + t.id());
	}

	private static int traitColor(int ordinal) {
		dev.villageheart.core.people.Trait t = dev.villageheart.core.people.Trait.byOrdinal(ordinal);
		return t == null ? INK2 : t.good() ? GREEN : 0xFFA0522D;
	}

	/** "Farmer, level 2", "Unemployed", "Baby", "Nitwit" or "Died on day 4". */
	private Component roleLine(int kind, String jobId, int level, int day) {
		return switch (kind) {
			case PeopleView.PersonRow.WORKER -> t("people.job_level", jobName(jobId), level);
			case PeopleView.PersonRow.BABY -> t("people.baby");
			case PeopleView.PersonRow.NITWIT -> t("people.nitwit");
			case PeopleView.PersonRow.DEAD -> jobId.isEmpty() ? t("people.died_day", day)
					: Component.empty().append(jobName(jobId)).append(", ").append(t("people.died_day", day));
			default -> t("people.unemployed");
		};
	}

	/** A villager's job line: "Farmer L2", "Nitwit", "Unemployed" or its vanilla profession. */
	private static Component jobLine(VillagerRow v) {
		if (v.isWorker()) return t("villagers.level", jobName(v.jobId()), v.level());
		if (v.nitwit()) return t("villagers.nitwit");
		if (v.vanillaProfession().isEmpty() || v.vanillaProfession().equals("minecraft:none")) return t("villagers.unemployed");
		return Component.translatable("entity.minecraft.villager." + Identifier.parse(v.vanillaProfession()).getPath());
	}

	/** What a villager is doing: on strike, without a workstation, a guard's shift, or its activity. */
	private static Component activityLine(VillagerRow v) {
		boolean onStrike = v.isWorker() && v.activity() == dev.villageheart.core.heart.ActivityKind.ON_STRIKE;
		boolean noWorkstation = v.isWorker() && v.workplaceInvalid();
		if (onStrike || noWorkstation) return Component.translatable(dev.villageheart.core.heart.WorkstationCopy.rowKey(onStrike, noWorkstation));
		if (v.shift().isGuard()) {
			return Component.translatable(HeartTexts.key("shift." + v.shift().langId())).append(" - ")
					.append(Component.translatable(HeartTexts.activityKey(v.activity(), v.jobId())));
		}
		return Component.translatable(HeartTexts.activityKey(v.activity(), v.jobId()));
	}

	private static boolean warns(VillagerRow v) {
		return v.workplaceInvalid() && v.isWorker() || dev.villageheart.core.heart.ActivityWarnings.isWarning(v.activity());
	}

	/** The small mark at the end of a worker's row: blocked (red), away, or working. */
	private static Identifier statusIcon(VillagerRow v) {
		if (!v.isWorker()) return null;
		if (warns(v) || v.activity() == dev.villageheart.core.heart.ActivityKind.ON_STRIKE) return ModTextures.STATUS_BLOCKED;
		if (v.activity().name().startsWith("AWAY")) return ModTextures.STATUS_WAITING;
		return ModTextures.STATUS_VALID;
	}

	private void drawPeople(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		links.clear();
		drawPeopleList(g, mx, my);
		if (selectedPerson == null) bigSketch(g, drawRightNow(g), barTop[1]);
		else drawPersonPage(g, mx, my);
	}

	private void drawPeopleList(GuiGraphics g, int mx, int my) {
		Box l = leftPage();
		List<PeopleEntry> entries = peopleEntries();
		int rows = 0;
		for (PeopleEntry e : entries) if (e.kind() == ENTRY_ROW) rows++;
		// Living | Remembered: the open one in ink and underlined, with its count
		int sw = groupCounter++;
		Component living = showRemembered ? t("people.living")
				: t("people.living").copy().append(" (" + (rows + snap().moreVillagers()) + ")");
		Component dead = showRemembered ? t("people.remembered").copy().append(" (" + menu.people().remembered().size() + ")") : t("people.remembered");
		int lw = text(g, living, l.x(), l.y(), l.w() / 2, showRemembered ? FAINT : INK, sw);
		int rx = l.x() + lw + 10;
		int rw = text(g, dead, rx, l.y(), l.right() - rx, showRemembered ? INK : FAINT, sw);
		livingSwitch = new Box(l.x(), l.y() - 1, lw, LINE_H + 1);
		rememberedSwitch = new Box(rx, l.y() - 1, rw, LINE_H + 1);
		Box on = showRemembered ? rememberedSwitch : livingSwitch;
		g.fill(on.x(), l.y() + LINE_H, on.right(), l.y() + LINE_H + 1, INK);
		g.fill(l.x(), l.y() + HEADING_H, l.right(), l.y() + HEADING_H + 1, RULE);
		if (mx >= l.x() && mx < l.right() && (livingSwitch.contains(mx, my) || rememberedSwitch.contains(mx, my))) {
			Box hot = livingSwitch.contains(mx, my) ? livingSwitch : rememberedSwitch;
			if (hot != on) g.fill(hot.x(), l.y() + LINE_H, hot.right(), l.y() + LINE_H + 1, FAINT);
		}

		int[] r = listRect();
		beginScroll(g, "People list", r, scroll[TAB_VILLAGERS], false);
		if (rows == 0) text(g, t(showRemembered ? "people.none_dead" : "villagers.none"), r[0] + 2, r[1] + 3, r[2] - 4, INK2, -1);
		int w = rowWidth(r);
		int y = r[1] - scroll[TAB_VILLAGERS];
		for (PeopleEntry e : entries) {
			if (y >= r[1] && y + e.h() <= r[1] + r[3]) {
				row(y, e.h());
				switch (e.kind()) {
					case ENTRY_HEADING -> {
						text(g, e.label(), r[0] + 1, y + 2, w - 2, GOLD, groupCounter++);
						g.fill(r[0], y + 2 + LINE_H, r[0] + w, y + 3 + LINE_H, RULE);
					}
					case ENTRY_MORE -> text(g, e.label(), r[0] + 2, y + 2, w - 4, INK2, groupCounter++);
					default -> drawPeopleRow(g, e, r[0], y, w, mx, my, r);
				}
			}
			y += e.h();
		}
		endScroll(g);
		scrollbar(g, r, peopleHeight(), scroll[TAB_VILLAGERS]);
	}

	private void drawPeopleRow(GuiGraphics g, PeopleEntry e, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		boolean selected = e.id().equals(selectedPerson);
		int h = e.h();
		boolean hover = inside(mx, my, x, y, w, h) && my >= r[1] && my < r[1] + r[3];
		if (selected) {
			g.fill(x, y, x + w, y + h, SELECTED);
			g.fill(x, y, x + 1, y + h, BAR_EDGE);
		} else if (hover) g.fill(x, y, x + w, y + h, HOVER);
		VillagerRow v = e.villager();
		PeopleView.PersonRow p = e.person();
		int ty = y + 2, right = x + w - 2;
		Component tag;
		int tagColor = INK2;
		boolean dead = p != null && p.kind() == PeopleView.PersonRow.DEAD;
		if (v != null) {
			if (v.isWorker() && !v.jobId().isEmpty()) {
				icon(g, ModTextures.job(v.jobId()), x + 1, y + 2, 8, grp);
			}
			Identifier icon = statusIcon(v);
			if (icon != null) {
				icon(g, icon, right - 8, y + 2, 8, grp);
				right -= 11;
			}
			tag = v.isWorker() ? t("people.level_short", v.level()) : jobLine(v);
			if (v.isWorker() && v.levelCapped()) tagColor = GOLD;
		} else if (p != null) {
			tag = dead ? t("people.day", p.day()) : roleLine(p.kind(), p.jobId(), p.level(), p.day());
		} else tag = Component.empty();
		int nameX = x + 11;
		Component name = Component.literal(personName(v, p));
		int tw = font.width(tag.getString());
		// the tag only when it fits beside the whole name: the name is never cut for it
		if (tw > 0 && nameX + font.width(name.getString()) + 6 + tw <= right) {
			textRight(g, tag, right, ty, tw + 1, tagColor, grp);
			right -= tw + 6;
		}
		int nameColor = dead ? INK2 : v != null && v.nitwit() ? FAINT : INK;
		// a name too long for the row goes on to more lines (the row grew for it)
		drawLines(g, personLines(v, p, w), nameX, ty, nameColor, grp);
		if (hover) {
			MutableComponent tip = Component.literal(v != null ? v.name() : p != null ? p.name() : "").copy();
			if (v != null) tip.append("\n").append(jobLine(v)).append("\n").append(activityLine(v));
			else if (p != null) tip.append("\n").append(roleLine(p.kind(), p.jobId(), p.level(), p.day()));
			tip(g, tip);
		}
	}

	/** Nobody is chosen: what each worker is doing, the old Villagers tab's last column. Returns where the writing ends. */
	private int drawRightNow(GuiGraphics g) {
		Box rp = rightPage();
		int[] col = {rp.x(), rp.y(), rp.w(), barTop[1] - rp.y()};
		beginClip(g, col);
		int x = rp.x(), w = rp.w(), bottom = col[1] + col[3];
		int y = wrap(g, t("people.pick"), x, rp.y(), w, INK2, groupCounter++) + 4;
		List<VillagerRow> workers = new ArrayList<>();
		for (VillagerRow v : snap().villagers()) if (v.isWorker()) workers.add(v);
		workers.sort(Comparator.comparing(VillagerRow::jobId));
		if (!workers.isEmpty()) {
			y = heading(g, t("people.right_now"), x, y, w, INK2);
			for (int i = 0; i < workers.size(); i++) {
				VillagerRow v = workers.get(i);
				Component line = Component.literal(v.name() + ": ").append(activityLine(v));
				int h = wrapHeight(line, w - 10);
				boolean last = i == workers.size() - 1;
				if (y + h > bottom - (last ? 0 : LINE_H)) {
					text(g, t("overview.more_alerts", workers.size() - i), x, y, w, INK2, groupCounter++);
					y = bottom;
					break;
				}
				int grp = groupCounter++;
				if (!v.jobId().isEmpty()) {
					icon(g, ModTextures.job(v.jobId()), x, y, 8, grp);
				}
				y = wrap(g, line, x + 10, y, w - 10, warns(v) ? RED : INK, grp) + 1;
			}
		}
		endClip(g);
		return y;
	}

	/** The chosen villager's page: who they are and what they do now, then their traits, friends, family and life story. It scrolls. */
	private void drawPersonPage(GuiGraphics g, int mx, int my) {
		Box rp = rightPage();
		int[] col = {rp.x(), rp.y(), rp.w(), barTop[1] - rp.y()};
		personScroll = personStops.snap(personScroll);
		beginScroll(g, "villager page", col, personScroll, true);
		int top = col[1] - personScroll;
		int w = personContentH > col[3] ? col[2] - SCROLLBAR_W - 3 : col[2];
		int y = drawPersonColumn(g, col[0], top, w, col, mx, my);
		personContentH = y - top;
		// where the page may stop next frame: at a line's top, never inside a line or between a heading and its rule
		personStops = ScrollStops.spans(personContentH, col[3], spans);
		endScroll(g);
		scrollbar(g, col, personContentH, personScroll);
	}

	/** Whether a thing {@code h} high at {@code y} shows whole in the column {@code col} (only whole lines are drawn). */
	private boolean showing(int[] col, int y, int h) { return y >= col[1] && y + h <= col[1] + col[3]; }

	/** Whether a list row from {@code top} (on screen), {@code h} high, is drawn: only whole rows are (a click on a hidden one does nothing). */
	private static boolean wholeRow(int top, int h, int[] r) { return top >= r[1] && top + h <= r[1] + r[3]; }

	private int drawPersonColumn(GuiGraphics g, int x, int y, int w, int[] col, int mx, int my) {
		VillagerRow v = selectedRow();
		PersonPage page = pageFor(selectedPerson, "");
		PeopleView.PersonRow pr = menu.people().row(selectedPerson).orElse(null);
		if (pr == null) for (PeopleView.PersonRow p : menu.people().remembered()) if (p.id().equals(selectedPerson)) pr = p;
		String name = v != null ? v.name() : page != null ? page.name() : pr != null ? pr.name() : "";
		y = wrap(g, Component.literal(name), x, y, w, GOLD, groupCounter++);
		if (page != null) y = wrap(g, t(HeartTexts.countSuffix("people.days", page.days()), page.days()), x, y, w, INK2, groupCounter++);
		y += 2;
		if (v != null) {
			int grp = groupCounter++;
			Component job = jobLine(v);
			int barW = v.isWorker() ? 36 : 0;
			int jw = text(g, job, x, y, w - (barW > 0 ? barW + 6 : 0), v.isWorker() ? INK : INK2, grp);
			if (v.isWorker() && whole(y, LINE_H)) { // the bar shows with its line, never alone
				// the bar's edge ends at the column's right edge, not a pixel past it
				int bx = x + w - barW - 1, by = y + 2;
				g.fill(bx - 1, by - 1, bx + barW + 1, by + 5, BAR_EDGE);
				g.fill(bx, by, bx + barW, by + 4, BAR_BG);
				if (v.levelCapped()) {
					// the XP for the next level is banked, the village tier holds the level back (M15): a full gold bar
					g.fill(bx, by, bx + barW, by + 4, LEVEL_CAPPED_GOLD);
					if (inside(mx, my, bx, by - 2, barW, 8) && showing(col, by, 4)) {
						String need = dev.villageheart.core.job.Leveling.tierForNext(new dev.villageheart.core.job.Progress(Math.min(3, v.level()), v.xp()))
								.map(dev.villageheart.core.Tier::displayName).orElse("");
						tip(g, t("villagers.level_capped", need, v.level() + 1));
					}
				} else {
					int fill = v.xpForNext() > 0 ? Math.max(0, Math.min(barW, barW * v.xp() / v.xpForNext())) : barW;
					if (fill > 0) g.fill(bx, by, bx + fill, by + 4, XP_GREEN);
				}
				note(AREA_BODY, grp, bx - 1, by - 1, barW + 2, 6);
			}
			y += LINE_H + 1;
			if (v.isWorker() && v.needs().known()) y = drawNeeds(g, v.needs(), x, y, w);
			y = wrap(g, activityLine(v), x, y, w, warns(v) ? RED : INK, groupCounter++);
			// #132: the team effect, with who is behind it in the tooltip
			if (pr != null && v.isWorker() && pr.team() != 0) {
				Component team = teamText(pr.team());
				int tw = text(g, team, x, y, w, pr.team() > 0 ? GREEN : RED, groupCounter++);
				if (inside(mx, my, x, y - 1, tw, LINE_H) && showing(col, y, LINE_H)) {
					var tip = t("team.tip").copy();
					for (var m : pr.mates()) tip.append("\n").append(t(m.score() > 0 ? "team.likes" : "team.dislikes", m.name(), signed(m.score())));
					tip(g, tip);
				}
				y += LINE_H;
			}
			if (v.nitwit() && allows(Permission.HIRE)) y = wrap(g, t("villagers.nitwit_note"), x, y, w, INK2, groupCounter++);
		} else if (page != null) {
			y = wrap(g, roleLine(page.kind(), page.jobId(), page.level(), pr != null ? pr.day() : 0), x, y, w, INK2, groupCounter++);
		} else if (pr != null) {
			y = wrap(g, roleLine(pr.kind(), pr.jobId(), pr.level(), pr.day()), x, y, w, INK2, groupCounter++);
		}
		y += 3;
		if (page == null) {
			text(g, t("people.loading"), x, y, w, INK2, -1);
			return y + LINE_H;
		}
		if (page.mood().isPresent()) y = drawMood(g, page.mood().get(), x, y, w, col, mx, my) + 2;
		// traits, each with its (i)
		y = heading(g, t("people.traits"), x, y, w, INK2);
		for (int ord : new int[] {page.traitA(), page.traitB()}) {
			if (ord < 0) continue;
			dev.villageheart.core.people.Trait tr = dev.villageheart.core.people.Trait.byOrdinal(ord);
			int grp = groupCounter++;
			int tw = text(g, traitName(ord), x, y, w - 20, traitColor(ord), grp);
			int ix = x + tw + 4;
			int iw = text(g, Component.literal("(i)"), ix, y, 16, LINK_BLUE, grp);
			if (tr != null && inside(mx, my, x, y - 1, ix + iw - x, LINE_H) && showing(col, y, LINE_H)) {
				g.setTooltipForNextFrame(font, font.split(t("trait." + tr.id() + ".info"), 200), screenMouseX, screenMouseY);
			}
			y += LINE_H;
		}
		y += 2;
		// friends and dislikes, each with its score
		y = heading(g, t("people.friends"), x, y, w, INK2);
		if (page.friends().isEmpty()) y = wrap(g, t("people.no_friends"), x, y, w, INK2, groupCounter++);
		for (var f : page.friends()) {
			String key = f.relation() == PersonPage.LinkRow.BEST ? "people.best_friend" : "people.friend";
			y = linkLine(g, t(key, f.name(), signed(f.score())), f.id(), x, y, w, GREEN, col);
		}
		y += 2;
		y = heading(g, t("people.dislikes"), x, y, w, INK2);
		if (page.dislikes().isEmpty()) y = wrap(g, t("people.no_dislikes"), x, y, w, INK2, groupCounter++);
		for (var f : page.dislikes()) y = linkLine(g, t("people.dislike", f.name(), signed(f.score())), f.id(), x, y, w, RED, col);
		y += 2;
		// family: every relative is a link
		y = heading(g, t("people.family"), x, y, w, INK2);
		if (page.family().isEmpty()) {
			String origin = dev.villageheart.core.people.Origin.byOrdinal(page.origin()).name().toLowerCase(Locale.ROOT);
			y = wrap(g, t("people.origin." + origin), x, y, w, INK2, groupCounter++);
		}
		for (var f : page.family()) {
			Component who = f.dead() ? t("people.dead_mark", f.name()) : Component.literal(f.name());
			y = linkLine(g, t(f.relation() == PersonPage.LinkRow.PARENT ? "people.parent" : "people.child", who), f.id(), x, y, w, LINK_BLUE, col);
		}
		y += 2;
		// the life story
		y = heading(g, t("people.story"), x, y, w, INK2);
		for (var line : page.story()) {
			Component c = t("people.day", line.day()).copy().append(": ").append(storyText(line));
			y = wrap(g, c, x, y, w, INK, groupCounter++);
		}
		return y + 2;
	}

	/**
	 * #133: a villager's mood as a heading ("Mood 72 (Happy)"), then its reasons, strongest first: the points in a column of their own, green for
	 * a plus and red for a minus. A long list ends in a "(+N more)" line with the rest in its tooltip, so the traits and family stay near.
	 */
	private int drawMood(GuiGraphics g, MoodView m, int x, int y, int w, int[] col, int mx, int my) {
		if (inside(mx, my, x, y, w, LINE_H) && showing(col, y, LINE_H)) tip(g, text(MoodLines.personTip()));
		y = heading(g, text(MoodLines.score(m.score())), x, y, w, INK2);
		if (m.reasons().isEmpty()) return wrap(g, t("mood.no_reason"), x, y, w, INK2, groupCounter++);
		int shown = MoodLines.shown(m), hidden = m.reasons().size() + m.more() - shown;
		for (MoodReason r : m.reasons().subList(0, shown)) {
			int grp = groupCounter++;
			textRight(g, Component.literal(MoodLines.points(r.points())), x + MoodLines.POINTS_W, y, MoodLines.POINTS_W, r.points() > 0 ? GREEN : RED, grp);
			y = wrap(g, text(MoodLines.reason(r)), x + MoodLines.TEXT_X, y, w - MoodLines.TEXT_X, INK, grp);
		}
		if (hidden == 0) return y;
		List<Component> rest = new ArrayList<>();
		for (MoodReason r : m.reasons().subList(shown, m.reasons().size())) rest.add(Component.literal(MoodLines.points(r.points()) + " ").append(text(MoodLines.reason(r))));
		if (m.more() > 0) rest.add(t("overview.more_alerts", m.more()));
		line(g, t("overview.more_alerts", hidden), stacked(rest), x + MoodLines.TEXT_X, y, w - MoodLines.TEXT_X, INK2, groupCounter++, mx, my);
		return y + LINE_H;
	}

	/** One text under another, for a tooltip. */
	private static Component stacked(List<Component> lines) {
		MutableComponent out = Component.empty();
		for (int i = 0; i < lines.size(); i++) out.append(i > 0 ? "\n" : "").append(lines.get(i));
		return out;
	}

	/** Fed, a bed, paid: an icon and a word each, crossed out in red when it is missing. */
	private int drawNeeds(GuiGraphics g, NeedsFlags n, int x, int y, int w) {
		int grp = groupCounter++;
		Object[][] needs = {{ModTextures.NEED_FOOD, n.fed(), "people.need.fed", "people.need.hungry"},
				{ModTextures.NEED_BED, n.housed(), "people.need.bed", "people.need.no_bed"},
				{ModTextures.NEED_PAY, n.paid(), "people.need.paid", "people.need.unpaid"}};
		int cx = x;
		for (Object[] need : needs) {
			boolean met = (Boolean) need[1];
			Component word = t((String) (met ? need[2] : need[3]));
			int ww = 10 + font.width(word.getString());
			if (cx > x && cx + ww > x + w) {
				cx = x;
				y += LINE_H;
			}
			icon(g, (Identifier) need[0], cx, y, 8, grp);
			if (!met && whole(y, 8)) for (int i = 0; i < 8; i++) g.fill(cx + i, y + 7 - i, cx + i + 1, y + 8 - i, RED);
			text(g, word, cx + 10, y, w, met ? INK : RED, grp);
			cx += ww + 6;
		}
		return y + LINE_H + 1;
	}

	/** A clickable line naming another villager: clicking opens its page. */
	private int linkLine(GuiGraphics g, Component c, UUID id, int x, int y, int w, int color, int[] col) {
		int grp = groupCounter++;
		for (FormattedCharSequence line : font.split(c, Math.max(10, w))) {
			if (whole(y, LINE_H)) {
				g.drawString(font, line, x, y, color, false);
				int tw = Math.min(w, font.width(line));
				note(AREA_BODY, grp, x, y, tw, LINE_H);
				wrote(line);
				int top = Math.max(y - 1, col[1]), bottom = Math.min(y - 1 + LINE_H, col[1] + col[3]);
				if (bottom > top) links.add(new Link(x, top, tw, bottom - top, id));
			}
			y += LINE_H;
		}
		return y;
	}

	private static Component storyText(PersonPage.StoryLine line) {
		dev.villageheart.core.people.StoryKind kind = dev.villageheart.core.people.StoryKind.byOrdinal(line.kind());
		if (kind == null) return Component.literal("?");
		List<String> a = line.args();
		String a0 = a.isEmpty() ? "" : a.get(0), a1 = a.size() > 1 ? a.get(1) : "";
		return switch (kind) {
			case BORN -> a.size() >= 2 && !a1.isEmpty() ? t("story.born", a0, a1) : a.isEmpty() ? t("story.arrived") : t("story.born_one", a0);
			case HIRED, FIRED -> t("story." + kind.id(), jobName(a0));
			case MOVED -> t("story.moved", buildingName(a0));
			case RAID_KILLS -> t(HeartTexts.countSuffix("story.raid_kills", "1".equals(a0) ? 1 : 2), a0);
			case LEVEL_UP -> t("story.level_up", jobName(a0), a1);
			case DIED -> t("story.died", DeathCauseText.translationKey(a0).map(k -> (Component) Component.translatableWithFallback(k, a0))
					.orElse(Component.literal(a0)));
			default -> t("story." + kind.id(), a0, a1);
		};
	}

	// ---- Stores: the reserve controls (M22) ----------------------------------------------------------

	private Button foodLess, foodMore, itemsLess, itemsMore;
	/** Where the reserve controls start on the right page. */
	private int reserveTop;

	private static final int RESERVE_BTN_W = 20, RESERVE_ITEM_BTN_W = 28, RESERVE_VALUE_W = 56;

	private void sendReserves(int foodDays, int itemReserve) {
		ClientPlayNetworking.send(new dev.villageheart.heart.net.SetReservesPayload(menu.containerId, foodDays, itemReserve));
	}

	/** "Keep: food [-] 3 days [+]", "other items [-16] 64 each [+16]" at the foot of the right page: buttons for those who may set them. */
	private void reserveBar() {
		foodLess = foodMore = itemsLess = itemsMore = null;
		Box r = rightPage();
		boolean edit = allows(Permission.SET_RESERVES);
		reserveTop = r.bottom() - (edit ? 2 * (LINE_H + 1 + PageButton.H) + 4 : 2 * LINE_H);
		barTop[1] = reserveTop - 3;
		if (!edit) return;
		int foodY = reserveTop + LINE_H + 1, itemsY = foodY + PageButton.H + 4 + LINE_H + 1;
		foodLess = place(new PageButton(t("reserve.food_less"), RESERVE_BTN_W, b -> sendReserves(snap().stock().reserves().foodDays() - Balance.FOOD_RESERVE_STEP,
				snap().stock().reserves().itemReserve())), r.x(), foodY);
		foodMore = place(new PageButton(t("reserve.food_more"), RESERVE_BTN_W, b -> sendReserves(snap().stock().reserves().foodDays() + Balance.FOOD_RESERVE_STEP,
				snap().stock().reserves().itemReserve())), r.x() + RESERVE_BTN_W + 4 + RESERVE_VALUE_W + 4, foodY);
		itemsLess = place(new PageButton(t("reserve.items_less"), RESERVE_ITEM_BTN_W, b -> sendReserves(snap().stock().reserves().foodDays(),
				snap().stock().reserves().itemReserve() - Balance.ITEM_RESERVE_STEP)), r.x(), itemsY);
		itemsMore = place(new PageButton(t("reserve.items_more"), RESERVE_ITEM_BTN_W, b -> sendReserves(snap().stock().reserves().foodDays(),
				snap().stock().reserves().itemReserve() + Balance.ITEM_RESERVE_STEP)), r.x() + RESERVE_ITEM_BTN_W + 4 + RESERVE_VALUE_W + 4, itemsY);
		refreshReserveButtons();
	}

	private <T extends AbstractWidget> T place(T w, int x, int y) {
		w.setX(x);
		w.setY(y);
		return addAction(w);
	}

	/** The buttons stop at the ends of the range (checked against the latest snapshot, every tick). */
	private void refreshReserveButtons() {
		var r = snap().stock().reserves();
		if (foodLess != null) foodLess.active = r.foodDays() - Balance.FOOD_RESERVE_STEP >= 0;
		if (foodMore != null) foodMore.active = r.foodDays() + Balance.FOOD_RESERVE_STEP <= Balance.MAX_FOOD_RESERVE_DAYS;
		if (itemsLess != null) itemsLess.active = r.itemReserve() - Balance.ITEM_RESERVE_STEP >= 0;
		if (itemsMore != null) itemsMore.active = r.itemReserve() + Balance.ITEM_RESERVE_STEP <= Balance.MAX_ITEM_RESERVE;
	}

	// ---- Village: the treasury (M12) and Move the Heart (#146) -----------------------------------------

	private Button depositButton, withdrawOneButton, withdrawStackButton, moveHeartButton, voicesButton;

	/** Deposit all for Residents and above, Withdraw 1 and 64 for the Owner and Stewards, under Today on the right page; Move the Heart on the left. */
	private void treasuryBar() {
		depositButton = withdrawOneButton = withdrawStackButton = moveHeartButton = voicesButton = null;
		List<AbstractWidget> money = new ArrayList<>();
		if (allows(Permission.DEPOSIT_TREASURY)) {
			depositButton = banner(t("deposit_all"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, false, 0)));
			depositButton.setTooltip(Tooltip.create(t("deposit_all.tip")));
			money.add(addAction(depositButton));
		}
		if (allows(Permission.WITHDRAW_TREASURY)) {
			withdrawOneButton = button(t("withdraw_one"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, true, 1)));
			money.add(addAction(withdrawOneButton));
			withdrawStackButton = button(t("withdraw_stack"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, true, Balance.MAX_WITHDRAW)));
			money.add(addAction(withdrawStackButton));
		}
		barTop[1] = flowUp(money, rightPage());
		moveHeartBar();
		refreshTreasuryButtons();
	}

	/**
	 * #146: Move the Heart, at the foot of the Village's left page. Every rank sees it; only the Owner and Stewards can press it, and the
	 * tooltip tells everyone else why. The server packs the Heart and the screen closes with it.
	 */
	private void moveHeartBar() {
		boolean may = allows(Permission.MOVE_HEART);
		moveHeartButton = button(t("move_heart"), b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.MoveHeartPayload(menu.containerId)));
		moveHeartButton.setTooltip(Tooltip.create(t(may ? "move_heart.tip" : "move_heart.not_allowed")));
		moveHeartButton.active = may;
		// #162: beside it, for every rank: the setting is the player's own (a short label: both buttons fit one row)
		voicesButton = button(t("voices"), b -> minecraft.setScreen(new dev.villageheart.client.talk.VoicesScreen(this)));
		voicesButton.setTooltip(Tooltip.create(t("voices.tip")));
		barTop[0] = flowUp(List.of(addAction(moveHeartButton), addAction(voicesButton)), leftPage());
	}

	/** GUI coordinates of the middle of the Villager voices button, or null when the Village does not show it (client tests). */
	public int[] voicesButtonCentre() { return voicesButton == null || !actionWidgets.contains(voicesButton) ? null : centre(voicesButton); }

	/** GUI coordinates of the middle of the Move the Heart button, or null when the Village does not show it (client tests). */
	public int[] moveHeartButtonCentre() {
		if (moveHeartButton == null || !actionWidgets.contains(moveHeartButton)) return null;
		return centre(moveHeartButton);
	}

	/** Whether the Move the Heart button can be pressed (client tests). */
	public boolean moveHeartActive() { return moveHeartButton != null && moveHeartButton.active; }

	/** Deposit needs an emerald in the client's inventory; Withdraw needs something in the treasury. Run every tick (the inventory changes). */
	private void refreshTreasuryButtons() {
		if (depositButton != null) {
			depositButton.active = minecraft != null && minecraft.player != null && minecraft.player.getInventory().countItem(Items.EMERALD) > 0;
		}
		boolean stocked = snap().overview().treasury() > 0;
		if (withdrawOneButton != null) withdrawOneButton.active = stocked;
		if (withdrawStackButton != null) withdrawStackButton.active = stocked;
	}

	/** One of the three "make them ..." buttons. */
	private Button rankButton(String key, Rank target, Rank current, UUID id) {
		Button b = button(t(key), btn -> {
			pendingConfirm = false;
			ClientPlayNetworking.send(new SetRankPayload(menu.containerId, id, target.ordinal()));
			actionsDirty = true;
		});
		boolean self = minecraft != null && minecraft.player != null && minecraft.player.getUUID().equals(id);
		var refused = RankRules.mayAssign(snap().viewerRank(), self, current, target);
		b.active = current != target && refused.isEmpty();
		refused.ifPresent(r -> b.setTooltip(Tooltip.create(Component.translatable(r.langKey()))));
		return addAction(b);
	}

	private static Component jobName(String jobId) { return Component.translatable("entity.villageheart.villager." + jobId); }

	// ---- input --------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		MouseButtonEvent ev = toLayout(event);
		if (super.mouseClicked(ev, doubleClick)) return true;
		if (ev.button() != 0) return false;
		double mx = ev.x(), my = ev.y();
		int ribbon = lay.tabAt(mx, my);
		if (ribbon >= 0) {
			turnTo(ribbon);
			return true;
		}
		int[] r = listRect();
		boolean inList = mx >= r[0] && mx < r[0] + rowWidth(r) && my >= r[1] && my < r[1] + r[3];
		switch (tab()) {
			case TAB_RANKS -> {
				if (!inList) return false;
				int idx = (int) ((my - r[1] + scroll[TAB_RANKS]) / MEMBER_ROW_H);
				if (idx < 0 || idx >= snap().members().size() || !wholeRow(r[1] + idx * MEMBER_ROW_H - scroll[TAB_RANKS], MEMBER_ROW_H, r)) return false;
				UUID id = snap().members().get(idx).id();
				if (!id.equals(selectedMember)) {
					pendingConfirm = false;
					pendingTransferTicks = 0;
				}
				selectedMember = id;
				actionsDirty = true;
				return true;
			}
			case TAB_TRADE -> {
				return tradeClick(mx, my);
			}
			case TAB_CHARTS -> {
				return inList && charts.toggle((int) ((my - r[1] + scroll[TAB_CHARTS]) / ChartsPage.ROW_H));
			}
			case TAB_VILLAGERS, TAB_POPULATION -> {
				return peopleClick(mx, my);
			}
			case TAB_GUIDE -> {
				String hit = guideHit(mx, my);
				if (hit == null) return false;
				selectedGuide = hit.equals(selectedGuide) ? null : hit;
				return true;
			}
			case TAB_BUILDINGS -> {
				if (!inList) return false;
				int idx = (int) ((my - r[1] + scroll[TAB_BUILDINGS]) / ROW_H);
				if (idx < 0 || idx >= snap().buildings().size() || !wholeRow(r[1] + idx * ROW_H - scroll[TAB_BUILDINGS], ROW_H, r)) return false;
				BlockPos p = pos(snap().buildings().get(idx));
				selectedBuilding = p.equals(selectedBuilding) ? null : p;
				actionsDirty = true;
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) { return super.mouseReleased(toLayout(event)); }

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return super.mouseDragged(toLayout(event), lay.toLayout(dx), lay.toLayout(dy));
	}

	@Override
	public void mouseMoved(double x, double y) { super.mouseMoved(lay.toLayout(x), lay.toLayout(y)); }

	@Override
	public boolean mouseScrolled(double x, double y, double sx, double sy) {
		double mx = lay.toLayout(x), my = lay.toLayout(y);
		if (tab() == TAB_OVERVIEW) return super.mouseScrolled(mx, my, sx, sy);
		// a notch moves one row (one line on the villager page), and every scroll area stops only at a row's top
		int n = notches(sy);
		if (onPeople() && rightSide(mx) && selectedPerson != null) {
			personScroll = personStops.step(personScroll, n);
			return true;
		}
		if (tab == TAB_CHARTS && rightSide(mx)) {
			charts.scroll(n);
			return true;
		}
		if (tab == TAB_TRADE && rightSide(mx)) {
			offerScroll = offerStops().step(offerScroll, n);
			return true;
		}
		scroll[slot()] = listStops().step(scroll[slot()], n);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent ev) {
		// typing in the Market's search box: its letters are not shortcuts (E would close the book)
		if (tradeSearch != null && tradeSearch.isFocused() && ev.input() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(ev);
		if (minecraft != null && minecraft.options.keyInventory.matches(ev)) {
			onClose();
			return true;
		}
		boolean ctrl = ev.hasControlDown() || minecraft != null && minecraft.hasControlDown(); // the event's modifiers, or the held key
		if (ctrl && ev.input() >= '1' && ev.input() <= '9') {
			Optional<Bookmark> b = HeartBook.byNumber(ev.input() - '0');
			if (b.isPresent()) {
				turnTo(b.get().shows(tab) ? tab : b.get().tab());
				return true;
			}
		}
		return super.keyPressed(ev);
	}

	// ---- rendering ----------------------------------------------------------------------------

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
		g.pose().pushMatrix();
		if (lay.scale() != 1.0) g.pose().scale((float) lay.scale(), (float) lay.scale());
		super.render(g, toLayout(mouseX), toLayout(mouseY), pt);
		g.pose().popMatrix();
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
		super.renderBackground(g, mouseX, mouseY, pt);
		lastFrame = frame;
		frame = new ArrayList<>();
		lastCut = cut;
		cut = new ArrayList<>();
		lastAreas = areas;
		areas = new ArrayList<>();
		lastClipped = clipped;
		clipped = 0;
		groupCounter = 0;
		lastScrollbarRight = scrollbarRight;
		scrollbarRight = 0;
		lastDecor = decor;
		decor = new ArrayList<>();
		lastTitleShown = titleShown;
		lastBigSketch = bigSketch;
		bigSketch = false;
		lastTexts = texts;
		texts = new ArrayList<>();
		lastTooWide = tooWide;
		tooWide = new ArrayList<>();
		screenMouseX = mouseX;
		screenMouseY = mouseY;
		tab();
		clampScroll();
		int mx = toLayout(mouseX), my = toLayout(mouseY);
		g.pose().pushMatrix();
		if (lay.scale() != 1.0) g.pose().scale((float) lay.scale(), (float) lay.scale());
		drawRibbons(g, mx, my);
		ModTextures.blitBook(g, lay.book().x(), lay.book().y());
		drawOrnaments(g);
		drawPageNumbers(g);
		clip = new int[] {0, 0, 0, 0};
		drawTitleRow(g, mx, my);
		switch (tab) {
			case TAB_OVERVIEW -> drawVillage(g, mx, my);
			case TAB_VILLAGERS, TAB_POPULATION -> drawPeople(g, mx, my);
			case TAB_BUILDINGS -> drawBuildings(g, mx, my);
			case TAB_RANKS -> drawMembers(g, mx, my);
			case TAB_GUIDE -> drawGuide(g);
			case TAB_TRADE -> drawTrade(g, mx, my);
			case TAB_CHARTS -> {
				if (!lockedBody(g)) charts.draw(g, mx, my);
			}
			default -> drawStores(g, mx, my);
		}
		clip = new int[] {0, 0, 0, 0};
		drawStatus(g);
		g.pose().popMatrix();
	}

	/** The ribbons hang out of the book's right edge; the open one sticks out further. Drawn before the book, so the cover hides their ends. */
	private void drawRibbons(GuiGraphics g, int mx, int my) {
		Bookmark open = HeartBook.of(tab);
		Rank viewer = snap().viewerRank();
		int icons = groupCounter++;
		for (Bookmark b : Bookmark.values()) {
			boolean allowed = b.allowed(viewer);
			Box rb = lay.ribbon(b, b == open);
			int x = rb.right() - ModTextures.RIBBON_W;
			ModTextures.blitRibbon(g, allowed ? ModTextures.ribbon(b) : ModTextures.RIBBON_LOCKED, x, rb.y());
			int ix = rb.right() - 14, iy = rb.y() + (rb.h() - 8) / 2;
			ModTextures.blit(g, ModTextures.bookmarkIcon(b), ix, iy, 8);
			if (!allowed) g.fill(ix, iy, ix + 8, iy + 8, 0x886B6358);
			note(AREA_RIBBONS, icons, ix, iy, 8, 8);
			if (lay.ribbonHit(b).contains(mx, my)) {
				Component name = allowed ? t("book." + b.id())
						: t("book." + b.id()).copy().append(": ").append(t(b == Bookmark.MEMBERS ? "tab.ranks_locked" : "tab.locked"));
				tip(g, name);
			}
		}
	}

	/** #155: the village map scrap sticking out of the book's left side and the red wax seal on its bottom-right corner (decoration only). */
	private void drawOrnaments(GuiGraphics g) {
		Box scrap = lay.mapScrap(), seal = lay.seal();
		ModTextures.blitTexture(g, ModTextures.HEART_MAP_SCRAP, scrap.x(), scrap.y(), scrap.w(), scrap.h());
		ModTextures.blitTexture(g, ModTextures.HEART_SEAL, seal.x(), seal.y(), seal.w(), seal.h());
	}

	/** The writing on an illuminated letter, its shadow, and the title beside it (#155). */
	static final int LETTER = 0xFFFBF0D0, LETTER_SHADOW = 0xFF2A1207, TITLE = 0xFF3B2A1A;

	/**
	 * #155: the title row at the top of the left page: the title's first letter twice its size in a gold-framed box of the bookmark's
	 * colour, the rest of the title beside it, the bookmark's ink sketch at the row's right end, and a drawn divider under it. The Village's
	 * title is the village's name. The title is written whole (Kees, 2026-12-21: nothing in the book is cut off): on two lines when one is
	 * too short for it; when even two are, the bookmark's name instead, the village's name in its tooltip.
	 */
	private void drawTitleRow(GuiGraphics g, int mx, int my) {
		Bookmark b = HeartBook.of(tab);
		Component full = b == Bookmark.VILLAGE ? t("overview.title", snap().overview().ownerName()) : t(b.titleKey());
		Box tb = lay.titleText();
		Component title = titleLines(full, tb.w()).size() <= 2 ? full : t(b.titleKey());
		String[] parts = HeartBook.initial(title.getString());
		titleShown = parts[0] + parts[1];
		int grp = groupCounter++;
		Box ib = lay.initial();
		int colour = 0xFF000000 | b.colour();
		g.fill(ib.x() + 2, ib.y() + 2, ib.right() - 2, ib.bottom() - 2, colour);
		// the box is lit from the top left: its lower right half a shade darker
		int dark = 0xFF000000 | (int) (((colour >> 16) & 0xFF) * 0.82) << 16 | (int) (((colour >> 8) & 0xFF) * 0.82) << 8 | (int) ((colour & 0xFF) * 0.82);
		for (int d = 0; d < HeartBook.INITIAL - 4; d++) {
			int x0 = ib.x() + 2 + Math.max(0, HeartBook.INITIAL - 4 - d), y = ib.y() + 2 + d;
			if (x0 < ib.right() - 2) g.fill(x0, y, ib.right() - 2, y + 1, dark);
		}
		ModTextures.blit(g, ModTextures.INITIAL_FRAME, ib.x(), ib.y(), HeartBook.INITIAL, HeartBook.INITIAL);
		if (!parts[0].isEmpty()) {
			float lx = ib.x() + (ib.w() - 2 * (font.width(parts[0]) - 1)) / 2.0F, ly = ib.y() + 2;
			g.pose().pushMatrix();
			g.pose().translate(lx + 1, ly + 1);
			g.pose().scale(2.0F, 2.0F);
			g.drawString(font, parts[0], 0, 0, LETTER_SHADOW, false);
			g.pose().popMatrix();
			g.pose().pushMatrix();
			g.pose().translate(lx, ly);
			g.pose().scale(2.0F, 2.0F);
			g.drawString(font, parts[0], 0, 0, LETTER, false);
			g.pose().popMatrix();
		}
		decor.add(new Rect(AREA_BODY, grp, ib.x(), ib.y(), ib.w(), ib.h()));
		note(AREA_BODY, grp, ib.x(), ib.y(), ib.w(), ib.h());
		List<FormattedCharSequence> lines = titleLines(title, tb.w());
		int ty = ib.y() + (lines.size() > 1 ? 0 : 9);
		for (FormattedCharSequence line : lines) {
			g.drawString(font, line, tb.x(), ty, TITLE, false);
			note(AREA_BODY, grp, tb.x(), ty, Math.min(tb.w(), font.width(line)), LINE_H);
			wrote(line);
			ty += LINE_H;
		}
		if (title != full && inside(mx, my, tb.x(), ib.y(), tb.w(), ib.h())) tip(g, full);
		Box sk = lay.sketch();
		ModTextures.blit(g, ModTextures.sketch(b, false), sk.x(), sk.y(), sk.w(), sk.h());
		decor.add(new Rect(AREA_BODY, -2, sk.x(), sk.y(), sk.w(), sk.h()));
		Box dv = lay.divider();
		ModTextures.blit(g, ModTextures.DIVIDER, dv.x(), dv.y(), dv.w(), dv.h());
		decor.add(new Rect(AREA_BODY, -2, dv.x(), dv.y(), dv.w(), dv.h()));
	}

	/**
	 * #155: a right page with nothing chosen yet (People, Buildings, Members) shows its bookmark's bigger sketch in the paper left free
	 * under its writing, from {@code top} to {@code bottom}, when it fits there whole.
	 */
	private void bigSketch(GuiGraphics g, int top, int bottom) {
		Bookmark b = HeartBook.of(tab);
		if (!b.bigSketch() || bottom - top < HeartBook.BIG_SKETCH_H + 8) return;
		Box rp = rightPage();
		int x = rp.x() + (rp.w() - HeartBook.BIG_SKETCH_W) / 2, y = top + (bottom - top - HeartBook.BIG_SKETCH_H) / 2;
		ModTextures.blit(g, ModTextures.sketch(b, true), x, y, HeartBook.BIG_SKETCH_W, HeartBook.BIG_SKETCH_H);
		decor.add(new Rect(AREA_BODY, -2, x, y, HeartBook.BIG_SKETCH_W, HeartBook.BIG_SKETCH_H));
		bigSketch = true;
	}

	/** The rest of {@code title} after its illuminated first letter, wrapped to {@code w}. */
	private List<FormattedCharSequence> titleLines(Component title, int w) {
		return font.split(Component.literal(HeartBook.initial(title.getString())[1]), Math.max(10, w));
	}

	/** The title its title row shows, its first letter included (for tests). */
	public String titleShown() { return lastTitleShown; }

	/** Whether the right page shows the bigger sketch of an empty page (for tests). */
	public boolean bigSketchShown() { return lastBigSketch; }

	/** Faint page numbers at the foot of each page. */
	private void drawPageNumbers(GuiGraphics g) {
		int[] n = HeartBook.of(tab).pageNumbers();
		Box[] paper = {lay.leftPaper(), lay.rightPaper()};
		int y = lay.book().y() + HeartBook.PAGE_NUMBER_Y;
		for (int i = 0; i < 2; i++) {
			String s = Integer.toString(n[i]);
			int x = paper[i].x() + (paper[i].w() - font.width(s)) / 2;
			g.drawString(font, s, x, y, PAGE_NUMBER, false);
			note(AREA_BODY, -1, x, y, font.width(s), LINE_H);
			wrote(s);
		}
	}

	/**
	 * The result of the last action, under the book left of Done, for five seconds: whole (Kees, 2026-12-21: nothing is cut off), on one or
	 * two lines beside Done, on three from the book's foot; a longer one runs out of its room, which the layout check reports.
	 */
	private void drawStatus(GuiGraphics g) {
		if (statusTicks <= 0 || status == null) return;
		Box d = lay.done();
		int x = HeartBook.EDGE, w = d.x() - 6 - x;
		List<FormattedCharSequence> lines = font.split(status, Math.max(20, w));
		int y = lines.size() <= 2 ? d.y() + (lines.size() > 1 ? 1 : 6) : lay.book().bottom() + 1;
		int step = lines.size() <= 2 ? 10 : LINE_H;
		int color = statusOk ? STATUS_GREEN : STATUS_RED;
		for (FormattedCharSequence line : lines) {
			g.drawString(font, line, x, y, color, true);
			note(AREA_FOOTER, -1, x, y, Math.min(w, font.width(line)), LINE_H);
			wrote(line);
			y += step;
		}
	}

	private boolean lockedBody(GuiGraphics g) {
		if (tabAllowed(tab)) return false;
		Box l = leftPage();
		wrap(g, t("locked.body"), l.x(), l.y(), l.w(), INK2, -1);
		return true;
	}

	void scrollbar(GuiGraphics g, int[] r, int contentH, int scrolled) {
		if (contentH <= r[3]) return;
		int x = r[0] + r[2] - SCROLLBAR_W;
		g.fill(x, r[1], x + SCROLLBAR_W, r[1] + r[3], BAR_BG);
		int thumbH = Math.max(10, r[3] * r[3] / contentH);
		int range = r[3] - thumbH;
		int ms = Math.max(1, contentH - r[3]);
		int ty = r[1] + range * Math.min(scrolled, ms) / ms;
		g.fill(x, ty, x + SCROLLBAR_W, ty + thumbH, BAR_EDGE);
		note(AREA_BODY, -1, x, r[1], SCROLLBAR_W, r[3]);
		scrollbarRight = Math.max(scrollbarRight, x + SCROLLBAR_W);
	}

	// ---- Village (the old Overview) -------------------------------------------------------------------

	private void drawVillage(GuiGraphics g, int mx, int my) {
		Overview o = snap().overview();
		// left page: the village, its tier, the goals for the next one, recent deaths; Move the Heart at the foot
		Box l = leftPage();
		int x = l.x(), w = l.w();
		beginClip(g, new int[] {x, l.y(), w, barTop[0] - l.y()});
		int y = l.y(); // the village's name is the spread's title (#155)
		int tier = groupCounter++;
		icon(g, ModTextures.tier(o.tier()), x, y, 8, tier);
		y = wrap(g, t("overview.tier", o.tier().displayName()), x + 10, y, w - 10, INK, tier) + 3;
		boolean ready = !o.goals().isEmpty() && o.goals().stream().allMatch(GoalLine::met);
		Component next = o.nextTier().isPresent() ? t(ready ? "overview.next_tier_ready" : "overview.next_tier", o.nextTier().get().displayName()) : t("overview.top_tier");
		y = heading(g, next, x, y, w, ready ? GREEN : INK2);
		int rows = 0;
		for (GoalLine goal : o.goals()) {
			if (rows++ >= dev.villageheart.core.heart.HeartLimits.MAX_GOAL_ROWS) break;
			// an 8 x 8 check (met) or an open box, the goal's name, its count right-aligned; a counted goal gets a bar under it. A name too
			// long for its line goes on to a second one (Kees, 2026-12-21: nothing in the book is cut off).
			int grp = groupCounter++, color = goal.met() ? GREEN : INK;
			icon(g, goal.met() ? ModTextures.GOAL_MET : ModTextures.GOAL_OPEN, x, y, 8, grp);
			if (goal.counted()) {
				Component count = Component.literal(goal.countText());
				int cw = font.width(count.getString());
				textRight(g, count, x + w, y, cw + 1, color, grp);
				Component name = Component.translatableWithFallback(goal.nameKey(), text(goal.label()).getString());
				y = drawLines(g, rowLines(name, w - 10, cw + 4), x + 10, y, color, grp); // the count beside its first line only
			} else {
				y = wrap(g, text(goal.label()), x + 10, y, w - 10, color, grp);
			}
			if (goal.counted()) {
				int bw = w - 10, fill = Math.max(0, Math.min(bw, bw * goal.have() / goal.need()));
				g.fill(x + 10, y, x + 10 + bw, y + 2, BAR_BG);
				if (fill > 0) g.fill(x + 10, y, x + 10 + fill, y + 2, goal.met() ? GREEN : XP_GREEN);
				y += 3;
			}
			y += 1;
		}
		// recent deaths (M25): as many as fit above Move the Heart, the rest counted
		int deaths = Math.min(o.recentDeaths().size(), dev.villageheart.core.heart.HeartLimits.MAX_DEATH_ROWS);
		if (deaths > 0) {
			int bottom = barTop[0];
			y += 3;
			if (y + HEADING_H + LINE_H <= bottom) {
				y = heading(g, t("overview.recent_deaths"), x, y, w, GOLD);
				for (int i = 0; i < deaths; i++) {
					Component line = deathLine(o.recentDeaths().get(i));
					boolean last = i == deaths - 1;
					if (y + wrapHeight(line, w) > bottom - (last ? 0 : LINE_H)) {
						MutableComponent rest = Component.empty();
						for (int j = i; j < deaths; j++) rest.append(j > i ? "\n" : "").append(deathLine(o.recentDeaths().get(j)));
						line(g, t("overview.more_alerts", deaths - i), rest, x, y, w, INK2, groupCounter++, mx, my);
						break;
					}
					y = wrap(g, line, x, y, w, INK, groupCounter++);
				}
			}
		}

		endClip(g);

		// right page: what needs you, the village's appeal, today's numbers and mood, the treasury buttons at the foot
		Box r = rightPage();
		x = r.x();
		w = r.w();
		List<Component> today = new ArrayList<>();
		today.add(t("overview.population", o.population(), o.beds()));
		today.add(t("overview.workers", o.workers(), o.workerSlots()));
		today.add(o.foodDaysTenths() < 0 ? t("overview.food_none") : t("overview.food", days(o.foodDaysTenths())));
		today.add(t("overview.treasury", dev.villageheart.core.Plural.emeralds(o.treasury())));
		today.add(o.wageBill() < 0 ? t("overview.wages_none") : t("overview.wages", o.wageBill()));
		int todayH = headingHeight(t("book.today"), w);
		for (Component c : today) todayH += wrapHeight(c, w);
		int page = groupCounter++;
		beginClip(g, new int[] {x, r.y(), w, barTop[1] - r.y()});
		y = heading(g, t("book.needs_you"), x, r.y(), w, INK2);
		// #134: the appeal has its section above Today while every alert shows whole above it; else its score goes beside the word Today. #133:
		// the mood goes beside the word Today or on the lines under it. Neither ever takes an alert's room (core VillageRoom)
		AppealView appeal = o.appeal();
		Component mood = MoodLines.village(o.mood()).map(HeartScreen::text).orElse(null), complaint = MoodLines.complaint(o.mood()).map(HeartScreen::text).orElse(null);
		int moodH = mood == null ? 0 : wrapHeight(mood, w), complaintH = complaint == null ? 0 : wrapHeight(complaint, w);
		VillageRoom room = VillageRoom.of(barTop[1] - todayH - y, alertsHeight(o, w), appealHeight(appeal, w), moodH, complaintH);
		boolean appealSection = room.appealSection();
		int todayTop = barTop[1] - todayH - room.moodHeight(moodH, complaintH);
		int appealTop = todayTop - VillageRoom.GAP - appealHeight(appeal, w);
		// the alerts end above that, never on it: those that do not fit become one "(+N more)" line, with the rest in its tooltip
		int budget = (appealSection ? appealTop : todayTop) - VillageRoom.GAP;
		if (o.alerts().isEmpty()) {
			y = wrap(g, t("overview.no_alerts"), x, y, w, INK2, page);
		} else {
			List<AlertLine> alerts = o.alerts();
			int shown = 0;
			for (; shown < alerts.size(); shown++) {
				AlertLine a = alerts.get(shown);
				Component line = text(a.text());
				boolean last = shown == alerts.size() - 1 && o.moreAlerts() == 0;
				if (y + wrapHeight(line, w - 10) > budget - (last ? 0 : LINE_H)) break;
				icon(g, a.severity() == Severity.DANGER ? ModTextures.ALERT_DANGER : ModTextures.ALERT_WARNING, x, y, 8, page);
				y = wrap(g, line, x + 10, y, w - 10, severityColor(a.severity()), page) + 1;
			}
			int hidden = alerts.size() - shown + o.moreAlerts();
			if (hidden > 0 && y + LINE_H <= budget) {
				MutableComponent rest = Component.empty();
				for (int j = shown; j < alerts.size(); j++) rest.append(j > shown ? "\n" : "").append(text(alerts.get(j).text()));
				if (o.moreAlerts() > 0) rest.append(shown < alerts.size() ? "\n" : "").append(t("overview.more_alerts", o.moreAlerts()));
				line(g, t("overview.more_alerts", hidden), rest, x, y, w, INK2, page, mx, my);
				y += LINE_H;
			}
		}
		if (appealSection) y = drawAppeal(g, appeal, x, appealTop, w, page, mx, my);
		y = Math.max(y + VillageRoom.GAP, todayTop);
		besideToday(g, o, room, x, y, w, page, mx, my);
		y = heading(g, t("book.today"), x, y, w, INK2);
		int moodTop = y;
		if (room.mood() == MoodPlace.LINE) y = wrap(g, mood, x, y, w, INK, page);
		if (room.complaint()) y = wrap(g, complaint, x, y, w, INK2, page);
		if (inside(mx, my, x, moodTop, w, y - moodTop)) tip(g, moodTip(o.mood()));
		for (int i = 0; i < today.size(); i++) {
			Component c = today.get(i);
			int color = i == 4 && o.wageBill() >= 0 && o.treasury() < o.wageBill() ? RED : i == 4 ? INK2 : INK;
			int y0 = y;
			y = wrap(g, c, x, y, w, color, page);
			if (i == 0 && inside(mx, my, x, y0, w, y - y0)) tip(g, t("overview.population_tip"));
		}
		endClip(g);
		for (AbstractWidget wd : actionWidgets) if (wd != moveHeartButton && wd != voicesButton) note(AREA_BODY, page, wd.getX(), wd.getY(), wd.getWidth(), wd.getHeight());
	}

	/** How high the alerts of Needs you are when every one of them shows whole. */
	private int alertsHeight(Overview o, int w) {
		if (o.alerts().isEmpty()) return wrapHeight(t("overview.no_alerts"), w);
		int h = o.moreAlerts() > 0 ? LINE_H : -1; // each alert has a pixel under it; the last one's is part of the gap below
		for (AlertLine a : o.alerts()) h += wrapHeight(text(a.text()), w - 10) + 1;
		return h;
	}

	private int appealHeight(AppealView v, int w) {
		int h = headingHeight(text(AppealLines.village(v)), w);
		for (var part : AppealLines.villageParts(v)) h += wrapHeight(text(part), w);
		return h;
	}

	/** #134: the Village page's appeal section: the score and its band as the heading, the parts under it; returns the y under it. */
	private int drawAppeal(GuiGraphics g, AppealView v, int x, int top, int w, int grp, int mx, int my) {
		int y = heading(g, text(AppealLines.village(v)), x, top, w, INK2);
		for (var part : AppealLines.villageParts(v)) y = wrap(g, text(part), x, y, w, INK, grp);
		if (inside(mx, my, x, top, w, y - top)) tip(g, text(AppealLines.villageTip()));
		return y;
	}

	/**
	 * At the right end of the line of the word Today: the average mood with its band (#133), or the appeal's score when it has no section (#134),
	 * or both short when the alerts fill the page. What they leave out is in their tooltips.
	 */
	private void besideToday(GuiGraphics g, Overview o, VillageRoom places, int x, int y, int w, int grp, int mx, int my) {
		int right = x + w, room = w - font.width(t("book.today").getString()) - AppealLines.GAP;
		java.util.function.ToIntFunction<dev.villageheart.core.heart.CaravanLines.Text> width = form -> font.width(text(form).getString());
		if (places.mood() == MoodPlace.SHARED) {
			MoodLines.Shared both = MoodLines.shared(o.appeal(), o.mood(), width, room);
			int moodW = beside(g, text(both.mood()), moodTip(o.mood()), right, y, room, grp, mx, my);
			// the appeal stands in the middle of what is left between the word Today and the mood
			int gap = Math.max(AppealLines.GAP, (room + AppealLines.GAP - moodW - width.applyAsInt(both.appeal())) / 2);
			beside(g, text(both.appeal()), appealTip(o.appeal()), right - moodW - gap, y, room - moodW - gap, grp, mx, my);
		} else if (places.mood() == MoodPlace.BESIDE) {
			beside(g, text(MoodLines.village(o.mood()).orElseThrow()), moodTip(o.mood()), right, y, room, grp, mx, my);
		} else if (!places.appealSection()) {
			beside(g, text(dev.villageheart.core.heart.CaravanLines.choose(AppealLines.villageShort(o.appeal()), width, room)), appealTip(o.appeal()), right, y,
					room, grp, mx, my);
		}
	}

	/** Writes {@code shown} so that it ends at {@code right}, with its tooltip; returns its width. */
	private int beside(GuiGraphics g, Component shown, Component tip, int right, int y, int maxW, int grp, int mx, int my) {
		textRight(g, shown, right, y, maxW, INK, grp);
		int sw = font.width(shown.getString());
		if (inside(mx, my, right - sw, y - 1, sw, LINE_H)) tip(g, tip);
		return sw;
	}

	/** The village's appeal with its parts and how they are weighed. */
	private static Component appealTip(AppealView v) {
		List<Component> lines = new ArrayList<>(List.of(text(AppealLines.village(v))));
		for (var part : AppealLines.villageParts(v)) lines.add(text(part));
		lines.add(text(AppealLines.villageTip()));
		return stacked(lines);
	}

	private static Component moodTip(VillageMood m) { return stacked(MoodLines.villageTip(m).stream().map(HeartScreen::text).toList()); }

	/** "%s (%s): %s, day %s" and, during a raid, " (raid)". A job with no id reads as Villager. */
	private static Component deathLine(DeathRow d) {
		Component job = d.jobId().isEmpty() ? t("overview.death_no_job")
				: Component.translatable("entity.villageheart.villager." + d.jobId());
		Component cause = DeathCauseText.translationKey(d.cause()).map(Component::translatable).orElseGet(() -> Component.literal(d.cause()));
		Component line = t("overview.death_row", d.name(), job, cause, d.day());
		return d.duringRaid() ? t("overview.death_raid", line) : line;
	}

	static String days(int tenths) { return (tenths / 10) + "." + (tenths % 10); }

	// ---- Guide ---------------------------------------------------------------------------------

	/** The rows of the Guide: every step the book asks for, and any other the village has already done. */
	private List<GuideTask> guideTasks() {
		Set<String> done = new HashSet<>(snap().guideDone());
		return java.util.Arrays.stream(GuideTask.values()).filter(t -> t.listed() || done.contains(t.id())).toList();
	}

	/** One line of the task list: a chapter heading or a task (its title wrapped), with its height. */
	private record GuideEntry(GuideTask.Chapter chapter, GuideTask task, int h) {}

	private List<GuideEntry> guideEntries() {
		int w = rowWidth(listRect()) - 10;
		List<GuideEntry> out = new ArrayList<>();
		GuideTask.Chapter chapter = null;
		for (GuideTask task : guideTasks()) {
			if (task.chapter() != chapter) {
				chapter = task.chapter();
				out.add(new GuideEntry(chapter, null, HEADING_H + 2));
			}
			out.add(new GuideEntry(null, task, wrapHeight(t("guide.task." + task.id()), w) + 2));
		}
		return out;
	}

	private int guideContentHeight() {
		int h = 0;
		for (GuideEntry e : guideEntries()) h += e.h();
		return h;
	}

	/** The task the village is on, or "" when every listed one is done. */
	private String currentGuide() {
		Set<String> done = new HashSet<>(snap().guideDone());
		for (GuideTask task : guideTasks()) if (!done.contains(task.id())) return task.id();
		return "";
	}

	private Component guideHeader() {
		String current = currentGuide();
		return current.isEmpty() ? t("guide.done") : t("guide.next", t("guide.task." + current));
	}

	/** The left page's head: Next (or done), and what the village still needs. */
	private int guideHeaderH() {
		int w = leftPage().w();
		int h = wrapHeight(guideHeader(), w);
		for (String need : snap().guideNeeds()) h += wrapHeight(t("guide.need." + need), w);
		return h + 4;
	}

	private void drawGuide(GuiGraphics g) {
		HeartSnapshot s = snap();
		Box l = leftPage();
		String current = currentGuide();
		Set<String> done = new HashSet<>(s.guideDone());
		int y = wrap(g, guideHeader(), l.x(), l.y(), l.w(), current.isEmpty() ? GREEN : GOLD, groupCounter++);
		for (String need : s.guideNeeds()) y = wrap(g, t("guide.need." + need), l.x(), y, l.w(), YELLOW, groupCounter++);
		int[] r = listRect();
		g.fill(r[0], r[1] - 2, r[0] + r[2], r[1] - 1, RULE);
		beginScroll(g, "Guide list", r, scroll[TAB_GUIDE], false);
		int w = rowWidth(r);
		int rowY = r[1] - scroll[TAB_GUIDE];
		for (GuideEntry e : guideEntries()) {
			if (rowY >= r[1] && rowY + e.h() <= r[1] + r[3]) {
				row(rowY, e.h());
				if (e.task() == null) {
					text(g, t("guide.chapter." + e.chapter().name().toLowerCase(Locale.ROOT)), r[0], rowY + 2, w, GOLD, groupCounter++);
					g.fill(r[0], rowY + 2 + LINE_H, r[0] + w, rowY + 3 + LINE_H, RULE);
				} else {
					GuideTask task = e.task();
					boolean checked = done.contains(task.id());
					boolean selected = task.id().equals(selectedGuide);
					if (selected) g.fill(r[0], rowY, r[0] + w, rowY + e.h(), SELECTED);
					int grp = groupCounter++;
					icon(g, checked ? ModTextures.GOAL_MET : ModTextures.GOAL_OPEN, r[0] + 1, rowY + 1, 8, grp);
					wrap(g, t("guide.task." + task.id()), r[0] + 11, rowY + 1, w - 11, checked ? GREEN : (selected || task.id().equals(current) ? INK : INK2), grp);
				}
			}
			rowY += e.h();
		}
		endScroll(g);
		scrollbar(g, r, guideContentHeight(), scroll[TAB_GUIDE]);
		drawGuideDetail(g, selectedGuide != null ? GuideTask.byId(selectedGuide).orElse(null) : null, current);
	}

	/** GUI centre of a guide row, scrolling it into view. Null when the id is unknown. */
	public int[] guideRowCentre(String id) {
		if (tab != TAB_GUIDE) return null;
		int[] r = listRect();
		int y = 0;
		for (GuideEntry e : guideEntries()) {
			if (e.task() != null && e.task().id().equals(id)) {
				int top = scrollIntoView(y, e.h(), r);
				return gui(r[0] + 40, top + 5);
			}
			y += e.h();
		}
		return null;
	}

	public String selectedGuide() { return selectedGuide == null ? "" : selectedGuide; }

	private String guideHit(double mx, double my) {
		int[] r = listRect();
		if (mx < r[0] || mx >= r[0] + rowWidth(r) || my < r[1] || my >= r[1] + r[3]) return null;
		int at = (int) my - r[1] + scroll[TAB_GUIDE];
		int y = 0;
		for (GuideEntry e : guideEntries()) {
			if (at >= y && at < y + e.h()) return e.task() == null || !wholeRow(r[1] + y - scroll[TAB_GUIDE], e.h(), r) ? null : e.task().id();
			y += e.h();
		}
		return null;
	}

	/** The right page: the chosen task with its steps and recipe; with none chosen, the hint for the next one. */
	private void drawGuideDetail(GuiGraphics g, GuideTask task, String current) {
		Box r = rightPage();
		int x = r.x(), w = r.w();
		beginClip(g, new int[] {x, r.y(), w, r.h()});
		if (task == null) {
			int y = r.y();
			if (!current.isEmpty()) {
				y = heading(g, t("guide.task." + current), x, y, w, INK);
				y = wrap(g, t("guide.hint." + current), x, y, w, INK2, groupCounter++) + 4;
			}
			wrap(g, t("guide.pick"), x, y, w, INK2, groupCounter++);
			endClip(g);
			return;
		}
		List<String> grid = GuideRecipes.grid(task);
		boolean recipe = grid.size() == 9;
		int gridH = recipe ? 3 * 18 + 4 : 0;
		Component hint = t("guide.hint." + task.id());
		int y = heading(g, t("guide.task." + task.id()), x, r.y(), w, INK);
		String[] steps = t("guide.detail." + task.id()).getString().split("\n");
		int stepsH = 0;
		for (String line : steps) stepsH += wrapHeight(Component.literal(line), w);
		// the hint only when the steps and the recipe still fit under it
		if (y + wrapHeight(hint, w) + 3 + stepsH + gridH <= r.bottom()) y = wrap(g, hint, x, y, w, INK2, groupCounter++) + 3;
		for (String line : steps) y = wrap(g, Component.literal(line), x, y, w, INK, groupCounter++);
		if (recipe && whole(y + 4 - 1, 3 * 18)) {
			y += 4;
			int grp = groupCounter++;
			for (int i = 0; i < 9; i++) {
				int sx = x + (i % 3) * 18;
				int sy = y + (i / 3) * 18;
				g.fill(sx - 1, sy - 1, sx + 17, sy + 17, BAR_EDGE);
				g.fill(sx, sy, sx + 16, sy + 16, BAR_BG);
				ItemStack icon = ingredient(grid.get(i));
				if (!icon.isEmpty()) g.renderItem(icon, sx, sy);
				note(AREA_BODY, grp, sx, sy, 16, 16);
			}
		}
		endClip(g);
	}

	private ItemStack ingredient(String ing) {
		if (ing == null || ing.isEmpty()) return ItemStack.EMPTY;
		if (ing.startsWith("#")) {
			var tag = TagKey.create(Registries.ITEM, Identifier.parse(ing.substring(1)));
			var it = BuiltInRegistries.ITEM.getTagOrEmpty(tag).iterator();
			return it.hasNext() ? new ItemStack(it.next().value()) : ItemStack.EMPTY;
		}
		return stack(ing);
	}

	// ---- Members (the old Ranks) ----------------------------------------------------------------------

	private Component membersHeader() {
		HeartSnapshot s = snap();
		int n = s.members().size() + s.moreMembers();
		return t(HeartTexts.countSuffix("ranks.header", n), n);
	}

	private int membersHeaderH() { return wrapHeight(membersHeader(), leftPage().w()) + 3; }

	private void drawMembers(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		Box l = leftPage();
		wrap(g, membersHeader(), l.x(), l.y(), l.w(), INK2, groupCounter++);
		int[] r = listRect();
		g.fill(r[0], r[1] - 2, r[0] + r[2], r[1] - 1, RULE);
		beginScroll(g, "Members list", r, scroll[TAB_RANKS], false);
		int rowW = rowWidth(r);
		int y = r[1] - scroll[TAB_RANKS];
		for (MemberRow m : s.members()) {
			if (y >= r[1] && y + MEMBER_ROW_H <= r[1] + r[3]) {
				row(y, MEMBER_ROW_H);
				drawMemberRow(g, m, r[0], y, rowW, mx, my, r);
			}
			y += MEMBER_ROW_H;
		}
		if (s.moreMembers() > 0 && y >= r[1] && y + MEMBER_ROW_H <= r[1] + r[3]) {
			row(y, MEMBER_ROW_H);
			text(g, t(HeartTexts.countSuffix("ranks.more", s.moreMembers()), s.moreMembers()), r[0] + 2, y + 2, rowW - 4, INK2, groupCounter++);
		}
		endScroll(g);
		scrollbar(g, r, s.members().size() * MEMBER_ROW_H, scroll[TAB_RANKS]);

		// the chosen player, with the rank buttons at the foot
		Box rp = rightPage();
		int x = rp.x(), w = rp.w();
		beginClip(g, new int[] {x, rp.y(), w, barTop[1] - rp.y()});
		MemberRow m = selectedMemberRow();
		int end = -1;
		if (m == null) {
			end = wrap(g, t("members.pick"), x, rp.y(), w, INK2, groupCounter++) + 4;
		} else {
			int yy = wrap(g, Component.literal(m.name()), x, rp.y(), w, m.rank() == Rank.OWNER ? GOLD : INK, groupCounter++) + 2;
			int grp = groupCounter++;
			icon(g, ModTextures.rank(m.rank()), x, yy, 8, grp);
			Component rank = Component.translatable(HeartTexts.key("rank." + m.rank().name().toLowerCase(Locale.ROOT)));
			yy = wrap(g, rank, x + 10, yy, w - 10, m.rank() == Rank.OWNER ? GOLD : m.rank() == Rank.VISITOR ? INK2 : INK, grp);
			int dot = groupCounter++;
			if (whole(yy, LINE_H)) {
				g.fill(x + 2, yy + 2, x + 6, yy + 6, m.online() ? GREEN : FAINT);
				note(AREA_BODY, dot, x + 2, yy + 2, 4, 4);
			}
			wrap(g, t(m.online() ? "ranks.online" : "ranks.offline"), x + 10, yy, w - 10, INK2, dot);
		}
		endClip(g);
		if (m == null) bigSketch(g, end, barTop[1]);
	}

	private void drawMemberRow(GuiGraphics g, MemberRow m, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		boolean selected = m.id().equals(selectedMember);
		boolean hover = inside(mx, my, x, y, w, MEMBER_ROW_H) && my >= r[1] && my < r[1] + r[3];
		if (selected) g.fill(x, y, x + w, y + MEMBER_ROW_H, SELECTED);
		else if (hover) g.fill(x, y, x + w, y + MEMBER_ROW_H, HOVER);
		ModTextures.blit(g, ModTextures.rank(m.rank()), x + 1, y + 2, 8);
		g.fill(x + 7, y + 7, x + 10, y + 10, m.online() ? GREEN : FAINT);
		note(AREA_BODY, grp, x + 1, y + 2, 9, 8);
		int color = m.rank() == Rank.OWNER ? GOLD : m.online() ? INK : INK2;
		text(g, Component.literal(m.name()), x + 13, y + 2, w - 15, color, grp);
	}

	// ---- Buildings ---------------------------------------------------------------------------------

	private void drawBuildings(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		int[] r = listRect();
		beginScroll(g, "Buildings list", r, scroll[TAB_BUILDINGS], false);
		if (s.buildings().isEmpty()) text(g, t("buildings.none"), r[0] + 2, r[1] + 3, r[2] - 4, INK2, -1);
		int rowW = rowWidth(r);
		int y = r[1] - scroll[TAB_BUILDINGS];
		for (BuildingRow b : s.buildings()) {
			if (y >= r[1] && y + ROW_H <= r[1] + r[3]) {
				row(y, ROW_H);
				drawBuildingRow(g, b, r[0], y, rowW, mx, my, r);
			}
			y += ROW_H;
		}
		if (s.moreBuildings() > 0 && y >= r[1] && y + ROW_H <= r[1] + r[3]) {
			row(y, ROW_H);
			text(g, t("buildings.more", s.moreBuildings()), r[0] + 2, y + 2, rowW - 4, INK2, groupCounter++);
		}
		endScroll(g);
		scrollbar(g, r, contentHeight(), scroll[TAB_BUILDINGS]);

		Box rp = rightPage();
		beginClip(g, new int[] {rp.x(), rp.y(), rp.w(), barTop[1] - rp.y()});
		BuildingRow chosen = null;
		for (BuildingRow b : s.buildings()) if (pos(b).equals(selectedBuilding)) chosen = b;
		int end = chosen != null ? -1 : drawBuilds(g, s, rp);
		if (chosen != null) drawBuildingPage(g, chosen, rp);
		endClip(g);
		if (chosen == null) bigSketch(g, end, barTop[1]);
	}

	private void drawBuildingRow(GuiGraphics g, BuildingRow b, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		boolean selected = pos(b).equals(selectedBuilding);
		boolean hover = inside(mx, my, x, y, w, ROW_H) && my >= r[1] && my < r[1] + r[3];
		if (selected) g.fill(x, y, x + w, y + ROW_H, SELECTED);
		else if (hover) g.fill(x, y, x + w, y + ROW_H, HOVER);
		if (BuildingType.byId(b.typeId()).isPresent()) {
			icon(g, ModTextures.building(b.typeId()), x + 1, y + 2, 8, grp);
		}
		icon(g, statusIcon(b), x + w - 10, y + 2, 8, grp);
		text(g, buildingTitle(b), x + 11, y + 2, w - 11 - 13, INK, grp);
		if (hover) {
			MutableComponent tip = buildingTitle(b).copy().append(" ").append(t("buildings.coords", b.x(), b.y(), b.z())).append("\n").append(statusName(b));
			for (TextLine l : b.reasons()) tip.append("\n").append(text(l));
			tip(g, tip);
		}
	}

	/** GUI coordinates of the middle of the Buildings row of the building at {@code pos}, scrolling it into view; null when not listed. */
	public int[] buildingRowCentre(BlockPos pos) {
		if (tab != TAB_BUILDINGS) return null;
		List<BuildingRow> rows = snap().buildings();
		for (int i = 0; i < rows.size(); i++) {
			if (!pos(rows.get(i)).equals(pos)) continue;
			int[] r = listRect();
			int top = scrollIntoView(i * ROW_H, ROW_H, r);
			return gui(r[0] + 40, top + ROW_H / 2);
		}
		return null;
	}

	private static Component buildingTitle(BuildingRow b) {
		return BuildingType.byId(b.typeId()).isPresent() ? Component.translatable(HeartTexts.key("building." + b.typeId())) : Component.literal(b.typeId());
	}

	private static Component statusName(BuildingRow b) {
		return Component.translatable(HeartTexts.key("status." + b.status().name().toLowerCase(Locale.ROOT)));
	}

	private static Identifier statusIcon(BuildingRow b) {
		return switch (b.status()) {
			case VALID -> ModTextures.STATUS_VALID;
			case INVALID -> ModTextures.STATUS_INVALID;
			case UNCHECKED, DEFERRED -> ModTextures.STATUS_UNCHECKED;
		};
	}

	/** The chosen building: where it is, valid or not, its slots or containers, and what it needs. */
	private void drawBuildingPage(GuiGraphics g, BuildingRow b, Box rp) {
		int x = rp.x(), w = rp.w();
		int y = heading(g, buildingTitle(b), x, rp.y(), w, GOLD);
		y = wrap(g, t("buildings.coords", b.x(), b.y(), b.z()), x, y, w, INK2, groupCounter++) + 2;
		int grp = groupCounter++;
		icon(g, statusIcon(b), x, y, 8, grp);
		int color = switch (b.status()) {
			case VALID -> GREEN;
			case INVALID -> RED;
			default -> INK2;
		};
		y = wrap(g, statusName(b), x + 10, y, w - 10, color, grp);
		Component detail = switch (b.detail()) {
			case WORKER_SLOTS -> workerSlotsLine(b);
			case HOMES -> t("detail.homes", b.detailCount());
			case CONTAINERS -> t("detail.containers", b.detailCount());
			case NONE -> Component.empty();
		};
		if (!detail.getString().isEmpty()) y = wrap(g, detail, x, y, w, INK, groupCounter++);
		// #134: a House's appeal, then what would raise it the most
		List<dev.villageheart.core.heart.CaravanLines.Text> appeal = AppealLines.house(b);
		for (int i = 0; i < appeal.size(); i++) y = wrap(g, text(appeal.get(i)), x, y, w, i == 0 ? INK : INK2, groupCounter++);
		y += 3;
		for (TextLine reason : b.reasons()) y = wrap(g, text(reason), x, y, w, b.status() == dev.villageheart.core.heart.RowStatus.INVALID ? RED : INK2, groupCounter++) + 1;
		if (b.moreReasons() > 0) wrap(g, t("reasons.more", b.moreReasons()), x, y, w, INK2, groupCounter++);
	}

	/** With no building chosen: the builds under way (M20), each with its status, what it needs and its builder. Returns where it ends. */
	private int drawBuilds(GuiGraphics g, HeartSnapshot s, Box rp) {
		int x = rp.x(), w = rp.w(), bottom = barTop[1];
		int y = wrap(g, t("buildings.pick"), x, rp.y(), w, INK2, groupCounter++) + 4;
		if (s.builds().isEmpty()) return y;
		y = heading(g, t("buildings.builds"), x, y, w, INK2);
		for (int i = 0; i < s.builds().size(); i++) {
			BuildRow b = s.builds().get(i);
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatableWithFallback("build.villageheart.blueprint." + b.blueprintId(), b.blueprintId()));
			lines.add(t("buildings.coords", b.x(), b.y(), b.z()));
			lines.add(text(b.status()));
			for (TextLine m : b.missing()) lines.add(text(m));
			if (b.missing().isEmpty() && !b.builderName().isEmpty()) lines.add(t("builds.builder", b.builderName()));
			int h = 0;
			for (int j = 0; j < lines.size(); j++) h += wrapHeight(lines.get(j), j == 2 ? w - 10 : w);
			boolean last = i == s.builds().size() - 1;
			if (y + h > bottom - (last ? 0 : LINE_H)) {
				text(g, t("overview.more_alerts", s.builds().size() - i), x, y, w, INK2, groupCounter++);
				return bottom;
			}
			int color = switch (b.state()) {
				case WAITING_FOR_BUILDER -> INK2;
				case CLEARING, BUILDING, CHECKING -> GREEN;
				default -> YELLOW;
			};
			Identifier stateIcon = switch (b.state()) {
				case WAITING_FOR_BUILDER, NOT_LOADED -> ModTextures.STATUS_WAITING;
				case CLEARING, BUILDING, CHECKING -> ModTextures.STATUS_PROGRESS;
				default -> ModTextures.STATUS_BLOCKED;
			};
			y = wrap(g, lines.get(0), x, y, w, INK, groupCounter++);
			y = wrap(g, lines.get(1), x, y, w, INK2, groupCounter++);
			int grp = groupCounter++;
			icon(g, stateIcon, x, y, 8, grp);
			y = wrap(g, lines.get(2), x + 10, y, w - 10, color, grp);
			for (int j = 3; j < lines.size(); j++) y = wrap(g, lines.get(j), x, y, w, b.missing().isEmpty() ? INK2 : YELLOW, groupCounter++);
			y += 4;
		}
		return y;
	}

	// ---- Stores (the old Stockpile) ------------------------------------------------------------------

	private void drawStores(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		Stock st = s.stock();
		// left page: the goods, one per row
		int[] r = listRect();
		beginScroll(g, "Stores list", r, scroll[TAB_STOCKPILE], false);
		if (st.items().isEmpty()) text(g, t("stock.none"), r[0] + 2, r[1] + 3, r[2] - 4, INK2, -1);
		int rowW = rowWidth(r);
		int ry = r[1] - scroll[TAB_STOCKPILE];
		for (StockLine line : st.items()) {
			int h = stockRowH(line);
			if (ry >= r[1] && ry + h <= r[1] + r[3]) {
				row(ry, h);
				drawStockRow(g, line, r[0], ry, rowW, h, mx, my, r);
			}
			ry += h;
		}
		if (st.moreKinds() > 0 && ry >= r[1] && ry + STOCK_ROW_H <= r[1] + r[3]) {
			row(ry, STOCK_ROW_H);
			text(g, t("stock.more", st.moreKinds()), r[0] + 2, ry + 5, rowW - 4, INK2, groupCounter++);
		}
		endScroll(g);
		scrollbar(g, r, contentHeight(), scroll[TAB_STOCKPILE]);

		// right page: the totals, food, the market; what to keep at the foot
		Box rp = rightPage();
		int x = rp.x(), w = rp.w();
		int page = groupCounter++;
		beginClip(g, new int[] {x, rp.y(), w, barTop[1] - rp.y()});
		int y = wrap(g, t("stock.line1", st.totalItems(), st.storages(), st.freeSlots(), st.slots()), x, rp.y(), w, INK, page) + 3;
		int ft = s.overview().foodDaysTenths();
		y = wrap(g, ft < 0 ? t("stock.line2_none", st.nutrition()) : t("stock.line2", st.nutrition(), days(ft)), x, y, w, INK, page) + 3;
		boolean alerted = false;
		if (st.alert() != StorageAlert.OK) {
			for (AlertLine a : s.overview().alerts()) {
				if (a.code() == dev.villageheart.core.heart.AlertCode.NO_STORAGE || a.code() == dev.villageheart.core.heart.AlertCode.STORAGE_FULL) {
					y = wrap(g, text(a.text()), x, y, w, severityColor(a.severity()), page) + 3;
					alerted = true;
				}
			}
		}
		if (!alerted) {
			// the market line takes the place of the (usually empty) storage alert
			wrap(g, st.merchants() > 0 ? text(dev.villageheart.core.market.MarketTexts.lastTrip(st.soldToday())) : t("stock.market_none"),
					x, y, w, st.merchants() > 0 ? GREEN : INK2, page);
		}
		endClip(g);
		drawReserves(g, st, page);
	}

	/** Labels and values of the reserve controls; the buttons themselves are widgets ({@link #reserveBar}). */
	private void drawReserves(GuiGraphics g, Stock st, int page) {
		Box rp = rightPage();
		int x = rp.x();
		var r = st.reserves();
		g.fill(x, reserveTop - 2, rp.right(), reserveTop - 1, RULE);
		if (!allows(Permission.SET_RESERVES)) {
			int lw = text(g, t("reserve.label_food"), x, reserveTop, 80, INK2, page);
			text(g, t(HeartTexts.countSuffix("reserve.days", r.foodDays()), r.foodDays()), x + lw + 6, reserveTop, RESERVE_VALUE_W, INK, page);
			lw = text(g, t("reserve.label_items"), x, reserveTop + LINE_H, 80, INK2, page);
			text(g, t("reserve.each", r.itemReserve()), x + lw + 6, reserveTop + LINE_H, RESERVE_VALUE_W, INK, page);
			return;
		}
		int foodY = reserveTop + LINE_H + 1, itemsY = foodY + PageButton.H + 4 + LINE_H + 1;
		text(g, t("reserve.label_food"), x, reserveTop, rp.w(), INK2, page);
		text(g, t(HeartTexts.countSuffix("reserve.days", r.foodDays()), r.foodDays()), x + RESERVE_BTN_W + 4 + 2, foodY + 3, RESERVE_VALUE_W - 2, INK, page);
		text(g, t("reserve.label_items"), x, foodY + PageButton.H + 4, rp.w(), INK2, page);
		text(g, t("reserve.each", r.itemReserve()), x + RESERVE_ITEM_BTN_W + 4 + 2, itemsY + 3, RESERVE_VALUE_W - 2, INK, page);
		for (AbstractWidget wd : actionWidgets) note(AREA_BODY, page, wd.getX(), wd.getY(), wd.getWidth(), wd.getHeight());
	}

	/** A Stores row's item name: the item's name, or its id when the client does not know it. */
	private Component stockName(StockLine line) {
		ItemStack stack = stack(line.itemId());
		return stack.isEmpty() ? Component.literal(line.itemId()) : stack.getHoverName();
	}

	/**
	 * A Stores row's name in lines: right of the item's icon; its first line left of the count, the later ones to the row's margin (core
	 * BookWrap).
	 */
	private List<String> stockLines(StockLine line, int w) {
		return rowLines(stockName(line), w - 22, font.width(t("stock.count", line.count()).getString()) + 4);
	}

	/** A Stores row is one item's icon high; a name too long for one line goes on to the next, and a row with more than two grows. */
	private int stockRowH(StockLine line) { return Math.max(STOCK_ROW_H, stockLines(line, rowWidth(listRect())).size() * LINE_H); }

	/** The heights of the Stores rows, the "N more kinds" row included. */
	private int[] stockRowHeights() {
		Stock st = snap().stock();
		int[] out = new int[st.items().size() + (st.moreKinds() > 0 ? 1 : 0)];
		for (int i = 0; i < out.length; i++) out[i] = i < st.items().size() ? stockRowH(st.items().get(i)) : STOCK_ROW_H;
		return out;
	}

	/**
	 * One item: its icon, its name and its count. The name is written whole (Kees, 2026-12-21: nothing in the book is cut off): a long one
	 * on two lines in the row, a longer one on more as the row grows.
	 */
	private void drawStockRow(GuiGraphics g, StockLine line, int x, int y, int w, int h, int mx, int my, int[] lr) {
		int grp = groupCounter++;
		ItemStack stack = stack(line.itemId());
		item(g, stack, x + 1, y + 1, grp);
		Component count = t("stock.count", line.count());
		int countW = font.width(count.getString());
		List<String> lines = stockLines(line, w);
		// one line in the middle of the row; a wrapped name from its top, the count beside its first line
		int ty = lines.size() == 1 ? y + 5 : y;
		drawLines(g, lines, x + 20, ty, INK, grp);
		textRight(g, count, x + w - 2, ty, countW + 2, line.forSale() > 0 ? GREEN : INK2, grp);
		if (line.forSale() > 0 && inside(mx, my, x, y, w, h) && my >= lr[1] && my < lr[1] + lr[3]) tip(g, t("stock.for_sale", line.forSale()));
	}

	// ---- Market (the old Trade: caravans #91) ----------------------------------------------------------

	private String selectedPrice;
	private int selectedOffer = -1;
	private int offerScroll;
	private EditBox tradeSearch;
	/** The placeholder the search box shows while it is empty. */
	private Component tradeSearchHint;
	private String tradeFilter = "";
	/** Where the right page's switch turns from the towns' goods to the contracts. */
	private int tradeSwitchX = Integer.MAX_VALUE;

	/** The price rows shown: the village's goods and ruled items; the other towns' goods (stock 0, default rule) only while searching. */
	private List<dev.villageheart.core.heart.TradeView.PriceRow> tradePrices() {
		var all = snap().trade().prices();
		List<dev.villageheart.core.heart.TradeView.PriceRow> out = new ArrayList<>();
		if (tradeFilter.isBlank()) {
			for (var r : all) if (r.stock() > 0 || r.rule() == 1 || r.rule() == 2) out.add(r);
			return out;
		}
		String f = tradeFilter.toLowerCase(Locale.ROOT);
		for (var r : all) {
			if (r.item().contains(f) || stack(r.item()).getHoverName().getString().toLowerCase(Locale.ROOT).contains(f)) out.add(r);
		}
		return out;
	}

	private dev.villageheart.core.heart.TradeView.PriceRow selectedPriceRow() {
		if (selectedPrice == null) return null;
		for (var r : snap().trade().prices()) if (r.item().equals(selectedPrice)) return r;
		return null;
	}

	private void sendRule(String item, int kind, int keep) {
		ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.rule(menu.containerId, item, kind, Math.max(0, Math.min(keep, Balance.MAX_ITEM_RESERVE))));
	}

	/**
	 * Search and the guard switch at the foot of the left page; the rule buttons of the chosen goods and Order / Cancel for the chosen listing
	 * (or the contract controls) at the foot of the right page.
	 */
	private void tradeBar() {
		List<AbstractWidget> right = new ArrayList<>();
		boolean edit = allows(Permission.SET_TRADE);
		var tv = snap().trade();
		// the guard switch at the right of the left page's foot, as wide for "on" as for "off" so the search box beside it keeps its size
		Box l = leftPage();
		int gw = Math.max(font.width(t("trade.btn.guard_on").getString()), font.width(t("trade.btn.guard_off").getString())) + 8;
		Button guard = new PageButton(t(tv.sendGuard() ? "trade.btn.guard_on" : "trade.btn.guard_off"), gw,
				b -> ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.guard(menu.containerId, !snap().trade().sendGuard())));
		guard.active = edit;
		int footY = l.bottom() - PageButton.H;
		PageSearchBox search = new PageSearchBox(font, l.x(), footY, l.w() - gw - BUTTON_GAP, t("trade.search"), t("trade.search"), t("trade.search_short"));
		tradeSearch = search;
		tradeSearchHint = search.placeholder();
		tradeSearch.setValue(tradeFilter);
		tradeSearch.setResponder(v -> {
			tradeFilter = v;
			scroll[TAB_TRADE] = 0;
		});
		addAction(tradeSearch);
		place(guard, l.right() - gw, footY);
		barTop[0] = footY - 3;
		if (tradeContracts) {
			contractBar(edit, right);
			barTop[1] = flowUp(right, rightPage());
			return;
		}
		var row = selectedPriceRow();
		String item = row == null ? null : row.item();
		int keepNow = row == null ? 0 : (row.rule() == 0 || row.rule() == 1 ? row.keep() : 0);
		String[][] rules = {{"trade.btn.less", "1", "-16"}, {"trade.btn.more", "1", "16"}, {"trade.btn.sell_all", "1", "0"}, {"trade.btn.never", "2", "0"},
				{"trade.btn.reset", "0", "0"}};
		for (String[] r : rules) {
			int kind = Integer.parseInt(r[1]);
			int arg = Integer.parseInt(r[2]);
			Button b = button(t(r[0]), btn -> {
				if (item == null) return;
				int keep = r[0].endsWith("less") || r[0].endsWith("more") ? keepNow + arg : arg;
				sendRule(item, kind, keep);
			});
			b.active = edit && item != null;
			right.add(addAction(b));
		}
		boolean onList = false;
		for (var o : tv.offers()) if (o.id() == selectedOffer) onList = o.onList();
		int offer = selectedOffer;
		Button order = banner(t(onList ? "trade.btn.cancel" : "trade.btn.order"),
				b -> ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.order(menu.containerId, offer)));
		order.active = edit && offer >= 0 && tv.phase() != 2;
		right.add(addAction(order));
		barTop[1] = flowUp(right, rightPage());
	}

	/** The colour of a caravan line's tone. */
	private static int toneColor(dev.villageheart.core.heart.CaravanLines.Tone tone) {
		return switch (tone) {
			case INK -> INK;
			case INK2 -> INK2;
			case FAINT -> FAINT;
			case GOLD -> GOLD;
			case GREEN -> GREEN;
			case RED -> RED;
			case YELLOW -> YELLOW;
		};
	}

	private static Component text(dev.villageheart.core.heart.CaravanLines.Text t) { return t(t.suffix(), t.args().toArray()); }

	/** A caravan line's tooltip: its whole sentence; the news line's lists every rumour of this cycle, a line each. */
	private Component caravanTip(dev.villageheart.core.heart.CaravanLines.Line l) {
		MutableComponent all = Component.empty();
		if (l.rumourTip()) {
			var rumours = snap().trade().rumours();
			for (int i = 0; i < rumours.size(); i++) all.append(i > 0 ? "\n" : "").append(rumour(rumours.get(i)));
			return all;
		}
		for (int i = 0; i < l.tip().size(); i++) all.append(i > 0 ? " " : "").append(text(l.tip().get(i)));
		return all;
	}

	/**
	 * #155 (Kees, 2026-12-21: "the market one has words cut off"): the caravan's state at the top of the right page, five short lines from
	 * {@link dev.villageheart.core.heart.CaravanLines}, each led by its ink icon and written whole (the first of its forms that fits), the
	 * whole sentence in its tooltip.
	 */
	private void drawCaravanLines(GuiGraphics g, int mx, int my) {
		Box rp = rightPage();
		int y = rp.y(), room = dev.villageheart.core.heart.CaravanLines.room();
		for (var l : dev.villageheart.core.heart.CaravanLines.of(snap().trade())) {
			int grp = groupCounter++;
			icon(g, ModTextures.caravan(l.icon()), rp.x(), y, 8, grp);
			var form = dev.villageheart.core.heart.CaravanLines.choose(l.forms(), f -> font.width(text(f).getString()), room);
			text(g, text(form), rp.x() + dev.villageheart.core.heart.CaravanLines.TEXT_X, y, room, toneColor(l.tone()), grp);
			if (inside(mx, my, rp.x(), y - 1, rp.w(), LINE_H)) tip(g, caravanTip(l));
			y += LINE_H;
		}
	}

	/** The top of the right page's Towns / Contracts switch: under the caravan's lines, one line each. */
	private int tradeSwitchY() { return rightPage().y() + dev.villageheart.core.heart.CaravanLines.LINES * LINE_H + 3; }

	private boolean tradeClick(double mx, double my) {
		Box rp = rightPage();
		// the switch on the right page: the towns' goods or the contracts
		int sy = tradeSwitchY();
		if (my >= sy - 1 && my < sy + LINE_H + 2 && mx >= rp.x() && mx < rp.right()) {
			boolean contracts = mx >= tradeSwitchX;
			if (contracts != tradeContracts) showTradeContracts(contracts);
			return true;
		}
		int[] r = listRect();
		if (!rightSide(mx)) {
			if (mx < r[0] || mx >= r[0] + rowWidth(r) || my < r[1] || my >= r[1] + r[3]) return false;
			int at = (int) (my - r[1] + scroll[TAB_TRADE]);
			var rows = tradePrices();
			int top = 0;
			for (var row : rows) {
				int h = priceRowH(row);
				if (at >= top && at < top + h) {
					if (!wholeRow(r[1] + top - scroll[TAB_TRADE], h, r)) return false;
					selectedPrice = row.item();
					actionsDirty = true;
					return true;
				}
				top += h;
			}
			return false;
		}
		int[] o = offerRect();
		if (mx < o[0] || mx >= o[0] + o[2] || my < o[1] || my >= o[1] + o[3]) return false;
		int at = (int) (my - o[1] + offerScroll);
		if (tradeContracts) {
			int top = 0;
			for (var e : contractEntries()) {
				int eh = entryH(e);
				if (at >= top && at < top + eh) {
					if (e.kind() == 0 || !wholeRow(o[1] + top - offerScroll, eh, o)) return false;
					selectedEntry = e.key();
					actionsDirty = true;
					return true;
				}
				top += eh;
			}
			return false;
		}
		int top = 0;
		for (var of : snap().trade().offers()) {
			int h = offerRowH(of);
			if (at >= top && at < top + h) {
				if (!wholeRow(o[1] + top - offerScroll, h, o)) return false;
				selectedOffer = of.id();
				actionsDirty = true;
				return true;
			}
			top += h;
		}
		return false;
	}

	/** The exact price of one item, for tooltips ("0.04"). */
	private static String emeraldsOf(double price) { return dev.villageheart.core.market.PriceFormat.exact(price); }

	/** The colour of a price by its tag: Sale green, Flooded blue, In demand gold, none {@code plain}. */
	private static int tagColor(int tag, int plain) {
		return switch (tag) {
			case 1 -> GREEN;
			case 2 -> LINK_BLUE;
			case 3 -> GOLD;
			default -> plain;
		};
	}

	private Component tagName(int tag) {
		return switch (tag) {
			case 1 -> t("trade.tag.sale");
			case 2 -> t("trade.tag.flooded");
			case 3 -> t("trade.tag.demand");
			default -> Component.literal("-");
		};
	}

	/** The right page's column under the switch: {x, y, w, h}. */
	private int[] offerRect() {
		Box rp = rightPage();
		int top = tradeSwitchY() + HEADING_H + 3;
		return new int[] {rp.x(), top, rp.w(), Math.max(0, barTop[1] - top)};
	}

	private void drawTrade(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		var tv = snap().trade();
		// left page: your goods, filling the page; the search box and the guard switch at its foot
		Box l = leftPage();
		Component heading = t("trade.goods");
		int hy = l.y();
		heading(g, heading, l.x(), hy, l.w(), INK2);
		if (inside(mx, my, l.x(), hy - 1, font.width(heading.getString()), LINE_H)) tip(g, t(tradeContracts ? "trade.prices_contracts" : "trade.prices"));
		int[] r = listRect();
		int w = rowWidth(r);
		beginScroll(g, "Market goods", r, scroll[TAB_TRADE], false);
		int y = r[1] - scroll[TAB_TRADE];
		var rows = tradePrices();
		if (rows.isEmpty()) wrap(g, t("trade.no_prices"), r[0] + 2, y + 3, w - 4, INK2, -1);
		for (var row : rows) {
			int h = priceRowH(row);
			if (y >= r[1] && y + h <= r[1] + r[3]) {
				row(y, h);
				drawPriceRow(g, row, r[0], y, w, h, mx, my, r);
			}
			y += h;
		}
		if (tv.morePrices() > 0 && y >= r[1] && y + TRADE_ROW_H <= r[1] + r[3]) {
			row(y, TRADE_ROW_H);
			text(g, t("trade.more_prices", tv.morePrices()), r[0] + 2, y + 5, w - 4, INK2, groupCounter++);
		}
		endScroll(g);
		scrollbar(g, r, contentHeight(), scroll[TAB_TRADE]);

		// right page: the caravan's lines, the switch, then the other towns' goods or the contracts
		Box rp = rightPage();
		drawCaravanLines(g, mx, my);
		int sy = tradeSwitchY();
		g.fill(rp.x(), sy - 2, rp.right(), sy - 1, RULE);
		int labels = groupCounter++;
		int gw = text(g, t("book.towns"), rp.x(), sy, rp.w() / 2, tradeContracts ? FAINT : INK, labels);
		tradeSwitchX = rp.x() + gw + 5;
		int cx = tradeSwitchX + 5;
		int cw = text(g, t("trade.view.contracts", tv.contracts().stream().filter(c -> c.accepted()).count() + tv.posted().size()), cx, sy,
				rp.right() - cx, tradeContracts ? INK : FAINT, labels);
		if (inside(mx, my, rp.x(), sy - 1, gw, LINE_H + 1)) tip(g, t("trade.view.goods"));
		g.fill(rp.x(), sy + HEADING_H, rp.right(), sy + HEADING_H + 1, RULE);
		g.fill(tradeContracts ? cx : rp.x(), sy + LINE_H, tradeContracts ? cx + cw : rp.x() + gw, sy + LINE_H + 2, GOLD);
		int[] o = offerRect();
		offerScroll = offerStops().snap(offerScroll);
		beginScroll(g, tradeContracts ? "Contracts column" : "Towns column", o, offerScroll, false);
		int oy = o[1] - offerScroll;
		int offersH = offerContentH();
		int ew = offersH > o[3] ? rowWidth(o) : o[2];
		if (tradeContracts) {
			for (var e : contractEntries()) {
				int eh = entryH(e);
				if (oy >= o[1] && oy + eh <= o[1] + o[3]) {
					row(oy, eh);
					drawContractEntry(g, e, o[0], oy, ew, mx, my, o);
				}
				oy += eh;
			}
		} else {
			if (tv.offers().isEmpty()) wrap(g, t("trade.no_offers"), o[0] + 2, o[1] + 3, o[2] - 4, INK2, -1);
			for (var of : tv.offers()) {
				int h = offerRowH(of);
				if (oy >= o[1] && oy + h <= o[1] + o[3]) {
					row(oy, h);
					drawOfferRow(g, of, o[0], oy, ew, h, mx, my, o);
				}
				oy += h;
			}
		}
		endScroll(g);
		scrollbar(g, o, offersH, offerScroll);
	}

	/** An item's name on a Market row: its name, or its id when the client does not know it. */
	private Component itemName(String item) {
		ItemStack stack = stack(item);
		return stack.isEmpty() ? Component.literal(item) : stack.getHoverName();
	}

	/** How many lines {@code c} takes wrapped to {@code w}. */
	private int linesOf(Component c, int w) { return Math.max(1, font.split(c, Math.max(10, w)).size()); }

	/** A row of your goods: the item's name (on as many lines as it needs, Kees 2026-12-21: nothing is cut off), then its price line. */
	private int priceRowH(dev.villageheart.core.heart.TradeView.PriceRow row) {
		return TRADE_ROW_H + (linesOf(itemName(row.item()), rowWidth(listRect()) - 22) - 1) * LINE_H;
	}

	/** The heights of the Market's goods rows (one row's room for "nothing has a price" when there are none), the "N more kinds" row included. */
	private int[] priceRowHeights() {
		var rows = tradePrices();
		int[] out = new int[Math.max(1, rows.size()) + (snap().trade().morePrices() > 0 ? 1 : 0)];
		for (int i = 0; i < out.length; i++) out[i] = i < rows.size() ? priceRowH(rows.get(i)) : TRADE_ROW_H;
		return out;
	}

	/** A town's listing: "64 Cobblestone" (on as many lines as it needs), then its price. */
	private Component offerName(dev.villageheart.core.heart.TradeView.OfferRow o) { return Component.literal(o.count() + " ").append(itemName(o.item())); }

	/** The room for a listing's name: the column less its scrollbar (whether or not it scrolls), the icon and the margins. */
	private int offerNameW() { return rowWidth(offerRect()) - 24; }

	private int offerRowH(dev.villageheart.core.heart.TradeView.OfferRow o) { return TRADE_ROW_H + (linesOf(offerName(o), offerNameW()) - 1) * LINE_H; }

	/**
	 * Your goods, two lines a row: the item (whole, on more lines when it is long); then its price a stack (in its tag's colour), the rule,
	 * and how many are in Storage.
	 */
	private void drawPriceRow(GuiGraphics g, dev.villageheart.core.heart.TradeView.PriceRow row, int x, int y, int w, int h, int mx, int my, int[] r) {
		int grp = groupCounter++;
		if (row.item().equals(selectedPrice)) g.fill(x, y, x + w, y + h, SELECTED);
		ItemStack stack = stack(row.item());
		item(g, stack, x + 1, y + 2, grp);
		Component name = itemName(row.item());
		int py = wrap(g, name, x + 20, y + 1, w - 22, INK, grp); // the price line goes under the name's last line
		// a full stack's price (one item for what does not stack): "0.04" each is unreadable, "2.6e" a stack is not
		int maxStack = stack.isEmpty() ? 1 : stack.getMaxStackSize();
		double perStack = dev.villageheart.core.market.PriceFormat.stackTotal(row.price(), maxStack);
		String arrow = row.arrow() == 1 ? "▲" : row.arrow() == 2 ? "▼" : "";
		int px = x + 20;
		px += text(g, Component.literal(dev.villageheart.core.market.PriceFormat.brief(perStack) + "e" + arrow), px, py, 40, tagColor(row.tag(), INK), grp) + 6;
		Component stock = Component.literal(Long.toString(row.stock()));
		int sw = font.width(stock.getString());
		// the rule is left out while the right page shows the contracts (their bar has no rule buttons)
		if (!tradeContracts) {
			Component rule = switch (row.rule()) {
				case 2, 4 -> t("trade.rule.never");
				case 3 -> t(HeartTexts.countSuffix("trade.rule.food", row.keep()), row.keep());
				default -> t("trade.rule.keep", row.keep());
			};
			int room = x + w - 2 - sw - 6 - px;
			if (font.width(rule.getString()) <= room) text(g, rule, px, py, room, row.rule() == 1 || row.rule() == 2 ? YELLOW : INK2, grp);
		}
		textRight(g, stock, x + w - 2, py, sw + 1, INK2, grp);
		if (inside(mx, my, x, y, w, h) && my >= r[1] && my < r[1] + r[3]) {
			String each = emeraldsOf(row.price()) + (row.price() == 1.0 ? " emerald" : " emeralds");
			tip(g, maxStack > 1 ? t("trade.price_tip", name, each, dev.villageheart.core.market.PriceFormat.brief(perStack), maxStack, tagName(row.tag()), row.stock())
					: t("trade.price_tip_single", name, each, tagName(row.tag()), row.stock()));
		}
	}

	/** Another town's listing, two lines: how many of what (whole, on more lines when it is long); then its price in its tag's colour. */
	private void drawOfferRow(GuiGraphics g, dev.villageheart.core.heart.TradeView.OfferRow o, int x, int y, int w, int h, int mx, int my, int[] r) {
		int grp = groupCounter++;
		if (o.id() == selectedOffer) g.fill(x, y, x + w, y + h, SELECTED);
		if (o.onList()) g.fill(x, y, x + 2, y + h, GREEN);
		ItemStack stack = stack(o.item());
		item(g, stack, x + 3, y + 2, grp);
		// the price in its tag's colour, with the tag's arrow: a listing on Sale was listed cheap
		String arrow = o.tag() == 1 || o.tag() == 2 ? "▼" : o.tag() == 3 ? "▲" : "";
		Component name = itemName(o.item());
		int py = wrap(g, offerName(o), x + 22, y + 1, offerNameW(), o.onList() ? GREEN : INK, grp); // whole, on more lines when long
		text(g, Component.literal(o.price() + "e" + arrow), x + 22, py, w - 24, tagColor(o.tag(), GOLD), grp);
		if (inside(mx, my, x, y, w, h) && my >= r[1] && my < r[1] + r[3]) {
			Component offer = t("trade.offer_tip", o.town(), o.count(), name, dev.villageheart.core.Plural.emeralds(o.price()));
			if (o.tag() != 0) offer = Component.empty().append(offer).append(" (").append(tagName(o.tag())).append(")");
			tip(g, offer);
		}
	}

	/** For tests: the Market's price rows after the search filter. */
	public int tradeRowsShown() { return tradePrices().size(); }

	// ---- contracts on the Market (caravans #91, phase 2) ---------------------------------------------

	private boolean tradeContracts;
	/** The selected contract row: "c" + id (a town's contract) or "p" + id (a posted one). */
	private String selectedEntry;
	private static final int[] DRAFT_QTY = {1, 8, 16, 32, 64, 128, 256};
	private static final int[] DRAFT_PCT = {50, 75, 90, 100, 110, 125, 150, 200};
	private int draftQty = 4, draftPct = 3, draftAhead = 1;

	/** One row of the contracts column: kind 0 a heading, 1 a town's contract, 2 a posted contract. */
	private record ContractEntry(int kind, String key, Component heading, dev.villageheart.core.heart.TradeView.ContractRow contract,
			dev.villageheart.core.heart.TradeView.PostedRow posted) {}

	private Component rumour(dev.villageheart.core.heart.TradeView.RumourRow r) {
		return t(r.glut() ? "trade.rumour_glut" : "trade.rumour_short", r.town(), stack(r.item()).getHoverName());
	}

	/** A heading of the contracts column is its words, wrapped; a town's contract has its goods on one line and its terms on the next. */
	private int entryH(ContractEntry e) {
		if (e.kind() == 0) return wrapHeight(e.heading(), contractTextW()) + CONTRACT_HEADING_H - LINE_H;
		return e.kind() == 1 ? CONTRACT_ROW_H : STOCK_ROW_H;
	}

	/** The width a contracts heading wraps to: the column, less its scrollbar and margins (the same whether or not it scrolls). */
	private int contractTextW() { return rowWidth(offerRect()) - 4; }

	/** The height of the right column's content: the towns' goods or the contracts. */
	private int offerContentH() {
		if (!tradeContracts) {
			int h = 0;
			for (var of : snap().trade().offers()) h += offerRowH(of);
			return h;
		}
		int h = 0;
		for (var e : contractEntries()) h += entryH(e);
		return h;
	}

	/** Where the right column of the Market may stop scrolling: at the top of a listing, a contract or a heading. */
	private ScrollStops offerStops() {
		int viewH = offerRect()[3];
		if (!tradeContracts) return ScrollStops.rows(viewH, snap().trade().offers().stream().mapToInt(this::offerRowH).toArray());
		return ScrollStops.rows(viewH, contractEntries().stream().mapToInt(this::entryH).toArray());
	}

	private int offerMaxScroll() { return offerStops().max(); }

	/** For tests: scroll the right column of the Market to its end. */
	public void scrollTradeColumnToEnd() { offerScroll = offerMaxScroll(); }

	/** For tests: how far the right column of the Market is scrolled, and its most. */
	public int[] tradeColumnScroll() { return new int[] {offerScroll, offerMaxScroll()}; }

	private List<ContractEntry> contractEntries() {
		var tv = snap().trade();
		List<ContractEntry> out = new ArrayList<>();
		out.add(new ContractEntry(0, "", t("trade.contracts.asks"), null, null));
		if (tv.contracts().isEmpty()) out.add(new ContractEntry(0, "", t("trade.contracts.none"), null, null));
		for (var c : tv.contracts()) out.add(new ContractEntry(1, "c" + c.id(), null, c, null));
		out.add(new ContractEntry(0, "", t("trade.contracts.posted", tv.posted().size(), Balance.CARAVAN_POSTED_MAX), null, null));
		if (tv.posted().isEmpty()) out.add(new ContractEntry(0, "", t("trade.contracts.post_hint"), null, null));
		for (var p : tv.posted()) out.add(new ContractEntry(2, "p" + p.id(), null, null, p));
		return out;
	}

	private ContractEntry selectedContractEntry() {
		if (selectedEntry == null) return null;
		for (var e : contractEntries()) if (selectedEntry.equals(e.key())) return e;
		return null;
	}

	/** For tests: show the contracts (true) or the other towns' goods (false) on the right page. */
	public void showTradeContracts(boolean on) {
		tradeContracts = on;
		offerScroll = 0;
		actionsDirty = true;
	}

	/** For tests: select a price row (the item a contract would be posted for). */
	public void selectTradeItem(String item) {
		selectedPrice = item;
		actionsDirty = true;
	}

	/** For tests: the contract rows shown (headings left out). */
	public int contractRowsShown() {
		int n = 0;
		for (var e : contractEntries()) if (e.kind() != 0) n++;
		return n;
	}

	/** The draft's emeralds: the count at the chosen share of today's price, rounded up, at least 1. */
	private static int draftHeld(int qty, double price, int pct) { return (int) Math.max(1, Math.ceil(qty * price * pct / 100.0 - 1e-9)); }

	/** Qty, price, due and Post for the selected item; Accept for a selected town's contract, Cancel for a selected posted one. */
	private void contractBar(boolean edit, List<AbstractWidget> bar) {
		var tv = snap().trade();
		var row = selectedPriceRow();
		Button qty = button(t("trade.btn.qty", DRAFT_QTY[draftQty]), b -> {
			draftQty = (draftQty + 1) % DRAFT_QTY.length;
			actionsDirty = true;
		});
		qty.setTooltip(Tooltip.create(t("trade.qty_tip")));
		bar.add(addAction(qty));
		Button pct = button(t("trade.btn.price", DRAFT_PCT[draftPct]), b -> {
			draftPct = (draftPct + 1) % DRAFT_PCT.length;
			actionsDirty = true;
		});
		pct.setTooltip(Tooltip.create(t("trade.pct_tip")));
		bar.add(addAction(pct));
		Button due = button(t("trade.btn.due", draftAhead), b -> {
			draftAhead = draftAhead % Balance.CARAVAN_POSTED_AHEAD_MAX + 1;
			actionsDirty = true;
		});
		due.setTooltip(Tooltip.create(t("trade.due_tip")));
		bar.add(addAction(due));
		int count = DRAFT_QTY[draftQty];
		int held = row == null ? 0 : draftHeld(count, row.price(), DRAFT_PCT[draftPct]);
		String item = row == null ? null : row.item();
		Button post = banner(t("trade.btn.post"), b -> {
			if (item != null) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.post(menu.containerId, item, count, held, draftAhead));
		});
		post.active = edit && row != null && row.price() > 0 && tv.merchants() > 0 && tv.posted().size() < Balance.CARAVAN_POSTED_MAX;
		if (row != null) {
			post.setTooltip(Tooltip.create(t("trade.post_tip", count, stack(item).getHoverName(), emeraldsOf(held / (double) count), DRAFT_PCT[draftPct] + "%",
					dev.villageheart.core.Plural.emeralds(held), tv.nextTrip() + draftAhead - (tv.phase() == 2 ? 0 : 1))));
		} else {
			post.setTooltip(Tooltip.create(t("trade.post_pick")));
		}
		bar.add(addAction(post));
		var e = selectedContractEntry();
		boolean offered = e != null && e.kind() == 1 && !e.contract().accepted();
		boolean posted = e != null && e.kind() == 2;
		long accepted = tv.contracts().stream().filter(c -> c.accepted()).count();
		Button act = button(t(posted ? "trade.btn.cancel" : "trade.btn.accept"), b -> {
			if (offered) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.accept(menu.containerId, e.contract().id()));
			else if (posted) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.cancelPosted(menu.containerId, e.posted().id()));
		});
		act.active = edit && ((offered && accepted < Balance.CARAVAN_CONTRACTS_ACCEPTED_MAX) || (posted && e.posted().cancellable()));
		bar.add(addAction(act));
	}

	private Component goodsList(List<dev.villageheart.core.heart.TradeView.GoodRow> goods) {
		MutableComponent out = Component.empty();
		for (int i = 0; i < goods.size(); i++) {
			var gr = goods.get(i);
			if (i > 0) out.append(", ");
			out.append(gr.count() + " ").append(stack(gr.item()).getHoverName());
			if (gr.delivered() > 0) out.append(" (" + gr.delivered() + " sent)");
		}
		return out;
	}

	private void drawContractEntry(GuiGraphics g, ContractEntry e, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		if (e.kind() == 0) {
			wrap(g, e.heading(), x + 2, y + 2, contractTextW(), INK2, grp);
			return;
		}
		boolean hover = inside(mx, my, x, y, w, entryH(e)) && my >= r[1] && my < r[1] + r[3];
		if (e.key().equals(selectedEntry)) g.fill(x, y, x + w, y + entryH(e), SELECTED);
		if (e.kind() == 1) {
			var c = e.contract();
			if (c.accepted()) g.fill(x, y, x + 2, y + entryH(e), GREEN);
			drawGoods(g, c.goods(), x + 4, y, x + w - 2, grp);
			Component due = t("trade.contract.due", c.dueTrip());
			text(g, due, x + 4, y + 18, w / 2, c.accepted() ? GREEN : INK2, grp);
			Component reward = Component.literal(c.reward() + "e");
			textRight(g, reward, x + w - 2, y + 18, font.width(reward.getString()) + 1, GOLD, grp);
			if (hover) {
				Component diff = t(c.difficulty() == 0 ? "trade.difficulty.easy" : c.difficulty() == 1 ? "trade.difficulty.medium" : "trade.difficulty.hard");
				tip(g, t(c.accepted() ? "trade.contract_tip_accepted" : "trade.contract_tip", c.town(), goodsList(c.goods()),
						dev.villageheart.core.Plural.emeralds(c.reward()), c.dueTrip(), diff));
			}
			return;
		}
		var p = e.posted();
		g.fill(x, y, x + 2, y + STOCK_ROW_H, LINK_BLUE);
		ItemStack st = stack(p.item());
		item(g, st, x + 4, y + 1, grp);
		double each = p.held() / (double) p.count();
		// filled of asked, and the whole price held for it ("0/32 for 2e"); the price of one item is in the tooltip
		Component left = t("trade.posted_row", p.filled(), p.count(), p.held());
		Component due = t("trade.contract.due", p.dueTrip());
		int dw = font.width(due.getString());
		// on one line when it fits beside "due N"; else the two on two lines of the row, so neither is cut (Kees, 2026-12-21)
		boolean oneLine = font.width(left.getString()) <= w - 23 - dw - 6;
		text(g, left, x + 23, oneLine ? y + 5 : y, oneLine ? w - 23 - dw - 6 : w - 25, each >= p.priceNow() ? INK : YELLOW, grp);
		textRight(g, due, x + w - 2, oneLine ? y + 5 : y + LINE_H, dw + 1, INK2, grp);
		if (hover) {
			tip(g, t(p.cancellable() ? "trade.posted_tip_cancel" : "trade.posted_tip", p.count(), st.getHoverName(), emeraldsOf(each),
					emeraldsOf(p.priceNow()), dev.villageheart.core.Plural.emeralds(p.held()), p.filled(), p.dueTrip()));
		}
	}

	/** Gap between one good's count and the next good's icon. */
	private static final int GOOD_GAP = 6;

	/**
	 * A contract's goods in a row, each an icon with its count beside it ("[icon] 128"), so no count runs into the next. What does not fit
	 * before {@code right} is counted as "+N" (the tooltip has the whole list).
	 */
	private void drawGoods(GuiGraphics g, List<dev.villageheart.core.heart.TradeView.GoodRow> goods, int x, int y, int right, int grp) {
		int[] widths = new int[goods.size()];
		int all = 0;
		for (int i = 0; i < goods.size(); i++) {
			widths[i] = 16 + 2 + font.width(Integer.toString(goods.get(i).count()));
			all += widths[i] + (i > 0 ? GOOD_GAP : 0);
		}
		int shown = goods.size();
		if (x + all > right) {
			// leave room for "+N"
			int used = 0;
			shown = 0;
			while (shown < goods.size()) {
				int more = font.width("+" + (goods.size() - shown - 1));
				int next = used + (shown > 0 ? GOOD_GAP : 0) + widths[shown];
				if (x + next + GOOD_GAP + more > right) break;
				used = next;
				shown++;
			}
		}
		int ix = x;
		for (int i = 0; i < shown; i++) {
			var gr = goods.get(i);
			ItemStack st = stack(gr.item());
			item(g, st, ix, y + 1, grp);
			boolean done = gr.delivered() >= gr.count();
			text(g, Component.literal(Integer.toString(gr.count())), ix + 18, y + 5, widths[i] - 18, done ? GREEN : INK, grp);
			ix += widths[i] + GOOD_GAP;
		}
		if (shown < goods.size()) text(g, Component.literal("+" + (goods.size() - shown)), ix, y + 5, Math.max(0, right - ix), INK2, grp);
	}
}
