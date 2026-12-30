package dev.villageheart.client.talk;

import dev.villageheart.core.talk.TalkLevel;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** "Villager voices" (#162), opened from the Heart book's Village page: how much villagers talk to this player. Closing it opens the book again. */
@Environment(EnvType.CLIENT)
public final class VoicesScreen extends Screen {
	private static final int W = 200, H = 20, GAP = 4;
	private final Screen parent;
	private final Map<TalkLevel, Button> choices = new EnumMap<>(TalkLevel.class);
	private int top;

	public VoicesScreen(Screen parent) {
		super(t("title"));
		this.parent = parent;
	}

	private static Component t(String key) { return Component.translatable("gui.villageheart.voices." + key); }

	@Override
	protected void init() {
		choices.clear();
		top = Math.max(4, (height - (5 * (H + GAP) + 56)) / 2);
		int y = top + 34;
		for (TalkLevel l : TalkLevel.values()) {
			Button b = Button.builder(t(l.id()), x -> {
				TalkSettings.choose(l);
				mark();
			}).bounds((width - W) / 2, y, W, H).tooltip(Tooltip.create(t(l.id() + ".tip"))).build();
			choices.put(l, addRenderableWidget(b));
			y += H + GAP;
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, x -> onClose()).bounds((width - W) / 2, y + 18, W, H).build());
		mark();
	}

	/** The chosen one is pressed in: it cannot be pressed again, and says so. */
	private void mark() {
		choices.forEach((l, b) -> {
			boolean chosen = l == TalkSettings.get().talk();
			b.active = !chosen;
			b.setMessage(chosen ? Component.translatable("gui.villageheart.voices.chosen", t(l.id())) : t(l.id()));
		});
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		g.drawCenteredString(font, title, width / 2, top, 0xFFFFFFFF);
		g.drawCenteredString(font, t("how_much"), width / 2, top + 16, 0xFFC0C0C0);
		g.drawCenteredString(font, t("volume"), width / 2, top + 34 + 4 * (H + GAP) + 2, 0xFFA0A0A0);
	}

	@Override
	public void onClose() { minecraft.setScreen(parent); }

	/** GUI coordinates of the middle of a choice (client tests). */
	public int[] choiceCentre(TalkLevel l) {
		Button b = choices.get(l);
		return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
	}
}
