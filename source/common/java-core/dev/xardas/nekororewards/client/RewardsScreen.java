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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.xardas.nekororewards.Label;
import dev.xardas.nekororewards.RewardOption;
import dev.xardas.nekororewards.RewardsView;

/**
 * One tab per kind of reward (square buttons in the top panel), its rewards as tiles like a calendar; click a waiting
 * one to claim it.
 */
public final class RewardsScreen extends NekoroMenu implements NekoroMenu.Root {
    private static final int TILE_W = 40, TILE_H = 42, GAP = 4;
    private static int selected;

    private FlatButton claimAll;
    private final List<FlatButton> tabButtons = new ArrayList<>();
    /** The tabs the buttons were made for; new data from the server makes them again. */
    private String tabsShown = "";

    /** parent: the screen to go back to (the inventory when opened from its dot), or null. */
    public RewardsScreen(Screen parent) {
        super(Component.translatable("nekororewards.screen.title"), "rewards", parent);
    }

    Screen parent() {
        return parent;
    }


    @Override
    protected Component header() {
        ClientRewards.Tab tab = ClientRewards.known ? current() : null;
        return tab == null ? Component.empty() : tabName(tab);
    }

    private static String tabsKey() {
        StringBuilder key = new StringBuilder();
        for (ClientRewards.Tab t : ClientRewards.tabs) key.append(t.track()).append(t.claimable() ? '+' : '-');
        return key.toString();
    }

    @Override
    protected void initMenu() {
        claimAll = addTopButton(topIcon(new ItemStack(Items.CHEST), Component.translatable("nekororewards.screen.claim_all"),
                b -> ClientRewards.send("claim_all", 0, 0, false)));
        tabButtons.clear();
        tabsShown = tabsKey();
        List<ClientRewards.Tab> tabs = tabs();
        // added from the right, so the last tab first: they read Daily, Weekly ... from the left
        for (int i = tabs.size() - 1; i >= 0; i--) {
            ClientRewards.Tab tab = tabs.get(i);
            int index = i;
            FlatButton b = addTopButton(topIcon(new ItemStack(tabIcon(tab.track())), tabName(tab), button -> {
                selected = index;
                scroll = 0;
                updateTabs();
            }));
            tabButtons.add(0, b);
        }
        updateTabs();
    }

    /** The selected tab highlighted; tabs with something to claim get a green frame. */
    private void updateTabs() {
        List<ClientRewards.Tab> tabs = tabs();
        current();
        for (int i = 0; i < tabButtons.size() && i < tabs.size(); i++) {
            tabButtons.get(i).selected = i == selected;
            tabButtons.get(i).setIconFrame(tabs.get(i).claimable() ? 0xFF55FF55 : 0);
        }
    }

    private static Item tabIcon(String track) {
        return switch (track) {
            case "daily" -> Items.SUNFLOWER;
            case "weekly" -> Items.PAPER;
            case "monthly" -> Items.MAP;
            case "special" -> Items.CAKE;
            case "playtime" -> Items.CLOCK;
            case "levels" -> Items.EXPERIENCE_BOTTLE;
            case "lootboxes" -> Items.ENDER_CHEST;
            default -> Items.CHEST;
        };
    }

    private List<ClientRewards.Tab> tabs() {
        return ClientRewards.tabs;
    }

    private ClientRewards.Tab current() {
        List<ClientRewards.Tab> tabs = tabs();
        if (tabs.isEmpty()) return null;
        selected = Mth.clamp(selected, 0, tabs.size() - 1);
        return tabs.get(selected);
    }

    private int columns() {
        return Mth.clamp((contentWidth() + GAP) / (TILE_W + GAP), 1, 7);
    }

    private int gridLeft() {
        int cols = columns();
        return contentLeft() + (contentWidth() - (cols * TILE_W + (cols - 1) * GAP)) / 2;
    }

    /** The line "Next reward in ... minutes" above the tiles, when a reward still comes today. */
    private int noteHeight() {
        return ClientRewards.nextMinutes() > 0 ? 14 : 0;
    }

