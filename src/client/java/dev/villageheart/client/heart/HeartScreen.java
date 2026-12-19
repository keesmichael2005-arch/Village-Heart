package dev.villageheart.client.heart;

import dev.villageheart.client.art.ModTextures;
import dev.villageheart.core.Rank;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.Balance;
import dev.villageheart.core.guide.GuideRecipes;
import dev.villageheart.core.guide.GuideTask;
import dev.villageheart.core.rank.RankRules;
import dev.villageheart.core.heart.AlertLine;
import dev.villageheart.core.heart.BuildRow;
import dev.villageheart.core.heart.BuildingRow;
import dev.villageheart.core.heart.DeathCauseText;
import dev.villageheart.core.heart.DeathRow;
import dev.villageheart.core.heart.DetailKind;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.HeartTexts;
import dev.villageheart.core.heart.JobChoice;
import dev.villageheart.core.heart.MemberRow;
import dev.villageheart.core.heart.Overview;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.core.heart.Severity;
import dev.villageheart.core.heart.Stock;
import dev.villageheart.core.heart.StockLine;
import dev.villageheart.core.heart.TextLine;
import dev.villageheart.core.heart.VillagerRow;
import dev.villageheart.core.stock.StorageAlert;
import dev.villageheart.heart.HeartMenu;
import dev.villageheart.heart.net.AssignJobPayload;
import dev.villageheart.heart.net.FireWorkerPayload;
import dev.villageheart.heart.net.HeartActionResultPayload;
import dev.villageheart.heart.net.RecheckBuildingPayload;
import dev.villageheart.heart.net.SetRankPayload;
import dev.villageheart.heart.net.TreasuryActionPayload;
import dev.villageheart.heart.net.TransferOwnershipPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Heart screen (DESIGN section 10): five tabs (the Ranks tab only for the Owner), all drawn here (no vanilla list widgets), sized for the smallest supported
 * window, 427 x 240 GUI pixels (854 x 480 at GUI scale 2). The data comes from {@link HeartMenu#snapshot()}; every write is a payload
 * the server checks again. Visitors get the Overview only: the other tabs are not even in their snapshot.
 */
@Environment(EnvType.CLIENT)
public class HeartScreen extends Screen implements MenuAccess<HeartMenu> {
	/** Set by tests: record every drawn rectangle so {@link #layoutProblems()} can check them. */
	public static boolean recordLayout;

	static final int TAB_H = 24;
	static final int FOOTER_H = 33;
	static final int ROW_H = 22;
	static final int MEMBER_ROW_H = 16;
	static final int RANKS_HEADER_H = 14;
	static final int BUILDS_HEADER_H = 14;
	public static final int TAB_RANKS = 4;
	static final int STOCK_ROW_H = 18;
	static final int MARGIN = 8;
	static final int SCROLLBAR_W = 4;

	static final int WHITE = 0xFFFFFFFF;
	static final int GREY = 0xFFAAAAAA;
	static final int DARK_GREY = 0xFF808080;
	static final int GREEN = 0xFF55FF55;
	/** The XP bar of a worker whose next level waits for a bigger village (M15). */
	static final int LEVEL_CAPPED_GOLD = 0xFFE0B040;
	static final int RED = 0xFFFF5555;
	static final int YELLOW = 0xFFFFD45A;
	static final int GOLD = 0xFFFFAA00;

	private static final int AREA_HEADER = 0, AREA_BODY = 1, AREA_FOOTER = 2;
	private static final String[] TAB_KEYS = {"tab.overview", "tab.villagers", "tab.buildings", "tab.stockpile", "tab.ranks", "tab.guide", "tab.trade",
			"tab.population"};
	/** The villagers' lives (#132). Its index is appended (tab indexes are append-only); it is drawn right after the Villagers tab. */
	public static final int TAB_POPULATION = 7;
	/** The tabs left to right: indexes into {@link #TAB_KEYS}. */
	private static final int[] TAB_ORDER = {0, 1, TAB_POPULATION, 2, 3, 4, 5, 6};
	public static final int TAB_GUIDE = 5;
	/** The caravan (#91). */
	public static final int TAB_TRADE = 6;
	static final int GUIDE_PANEL_W = 168;

	private final HeartMenu menu;
	private int tab;
	private final int[] scroll = new int[TAB_KEYS.length];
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
	private int statusColor;
	private int statusTicks;
	private final Map<String, ItemStack> stacks = new HashMap<>();
	private String selectedGuide;
	// #132: the Population tab and the people pages
	private boolean showRemembered;
	private UUID selectedPerson;
	private int hireJobIndexSeen = -1;
	private int placeIndex;
	private boolean moving;
	private int clientTicks;
	/** Pages by villager and job ("id|job"), as the server sent them; with the tick each was asked for. */
	private final Map<String, dev.villageheart.core.heart.PersonPage> pages = new HashMap<>();
	private final Map<String, Integer> askedAt = new HashMap<>();
	/** Clickable names on a page (family, friends): {x, y, w, h} and who. */
	private record Link(int x, int y, int w, int h, UUID id) {}
	private final List<Link> links = new ArrayList<>();

	// test hooks
	private record Rect(int area, int group, int x, int y, int w, int h) {}

	private List<Rect> frame = new ArrayList<>();
	private List<Rect> lastFrame = List.of();
	private int clipped;
	private int lastClipped;
	/** The last text that was cut off (for test messages). */
	private String lastClippedText = "";

	public String lastClippedText() { return lastClippedText; }
	private int groupCounter;
	private int[] clip = {0, 0, 0, 0};
	private int scrollbarRight;
	private int lastScrollbarRight;
	private int rowAnchorX, rowAnchorY; // set while drawing a row (see villagerRowCentre)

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
		doneButton = Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width - MARGIN - 100, height - FOOTER_H + 6, 100, 20).build();
		addRenderableWidget(doneButton);
		actionWidgets.clear();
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
		if (tab == 0) refreshTreasuryButtons();
		if (tab == 3) refreshReserveButtons();
	}

	private HeartSnapshot snap() { return menu.snapshot(); }

	private boolean allows(Permission p) { return Permissions.allows(snap().viewerRank(), p); }

	private boolean tabAllowed(int i) {
		if (i == 0 || i == TAB_GUIDE) return true;
		return i == TAB_RANKS ? allows(Permission.MANAGE_RANKS) : allows(Permission.VIEW_DETAILS);
	}

	/** The one place a tab is chosen: every route (click, key, rank change) ends here, so a locked tab can never be shown. */
	public void selectTab(int i) {
		int next = i >= 0 && i < TAB_KEYS.length && tabAllowed(i) ? i : 0;
		if (next != tab) {
			tab = next;
			pendingConfirm = false;
			moving = false;
			actionsDirty = true;
		}
	}

	private int tab() {
		if (!tabAllowed(tab)) selectTab(0);
		return tab;
	}

	private void onSnapshot() {
		selectTab(tab); // a rank change may lock the current tab
		HeartSnapshot s = snap();
		if (selectedVillager != null && s.villagers().stream().noneMatch(v -> v.id().equals(selectedVillager))) selectedVillager = null;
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
		statusColor = p.ok() ? GREEN : RED;
		statusTicks = 100;
	}

	private static BlockPos pos(BuildingRow b) { return new BlockPos(b.x(), b.y(), b.z()); }

	// ---- text helpers -------------------------------------------------------------------------

	private static Component t(String suffix, Object... args) { return Component.translatable(HeartTexts.key(suffix), args); }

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
		if (x2 > x1 && y2 > y1) frame.add(new Rect(area, group, x1, y1, x2 - x1, y2 - y1));
	}

	/** Draws {@code c} cut with an ellipsis to {@code maxW}; returns the drawn width. */
	private int text(GuiGraphics g, Component c, int x, int y, int maxW, int color, int area, int group) {
		String s = c.getString();
		if (font.width(s) > maxW) {
			s = font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("…"))) + "…";
			clipped++;
			lastClippedText = c.getString() + " in " + maxW;
		}
		g.drawString(font, s, x, y, color);
		int w = font.width(s);
		note(area, group, x, y, w, 9);
		return w;
	}

	private void textRight(GuiGraphics g, Component c, int right, int y, int maxW, int color, int area, int group) {
		String s = c.getString();
		if (font.width(s) > maxW) {
			s = font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("…"))) + "…";
			clipped++;
			lastClippedText = c.getString() + " in " + maxW;
		}
		int w = font.width(s);
		g.drawString(font, s, right - w, y, color);
		note(area, group, right - w, y, w, 9);
	}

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

	// ---- layout -------------------------------------------------------------------------------

	private int bodyTop() { return TAB_H; }

	private int bodyBottom() { return height - FOOTER_H; }

	private int tabW() { return Math.min(110, (width - 2 * MARGIN) / TAB_KEYS.length); }

	/**
	 * The width of each tab slot (left to right). Equal widths while every label fits; on a narrow window (eight tabs, #132) each tab gets its
	 * label's width and an equal share of what is left, so no label is cut.
	 */
	private int[] tabWidths() {
		int n = TAB_ORDER.length, eq = tabW();
		int[] need = new int[n];
		int sum = 0;
		boolean fits = true;
		for (int i = 0; i < n; i++) {
			need[i] = font.width(Component.translatable(HeartTexts.key(TAB_KEYS[TAB_ORDER[i]])).getString()) + 6;
			sum += need[i];
			if (need[i] > eq) fits = false;
		}
		int[] out = new int[n];
		if (fits) {
			java.util.Arrays.fill(out, eq);
			return out;
		}
		int spare = Math.max(0, width - 2 * MARGIN - sum);
		for (int i = 0; i < n; i++) out[i] = need[i] + spare / n;
		return out;
	}

	/** {x, w} of the tab with index {@code tabIndex}. */
	private int[] tabSpan(int tabIndex) {
		int[] w = tabWidths();
		int total = 0;
		for (int x : w) total += x;
		int x = (width - total) / 2;
		for (int slot = 0; slot < TAB_ORDER.length; slot++) {
			if (TAB_ORDER[slot] == tabIndex) return new int[] {x, w[slot]};
			x += w[slot];
		}
		return new int[] {0, 0};
	}

	/** GUI coordinates of the middle of tab {@code i}'s button (for tests). */
	public int[] tabButtonCentre(int i) {
		int[] span = tabSpan(i);
		return new int[] {span[0] + span[1] / 2, TAB_H / 2};
	}

	public int currentTab() { return tab; }

	public int clippedThisFrame() { return lastClipped; }

	private boolean actionBarShown() {
		if (tab == 1) return villagerActionBar();
		if (tab == 2) return allows(Permission.RECHECK_BUILDING) && selectedBuilding != null;
		if (tab == TAB_RANKS) return selectedMemberRow() != null && selectedMemberRow().rank() != Rank.OWNER;
		if (tab == 3) return true; // the reserve bar (M22)
		if (tab == TAB_TRADE) return true; // the trade bar (#91)
		if (tab == TAB_POPULATION) return true; // Living / Remembered, or Back (#132)
		return false;
	}

	private boolean villagerActionBar() {
		VillagerRow r = selectedRow();
		return r != null && (r.isWorker() ? allows(Permission.FIRE) : allows(Permission.HIRE));
	}

	/** The scrolling list's rectangle {x, y, w, h} on the current tab. */
	private int[] listRect() {
		int top = bodyTop() + 4;
		int bottom = bodyBottom() - 4 - (actionBarShown() ? 24 : 0);
		if (tab == 3) top = bodyTop() + 4 + 40;
		if (tab == TAB_RANKS) top = bodyTop() + 4 + RANKS_HEADER_H;
		if (tab == TAB_GUIDE) top = bodyTop() + 4 + 28 + snap().guideNeeds().size() * 12;
		if (tab == TAB_TRADE) top = bodyTop() + 4 + TRADE_HEADER_H;
		if (tab == TAB_POPULATION) top = bodyTop() + 4 + (selectedPerson == null ? 12 : 30 + familyLines() * PAGE_LINE_H + PAGE_LINE_H + 1);
		int w = width - 2 * MARGIN;
		if (tab == TAB_POPULATION && selectedPerson != null) {
			// a villager's page: the story scrolls in the right column
			int colW = (width - 3 * MARGIN) / 2;
			return new int[] {MARGIN * 2 + colW, top, colW, bottom - top};
		}
		if (tab == TAB_GUIDE) w -= GUIDE_PANEL_W + 6;
		if (tab == TAB_TRADE) w = tradePricesW();
		return new int[] {MARGIN, top, w, bottom - top};
	}

	private int maxScroll(int contentH) { return Math.max(0, contentH - listRect()[3]); }

	private int contentHeight() {
		HeartSnapshot s = snap();
		return switch (tab) {
			case 1 -> (s.villagers().size() + (s.moreVillagers() > 0 ? 1 : 0)) * ROW_H;
			case 2 -> (s.buildings().size() + (s.moreBuildings() > 0 ? 1 : 0)) * ROW_H + (s.builds().isEmpty() ? 0 : BUILDS_HEADER_H + s.builds().size() * ROW_H);
			case 3 -> ((s.stock().items().size() + 1) / 2 + (s.stock().moreKinds() > 0 ? 1 : 0)) * STOCK_ROW_H;
			case TAB_RANKS -> (s.members().size() + (s.moreMembers() > 0 ? 1 : 0)) * MEMBER_ROW_H;
			case TAB_GUIDE -> guideContentHeight();
			case TAB_TRADE -> (tradePrices().size() + 1) * STOCK_ROW_H;
			case TAB_POPULATION -> selectedPerson == null ? (peopleRows().size() + (!showRemembered && menu.people().moreLiving() > 0 ? 1 : 0)) * PEOPLE_ROW_H
					: storyHeight();
			default -> 0;
		};
	}

	/** Maximum scroll offset (pixels) of the current tab's list. */
	public int maxScrollAmount() { return maxScroll(contentHeight()); }

	public int scrollAmount() { return scroll[tab]; }

	private void clampScroll() { scroll[tab] = Math.max(0, Math.min(scroll[tab], maxScroll(contentHeight()))); }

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

	/** GUI coordinates of the middle of the row of player {@code id} in the Ranks tab, scrolling it into view; null when not listed. */
	public int[] memberRowCentre(UUID id) {
		List<MemberRow> rows = snap().members();
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).id().equals(id)) continue;
			int[] r = listRect();
			int y = i * MEMBER_ROW_H;
			if (y < scroll[TAB_RANKS]) scroll[TAB_RANKS] = y;
			else if (y + MEMBER_ROW_H > scroll[TAB_RANKS] + r[3]) scroll[TAB_RANKS] = y + MEMBER_ROW_H - r[3];
			scroll[TAB_RANKS] = Math.max(0, Math.min(scroll[TAB_RANKS], maxScroll(rows.size() * MEMBER_ROW_H)));
			return new int[] {r[0] + 60, r[1] + y - scroll[TAB_RANKS] + MEMBER_ROW_H / 2};
		}
		return null;
	}

	/** GUI coordinates of the middle of the last button of the action bar (the Transfer button in the Ranks tab); null when none. */
	public int[] lastActionCentre() {
		if (actionWidgets.isEmpty()) return null;
		AbstractWidget w = actionWidgets.get(actionWidgets.size() - 1);
		return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
	}

	/** GUI coordinates of the middle of the first button of the action bar (the guard's Shift button in the Villagers tab); null when none. */
	/** The centre of the {@code i}-th button of the action bar, left to right as added (tests), or null. */
	public int[] actionCentre(int i) {
		if (i < 0 || i >= actionWidgets.size()) return null;
		AbstractWidget w = actionWidgets.get(i);
		return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
	}

	public int[] firstActionCentre() {
		if (actionWidgets.isEmpty()) return null;
		AbstractWidget w = actionWidgets.get(0);
		return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
	}

	/** The labels of the buttons of the action bar, left to right (for tests: the Overview's treasury bar). */
	public List<String> actionLabels() {
		List<String> out = new ArrayList<>();
		for (AbstractWidget w : actionWidgets) out.add(w.getMessage().getString());
		return out;
	}

	/** True while the Transfer button asks for its second click. */
	public boolean transferPending() { return pendingConfirm && tab == TAB_RANKS; }

	/** GUI coordinates of the middle of the row of villager {@code id}, scrolling it into view first; null when not listed. */
	public int[] villagerRowCentre(UUID id) {
		List<VillagerRow> rows = snap().villagers();
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).id().equals(id)) continue;
			int[] r = listRect();
			int y = i * ROW_H;
			if (y < scroll[1]) scroll[1] = y;
			else if (y + ROW_H > scroll[1] + r[3]) scroll[1] = y + ROW_H - r[3];
			scroll[1] = Math.max(0, Math.min(scroll[1], maxScroll(rows.size() * ROW_H)));
			return new int[] {r[0] + 60, r[1] + y - scroll[1] + ROW_H / 2};
		}
		return null;
	}

	/** Index of the first villager row that is at least partly visible (for scroll tests). */
	public int firstVisibleVillagerRow() { return scroll[1] / ROW_H; }

	public List<String> layoutProblems() {
		List<String> out = new ArrayList<>();
		Map<Integer, List<Rect>> groups = new HashMap<>();
		for (Rect r : lastFrame) {
			int top, bottom;
			switch (r.area()) {
				case AREA_HEADER -> { top = 0; bottom = TAB_H; }
				case AREA_FOOTER -> { top = height - FOOTER_H; bottom = height; }
				default -> { top = TAB_H; bottom = height - FOOTER_H; }
			}
			if (r.x() < 0 || r.x() + r.w() > width || r.y() < top || r.y() + r.h() > bottom) {
				out.add("outside its area: " + r);
			}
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
		if (lastScrollbarRight > width - 2) out.add("scrollbar at " + lastScrollbarRight + " is outside the window");
		return out;
	}

	// ---- actions bar --------------------------------------------------------------------------

	private void rebuildActions() {
		actionsDirty = false;
		for (AbstractWidget w : actionWidgets) removeWidget(w);
		actionWidgets.clear();
		int y = bodyBottom() - 24;
		if (tab == 0) {
			treasuryBar(y);
		} else if (tab == 1) {
			VillagerRow r = selectedRow();
			if (r == null) return;
			if (r.isWorker()) {
				int x = MARGIN + 76;
				// the guard's Shift button stays the first of the bar (tests click it as such), Fire left of it
				if (r.shift().isGuard() && allows(Permission.SET_GUARD_SHIFT)) {
					UUID sid = r.id();
					int next = r.shift().nextChoice();
					addAction(Button.builder(Component.translatable(HeartTexts.key("shift.button"), Component.translatable(HeartTexts.key("shift.choice." + (r.shift().pinned() ? (r.shift() == dev.villageheart.core.heart.GuardShiftView.DAY_PINNED ? 1 : 2) : 0)))),
							b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.SetGuardShiftPayload(menu.containerId, sid, next))).bounds(x, y, 110, 20).build());
					x += 114;
					// #52: Sword or Bow, beside the Shift button
					int nextRole = r.role().next().ordinal();
					addAction(Button.builder(Component.translatable(HeartTexts.key("role.button"), Component.translatable(HeartTexts.key("role." + r.role().id()))),
							b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.SetGuardRolePayload(menu.containerId, sid, nextRole))).bounds(x, y, 80, 20).build());
					x += 86;
				}
				if (allows(Permission.FIRE)) {
					UUID id = r.id();
					addAction(Button.builder(Component.translatable(HeartTexts.key("fire")),
							b -> ClientPlayNetworking.send(new FireWorkerPayload(menu.containerId, id))).bounds(MARGIN, y, 70, 20).build());
				}
				if (allows(Permission.MOVE_WORKER)) moveButtons(r, x, y);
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
				addAction(Button.builder(t("villagers.job", jobName, c.freeSlots()), b -> {
					jobIndex++;
					pendingConfirm = false;
					actionsDirty = true;
				}).bounds(MARGIN, y, 150, 20).build());
				boolean usable = c.freeSlots() > 0 && !c.tierLocked();
				// #132: the building, each with how this villager would get on there
				dev.villageheart.core.heart.PersonPage page = usable ? pageFor(r.id(), c.jobId()) : null;
				List<dev.villageheart.core.heart.PersonPage.PlaceRow> places = page == null ? List.of() : page.places();
				dev.villageheart.core.heart.PersonPage.PlaceRow place = places.isEmpty() ? null : places.get(Math.floorMod(placeIndex, places.size()));
				if (!pendingConfirm && usable) {
					Button where = Button.builder(place == null ? t(page == null ? "people.loading" : "place.none") : placeLabel(place), b -> {
						placeIndex++;
						actionsDirty = true;
					}).bounds(MARGIN + 154, y, 180, 20).build();
					where.active = places.size() > 1;
					if (place != null) where.setTooltip(Tooltip.create(placeTip(place)));
					addAction(where);
				}
				Optional<BlockPos> at = place == null ? Optional.empty() : Optional.of(new BlockPos(place.x(), place.y(), place.z()));
				Component label = pendingConfirm ? t("confirm_trades") : Component.translatable(HeartTexts.key("assign"));
				Button assign = Button.builder(label, b -> {
					if (r.hasTraded() && !pendingConfirm) {
						pendingConfirm = true;
						actionsDirty = true;
						return;
					}
					pendingConfirm = false;
					ClientPlayNetworking.send(new AssignJobPayload(menu.containerId, r.id(), c.jobId(), at));
					forgetPages();
					actionsDirty = true;
				}).bounds(pendingConfirm ? MARGIN + 154 : MARGIN + 338, y, pendingConfirm ? 150 : 70, 20).build();
				assign.active = usable;
				if (!usable) assign.setTooltip(Tooltip.create(t(c.tierLocked() ? "assign.tier_locked" : "assign.no_slot")));
				addAction(assign);
			}
		} else if (tab == TAB_RANKS && allows(Permission.MANAGE_RANKS)) {
			MemberRow m = selectedMemberRow();
			if (m == null || m.rank() == Rank.OWNER) return;
			UUID id = m.id();
			Rank current = m.rank();
			int x = MARGIN;
			x = rankButton(x, y, "ranks.make_steward", Rank.STEWARD, current, id);
			x = rankButton(x, y, "ranks.make_resident", Rank.RESIDENT, current, id);
			x = rankButton(x, y, "ranks.make_visitor", Rank.VISITOR, current, id);
			boolean member = current == Rank.STEWARD || current == Rank.RESIDENT;
			Component label = pendingConfirm ? t("ranks.transfer_confirm", m.name()) : t("ranks.transfer");
			Button transfer = Button.builder(label, b -> {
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
			}).bounds(x + 4, y, pendingConfirm ? width - MARGIN - (x + 4) : 110, 20).build();
			boolean mayTransfer = allows(Permission.TRANSFER_OWNERSHIP);
			transfer.active = mayTransfer && member;
			if (!mayTransfer) transfer.setTooltip(Tooltip.create(t("ranks.transfer_owner_only")));
			else if (!member) transfer.setTooltip(Tooltip.create(t("ranks.transfer_needs_member")));
			addAction(transfer);
		} else if (tab == 3) {
			reserveBar(y);
		} else if (tab == TAB_TRADE) {
			tradeBar(y);
		} else if (tab == TAB_POPULATION) {
			populationBar(y);
		} else if (tab == 2 && allows(Permission.RECHECK_BUILDING) && selectedBuilding != null) {
			BlockPos p = selectedBuilding;
			addAction(Button.builder(t("check_now"), b -> ClientPlayNetworking.send(new RecheckBuildingPayload(menu.containerId, p)))
					.bounds(MARGIN, y, 100, 20).build());
		}
	}

	// ---- villager lives (#132): pages, the building choice, Move, the Population tab --------------------------------------------

	static final int PEOPLE_ROW_H = 14;
	static final int PAGE_LINE_H = 10;
	static final int LINK_BLUE = 0xFF88CCFF;

	private static String pageKey(UUID id, String job) { return id + "|" + job; }

	/** The page of a villager (with the buildings of {@code job}), asking the server for it when it has none or an old one. */
	private dev.villageheart.core.heart.PersonPage pageFor(UUID id, String job) {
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

	private void forgetPages() {
		pages.clear();
		askedAt.clear();
	}

	/** The page shown on the Population tab, or null while it loads. */
	public dev.villageheart.core.heart.PersonPage shownPage() { return selectedPerson == null ? null : pages.get(pageKey(selectedPerson, "")); }

	/** Test hook: select a villager on the Villagers tab, as a click on its row does. */
	public void selectVillager(UUID id) {
		if (!id.equals(selectedVillager)) {
			pendingConfirm = false;
			moving = false;
			placeIndex = 0;
		}
		selectedVillager = id;
		actionsDirty = true;
	}

	/** Test hook: pick the job the hire button shows, as clicking it round does. */
	public void selectJob(String jobId) {
		List<JobChoice> choices = snap().jobChoices();
		for (int i = 0; i < choices.size(); i++) if (choices.get(i).jobId().equals(jobId)) jobIndex = i;
		actionsDirty = true;
	}

	/** Opens a villager's page on the Population tab (tests use it too). */
	public void openPerson(UUID id) {
		selectedPerson = id;
		scroll[TAB_POPULATION] = 0;
		pageFor(id, "");
		actionsDirty = true;
	}

	private static String buildingName(String typeId) {
		return BuildingType.byId(typeId).map(t -> HeartTexts.english("building." + t.id())).orElse(typeId);
	}

	private static Component signed(int n) { return Component.literal(n > 0 ? "+" + n : Integer.toString(n)); }

	private static int scoreColor(int score) { return score > 0 ? GREEN : score < 0 ? RED : GREY; }

	private static Component teamText(int percent) {
		return dev.villageheart.core.heart.PeoplePages.teamText(percent).map(HeartScreen::text).orElse(Component.empty());
	}

	/** "Farmhouse at 12, -40" and, when there is one, the team effect. */
	private static Component placeLabel(dev.villageheart.core.heart.PersonPage.PlaceRow p) {
		Component c = t("place.button", buildingName(p.typeId()), p.x(), p.z());
		return p.team() == 0 ? c : c.copy().append(" ").append(teamText(p.team()).copy().withColor(p.team() > 0 ? GREEN : RED));
	}

	private static Component placeTip(dev.villageheart.core.heart.PersonPage.PlaceRow p) {
		var c = t("place.button", buildingName(p.typeId()), p.x(), p.z()).copy().append(" (").append(t("place.free", p.free())).append(")");
		if (p.mates().isEmpty()) return c.append("\n").append(t("team.none"));
		for (var m : p.mates()) c.append("\n").append(t(m.score() > 0 ? "team.likes" : "team.dislikes", m.name(), signed(m.score())));
		return c.append("\n").append(t("place.tip"));
	}

	/** Move (#132): a worker goes to another building of its job with a free slot, keeping its level and pay. */
	private void moveButtons(VillagerRow r, int x, int y) {
		if (!moving) {
			Button move = Button.builder(t("move"), b -> {
				moving = true;
				placeIndex = 0;
				actionsDirty = true;
			}).bounds(x, y, 70, 20).build();
			move.setTooltip(Tooltip.create(t("move.tip")));
			addAction(move);
			return;
		}
		dev.villageheart.core.heart.PersonPage page = pageFor(r.id(), r.jobId());
		List<dev.villageheart.core.heart.PersonPage.PlaceRow> places = page == null ? List.of() : page.places();
		dev.villageheart.core.heart.PersonPage.PlaceRow place = places.isEmpty() ? null : places.get(Math.floorMod(placeIndex, places.size()));
		int w = Math.max(80, Math.min(180, width - MARGIN - x - 74));
		Button where = Button.builder(place == null ? t(page == null ? "people.loading" : "move.none") : placeLabel(place), b -> {
			placeIndex++;
			actionsDirty = true;
		}).bounds(x, y, w, 20).build();
		where.active = places.size() > 1;
		if (place != null) where.setTooltip(Tooltip.create(placeTip(place)));
		addAction(where);
		Button go = Button.builder(t("move.confirm"), b -> {
			ClientPlayNetworking.send(new dev.villageheart.heart.net.MoveWorkerPayload(menu.containerId, r.id(), new BlockPos(place.x(), place.y(), place.z())));
			moving = false;
			forgetPages();
			actionsDirty = true;
		}).bounds(x + w + 4, y, 70, 20).build();
		go.active = place != null;
		addAction(go);
	}

	/** Living / Remembered on the list; Back on a page. */
	private void populationBar(int y) {
		if (selectedPerson != null) {
			addAction(Button.builder(t("people.back"), b -> {
				selectedPerson = null;
				actionsDirty = true;
			}).bounds(MARGIN, y, 70, 20).build());
			return;
		}
		Button living = Button.builder(t("people.living"), b -> {
			showRemembered = false;
			scroll[TAB_POPULATION] = 0;
			actionsDirty = true;
		}).bounds(MARGIN, y, 90, 20).build();
		living.active = showRemembered;
		addAction(living);
		Button dead = Button.builder(t("people.remembered"), b -> {
			showRemembered = true;
			scroll[TAB_POPULATION] = 0;
			actionsDirty = true;
		}).bounds(MARGIN + 94, y, 90, 20).build();
		dead.active = !showRemembered;
		addAction(dead);
	}

	private List<dev.villageheart.core.heart.PeopleView.PersonRow> peopleRows() {
		return showRemembered ? menu.people().remembered() : menu.people().living();
	}

	private boolean populationClick(double mx, double my) {
		if (selectedPerson != null) {
			for (Link l : links) {
				if (mx >= l.x() && mx < l.x() + l.w() && my >= l.y() && my < l.y() + l.h()) {
					openPerson(l.id());
					return true;
				}
			}
			return false;
		}
		int[] r = listRect();
		if (mx < r[0] || mx >= r[0] + r[2] - SCROLLBAR_W - 4 || my < r[1] || my >= r[1] + r[3]) return false;
		int idx = (int) ((my - r[1] + scroll[TAB_POPULATION]) / PEOPLE_ROW_H);
		List<dev.villageheart.core.heart.PeopleView.PersonRow> rows = peopleRows();
		if (idx < 0 || idx >= rows.size()) return false;
		openPerson(rows.get(idx).id());
		return true;
	}

	/** GUI coordinates of the middle of the Population row of {@code id} (for tests); null when not listed. */
	public int[] personRowCentre(UUID id) {
		List<dev.villageheart.core.heart.PeopleView.PersonRow> rows = peopleRows();
		int[] r = listRect();
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).id().equals(id)) continue;
			int y = i * PEOPLE_ROW_H;
			if (y < scroll[TAB_POPULATION]) scroll[TAB_POPULATION] = y;
			else if (y + PEOPLE_ROW_H > scroll[TAB_POPULATION] + r[3]) scroll[TAB_POPULATION] = y + PEOPLE_ROW_H - r[3];
			return new int[] {r[0] + 40, r[1] + y - scroll[TAB_POPULATION] + PEOPLE_ROW_H / 2};
		}
		return null;
	}

	private Component traitName(int ordinal) {
		dev.villageheart.core.people.Trait t = dev.villageheart.core.people.Trait.byOrdinal(ordinal);
		return t == null ? Component.empty() : t("trait." + t.id());
	}

	private static int traitColor(int ordinal) {
		dev.villageheart.core.people.Trait t = dev.villageheart.core.people.Trait.byOrdinal(ordinal);
		return t == null ? GREY : t.good() ? 0xFF8FE08F : 0xFFE0A070;
	}

	/** "Farmer, level 2", "Unemployed", "Baby", "Nitwit" or "Died on day 4". */
	private Component roleLine(int kind, String jobId, int level, int day) {
		return switch (kind) {
			case dev.villageheart.core.heart.PeopleView.PersonRow.WORKER -> t("people.job_level", jobName(jobId), level);
			case dev.villageheart.core.heart.PeopleView.PersonRow.BABY -> t("people.baby");
			case dev.villageheart.core.heart.PeopleView.PersonRow.NITWIT -> t("people.nitwit");
			case dev.villageheart.core.heart.PeopleView.PersonRow.DEAD -> jobId.isEmpty() ? t("people.died_day", day)
					: Component.empty().append(jobName(jobId)).append(", ").append(t("people.died_day", day));
			default -> t("people.unemployed");
		};
	}

	private void drawPopulation(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		links.clear();
		if (selectedPerson != null) {
			drawPersonPage(g, mx, my);
			return;
		}
		HeartSnapshot s = snap();
		List<dev.villageheart.core.heart.PeopleView.PersonRow> rows = peopleRows();
		int[] r = listRect();
		Component head = showRemembered ? t("people.remembered") : t("people.living");
		text(g, head.copy().append(" (" + (rows.size() + (showRemembered ? 0 : menu.people().moreLiving())) + ")"), MARGIN + 4, bodyTop() + 6,
				width - 2 * MARGIN - 8, WHITE, AREA_BODY, groupCounter++);
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		if (rows.isEmpty()) text(g, t(showRemembered ? "people.none_dead" : "people.none"), r[0] + 4, r[1] + 4, r[2] - 8, GREY, AREA_BODY, -1);
		int rowW = r[2] - SCROLLBAR_W - 4;
		int y = r[1] - scroll[TAB_POPULATION];
		for (var row : rows) {
			if (y + PEOPLE_ROW_H > r[1] && y < r[1] + r[3]) drawPersonRow(g, row, r[0], y, rowW, mx, my);
			y += PEOPLE_ROW_H;
		}
		if (!showRemembered && menu.people().moreLiving() > 0 && y + PEOPLE_ROW_H > r[1] && y < r[1] + r[3]) {
			text(g, t("people.more", menu.people().moreLiving()), r[0] + 4, y + 3, rowW - 8, GREY, AREA_BODY, groupCounter++);
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, contentHeight());
	}

	private void drawPersonRow(GuiGraphics g, dev.villageheart.core.heart.PeopleView.PersonRow p, int x, int y, int w, int mx, int my) {
		int grp = groupCounter++;
		boolean hover = mx >= x && mx < x + w && my >= y && my < y + PEOPLE_ROW_H;
		if (hover) g.fill(x, y, x + w, y + PEOPLE_ROW_H - 1, 0x33FFFFFF);
		boolean dead = p.kind() == dev.villageheart.core.heart.PeopleView.PersonRow.DEAD;
		int ty = y + 3;
		text(g, Component.literal(p.name()), x + 4, ty, 84, dead ? GREY : WHITE, AREA_BODY, grp);
		text(g, roleLine(p.kind(), p.jobId(), p.level(), p.day()), x + 92, ty, 112, GREY, AREA_BODY, grp);
		int tx = x + 208;
		int right = x + w - 4;
		if (p.traitA() >= 0) {
			tx += text(g, traitName(p.traitA()), tx, ty, Math.max(0, (right - tx) / 2 - 4), traitColor(p.traitA()), AREA_BODY, grp) + 8;
		}
		if (p.traitB() >= 0 && tx < right) text(g, traitName(p.traitB()), tx, ty, right - tx, traitColor(p.traitB()), AREA_BODY, grp);
	}

	/** The story lines of the shown page, each wrapped to the right column. */
	private List<net.minecraft.util.FormattedCharSequence> storyLines(int width) {
		dev.villageheart.core.heart.PersonPage page = shownPage();
		List<net.minecraft.util.FormattedCharSequence> out = new ArrayList<>();
		if (page == null) return out;
		for (var line : page.story()) {
			Component c = t("people.day", line.day()).copy().append(": ").append(storyText(line));
			out.addAll(font.split(c, Math.max(20, width)));
		}
		return out;
	}

	private int storyHeight() { return storyLines(listRect()[2] - SCROLLBAR_W - 6).size() * PAGE_LINE_H; }

	private static Component storyText(dev.villageheart.core.heart.PersonPage.StoryLine line) {
		dev.villageheart.core.people.StoryKind kind = dev.villageheart.core.people.StoryKind.byOrdinal(line.kind());
		if (kind == null) return Component.literal("?");
		List<String> a = line.args();
		String a0 = a.isEmpty() ? "" : a.get(0), a1 = a.size() > 1 ? a.get(1) : "";
		return switch (kind) {
			case BORN -> a.size() >= 2 && !a1.isEmpty() ? t("story.born", a0, a1) : a.isEmpty() ? t("story.arrived") : t("story.born_one", a0);
			case HIRED, FIRED -> t("story." + kind.id(), jobName(a0));
			case MOVED -> t("story.moved", buildingName(a0));
			case LEVEL_UP -> t("story.level_up", jobName(a0), a1);
			case DIED -> t("story.died", DeathCauseText.translationKey(a0).map(k -> (Component) Component.translatableWithFallback(k, a0))
					.orElse(Component.literal(a0)));
			default -> t("story." + kind.id(), a0, a1);
		};
	}

	private void drawPersonPage(GuiGraphics g, int mx, int my) {
		dev.villageheart.core.heart.PersonPage page = pageFor(selectedPerson, "");
		int colW = (width - 3 * MARGIN) / 2;
		int lx = MARGIN + 4, top = bodyTop() + 4;
		if (page == null) {
			text(g, t("people.loading"), lx, top + 4, colW, GREY, AREA_BODY, -1);
			return;
		}
		int head = groupCounter++;
		int nw = text(g, Component.literal(page.name()), lx, top + 2, colW / 2, WHITE, AREA_BODY, head);
		text(g, roleLine(page.kind(), page.jobId(), page.level(), 0).copy(), lx + nw + 8, top + 2, colW - nw - 12, GREY, AREA_BODY, head);
		textRight(g, t("people.days", page.days()), width - MARGIN - 4, top + 2, colW - 8, GREY, AREA_BODY, head);
		int y = top + 16;
		// traits, each with its (i)
		y = header(g, t("people.traits"), lx, y, colW);
		for (int ord : new int[] {page.traitA(), page.traitB()}) {
			if (ord < 0) continue;
			dev.villageheart.core.people.Trait tr = dev.villageheart.core.people.Trait.byOrdinal(ord);
			int grp = groupCounter++;
			int w = text(g, traitName(ord), lx + 4, y, colW - 30, traitColor(ord), AREA_BODY, grp);
			int ix = lx + 4 + w + 4;
			int iw = text(g, Component.literal("(i)"), ix, y, 16, LINK_BLUE, AREA_BODY, grp);
			if (tr != null && mx >= lx && mx < ix + iw && my >= y - 1 && my < y + PAGE_LINE_H - 1) {
				g.setTooltipForNextFrame(font, font.split(t("trait." + tr.id() + ".info"), 200), mx, my);
			}
			y += PAGE_LINE_H;
		}
		// friends and dislikes, each with its score
		y = header(g, t("people.friends"), lx, y, colW);
		if (page.friends().isEmpty()) {
			text(g, t("people.no_friends"), lx + 4, y, colW - 8, GREY, AREA_BODY, groupCounter++);
			y += PAGE_LINE_H;
		}
		for (var f : page.friends()) {
			String key = f.relation() == dev.villageheart.core.heart.PersonPage.LinkRow.BEST ? "people.best_friend" : "people.friend";
			y = linkLine(g, t(key, f.name(), signed(f.score())), f.id(), lx, y, colW, GREEN);
		}
		y = header(g, t("people.dislikes"), lx, y, colW);
		if (page.dislikes().isEmpty()) {
			text(g, t("people.no_dislikes"), lx + 4, y, colW - 8, GREY, AREA_BODY, groupCounter++);
		}
		for (var f : page.dislikes()) y = linkLine(g, t("people.dislike", f.name(), signed(f.score())), f.id(), lx, y, colW, RED);
		// family, on the right above the story
		int rx = MARGIN * 2 + colW + 4, fy = top + 16;
		fy = header(g, t("people.family"), rx, fy, colW);
		if (page.family().isEmpty()) {
			String origin = dev.villageheart.core.people.Origin.byOrdinal(page.origin()).name().toLowerCase(Locale.ROOT);
			text(g, t("people.origin." + origin), rx + 4, fy, colW - 8, GREY, AREA_BODY, groupCounter++);
			fy += PAGE_LINE_H;
		}
		int shown = 0;
		for (var f : page.family()) {
			if (shown++ == 3) {
				text(g, t("people.more", page.family().size() - 3), rx + 4, fy, colW - 8, GREY, AREA_BODY, groupCounter++);
				break;
			}
			Component who = f.dead() ? t("people.dead_mark", f.name()) : Component.literal(f.name());
			fy = linkLine(g, t(f.relation() == dev.villageheart.core.heart.PersonPage.LinkRow.PARENT ? "people.parent" : "people.child", who), f.id(), rx, fy, colW, LINK_BLUE);
		}
		// the life story, scrolling on the right
		int[] r = listRect();
		text(g, t("people.story"), r[0] + 4, r[1] - 12, r[2] - 8, WHITE, AREA_BODY, groupCounter++);
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		int lineW = r[2] - SCROLLBAR_W - 6;
		int sy = r[1] - scroll[TAB_POPULATION];
		for (var line : storyLines(lineW)) {
			if (sy + PAGE_LINE_H > r[1] && sy < r[1] + r[3]) {
				g.drawString(font, line, r[0] + 4, sy, GREY);
				note(AREA_BODY, groupCounter++, r[0] + 4, sy, Math.min(lineW, font.width(line)), 9);
			}
			sy += PAGE_LINE_H;
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, storyHeight());
	}

	/** Lines the family takes on the shown page: the origin line, or up to 3 relatives and a "more" line. */
	private int familyLines() {
		dev.villageheart.core.heart.PersonPage page = shownPage();
		if (page == null || page.family().isEmpty()) return 1;
		return Math.min(3, page.family().size()) + (page.family().size() > 3 ? 1 : 0);
	}

	private int header(GuiGraphics g, Component c, int x, int y, int w) {
		text(g, c, x, y + 1, w - 8, WHITE, AREA_BODY, groupCounter++);
		return y + PAGE_LINE_H + 1;
	}

	/** A clickable line naming another villager: clicking opens its page. */
	private int linkLine(GuiGraphics g, Component c, UUID id, int x, int y, int w, int color) {
		int tw = text(g, c, x + 4, y, w - 8, color, AREA_BODY, groupCounter++);
		links.add(new Link(x + 4, y - 1, tw, PAGE_LINE_H, id));
		return y + PAGE_LINE_H;
	}

	// ---- the reserve bar of the Stockpile tab (M22) ----------------------------------------------------

	private Button foodLess, foodMore, itemsLess, itemsMore;
	/** x of the four labels and values of the bar, set by {@link #reserveBar}. */
	private int barFoodLabelX, barFoodValueX, barItemsLabelX, barItemsValueX;

	private static final int BAR_BTN_W = 20, BAR_ITEM_BTN_W = 28, BAR_VALUE_W = 46;

	private void sendReserves(int foodDays, int itemReserve) {
		ClientPlayNetworking.send(new dev.villageheart.heart.net.SetReservesPayload(menu.containerId, foodDays, itemReserve));
	}

	/** "Keep: food [-] 3 days [+]   other items [-] 64 each [+]": buttons for those who may set the reserves, the values for everyone. */
	private void reserveBar(int y) {
		foodLess = foodMore = itemsLess = itemsMore = null;
		int x = MARGIN;
		barFoodLabelX = x;
		x += font.width(t("reserve.label_food").getString()) + 6;
		int bx = x;
		boolean edit = allows(Permission.SET_RESERVES);
		if (edit) {
			foodLess = Button.builder(t("reserve.food_less"), b -> sendReserves(snap().stock().reserves().foodDays() - Balance.FOOD_RESERVE_STEP, snap().stock().reserves().itemReserve()))
					.bounds(bx, y, BAR_BTN_W, 20).build();
			addAction(foodLess);
		}
		barFoodValueX = bx + (edit ? BAR_BTN_W + 4 : 0);
		if (edit) {
			foodMore = Button.builder(t("reserve.food_more"), b -> sendReserves(snap().stock().reserves().foodDays() + Balance.FOOD_RESERVE_STEP, snap().stock().reserves().itemReserve()))
					.bounds(barFoodValueX + BAR_VALUE_W + 4, y, BAR_BTN_W, 20).build();
			addAction(foodMore);
		}
		x = barFoodValueX + BAR_VALUE_W + (edit ? BAR_BTN_W + 8 : 0) + 10;
		barItemsLabelX = x;
		x += font.width(t("reserve.label_items").getString()) + 6;
		if (edit) {
			itemsLess = Button.builder(t("reserve.items_less"), b -> sendReserves(snap().stock().reserves().foodDays(), snap().stock().reserves().itemReserve() - Balance.ITEM_RESERVE_STEP))
					.bounds(x, y, BAR_ITEM_BTN_W, 20).build();
			addAction(itemsLess);
		}
		barItemsValueX = x + (edit ? BAR_ITEM_BTN_W + 4 : 0);
		if (edit) {
			itemsMore = Button.builder(t("reserve.items_more"), b -> sendReserves(snap().stock().reserves().foodDays(), snap().stock().reserves().itemReserve() + Balance.ITEM_RESERVE_STEP))
					.bounds(barItemsValueX + BAR_VALUE_W + 4, y, BAR_ITEM_BTN_W, 20).build();
			addAction(itemsMore);
		}
		refreshReserveButtons();
	}

	/** The buttons stop at the ends of the range (checked against the latest snapshot, every tick). */
	private void refreshReserveButtons() {
		var r = snap().stock().reserves();
		if (foodLess != null) foodLess.active = r.foodDays() - Balance.FOOD_RESERVE_STEP >= 0;
		if (foodMore != null) foodMore.active = r.foodDays() + Balance.FOOD_RESERVE_STEP <= Balance.MAX_FOOD_RESERVE_DAYS;
		if (itemsLess != null) itemsLess.active = r.itemReserve() - Balance.ITEM_RESERVE_STEP >= 0;
		if (itemsMore != null) itemsMore.active = r.itemReserve() + Balance.ITEM_RESERVE_STEP <= Balance.MAX_ITEM_RESERVE;
	}

	private Button depositButton, withdrawOneButton, withdrawStackButton, moveHeartButton;

	/** Width of the Move the Heart button at the right end of the treasury bar (#146). */
	static final int MOVE_HEART_W = 110;

	/** The treasury bar of the Overview (M12): Deposit all for Residents and above, Withdraw 1 and 64 for the Owner. */
	private void treasuryBar(int y) {
		depositButton = withdrawOneButton = withdrawStackButton = moveHeartButton = null;
		int x = MARGIN;
		if (allows(Permission.DEPOSIT_TREASURY)) {
			depositButton = Button.builder(t("deposit_all"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, false, 0)))
					.bounds(x, y, 100, 20).tooltip(Tooltip.create(t("deposit_all.tip"))).build();
			addAction(depositButton);
			x += 106;
		}
		if (allows(Permission.WITHDRAW_TREASURY)) {
			withdrawOneButton = Button.builder(t("withdraw_one"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, true, 1)))
					.bounds(x, y, 80, 20).build();
			addAction(withdrawOneButton);
			withdrawStackButton = Button.builder(t("withdraw_stack"), b -> ClientPlayNetworking.send(new TreasuryActionPayload(menu.containerId, true, Balance.MAX_WITHDRAW)))
					.bounds(x + 84, y, 86, 20).build();
			addAction(withdrawStackButton);
			x += 176;
		}
		moveHeartBar(Math.max(x, width - MARGIN - MOVE_HEART_W), y);
		refreshTreasuryButtons();
	}

	/**
	 * #146: Move the Heart, at the right end of the treasury bar. Every rank sees it; only the Owner and Stewards can press it, and the
	 * tooltip tells everyone else why. The server packs the Heart and the screen closes with it.
	 */
	private void moveHeartBar(int x, int y) {
		boolean may = allows(Permission.MOVE_HEART);
		moveHeartButton = Button.builder(t("move_heart"), b -> ClientPlayNetworking.send(new dev.villageheart.heart.net.MoveHeartPayload(menu.containerId)))
				.bounds(x, y, MOVE_HEART_W, 20).tooltip(Tooltip.create(t(may ? "move_heart.tip" : "move_heart.not_allowed"))).build();
		moveHeartButton.active = may;
		addAction(moveHeartButton);
	}

	/** GUI coordinates of the middle of the Move the Heart button, or null when the Overview does not show it (client tests). */
	public int[] moveHeartButtonCentre() {
		if (moveHeartButton == null || !actionWidgets.contains(moveHeartButton)) return null;
		return new int[] {moveHeartButton.getX() + moveHeartButton.getWidth() / 2, moveHeartButton.getY() + moveHeartButton.getHeight() / 2};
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

	/** One of the three "make them ..." buttons; returns the x where the next one starts. */
	private int rankButton(int x, int y, String key, Rank target, Rank current, UUID id) {
		Button b = Button.builder(t(key), btn -> {
			pendingConfirm = false;
			ClientPlayNetworking.send(new SetRankPayload(menu.containerId, id, target.ordinal()));
			actionsDirty = true;
		}).bounds(x, y, 66, 20).build();
		boolean self = minecraft != null && minecraft.player != null && minecraft.player.getUUID().equals(id);
		var refused = RankRules.mayAssign(snap().viewerRank(), self, current, target);
		b.active = current != target && refused.isEmpty();
		refused.ifPresent(r -> b.setTooltip(Tooltip.create(Component.translatable(r.langKey()))));
		addAction(b);
		return x + 70;
	}

	private void addAction(AbstractWidget w) {
		actionWidgets.add(w);
		addRenderableWidget(w);
	}

	private static Component jobName(String jobId) { return Component.translatable("entity.villageheart.villager." + jobId); }

	// ---- input --------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
		if (super.mouseClicked(ev, doubleClick)) return true;
		if (ev.button() != 0) return false;
		double mx = ev.x(), my = ev.y();
		if (my >= 0 && my < TAB_H) {
			for (int i = 0; i < TAB_KEYS.length; i++) {
				int[] span = tabSpan(i);
				if (mx >= span[0] && mx < span[0] + span[1]) {
					selectTab(i);
					return true;
				}
			}
			return false;
		}
		int[] r = listRect();
		if (tab() == TAB_RANKS) {
			if (mx >= r[0] && mx < r[0] + r[2] - SCROLLBAR_W - 4 && my >= r[1] && my < r[1] + r[3]) {
				int idx = (int) ((my - r[1] + scroll[tab]) / MEMBER_ROW_H);
				if (idx < snap().members().size()) {
					UUID id = snap().members().get(idx).id();
					if (!id.equals(selectedMember)) {
						pendingConfirm = false;
						pendingTransferTicks = 0;
					}
					selectedMember = id;
					actionsDirty = true;
					return true;
				}
			}
			return false;
		}
		if (tab() == TAB_TRADE) return tradeClick(mx, my);
		if (tab() == TAB_POPULATION) return populationClick(mx, my);
		if (tab() == TAB_GUIDE) {
			String hit = guideHit(mx, my);
			if (hit != null) {
				selectedGuide = hit.equals(selectedGuide) ? null : hit;
				return true;
			}
			return false;
		}
		if (tab() == 1 || tab() == 2) {
			if (mx >= r[0] && mx < r[0] + r[2] - SCROLLBAR_W - 4 && my >= r[1] && my < r[1] + r[3]) {
				int idx = (int) ((my - r[1] + scroll[tab]) / ROW_H);
				if (tab == 1 && idx < snap().villagers().size()) {
					UUID id = snap().villagers().get(idx).id();
					if (!id.equals(selectedVillager)) {
						pendingConfirm = false;
						moving = false;
						placeIndex = 0;
					}
					selectedVillager = id;
					actionsDirty = true;
					return true;
				}
				if (tab == 2 && idx < snap().buildings().size()) {
					selectedBuilding = pos(snap().buildings().get(idx));
					actionsDirty = true;
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (tab() == 0) return super.mouseScrolled(mx, my, sx, sy);
		if (tab() == TAB_TRADE && mx >= tradeOffersX()) {
			offerScroll = Math.max(0, Math.min(offerScroll - (int) Math.round(sy * STOCK_ROW_H), offerMaxScroll()));
			return true;
		}
		scroll[tab] -= (int) Math.round(sy * (tab == 3 ? STOCK_ROW_H : tab == TAB_RANKS ? MEMBER_ROW_H : tab == TAB_POPULATION ? PEOPLE_ROW_H : ROW_H));
		clampScroll();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent ev) {
		if (minecraft != null && minecraft.options.keyInventory.matches(ev)) {
			onClose();
			return true;
		}
		if (ev.hasControlDown() && ev.input() >= '1' && ev.input() < '1' + TAB_ORDER.length) {
			selectTab(TAB_ORDER[ev.input() - '1']);
			return true;
		}
		return super.keyPressed(ev);
	}

	// ---- rendering ----------------------------------------------------------------------------

	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
		super.renderBackground(g, mx, my, pt);
		lastFrame = frame;
		frame = new ArrayList<>();
		lastClipped = clipped;
		clipped = 0;
		groupCounter = 0;
		lastScrollbarRight = scrollbarRight;
		scrollbarRight = 0;
		tab();
		clampScroll();

		g.fill(0, 0, width, TAB_H, 0xFF202020);
		g.fill(0, TAB_H, width, bodyBottom(), 0x99000000);
		g.fill(0, bodyBottom(), width, height, 0xFF202020);
		g.fill(0, bodyBottom(), width, bodyBottom() + 1, 0xFF000000);
		drawTabs(g, mx, my);
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		switch (tab) {
			case 0 -> drawOverview(g, mx, my);
			case 1 -> drawVillagers(g, mx, my);
			case 2 -> drawBuildings(g, mx, my);
			case TAB_RANKS -> drawRanks(g, mx, my);
			case TAB_GUIDE -> drawGuide(g);
			case TAB_TRADE -> drawTrade(g, mx, my);
			case TAB_POPULATION -> drawPopulation(g, mx, my);
			default -> drawStockpile(g, mx, my);
		}
		clip = new int[] {0, 0, 0, 0};
		if (statusTicks > 0 && status != null) {
			text(g, status, MARGIN, height - FOOTER_H + 12, width - 3 * MARGIN - 100, statusColor, AREA_FOOTER, -1);
		}
	}

	private void drawTabs(GuiGraphics g, int mx, int my) {
		int tabIcons = groupCounter++;
		for (int i = 0; i < TAB_KEYS.length; i++) {
			int[] span = tabSpan(i);
			int x0 = span[0], tw = span[1];
			boolean allowed = tabAllowed(i);
			boolean selected = i == tab;
			int bg = selected ? 0xFF4A4A4A : (allowed ? 0xFF303030 : 0xFF1A1A1A);
			g.fill(x0, 2, x0 + tw - 1, TAB_H, bg);
			if (selected) g.fill(x0, TAB_H - 2, x0 + tw - 1, TAB_H, 0xFFFFFFFF);
			if (tw >= 64) { // seven tabs on a small window leave no room for the icon beside the label (#91)
				ModTextures.blit(g, ModTextures.TABS[i], x0 + 3, 8, 8);
				note(AREA_HEADER, tabIcons, x0 + 3, 8, 8, 8);
			}
			Component label = Component.translatable(HeartTexts.key(TAB_KEYS[i]));
			int color = !allowed ? DARK_GREY : selected ? WHITE : GREY;
			int w = Math.min(font.width(label.getString()), tw - 6);
			text(g, label, x0 + (tw - 1 - w) / 2, 10, tw - 6, color, AREA_HEADER, -1);
			if (!allowed && mx >= x0 && mx < x0 + tw && my >= 0 && my < TAB_H) {
				g.setTooltipForNextFrame(font, Component.translatable(HeartTexts.key(i == TAB_RANKS ? "tab.ranks_locked" : "tab.locked")), mx, my);
			}
		}
	}

	private void drawOverview(GuiGraphics g, int mx, int my) {
		Overview o = snap().overview();
		int colW = (width - 3 * MARGIN) / 2;
		int lx = MARGIN, rx = MARGIN * 2 + colW;
		int y = bodyTop() + 8;
		int grp = groupCounter++;
		text(g, t("overview.title", o.ownerName()), lx, y, colW, GOLD, AREA_BODY, grp);
		ModTextures.blit(g, ModTextures.tier(o.tier()), lx, y + 12, 8);
		note(AREA_BODY, grp, lx, y + 12, 8, 8);
		text(g, t("overview.tier", o.tier().displayName()), lx + 10, y + 12, colW - 10, WHITE, AREA_BODY, grp);
		boolean ready = !o.goals().isEmpty() && o.goals().stream().allMatch(dev.villageheart.core.heart.GoalLine::met);
		text(g, o.nextTier().isPresent() ? t(ready ? "overview.next_tier_ready" : "overview.next_tier", o.nextTier().get().displayName()) : t("overview.top_tier"),
				lx, y + 24, colW, ready ? GREEN : GREY, AREA_BODY, grp);
		int gy = y + 36;
		int rows = 0;
		int grpBox = groupCounter++;
		for (var goal : o.goals()) {
			if (rows++ >= dev.villageheart.core.heart.HeartLimits.MAX_GOAL_ROWS) break;
			// an 8 x 8 check (met) or an open box, then the label. The text stays at lx + 10, so the icon does not take any of its width.
			int bx = lx, by = gy;
			ModTextures.blit(g, goal.met() ? ModTextures.GOAL_MET : ModTextures.GOAL_OPEN, bx, by, 8);
			note(AREA_BODY, grpBox, bx, by, 8, 8);
			text(g, text(goal.label()), lx + 10, gy, colW - 50, goal.met() ? GREEN : WHITE, AREA_BODY, grp);
			gy += 10;
		}

		int grp2 = groupCounter++;
		Component pop = t("overview.population", o.population(), o.beds());
		text(g, pop, rx, y, colW, WHITE, AREA_BODY, grp2);
		if (mx >= rx && mx < rx + colW && my >= y && my < y + 9) {
			g.setTooltipForNextFrame(font, t("overview.population_tip"), mx, my);
		}
		text(g, t("overview.workers", o.workers(), o.workerSlots()), rx, y + 12, colW, WHITE, AREA_BODY, grp2);
		text(g, o.foodDaysTenths() < 0 ? t("overview.food_none") : t("overview.food", days(o.foodDaysTenths())), rx, y + 24, colW,
				WHITE, AREA_BODY, grp2);
		text(g, t("overview.treasury", dev.villageheart.core.Plural.emeralds(o.treasury())), rx, y + 36, colW, WHITE, AREA_BODY, grp2);
		if (o.wageBill() < 0) text(g, t("overview.wages_none"), rx, y + 48, colW, GREY, AREA_BODY, grp2);
		else text(g, t("overview.wages", dev.villageheart.core.Plural.emeralds(o.wageBill())), rx, y + 48, colW, o.treasury() < o.wageBill() ? RED : GREY, AREA_BODY, grp2);

		int ay = Math.max(y + 66, gy + 4);
		int grp3 = groupCounter++;
		// the treasury bar (M12) takes the bottom 24 px of the body: the alert list gives way to it.
		// recent deaths (M25) sit under the alerts and reserve their own rows, hidden when there are none.
		int deathRows = Math.min(o.recentDeaths().size(), dev.villageheart.core.heart.HeartLimits.MAX_DEATH_ROWS);
		int reserved = deathRows == 0 ? 0 : (1 + deathRows) * 12;
		boolean bar = !actionWidgets.isEmpty();
		int fit = Math.max(1, (bodyBottom() - (bar ? 24 : 0) - 2 - ay - reserved) / 12);
		if (o.alerts().isEmpty()) {
			text(g, t("overview.no_alerts"), lx, ay, width - 2 * MARGIN, GREY, AREA_BODY, grp3);
			ay += 12;
		} else {
			int lines = o.alerts().size() + (o.moreAlerts() > 0 ? 1 : 0);
			int shown = lines <= fit ? o.alerts().size() : Math.max(0, fit - 1);
			for (int i = 0; i < shown; i++) {
				AlertLine a = o.alerts().get(i);
				ModTextures.blit(g, a.severity() == dev.villageheart.core.heart.Severity.DANGER ? ModTextures.ALERT_DANGER : ModTextures.ALERT_WARNING, lx, ay, 8);
				note(AREA_BODY, grp3, lx, ay, 8, 8);
				text(g, text(a.text()), lx + 10, ay, width - 2 * MARGIN - 10, severityColor(a.severity()), AREA_BODY, grp3);
				ay += 12;
			}
			int hidden = o.moreAlerts() + (o.alerts().size() - shown);
			if (hidden > 0) {
				text(g, t("overview.more_alerts", hidden), lx, ay, width - 2 * MARGIN, GREY, AREA_BODY, grp3);
				ay += 12;
			}
		}
		if (deathRows > 0) {
			text(g, t("overview.recent_deaths"), lx, ay, width - 2 * MARGIN, GOLD, AREA_BODY, grp3);
			ay += 12;
			for (int i = 0; i < deathRows; i++) {
				text(g, deathLine(o.recentDeaths().get(i)), lx, ay, width - 2 * MARGIN, WHITE, AREA_BODY, grp3);
				ay += 12;
			}
		}
		for (AbstractWidget w : actionWidgets) note(AREA_BODY, grp3, w.getX(), w.getY(), w.getWidth(), w.getHeight());
	}

	/** "%s (%s): %s, day %s" and, during a raid, " (raid)". A job with no id reads as Villager. */
	private static Component deathLine(DeathRow d) {
		Component job = d.jobId().isEmpty() ? t("overview.death_no_job")
				: Component.translatable("entity.villageheart.villager." + d.jobId());
		Component cause = DeathCauseText.translationKey(d.cause()).map(Component::translatable).orElseGet(() -> Component.literal(d.cause()));
		Component line = t("overview.death_row", d.name(), job, cause, d.day());
		return d.duringRaid() ? t("overview.death_raid", line) : line;
	}

	static String days(int tenths) { return (tenths / 10) + "." + (tenths % 10); }

	private boolean lockedBody(GuiGraphics g) {
		if (tabAllowed(tab)) return false;
		text(g, t("locked.body"), MARGIN, bodyTop() + 8, width - 2 * MARGIN, GREY, AREA_BODY, -1);
		return true;
	}

	private void scrollbar(GuiGraphics g, int[] r, int contentH) { scrollbar(g, r, contentH, scroll[tab]); }

	private void scrollbar(GuiGraphics g, int[] r, int contentH, int scrolled) {
		if (contentH <= r[3]) return;
		int x = r[0] + r[2] - SCROLLBAR_W - 2;
		g.fill(x, r[1], x + SCROLLBAR_W, r[1] + r[3], 0xFF101010);
		int thumbH = Math.max(12, r[3] * r[3] / contentH);
		int range = r[3] - thumbH;
		int ms = Math.max(1, contentH - r[3]);
		int ty = r[1] + range * Math.min(scrolled, ms) / ms;
		g.fill(x, ty, x + SCROLLBAR_W, ty + thumbH, 0xFFA0A0A0);
		scrollbarRight = Math.max(scrollbarRight, x + SCROLLBAR_W);
	}

	/** The rows of the Guide tab: every step the book asks for, and any other the village has already done. */
	private java.util.List<GuideTask> guideTasks() {
		java.util.Set<String> done = new java.util.HashSet<>(snap().guideDone());
		return java.util.Arrays.stream(GuideTask.values()).filter(t -> t.listed() || done.contains(t.id())).toList();
	}

	private int guideContentHeight() {
		int h = 0;
		GuideTask.Chapter chapter = null;
		for (GuideTask task : guideTasks()) {
			if (task.chapter() != chapter) {
				h += 14;
				chapter = task.chapter();
			}
			h += 12;
		}
		return h;
	}

	private void drawGuide(GuiGraphics g) {
		HeartSnapshot s = snap();
		int y = bodyTop() + 6;
		int w = width - 2 * MARGIN - GUIDE_PANEL_W - 6;
		int grp = groupCounter++;
		String current = "";
		java.util.Set<String> done = new java.util.HashSet<>(s.guideDone());
		for (GuideTask task : guideTasks()) {
			if (!done.contains(task.id())) {
				current = task.id();
				break;
			}
		}
		if (current.isEmpty()) {
			text(g, t("guide.done"), MARGIN, y, w, GREEN, AREA_BODY, grp);
		} else {
			text(g, t("guide.next", t("guide.task." + current)), MARGIN, y, w, GOLD, AREA_BODY, grp);
			text(g, t("guide.hint." + current), MARGIN, y + 12, w, GREY, AREA_BODY, grp);
		}
		int ny = y + 28;
		for (String need : s.guideNeeds()) {
			text(g, t("guide.need." + need), MARGIN, ny, w, YELLOW, AREA_BODY, grp);
			ny += 12;
		}
		int[] r = listRect();
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		int rowY = r[1] - scroll[TAB_GUIDE];
		GuideTask.Chapter chapter = null;
		for (GuideTask task : guideTasks()) {
			if (task.chapter() != chapter) {
				if (rowY + 14 > r[1] && rowY < r[1] + r[3]) {
					text(g, t("guide.chapter." + task.chapter().name().toLowerCase(java.util.Locale.ROOT)), r[0], rowY, r[2] - 12, GOLD, AREA_BODY, grp);
				}
				rowY += 14;
				chapter = task.chapter();
			}
			if (rowY + 12 > r[1] && rowY < r[1] + r[3]) {
				boolean checked = done.contains(task.id());
				boolean selected = task.id().equals(selectedGuide);
				text(g, Component.literal(checked ? "x" : "o"), r[0], rowY, 12, checked ? GREEN : DARK_GREY, AREA_BODY, grp);
				text(g, t("guide.task." + task.id()), r[0] + 14, rowY, r[2] - 28,
						checked ? GREEN : (selected || task.id().equals(current) ? WHITE : GREY), AREA_BODY, grp);
			}
			rowY += 12;
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, guideContentHeight());
		if (selectedGuide != null) drawGuideDetail(g, GuideTask.byId(selectedGuide).orElse(null));
		else wrap(g, t("guide.pick").getString(), width - MARGIN - GUIDE_PANEL_W, bodyTop() + 8, GUIDE_PANEL_W, GREY, groupCounter++);
	}

	/** GUI centre of a guide row, scrolling it into view. Null when the id is unknown. */
	public int[] guideRowCentre(String id) {
		int top = guideRowTop(id);
		if (top < 0) return null;
		int[] r = listRect();
		if (top < scroll[TAB_GUIDE]) scroll[TAB_GUIDE] = top;
		return new int[] {r[0] + 40, r[1] + top - scroll[TAB_GUIDE] + 6};
	}

	public String selectedGuide() { return selectedGuide == null ? "" : selectedGuide; }

	private String guideHit(double mx, double my) {
		int[] r = listRect();
		if (mx < r[0] || mx >= r[0] + r[2] || my < r[1] || my >= r[1] + r[3]) return null;
		int local = (int) my - r[1] + scroll[TAB_GUIDE];
		GuideTask.Chapter chapter = null;
		int y = 0;
		for (GuideTask task : guideTasks()) {
			if (task.chapter() != chapter) {
				y += 14;
				chapter = task.chapter();
			}
			if (local >= y && local < y + 12) return task.id();
			y += 12;
		}
		return null;
	}

	private int guideRowTop(String id) {
		GuideTask.Chapter chapter = null;
		int y = 0;
		for (GuideTask task : guideTasks()) {
			if (task.chapter() != chapter) {
				y += 14;
				chapter = task.chapter();
			}
			if (task.id().equals(id)) return y;
			y += 12;
		}
		return -1;
	}

	private void drawGuideDetail(GuiGraphics g, GuideTask task) {
		if (task == null) return;
		int x = width - MARGIN - GUIDE_PANEL_W;
		int y = bodyTop() + 6;
		int grp = groupCounter++;
		g.fill(x - 4, bodyTop() + 4, width - MARGIN, bodyBottom() - 4, 0xC0101010);
		text(g, t("guide.task." + task.id()), x, y, GUIDE_PANEL_W, WHITE, AREA_BODY, grp);
		y += 14;
		for (String line : task.detail().split("\n")) {
			y = wrap(g, line, x, y, GUIDE_PANEL_W, GREY, grp);
		}
		List<String> grid = GuideRecipes.grid(task);
		if (grid.size() != 9) return;
		y += 4;
		for (int i = 0; i < 9; i++) {
			int sx = x + (i % 3) * 18;
			int sy = y + (i / 3) * 18;
			g.fill(sx, sy, sx + 16, sy + 16, 0xFF2B2B2B);
			ItemStack icon = ingredient(grid.get(i));
			if (!icon.isEmpty()) g.renderItem(icon, sx, sy);
			note(AREA_BODY, grp, sx, sy, 16, 16);
		}
	}

	private int wrap(GuiGraphics g, String line, int x, int y, int maxW, int color, int group) {
		String cur = "";
		for (String word : line.split(" ")) {
			String next = cur.isEmpty() ? word : cur + " " + word;
			if (!cur.isEmpty() && font.width(next) > maxW) {
				text(g, Component.literal(cur), x, y, maxW, color, AREA_BODY, group);
				y += 10;
				cur = word;
			} else cur = next;
		}
		if (!cur.isEmpty()) {
			text(g, Component.literal(cur), x, y, maxW, color, AREA_BODY, group);
			y += 10;
		}
		return y;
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

	private void drawRanks(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		int total = s.members().size() + s.moreMembers();
		text(g, t("ranks.header", total), MARGIN, bodyTop() + 6, width - 2 * MARGIN, GREY, AREA_BODY, groupCounter++);
		int[] r = listRect();
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		int rowW = r[2] - SCROLLBAR_W - 4;
		int y = r[1] - scroll[TAB_RANKS];
		for (MemberRow m : s.members()) {
			if (y + MEMBER_ROW_H > r[1] && y < r[1] + r[3]) drawMemberRow(g, m, r[0], y, rowW, mx, my);
			y += MEMBER_ROW_H;
		}
		if (s.moreMembers() > 0 && y + MEMBER_ROW_H > r[1] && y < r[1] + r[3]) {
			text(g, t("ranks.more", s.moreMembers()), r[0] + 4, y + 4, rowW - 8, GREY, AREA_BODY, groupCounter++);
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, s.members().size() * MEMBER_ROW_H);
	}

	private void drawMemberRow(GuiGraphics g, MemberRow m, int x, int y, int w, int mx, int my) {
		int grp = groupCounter++;
		boolean selected = m.id().equals(selectedMember);
		boolean hover = mx >= x && mx < x + w && my >= y && my < y + MEMBER_ROW_H;
		if (selected) g.fill(x, y, x + w, y + MEMBER_ROW_H - 1, 0x66FFFFFF);
		else if (hover) g.fill(x, y, x + w, y + MEMBER_ROW_H - 1, 0x33FFFFFF);
		ModTextures.blit(g, ModTextures.rank(m.rank()), x + 3, y + 4, 8);
		g.fill(x + 8, y + 9, x + 11, y + 12, m.online() ? GREEN : DARK_GREY);
		note(AREA_BODY, grp, x + 3, y + 4, 8, 8);
		int color = m.rank() == Rank.OWNER ? GOLD : m.online() ? WHITE : GREY;
		text(g, Component.literal(m.name()), x + 14, y + 4, 180, color, AREA_BODY, grp);
		Component rank = Component.translatable(HeartTexts.key("rank." + m.rank().name().toLowerCase(Locale.ROOT)));
		int rankColor = m.rank() == Rank.OWNER ? GOLD : m.rank() == Rank.VISITOR ? DARK_GREY : WHITE;
		text(g, rank, x + 210, y + 4, 90, rankColor, AREA_BODY, grp);
		Component state = t(m.online() ? "ranks.online" : "ranks.offline");
		textRight(g, state, x + w - 4, y + 4, 70, GREY, AREA_BODY, grp);
	}

	private void drawVillagers(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		int[] r = listRect();
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		if (s.villagers().isEmpty()) {
			text(g, t("villagers.none"), r[0] + 4, r[1] + 6, r[2] - 8, GREY, AREA_BODY, -1);
		}
		int rowW = r[2] - SCROLLBAR_W - 4;
		int y = r[1] - scroll[1];
		for (VillagerRow v : s.villagers()) {
			if (y + ROW_H > r[1] && y < r[1] + r[3]) drawVillagerRow(g, v, r[0], y, rowW, mx, my);
			y += ROW_H;
		}
		if (s.moreVillagers() > 0 && y + ROW_H > r[1] && y < r[1] + r[3]) {
			text(g, t("villagers.more", s.moreVillagers()), r[0] + 4, y + 7, rowW - 8, GREY, AREA_BODY, groupCounter++);
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, s.villagers().size() * ROW_H);
		if (selectedRow() != null && selectedRow().nitwit() && allows(Permission.HIRE)) {
			text(g, t("villagers.nitwit_note"), MARGIN, bodyBottom() - 20, width - 2 * MARGIN, GREY, AREA_BODY, groupCounter++);
		}
	}

	private void drawVillagerRow(GuiGraphics g, VillagerRow v, int x, int y, int w, int mx, int my) {
		int grp = groupCounter++;
		boolean selected = v.id().equals(selectedVillager);
		boolean hover = mx >= x && mx < x + w && my >= y && my < y + ROW_H;
		if (selected) g.fill(x, y, x + w, y + ROW_H - 1, 0x66FFFFFF);
		else if (hover) g.fill(x, y, x + w, y + ROW_H - 1, 0x33FFFFFF);
		int ty = y + 7;
		int nameX = x + 4;
		int nameW = 56;
		if (v.isWorker() && !v.jobId().isEmpty()) {
			ModTextures.blit(g, ModTextures.job(v.jobId()), x + 2, y + 7, 8);
			note(AREA_BODY, grp, x + 2, y + 7, 8, 8);
			nameX = x + 12;
			nameW = 48;
		}
		text(g, Component.literal(v.name()), nameX, ty, nameW, v.nitwit() ? DARK_GREY : WHITE, AREA_BODY, grp);
		Component job;
		if (v.isWorker()) job = t("villagers.level", jobName(v.jobId()), v.level());
		else if (v.nitwit()) job = t("villagers.nitwit");
		else if (v.vanillaProfession().isEmpty() || v.vanillaProfession().equals("minecraft:none")) job = t("villagers.unemployed");
		else job = Component.translatable("entity.minecraft.villager." + Identifier.parse(v.vanillaProfession()).getPath());
		text(g, job, x + 62, ty, 88, v.isWorker() ? WHITE : GREY, AREA_BODY, grp);
		if (v.isWorker()) {
			int bx = x + 152, by = y + 8;
			g.fill(bx, by, bx + 40, by + 5, 0xFF404040);
			if (v.levelCapped()) {
				// the XP for the next level is banked, the village tier holds the level back (M15): a full gold bar
				g.fill(bx, by, bx + 40, by + 5, LEVEL_CAPPED_GOLD);
				if (mx >= bx && mx < bx + 40 && my >= by - 2 && my < by + 7) {
					String need = dev.villageheart.core.job.Leveling.tierForNext(new dev.villageheart.core.job.Progress(Math.min(3, v.level()), v.xp()))
							.map(dev.villageheart.core.Tier::displayName).orElse("");
					g.setTooltipForNextFrame(font, t("villagers.level_capped", need, v.level() + 1), mx, my);
				}
			} else if (v.xpForNext() > 0) {
				int fill = Math.max(0, Math.min(40, 40 * v.xp() / v.xpForNext()));
				if (fill > 0) g.fill(bx, by, bx + fill, by + 5, 0xFF55CC55);
			} else {
				g.fill(bx, by, bx + 40, by + 5, 0xFF55CC55);
			}
			note(AREA_BODY, grp, bx, by, 40, 5);
			if (v.needs().known()) {
				drawNeed(g, ModTextures.NEED_FOOD, v.needs().fed(), x + 198, y + 3, grp);
				drawNeed(g, ModTextures.NEED_BED, v.needs().housed(), x + 216, y + 3, grp);
				drawNeed(g, ModTextures.NEED_PAY, v.needs().paid(), x + 234, y + 3, grp);
			}
		}
		boolean onStrike = v.isWorker() && v.activity() == dev.villageheart.core.heart.ActivityKind.ON_STRIKE;
		boolean noWorkstation = v.isWorker() && v.workplaceInvalid();
		Component act = onStrike || noWorkstation
				? Component.translatable(dev.villageheart.core.heart.WorkstationCopy.rowKey(onStrike, noWorkstation))
				: v.shift().isGuard() ? Component.translatable(HeartTexts.key("shift." + v.shift().langId())).append(" - ").append(Component.translatable(HeartTexts.activityKey(v.activity(), v.jobId())))
				: Component.translatable(HeartTexts.activityKey(v.activity(), v.jobId()));
		boolean warn = v.workplaceInvalid() && v.isWorker() || dev.villageheart.core.heart.ActivityWarnings.isWarning(v.activity());
		int actColor = warn ? RED : GREY;
		int actW = w - 258 - 4;
		// #132: the team effect at the right end, with who is behind it in the tooltip
		var person = v.isWorker() ? menu.people().row(v.id()).orElse(null) : null;
		if (person != null && person.team() != 0) {
			Component team = teamText(person.team());
			int tw = font.width(team.getString());
			int tx = x + w - 4 - tw;
			textRight(g, team, x + w - 4, ty, 60, person.team() > 0 ? GREEN : RED, AREA_BODY, grp);
			actW = Math.max(0, tx - 6 - (x + 258));
			if (mx >= tx && mx < x + w - 4 && my >= y && my < y + ROW_H) {
				var tip = t("team.tip").copy();
				for (var m : person.mates()) tip.append("\n").append(t(m.score() > 0 ? "team.likes" : "team.dislikes", m.name(), signed(m.score())));
				g.setTooltipForNextFrame(font, font.split(tip, 220), mx, my);
			}
		}
		text(g, act, x + 258, ty, actW, actColor, AREA_BODY, grp);
	}

	private void drawNeed(GuiGraphics g, Identifier icon, boolean met, int x, int y, int grp) {
		ModTextures.blit(g, icon, x, y, 16);
		if (!met) {
			g.fill(x, y, x + 16, y + 16, 0xAA000000);
			for (int i = 0; i < 16; i++) g.fill(x + i, y + 15 - i, x + i + 2, y + 16 - i, 0xFFFF3333);
		}
		note(AREA_BODY, grp, x, y, 16, 16);
	}

	private void drawBuildings(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		int[] r = listRect();
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		if (s.buildings().isEmpty()) text(g, t("buildings.none"), r[0] + 4, r[1] + 6, r[2] - 8, GREY, AREA_BODY, -1);
		int rowW = r[2] - SCROLLBAR_W - 4;
		int y = r[1] - scroll[2];
		Component hoverTip = null;
		for (BuildingRow b : s.buildings()) {
			if (y + ROW_H > r[1] && y < r[1] + r[3]) {
				drawBuildingRow(g, b, r[0], y, rowW, mx, my);
				if (mx >= r[0] && mx < r[0] + rowW && my >= y && my < y + ROW_H && my >= r[1] && my < r[1] + r[3] && b.reasons().size() > 1) {
					var m = Component.empty();
					boolean first = true;
					for (TextLine l : b.reasons()) {
						if (!first) m.append("\n");
						m.append(text(l));
						first = false;
					}
					hoverTip = m;
				}
			}
			y += ROW_H;
		}
		if (s.moreBuildings() > 0) {
			if (y + ROW_H > r[1] && y < r[1] + r[3]) text(g, t("buildings.more", s.moreBuildings()), r[0] + 4, y + 7, rowW - 8, GREY, AREA_BODY, groupCounter++);
			y += ROW_H;
		}
		if (!s.builds().isEmpty()) {
			if (y + BUILDS_HEADER_H > r[1] && y < r[1] + r[3]) text(g, t("buildings.builds"), r[0] + 4, y + 3, rowW - 8, GREY, AREA_BODY, groupCounter++);
			y += BUILDS_HEADER_H;
			for (BuildRow b : s.builds()) {
				if (y + ROW_H > r[1] && y < r[1] + r[3]) drawBuildRow(g, b, r[0], y, rowW);
				y += ROW_H;
			}
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, contentHeight());
		if (hoverTip != null) g.setTooltipForNextFrame(font, hoverTip, mx, my);
	}

	/** A build of the Buildings tab: blueprint, where, its status line (what it needs, what is in the way) and the builder; two lines like a building. */
	private void drawBuildRow(GuiGraphics g, BuildRow b, int x, int y, int w) {
		int grp = groupCounter++;
		Component name = Component.translatableWithFallback("build.villageheart.blueprint." + b.blueprintId(), b.blueprintId());
		int nameW = text(g, name, x + 4, y + 2, 110, WHITE, AREA_BODY, grp);
		text(g, t("buildings.coords", b.x(), b.y(), b.z()), x + 4 + nameW + 6, y + 2, 120, GREY, AREA_BODY, grp);
		int color = switch (b.state()) {
			case WAITING_FOR_BUILDER -> GREY;
			case CLEARING, BUILDING, CHECKING -> GREEN;
			default -> YELLOW;
		};
		Identifier stateIcon = switch (b.state()) {
			case WAITING_FOR_BUILDER, NOT_LOADED -> ModTextures.STATUS_WAITING;
			case CLEARING, BUILDING, CHECKING -> ModTextures.STATUS_PROGRESS;
			default -> ModTextures.STATUS_BLOCKED;
		};
		ModTextures.blit(g, stateIcon, x + 240, y + 1, 8);
		note(AREA_BODY, grp, x + 240, y + 1, 8, 8);
		text(g, text(b.status()), x + 250, y + 2, w - 254, color, AREA_BODY, grp);
		if (!b.missing().isEmpty()) {
			Component first = text(b.missing().get(0));
			Component line = b.missing().size() > 1 ? Component.empty().append(first).append(" ").append(t("reasons.more", b.missing().size() - 1)) : first;
			text(g, line, x + 4, y + 12, w - 8, YELLOW, AREA_BODY, grp);
		} else if (!b.builderName().isEmpty()) {
			text(g, t("builds.builder", b.builderName()), x + 4, y + 12, w - 8, DARK_GREY, AREA_BODY, grp);
		}
	}

	private void drawBuildingRow(GuiGraphics g, BuildingRow b, int x, int y, int w, int mx, int my) {
		int grp = groupCounter++;
		boolean selected = pos(b).equals(selectedBuilding);
		boolean hover = mx >= x && mx < x + w && my >= y && my < y + ROW_H;
		if (selected) g.fill(x, y, x + w, y + ROW_H - 1, 0x66FFFFFF);
		else if (hover) g.fill(x, y, x + w, y + ROW_H - 1, 0x33FFFFFF);
		Component name = BuildingType.byId(b.typeId()).isPresent()
				? Component.translatable(HeartTexts.key("building." + b.typeId())) : Component.literal(b.typeId());
		if (BuildingType.byId(b.typeId()).isPresent()) {
			ModTextures.blit(g, ModTextures.building(b.typeId()), x + 2, y + 2, 8);
			note(AREA_BODY, grp, x + 2, y + 2, 8, 8);
		}
		int nameW = text(g, name, x + 12, y + 2, 100, WHITE, AREA_BODY, grp);
		text(g, t("buildings.coords", b.x(), b.y(), b.z()), x + 12 + nameW + 6, y + 2, 120, GREY, AREA_BODY, grp);
		Component status = Component.translatable(HeartTexts.key("status." + b.status().name().toLowerCase(Locale.ROOT)));
		int color = switch (b.status()) {
			case VALID -> GREEN;
			case INVALID -> RED;
			default -> GREY;
		};
		Identifier statusIcon = switch (b.status()) {
			case VALID -> ModTextures.STATUS_VALID;
			case INVALID -> ModTextures.STATUS_INVALID;
			case UNCHECKED, DEFERRED -> ModTextures.STATUS_UNCHECKED;
		};
		ModTextures.blit(g, statusIcon, x + 240, y + 1, 8);
		note(AREA_BODY, grp, x + 240, y + 1, 8, 8);
		text(g, status, x + 250, y + 2, 80, color, AREA_BODY, grp);
		Component detail = switch (b.detail()) {
			case WORKER_SLOTS -> workerSlotsLine(b);
			case HOMES -> t("detail.homes", b.detailCount());
			case CONTAINERS -> t("detail.containers", b.detailCount());
			case NONE -> Component.empty();
		};
		textRight(g, detail, x + w - 4, y + 2, 70, WHITE, AREA_BODY, grp);
		if (!b.reasons().isEmpty()) {
			Component first = text(b.reasons().get(0));
			int more = b.reasons().size() - 1 + b.moreReasons();
			Component line = more > 0 ? Component.empty().append(first).append(" ").append(t("reasons.more", more)) : first;
			text(g, line, x + 4, y + 12, w - 8, DARK_GREY, AREA_BODY, grp);
		}
	}

	private void drawStockpile(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		HeartSnapshot s = snap();
		Stock st = s.stock();
		int y = bodyTop() + 6;
		int grp = groupCounter++;
		int w = width - 2 * MARGIN;
		text(g, t("stock.line1", st.totalItems(), st.storages(), st.freeSlots(), st.slots()), MARGIN, y, w, WHITE, AREA_BODY, grp);
		int ft = s.overview().foodDaysTenths();
		text(g, ft < 0 ? t("stock.line2_none", st.nutrition()) : t("stock.line2", st.nutrition(), days(ft)), MARGIN, y + 12, w,
				WHITE, AREA_BODY, grp);
		boolean alerted = false;
		if (st.alert() != StorageAlert.OK) {
			for (AlertLine a : s.overview().alerts()) {
				if (a.code() == dev.villageheart.core.heart.AlertCode.NO_STORAGE || a.code() == dev.villageheart.core.heart.AlertCode.STORAGE_FULL) {
					text(g, text(a.text()), MARGIN, y + 24, w, severityColor(a.severity()), AREA_BODY, grp);
					alerted = true;
				}
			}
		}
		if (!alerted) {
			// the market line takes the place of the (usually empty) storage alert
			text(g, st.merchants() > 0 ? text(dev.villageheart.core.market.MarketTexts.lastTrip(st.soldToday())) : t("stock.market_none"),
					MARGIN, y + 24, w, st.merchants() > 0 ? GREEN : GREY, AREA_BODY, grp);
		}
		int[] r = listRect();
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		if (st.items().isEmpty()) text(g, t("stock.none"), r[0] + 4, r[1] + 4, r[2] - 8, GREY, AREA_BODY, -1);
		int cellW = (r[2] - SCROLLBAR_W - 4) / 2;
		int ry = r[1] - scroll[3];
		List<StockLine> items = st.items();
		for (int i = 0; i < items.size(); i += 2) {
			if (ry + STOCK_ROW_H > r[1] && ry < r[1] + r[3]) {
				int rg = groupCounter++;
				drawStockCell(g, items.get(i), r[0], ry, cellW, rg, mx, my);
				if (i + 1 < items.size()) drawStockCell(g, items.get(i + 1), r[0] + cellW, ry, cellW, rg, mx, my);
			}
			ry += STOCK_ROW_H;
		}
		if (st.moreKinds() > 0 && ry + STOCK_ROW_H > r[1] && ry < r[1] + r[3]) {
			text(g, t("stock.more", st.moreKinds()), r[0] + 4, ry + 5, r[2] - 8, GREY, AREA_BODY, groupCounter++);
		}
		g.disableScissor();
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
		scrollbar(g, r, contentHeight());
		drawReserveBar(g, mx, my, st);
	}

	/** Labels and values of the reserve bar; the buttons themselves are widgets ({@link #reserveBar}). */
	private void drawReserveBar(GuiGraphics g, int mx, int my, Stock st) {
		int y = bodyBottom() - 24;
		int grp = groupCounter++;
		int ty = y + 6;
		var r = st.reserves();
		boolean edit = allows(Permission.SET_RESERVES);
		if (!edit) {
			// no buttons were laid out: compute the same positions for the read-only values
			int x = MARGIN;
			barFoodLabelX = x;
			barFoodValueX = x + font.width(t("reserve.label_food").getString()) + 6;
			barItemsLabelX = barFoodValueX + BAR_VALUE_W + 10;
			barItemsValueX = barItemsLabelX + font.width(t("reserve.label_items").getString()) + 6;
		}
		text(g, t("reserve.label_food"), barFoodLabelX, ty, 100, GREY, AREA_BODY, grp);
		text(g, t("reserve.days", r.foodDays()), barFoodValueX, ty, BAR_VALUE_W, WHITE, AREA_BODY, grp);
		text(g, t("reserve.label_items"), barItemsLabelX, ty, 100, GREY, AREA_BODY, grp);
		text(g, t("reserve.each", r.itemReserve()), barItemsValueX, ty, BAR_VALUE_W, WHITE, AREA_BODY, grp);
	}

	private void drawStockCell(GuiGraphics g, StockLine line, int x, int y, int w, int grp, int mx, int my) {
		ItemStack stack = stack(line.itemId());
		if (!stack.isEmpty()) g.renderItem(stack, x + 2, y + 1);
		note(AREA_BODY, grp, x + 2, y + 1, 16, 16);
		Component count = t("stock.count", line.count());
		int countW = font.width(count.getString());
		Component name = stack.isEmpty() ? Component.literal(line.itemId()) : stack.getHoverName();
		text(g, name, x + 22, y + 5, w - 22 - countW - 10, WHITE, AREA_BODY, grp);
		textRight(g, count, x + w - 6, y + 5, countW + 2, line.forSale() > 0 ? 0xFF55FF55 : GREY, AREA_BODY, grp);
		int[] lr = listRect();
		if (line.forSale() > 0 && mx >= x && mx < x + w && my >= y && my < y + STOCK_ROW_H && my >= lr[1] && my < lr[1] + lr[3]) {
			g.setTooltipForNextFrame(font, t("stock.for_sale", line.forSale()), mx, my);
		}
	}

	// ---- the Trade tab (caravans #91) -------------------------------------------------------------------

	/** Five header lines 10 apart (status, guard, orders, last trip, rumour), then the column labels. */
	static final int TRADE_HEADER_H = 60;
	static final int TRADE_LINE_H = 10;
	/** A heading row of the contracts column (shorter than a goods row). */
	static final int CONTRACT_HEADING_H = 12;
	private String selectedPrice;
	private int selectedOffer = -1;
	private int offerScroll;
	private net.minecraft.client.gui.components.EditBox tradeSearch;
	private String tradeFilter = "";

	/** The rule column of the price list, left out while the right column shows the contracts (their bar has no rule buttons). */
	private static final int TRADE_RULE_W = 44;

	private int tradePricesW() { return (width - 2 * MARGIN) * 3 / 5 - (tradeContracts ? TRADE_RULE_W : 0); }

	private int tradeOffersX() { return MARGIN + tradePricesW() + 6; }

	private int tradeOffersW() { return width - MARGIN - tradeOffersX(); }

	/** The price rows shown: the village's goods and ruled items; the other towns' goods (stock 0, default rule) only while searching. */
	private List<dev.villageheart.core.heart.TradeView.PriceRow> tradePrices() {
		var all = snap().trade().prices();
		List<dev.villageheart.core.heart.TradeView.PriceRow> out = new ArrayList<>();
		if (tradeFilter.isBlank()) {
			for (var r : all) if (r.stock() > 0 || r.rule() == 1 || r.rule() == 2) out.add(r);
			return out;
		}
		String f = tradeFilter.toLowerCase(java.util.Locale.ROOT);
		for (var r : all) {
			if (r.item().contains(f) || stack(r.item()).getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains(f)) out.add(r);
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

	/** Search, the guard switch, the rule buttons of the selected item, and Order / Cancel for the selected listing (or the contract controls). */
	private void tradeBar(int y) {
		int x = MARGIN;
		tradeSearch = new net.minecraft.client.gui.components.EditBox(font, x, y, 78, 20, t("trade.search"));
		tradeSearch.setHint(t("trade.search"));
		tradeSearch.setValue(tradeFilter);
		tradeSearch.setResponder(v -> {
			tradeFilter = v;
			scroll[TAB_TRADE] = 0;
		});
		addAction(tradeSearch);
		x += 82;
		boolean edit = allows(Permission.SET_TRADE);
		var tv = snap().trade();
		Button guard = Button.builder(t(tv.sendGuard() ? "trade.btn.guard_on" : "trade.btn.guard_off"),
				b -> ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.guard(menu.containerId, !snap().trade().sendGuard()))).bounds(x, y, 62, 20).build();
		guard.active = edit;
		addAction(guard);
		x += 66;
		if (tradeContracts) {
			contractBar(x, y, edit);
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
			int w = r[0].endsWith("less") || r[0].endsWith("more") ? 24 : 38;
			Button b = Button.builder(t(r[0]), btn -> {
				if (item == null) return;
				int keep = r[0].endsWith("less") || r[0].endsWith("more") ? keepNow + arg : arg;
				sendRule(item, kind, keep);
			}).bounds(x, y, w, 20).build();
			b.active = edit && item != null;
			addAction(b);
			x += w + 2;
		}
		x += 4;
		boolean onList = false;
		for (var o : tv.offers()) if (o.id() == selectedOffer) onList = o.onList();
		int offer = selectedOffer;
		Button order = Button.builder(t(onList ? "trade.btn.cancel" : "trade.btn.order"),
				b -> ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.order(menu.containerId, offer))).bounds(x, y, 46, 20).build();
		order.active = edit && offer >= 0 && tv.phase() != 2;
		addAction(order);
	}

	private boolean tradeClick(double mx, double my) {
		int[] r = listRect();
		// the switch over the right column: the towns' goods or the contracts
		int ox0 = tradeOffersX();
		if (my >= r[1] - 11 && my < r[1] - 1 && mx >= ox0 && mx < ox0 + tradeOffersW()) {
			boolean contracts = mx >= ox0 + tradeOffersW() / 2;
			if (contracts != tradeContracts) showTradeContracts(contracts);
			return true;
		}
		if (my < r[1] || my >= r[1] + r[3]) return false;
		if (mx >= r[0] && mx < r[0] + r[2] - SCROLLBAR_W - 4) {
			int idx = (int) ((my - r[1] + scroll[TAB_TRADE]) / STOCK_ROW_H);
			var rows = tradePrices();
			if (idx >= 0 && idx < rows.size()) {
				selectedPrice = rows.get(idx).item();
				actionsDirty = true;
				return true;
			}
		}
		int ox = tradeOffersX();
		if (tradeContracts && mx >= ox && mx < ox + tradeOffersW()) {
			int at = (int) (my - r[1] + offerScroll);
			int top = 0;
			for (var e : contractEntries()) {
				int eh = entryH(e);
				if (at >= top && at < top + eh) {
					if (e.kind() == 0) return false;
					selectedEntry = e.key();
					actionsDirty = true;
					return true;
				}
				top += eh;
			}
			return false;
		}
		if (mx >= ox && mx < ox + tradeOffersW()) {
			int idx = (int) ((my - r[1] + offerScroll) / STOCK_ROW_H);
			var offers = snap().trade().offers();
			if (idx >= 0 && idx < offers.size()) {
				selectedOffer = offers.get(idx).id();
				actionsDirty = true;
				return true;
			}
		}
		return false;
	}

	/** The exact price of one item, for tooltips ("0.04"). */
	private static String emeraldsOf(double price) { return dev.villageheart.core.market.PriceFormat.exact(price); }

	/** A tooltip wrapped to a readable width. */
	private void tip(GuiGraphics g, Component c, int mx, int my) { g.setTooltipForNextFrame(font, font.split(c, 240), mx, my); }

	private static boolean inside(int mx, int my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	/** The colour of a price by its tag: Sale green, Flooded blue, In demand gold, none {@code plain}. */
	private static int tagColor(int tag, int plain) {
		return switch (tag) {
			case 1 -> GREEN;
			case 2 -> 0xFF5599FF;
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

	private void drawTrade(GuiGraphics g, int mx, int my) {
		if (lockedBody(g)) return;
		var tv = snap().trade();
		int y = bodyTop() + 5;
		int w = width - 2 * MARGIN;
		int grp = groupCounter++;
		Component status = switch (tv.phase()) {
			case 1 -> t("trade.prep", tv.nextTrip());
			case 2 -> t("trade.away", tv.daysLeft());
			default -> tv.merchants() == 0 ? t("trade.none") : t("trade.idle");
		};
		text(g, status, MARGIN, y, w, tv.phase() == 1 ? GOLD : WHITE, AREA_BODY, grp);
		Component guard = tv.guards() == 0 ? t("trade.no_guard") : t(tv.sendGuard() ? "trade.guard_on" : "trade.guard_off");
		text(g, guard, MARGIN, y + TRADE_LINE_H, w, tv.guards() == 0 || !tv.sendGuard() ? RED : GREEN, AREA_BODY, grp);
		String fee = (tv.feePerMille() / 10) + "." + (tv.feePerMille() % 10) + "%";
		text(g, t("trade.orders", tv.slotsUsed(), tv.slotsMax(), dev.villageheart.core.Plural.emeralds(tv.shoppingCost()), fee), MARGIN, y + 2 * TRADE_LINE_H, w,
				GREY, AREA_BODY, grp);
		// the last trip: a short line, the whole story in its tooltip
		var last = tv.last();
		Component lastLine;
		Component lastTip = null;
		if (last.trip() == 0) lastLine = t("trade.last_none");
		else if (last.robbed()) {
			lastLine = t("trade.last_robbed", last.trip());
			lastTip = lastLine;
		} else {
			String sold = dev.villageheart.core.Plural.count(last.itemsSold(), "item", "items");
			String emeralds = dev.villageheart.core.Plural.emeralds(last.emeralds());
			String orders = dev.villageheart.core.Plural.count(last.imports(), "order", "orders");
			lastLine = t("trade.last", last.trip(), sold, emeralds, orders);
			lastTip = t("trade.last_tip", last.trip(), sold, emeralds, orders);
			if (last.dropped() > 0) {
				lastLine = Component.empty().append(lastLine).append(t("trade.last_dropped", last.dropped()));
				lastTip = Component.empty().append(lastTip).append(" ").append(t("trade.last_dropped_tip", dev.villageheart.core.Plural.count(last.dropped(), "order", "orders")));
			}
		}
		if (last.trip() != 0 && (last.contractRewards() > 0 || last.contractCharges() > 0 || last.postedItems() > 0)) {
			lastLine = Component.empty().append(lastLine).append(t("trade.last_contracts", last.contractRewards(), last.contractCharges()));
			lastTip = Component.empty().append(lastTip).append(" ").append(t("trade.last_contracts_tip", dev.villageheart.core.Plural.emeralds(last.contractRewards()),
					dev.villageheart.core.Plural.emeralds(last.contractCharges()), last.postedItems()));
		}
		int lastY = y + 3 * TRADE_LINE_H;
		int lastW = text(g, lastLine, MARGIN, lastY, w, last.robbed() ? RED : GREY, AREA_BODY, grp);
		if (lastTip != null && inside(mx, my, MARGIN, lastY - 1, lastW, TRADE_LINE_H)) tip(g, lastTip, mx, my);
		// the rumour: its own line; every rumour of this cycle in its tooltip
		int rumourY = y + 4 * TRADE_LINE_H;
		if (tv.rumours().isEmpty()) {
			text(g, t("trade.rumour_none"), MARGIN, rumourY, w, DARK_GREY, AREA_BODY, grp);
		} else {
			Component rumour = rumour(tv.rumours().get(0));
			if (tv.rumours().size() > 1) rumour = Component.empty().append(rumour).append(t("trade.rumour_more", tv.rumours().size() - 1));
			int rw = text(g, rumour, MARGIN, rumourY, w, YELLOW, AREA_BODY, grp);
			if (inside(mx, my, MARGIN, rumourY - 1, rw, TRADE_LINE_H)) {
				net.minecraft.network.chat.MutableComponent all = Component.empty();
				for (int i = 0; i < tv.rumours().size(); i++) {
					if (i > 0) all.append("\n");
					all.append(rumour(tv.rumours().get(i)));
				}
				tip(g, all, mx, my);
			}
		}

		int[] r = listRect();
		text(g, t(tradeContracts ? "trade.prices_contracts" : "trade.prices"), r[0], r[1] - 10, r[2], DARK_GREY, AREA_BODY, groupCounter++);
		int half2 = tradeOffersW() / 2;
		int labelGrp = groupCounter++;
		text(g, t("trade.view.goods"), tradeOffersX(), r[1] - 10, half2 - 4, tradeContracts ? DARK_GREY : WHITE, AREA_BODY, labelGrp);
		text(g, t("trade.view.contracts", tv.contracts().stream().filter(c -> c.accepted()).count() + tv.posted().size()), tradeOffersX() + half2, r[1] - 10,
				tradeOffersW() - half2, tradeContracts ? WHITE : DARK_GREY, AREA_BODY, labelGrp);
		g.fill(tradeOffersX() + (tradeContracts ? half2 : 0), r[1] - 1, tradeOffersX() + (tradeContracts ? tradeOffersW() : half2 - 4), r[1], GOLD);
		// your goods
		clip = new int[] {r[0], r[1], r[0] + r[2], r[1] + r[3]};
		g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
		var rows = tradePrices();
		if (rows.isEmpty()) text(g, t("trade.no_prices"), r[0] + 4, r[1] + 4, r[2] - 8, GREY, AREA_BODY, -1);
		int ry = r[1] - scroll[TAB_TRADE];
		int rowW = r[2] - SCROLLBAR_W - 4;
		for (var row : rows) {
			if (ry + STOCK_ROW_H > r[1] && ry < r[1] + r[3]) drawPriceRow(g, row, r[0], ry, rowW, mx, my, r);
			ry += STOCK_ROW_H;
		}
		if (tv.morePrices() > 0 && ry + STOCK_ROW_H > r[1] && ry < r[1] + r[3]) {
			text(g, t("trade.more_prices", tv.morePrices()), r[0] + 4, ry + 5, r[2] - 8, GREY, AREA_BODY, groupCounter++);
		}
		g.disableScissor();
		scrollbar(g, r, contentHeight());
		// other towns' goods, or the contracts
		int ox = tradeOffersX(), ow = tradeOffersW();
		clip = new int[] {ox, r[1], ox + ow, r[1] + r[3]};
		g.enableScissor(ox, r[1], ox + ow, r[1] + r[3]);
		offerScroll = Math.max(0, Math.min(offerScroll, offerMaxScroll()));
		int oy = r[1] - offerScroll;
		int offersH = offerContentH();
		int ew = offersH > r[3] ? ow - SCROLLBAR_W - 4 : ow;
		if (tradeContracts) {
			for (var e : contractEntries()) {
				int eh = entryH(e);
				if (oy + eh > r[1] && oy < r[1] + r[3]) drawContractEntry(g, e, ox, oy, ew, mx, my, r);
				oy += eh;
			}
		} else {
			if (tv.offers().isEmpty()) text(g, t("trade.no_offers"), ox + 4, r[1] + 4, ow - 8, GREY, AREA_BODY, -1);
			for (var o : tv.offers()) {
				if (oy + STOCK_ROW_H > r[1] && oy < r[1] + r[3]) drawOfferRow(g, o, ox, oy, ew, mx, my, r);
				oy += STOCK_ROW_H;
			}
		}
		g.disableScissor();
		scrollbar(g, new int[] {ox, r[1], ow, r[3]}, offersH, offerScroll);
		clip = new int[] {0, bodyTop(), width, bodyBottom()};
	}

	private void drawPriceRow(GuiGraphics g, dev.villageheart.core.heart.TradeView.PriceRow row, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		if (row.item().equals(selectedPrice)) g.fill(x, y, x + w, y + STOCK_ROW_H, 0x40FFFFFF);
		ItemStack stack = stack(row.item());
		if (!stack.isEmpty()) g.renderItem(stack, x + 2, y + 1);
		note(AREA_BODY, grp, x + 2, y + 1, 16, 16);
		Component rule = switch (row.rule()) {
			case 2, 4 -> t("trade.rule.never");
			case 3 -> t("trade.rule.food", row.keep());
			default -> t("trade.rule.keep", row.keep());
		};
		// the rule column is left out while the right column shows the contracts
		int ruleW = tradeContracts ? 0 : TRADE_RULE_W, priceW = 34, stockW = 30;
		int nameW = w - 22 - ruleW - priceW - stockW - 16;
		Component name = stack.isEmpty() ? Component.literal(row.item()) : stack.getHoverName();
		text(g, name, x + 22, y + 5, nameW, WHITE, AREA_BODY, grp);
		textRight(g, Component.literal(Long.toString(row.stock())), x + 22 + nameW + stockW, y + 5, stockW, GREY, AREA_BODY, grp);
		// a full stack's price (one item for what does not stack): "0.04" each is unreadable, "2.6e" a stack is not
		int maxStack = stack.isEmpty() ? 1 : stack.getMaxStackSize();
		double perStack = dev.villageheart.core.market.PriceFormat.stackTotal(row.price(), maxStack);
		String arrow = row.arrow() == 1 ? "▲" : row.arrow() == 2 ? "▼" : "";
		textRight(g, Component.literal(dev.villageheart.core.market.PriceFormat.brief(perStack) + "e" + arrow), x + 22 + nameW + stockW + 6 + priceW, y + 5,
				priceW + 6, tagColor(row.tag(), WHITE), AREA_BODY, grp);
		if (!tradeContracts) textRight(g, rule, x + w - 2, y + 5, ruleW, row.rule() == 1 || row.rule() == 2 ? YELLOW : GREY, AREA_BODY, grp);
		if (inside(mx, my, x, y, w, STOCK_ROW_H) && my >= r[1] && my < r[1] + r[3]) {
			String each = emeraldsOf(row.price()) + (row.price() == 1.0 ? " emerald" : " emeralds");
			tip(g, maxStack > 1 ? t("trade.price_tip", name, each, dev.villageheart.core.market.PriceFormat.brief(perStack), maxStack, tagName(row.tag()), row.stock())
					: t("trade.price_tip_single", name, each, tagName(row.tag()), row.stock()), mx, my);
		}
	}

	private void drawOfferRow(GuiGraphics g, dev.villageheart.core.heart.TradeView.OfferRow o, int x, int y, int w, int mx, int my, int[] r) {
		int grp = groupCounter++;
		if (o.id() == selectedOffer) g.fill(x, y, x + w, y + STOCK_ROW_H, 0x40FFFFFF);
		if (o.onList()) g.fill(x, y, x + 2, y + STOCK_ROW_H, 0xFF55FF55);
		ItemStack stack = stack(o.item());
		if (!stack.isEmpty()) g.renderItem(stack, x + 3, y + 1);
		note(AREA_BODY, grp, x + 3, y + 1, 16, 16);
		// the price in its tag's colour, with the tag's arrow: a listing on Sale was listed cheap
		String arrow = o.tag() == 1 || o.tag() == 2 ? "▼" : o.tag() == 3 ? "▲" : "";
		Component price = Component.literal(o.price() + "e" + arrow);
		int pw = font.width(price.getString());
		Component name = stack.isEmpty() ? Component.literal(o.item()) : stack.getHoverName();
		text(g, Component.literal(o.count() + " ").append(name), x + 22, y + 5, w - 22 - pw - 8, o.onList() ? GREEN : WHITE, AREA_BODY, grp);
		textRight(g, price, x + w - 4, y + 5, pw + 2, tagColor(o.tag(), GOLD), AREA_BODY, grp);
		if (inside(mx, my, x, y, w, STOCK_ROW_H) && my >= r[1] && my < r[1] + r[3]) {
			Component offer = t("trade.offer_tip", o.town(), o.count(), name, dev.villageheart.core.Plural.emeralds(o.price()));
			if (o.tag() != 0) offer = Component.empty().append(offer).append(" (").append(tagName(o.tag())).append(")");
			tip(g, offer, mx, my);
		}
	}

	/** For tests: the Trade tab's price rows after the search filter. */
	public int tradeRowsShown() { return tradePrices().size(); }

	// ---- contracts on the Trade tab (caravans #91, phase 2) ---------------------------------------------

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

	/** A heading of the contracts column is shorter than a row of goods. */
	private static int entryH(ContractEntry e) { return e.kind() == 0 ? CONTRACT_HEADING_H : STOCK_ROW_H; }

	/** The height of the right column's content: the towns' goods or the contracts. */
	private int offerContentH() {
		if (!tradeContracts) return snap().trade().offers().size() * STOCK_ROW_H;
		int h = 0;
		for (var e : contractEntries()) h += entryH(e);
		return h;
	}

	private int offerMaxScroll() { return Math.max(0, offerContentH() - listRect()[3]); }

	/** For tests: scroll the right column of the Trade tab to its end. */
	public void scrollTradeColumnToEnd() { offerScroll = offerMaxScroll(); }

	/** For tests: how far the right column of the Trade tab is scrolled, and its most. */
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

	/** For tests: show the contracts (true) or the other towns' goods (false) in the right column. */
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
	private void contractBar(int x, int y, boolean edit) {
		var tv = snap().trade();
		var row = selectedPriceRow();
		Button qty = Button.builder(t("trade.btn.qty", DRAFT_QTY[draftQty]), b -> {
			draftQty = (draftQty + 1) % DRAFT_QTY.length;
			actionsDirty = true;
		}).bounds(x, y, 52, 20).build();
		qty.setTooltip(Tooltip.create(t("trade.qty_tip")));
		addAction(qty);
		x += 54;
		Button pct = Button.builder(t("trade.btn.price", DRAFT_PCT[draftPct]), b -> {
			draftPct = (draftPct + 1) % DRAFT_PCT.length;
			actionsDirty = true;
		}).bounds(x, y, 44, 20).build();
		pct.setTooltip(Tooltip.create(t("trade.pct_tip")));
		addAction(pct);
		x += 46;
		Button due = Button.builder(t("trade.btn.due", draftAhead), b -> {
			draftAhead = draftAhead % Balance.CARAVAN_POSTED_AHEAD_MAX + 1;
			actionsDirty = true;
		}).bounds(x, y, 40, 20).build();
		due.setTooltip(Tooltip.create(t("trade.due_tip")));
		addAction(due);
		x += 42;
		int count = DRAFT_QTY[draftQty];
		int held = row == null ? 0 : draftHeld(count, row.price(), DRAFT_PCT[draftPct]);
		String item = row == null ? null : row.item();
		Button post = Button.builder(t("trade.btn.post"), b -> {
			if (item != null) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.post(menu.containerId, item, count, held, draftAhead));
		}).bounds(x, y, 40, 20).build();
		post.active = edit && row != null && row.price() > 0 && tv.merchants() > 0 && tv.posted().size() < Balance.CARAVAN_POSTED_MAX;
		if (row != null) {
			post.setTooltip(Tooltip.create(t("trade.post_tip", count, stack(item).getHoverName(), emeraldsOf(held / (double) count), DRAFT_PCT[draftPct] + "%",
					dev.villageheart.core.Plural.emeralds(held), tv.nextTrip() + draftAhead - (tv.phase() == 2 ? 0 : 1))));
		} else {
			post.setTooltip(Tooltip.create(t("trade.post_pick")));
		}
		addAction(post);
		x += 44;
		var e = selectedContractEntry();
		boolean offered = e != null && e.kind() == 1 && !e.contract().accepted();
		boolean posted = e != null && e.kind() == 2;
		long accepted = tv.contracts().stream().filter(c -> c.accepted()).count();
		Button act = Button.builder(t(posted ? "trade.btn.cancel" : "trade.btn.accept"), b -> {
			if (offered) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.accept(menu.containerId, e.contract().id()));
			else if (posted) ClientPlayNetworking.send(dev.villageheart.heart.net.TradeActionPayload.cancelPosted(menu.containerId, e.posted().id()));
		}).bounds(x, y, 50, 20).build();
		act.active = edit && ((offered && accepted < Balance.CARAVAN_CONTRACTS_ACCEPTED_MAX) || (posted && e.posted().cancellable()));
		addAction(act);
	}

	private Component goodsList(List<dev.villageheart.core.heart.TradeView.GoodRow> goods) {
		net.minecraft.network.chat.MutableComponent out = Component.empty();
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
			text(g, e.heading(), x + 4, y + 2, w - 8, GREY, AREA_BODY, grp);
			return;
		}
		boolean hover = inside(mx, my, x, y, w, STOCK_ROW_H) && my >= r[1] && my < r[1] + r[3];
		if (e.key().equals(selectedEntry)) g.fill(x, y, x + w, y + STOCK_ROW_H, 0x40FFFFFF);
		if (e.kind() == 1) {
			var c = e.contract();
			if (c.accepted()) g.fill(x, y, x + 2, y + STOCK_ROW_H, 0xFF55FF55);
			Component reward = Component.literal(c.reward() + "e");
			int rw = font.width(reward.getString());
			Component due = t("trade.contract.due", c.dueTrip());
			int dw = font.width(due.getString());
			textRight(g, reward, x + w - 4, y + 5, rw + 2, GOLD, AREA_BODY, grp);
			textRight(g, due, x + w - 8 - rw, y + 5, dw + 2, c.accepted() ? GREEN : GREY, AREA_BODY, grp);
			drawGoods(g, c.goods(), x + 4, y, x + w - 8 - rw - dw - 6, grp);
			if (hover) {
				Component diff = t(c.difficulty() == 0 ? "trade.difficulty.easy" : c.difficulty() == 1 ? "trade.difficulty.medium" : "trade.difficulty.hard");
				tip(g, t(c.accepted() ? "trade.contract_tip_accepted" : "trade.contract_tip", c.town(), goodsList(c.goods()),
						dev.villageheart.core.Plural.emeralds(c.reward()), c.dueTrip(), diff), mx, my);
			}
			return;
		}
		var p = e.posted();
		g.fill(x, y, x + 2, y + STOCK_ROW_H, 0xFF5599FF);
		ItemStack st = stack(p.item());
		if (!st.isEmpty()) g.renderItem(st, x + 4, y + 1);
		note(AREA_BODY, grp, x + 4, y + 1, 16, 16);
		double each = p.held() / (double) p.count();
		// filled of asked, and the whole price held for it ("0/32 for 2e"); the price of one item is in the tooltip
		Component left = t("trade.posted_row", p.filled(), p.count(), p.held());
		Component due = t("trade.contract.due", p.dueTrip());
		int dw = font.width(due.getString());
		text(g, left, x + 23, y + 5, w - 23 - dw - 8, each >= p.priceNow() ? WHITE : YELLOW, AREA_BODY, grp);
		textRight(g, due, x + w - 4, y + 5, dw + 2, GREY, AREA_BODY, grp);
		if (hover) {
			tip(g, t(p.cancellable() ? "trade.posted_tip_cancel" : "trade.posted_tip", p.count(), st.getHoverName(), emeraldsOf(each),
					emeraldsOf(p.priceNow()), dev.villageheart.core.Plural.emeralds(p.held()), p.filled(), p.dueTrip()), mx, my);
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
			if (!st.isEmpty()) g.renderItem(st, ix, y + 1);
			note(AREA_BODY, grp, ix, y + 1, 16, 16);
			boolean done = gr.delivered() >= gr.count();
			text(g, Component.literal(Integer.toString(gr.count())), ix + 18, y + 5, widths[i] - 18, done ? GREEN : WHITE, AREA_BODY, grp);
			ix += widths[i] + GOOD_GAP;
		}
		if (shown < goods.size()) text(g, Component.literal("+" + (goods.size() - shown)), ix, y + 5, Math.max(0, right - ix), GREY, AREA_BODY, grp);
	}
}
