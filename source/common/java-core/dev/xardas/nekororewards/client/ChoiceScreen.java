package dev.xardas.nekororewards.client;

import dev.xardas.nekorolibrary.client.FlatButton;
import dev.xardas.nekorolibrary.client.NekoroMenu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.xardas.nekororewards.Label;
import dev.xardas.nekororewards.RewardOption;

/** A reward with a choice: one card per option; clicking a card claims that option. */
public final class ChoiceScreen extends NekoroMenu {
    private static final int CARD_W = 90, CARD_H = 46, GAP = 6;

    private final ClientRewards.Tile tile;

    ChoiceScreen(Screen parent, ClientRewards.Tile tile) {
        super(Component.translatable("nekororewards.choice.title"), "rewards", parent);
        this.tile = tile;
    }

    Screen parent() {
        return parent;
    }


    @Override
    protected void initMenu() {
        addTopButton(FlatButton.symbol(0, 0, BUTTON, "←", Component.translatable("nekororewards.screen.back"), b -> onClose()));
    }

    @Override
    protected Component header() {
        return Component.translatable("nekororewards.choice.title").append(" · ").append(Label.of(tile.kind(), tile.a(), tile.b(), tile.s()));
    }

    private int columns() {
        return Mth.clamp((contentWidth() + GAP) / (CARD_W + GAP), 1, Math.max(1, tile.options().size()));
    }

    @Override
    protected int contentHeight() {
        int rows = (tile.options().size() + columns() - 1) / columns();
        return rows * (CARD_H + GAP) - GAP;
    }

    private int[] place(int i) {
        int cols = columns();
        int left = contentLeft() + (contentWidth() - (cols * CARD_W + (cols - 1) * GAP)) / 2;
        return new int[] {left + (i % cols) * (CARD_W + GAP), contentTop() - scroll + (i / cols) * (CARD_H + GAP)};
    }

    private int optionAt(double mouseX, double mouseY) {
        if (!inContent(mouseX, mouseY)) return -1;
        for (int i = 0; i < tile.options().size(); i++) {
            int[] p = place(i);
            if (mouseX >= p[0] && mouseX < p[0] + CARD_W && mouseY >= p[1] && mouseY < p[1] + CARD_H) return i;
        }
        return -1;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int hovered = -1;
        for (int i = 0; i < tile.options().size(); i++) {
            RewardOption o = tile.options().get(i);
            int[] p = place(i);
            boolean over = i == optionAt(mouseX, mouseY);
            if (over) hovered = i;
            if (over) {
                // green: this one will be taken
                g.fill(p[0], p[1], p[0] + CARD_W, p[1] + CARD_H, 0xC0284028);
                g.renderOutline(p[0], p[1], CARD_W, CARD_H, 0xFF80FF80);
            } else {
                FlatButton.box(g, FlatButton.PANEL, p[0], p[1], CARD_W, CARD_H);
            }
            g.renderItem(o.icon(), p[0] + (CARD_W - 16) / 2, p[1] + 6);
            Component name = RewardsScreen.optionName(o);
            int w = font.width(name);
            if (w > CARD_W - 6) {
                g.pose().pushPose();
                float scale = (CARD_W - 6f) / w;
                g.pose().translate(p[0] + CARD_W / 2f, p[1] + 28, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, name, -w / 2, 0, 0xFFFFFF);
                g.pose().popPose();
            } else {
                g.drawString(font, name, p[0] + (CARD_W - w) / 2, p[1] + 28, 0xFFFFFF);
            }
        }
        if (hovered >= 0) {
            List<Component> lines = new ArrayList<>();
            RewardOption o = tile.options().get(hovered);
            lines.add(RewardsScreen.optionName(o).copy().withStyle(ChatFormatting.AQUA));
            RewardsScreen.contents(lines, o, "");
            lines.add(Component.translatable("nekororewards.choice.pick").withStyle(ChatFormatting.GREEN));
            tooltip(lines);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        int i = button == 0 ? optionAt(mouseX, mouseY) : -1;
        if (i < 0) return false;
        playClick();
        ClientRewards.send("claim", tile.id(), i, false);
        minecraft.setScreen(parent);
        return true;
    }
}