    @Override
    protected int contentHeight() {
        ClientRewards.Tab tab = ClientRewards.known ? current() : null;
        if (tab == null) return 0;
        int rows = (tab.tiles().size() + columns() - 1) / columns();
        return noteHeight() + Math.max(0, rows * (TILE_H + GAP) - GAP);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!tabsKey().equals(tabsShown)) rebuildWidgets();
        boolean anyPlain = false;
        for (ClientRewards.Tab t : tabs()) for (ClientRewards.Tile tile : t.tiles()) if (tile.id() >= 0 && !tile.choice()) anyPlain = true;
        claimAll.active = anyPlain;
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int middle = contentLeft() + contentWidth() / 2;
        if (!ClientRewards.known || tabs().isEmpty()) {
            g.drawCenteredString(font, Component.translatable(ClientRewards.known ? "nekororewards.screen.none" : "nekororewards.screen.no_data"),
                    middle, contentTop() + 4, 0xAAAAAA);
            return;
        }
        int top = contentTop() - scroll;
        if (noteHeight() > 0) {
            int next = ClientRewards.nextMinutes();
            g.drawCenteredString(font, next == 1 ? Component.translatable("nekororewards.screen.next_one")
                    : Component.translatable("nekororewards.screen.next", next), middle, top, 0xC0A060);
        }
        ClientRewards.Tab tab = current();
        ClientRewards.Tile hovered = tileAt(mouseX, mouseY);
        int cols = columns(), left = gridLeft();
        for (int i = 0; i < tab.tiles().size(); i++) {
            ClientRewards.Tile tile = tab.tiles().get(i);
            int x = left + (i % cols) * (TILE_W + GAP);
            int y = top + noteHeight() + (i / cols) * (TILE_H + GAP);
            tile(g, tile, x, y, tile == hovered);
        }
        if (hovered != null) tooltip(tooltip(hovered));
    }

    private static Component tabName(ClientRewards.Tab t) {
        return Component.translatable("nekororewards.tab." + t.track());
    }

    private void tile(GuiGraphics g, ClientRewards.Tile tile, int x, int y, boolean over) {
        int bg, border;
        switch (tile.state()) {
            case RewardsView.CLAIMABLE -> {
                float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 250.0));
                bg = 0xC0183018;
                border = 0xFF000000 | (int) (0x40 + 0xBF * pulse) << 8 | 0x30 << 16 | 0x30;
            }
            case RewardsView.CLAIMED -> {
                bg = 0xC0141414;
                border = 0xFF303030;
            }
            case RewardsView.MISSED -> {
                bg = 0xC0201010;
                border = 0xFF502828;
            }
            case RewardsView.TODAY -> {
                bg = 0xC0282410;
                border = 0xFFC0A040;
            }
            default -> {
                bg = 0xC0101018;
                border = 0xFF404050;
            }
        }
        if (over) border = 0xFFE0E0E0;
        g.fill(x, y, x + TILE_W, y + TILE_H, bg);
        g.renderOutline(x, y, TILE_W, TILE_H, border);
        ItemStack icon = icon(tile);
        g.renderItem(icon, x + (TILE_W - 16) / 2, y + 6);
        if (tile.state() == RewardsView.CLAIMED) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x + 1, y + 1, x + TILE_W - 1, y + TILE_H - 1, 0x80000000);
            g.drawString(font, "✔", x + TILE_W - 9, y + 3, 0x55FF55);
            g.pose().popPose();
        }
        Component label = shortLabel(tile);
        g.pose().pushPose();
        g.pose().translate(x + TILE_W / 2f, y + 28, 300);
        int w = font.width(label);
        float scale = Math.min(0.75f, (TILE_W - 4f) / Math.max(1, w));
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, -w / 2, 0, tile.state() == RewardsView.CLAIMED ? 0x808080 : 0xFFFFFF);
        g.pose().popPose();
    }

    /** A choice shows its options one after another. */
    private static ItemStack icon(ClientRewards.Tile tile) {
        if (tile.options().isEmpty()) return ItemStack.EMPTY;
        int i = tile.choice() ? (int) (System.currentTimeMillis() / 1000 % tile.options().size()) : 0;
        return tile.options().get(i).icon();
    }

    private static Component shortLabel(ClientRewards.Tile t) {
        return switch (t.kind()) {
            case "daily", "date", "special" -> Label.date(t.a(), t.b());
            case "day" -> Component.translatable("nekororewards.label.day", t.a());
            case "play" -> Component.translatable("nekororewards.short.play", Label.hours(t.a()));
            case "online" -> Component.literal(Label.shortTime(t.a()));
            case "lootbox" -> Component.literal(t.options().isEmpty() ? t.s() : t.options().get(0).name().replaceAll("(?i) lootbox$", ""));
            default -> Component.translatable("nekororewards.short.level", t.a());
        };
    }

    private List<Component> tooltip(ClientRewards.Tile t) {
        List<Component> lines = new ArrayList<>();
        if (t.kind().equals("lootbox")) {
            lines.add(Component.literal(t.options().isEmpty() ? t.s() : t.options().get(0).name()).withStyle(ChatFormatting.WHITE));
            lines.add(Component.translatable("nekororewards.lootbox.click").withStyle(ChatFormatting.GREEN));
            return lines;
        }
        lines.add(Label.of(t.kind(), t.a(), t.b(), t.s()).copy().withStyle(ChatFormatting.WHITE));
        switch (t.state()) {
            case RewardsView.CLAIMABLE -> lines.add(Component.translatable(t.choice() ? "nekororewards.state.choose" : "nekororewards.state.claim")
                    .withStyle(ChatFormatting.GREEN));
            case RewardsView.CLAIMED -> lines.add(Component.translatable("nekororewards.state.claimed").withStyle(ChatFormatting.DARK_GRAY));
            case RewardsView.MISSED -> lines.add(Component.translatable("nekororewards.state.missed").withStyle(ChatFormatting.RED));
            case RewardsView.TODAY -> lines.add((ClientRewards.counted
                    ? Component.translatable("nekororewards.state.today_done")
                    : Component.translatable("nekororewards.state.today", ClientRewards.minutesLeft())).withStyle(ChatFormatting.GOLD));
            default -> {
                if (t.kind().equals("online")) {
                    lines.add(Component.translatable("nekororewards.state.online", Label.time(ClientRewards.onlineMinutes()), Label.time(t.a()))
                            .withStyle(ChatFormatting.GRAY));
                } else if (t.kind().equals("play")) {
                    lines.add(Component.translatable("nekororewards.state.played", Label.hours(ClientRewards.playedMinutes), Label.hours(t.a()))
                            .withStyle(ChatFormatting.GRAY));
                } else if (t.have() > 0 || t.kind().equals("skill") || t.kind().equals("total") || t.kind().equals("every")) {
                    lines.add(Component.translatable("nekororewards.state.level", t.have(), t.a()).withStyle(ChatFormatting.GRAY));
                } else {
                    lines.add(Component.translatable("nekororewards.state.future").withStyle(ChatFormatting.GRAY));
                }
            }
        }
        if (t.choice()) {
            lines.add(Component.translatable("nekororewards.tooltip.choose_one").withStyle(ChatFormatting.YELLOW));
            for (RewardOption o : t.options()) {
                lines.add(Component.literal("• ").append(optionName(o)).withStyle(ChatFormatting.AQUA));
                contents(lines, o, "   ");
            }
        } else if (!t.options().isEmpty()) {
            RewardOption o = t.options().get(0);
            if (!o.name().isEmpty()) lines.add(Component.literal(o.name()).withStyle(ChatFormatting.AQUA));
            contents(lines, o, "");
        }
        return lines;
    }

    static Component optionName(RewardOption o) {
        if (!o.name().isEmpty()) return Component.literal(o.name());
        return o.icon().isEmpty() ? Component.literal("?") : o.icon().getHoverName();
    }

    static void contents(List<Component> lines, RewardOption o, String indent) {
        for (ItemStack stack : o.items()) {
            lines.add(Component.literal(indent).append(Component.translatable("nekororewards.tooltip.item", stack.getCount(),
                    stack.getHoverName())).withStyle(ChatFormatting.GRAY));
        }
        for (String r : o.random()) {
            int colon = r.lastIndexOf(':');
            String pool = colon > 0 ? r.substring(0, colon) : r;
            String rolls = colon > 0 ? r.substring(colon + 1) : "1";
            lines.add(Component.literal(indent).append(Component.translatable("nekororewards.tooltip.random", rolls, pool))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (o.xp() > 0) lines.add(Component.literal(indent).append(Component.translatable("nekororewards.tooltip.xp", o.xp()))
                .withStyle(ChatFormatting.GREEN));
        if (!o.commands().isEmpty()) lines.add(Component.literal(indent).append(Component.translatable("nekororewards.tooltip.more"))
                .withStyle(ChatFormatting.GRAY));
    }

    private ClientRewards.Tile tileAt(double mouseX, double mouseY) {
        ClientRewards.Tab tab = ClientRewards.known ? current() : null;
        if (tab == null || !inContent(mouseX, mouseY)) return null;
        int cols = columns(), left = gridLeft(), top = contentTop() - scroll + noteHeight();
        for (int i = 0; i < tab.tiles().size(); i++) {
            int x = left + (i % cols) * (TILE_W + GAP);
            int y = top + (i / cols) * (TILE_H + GAP);
            if (mouseX >= x && mouseX < x + TILE_W && mouseY >= y && mouseY < y + TILE_H) return tab.tiles().get(i);
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button == 0 && ClientRewards.known) {
            ClientRewards.Tile tile = tileAt(mouseX, mouseY);
            if (tile != null && tile.kind().equals("lootbox")) {
                playClick();
                minecraft.setScreen(new LootboxScreen(this, tile.s(), tile.options().isEmpty() ? tile.s() : tile.options().get(0).name()));
                return true;
            }
            if (tile != null && tile.state() == RewardsView.CLAIMABLE && tile.id() >= 0) {
                playClick();
                if (tile.choice()) minecraft.setScreen(new ChoiceScreen(this, tile));
                else ClientRewards.send("claim", tile.id(), 0, false);
                return true;
            }
        }
        return false;
    }
}
