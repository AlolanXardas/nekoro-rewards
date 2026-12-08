package dev.xardas.nekororewards.client;

import dev.xardas.nekorolibrary.client.FlatButton;
import dev.xardas.nekorolibrary.client.NekoroMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import dev.xardas.nekororewards.Lootboxes;

/**
 * One lootbox: how many to open and the Open button in the right panel; the content shows what the last opening gave
 * and every reward of the box with its chance (pointing at one lists what it can give).
 */
public final class LootboxScreen extends NekoroMenu {
    private static final int ROW = 18;
    /** Rarity colors as in the FTB lootboxes: &a &e &6 &c &d &5. */
    private static final int[] COLORS = {0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555, 0xFF55FF, 0xAA00AA};

    private final String box;
    private final String name;
    private EditBox amount;

    LootboxScreen(Screen parent, String box, String name) {
        super(Component.literal(name), "rewards", parent);
        this.box = box;
        this.name = name;
        ClientRewards.lootResult = null;
        if (ClientRewards.lootInfo == null || !box.equals(ClientRewards.lootInfo.getString("box"))) ClientRewards.lootInfo = null;
        ClientRewards.send("info:" + box, 0, 0, false);
    }

    @Override
    protected Component header() {
        return Component.literal(name);
    }

    @Override
    protected boolean rightPanel() {
        return true;
    }

    @Override
    protected void initMenu() {
        addTopButton(FlatButton.symbol(0, 0, BUTTON, "←", Component.translatable("nekororewards.screen.back"), b -> onClose()));
        String old = amount != null ? amount.getValue() : "1";
        amount = addRenderableWidget(new EditBox(font, rightLeft(), rightTop(), rightWidth(), 16, Component.translatable("nekororewards.lootbox.amount")));
        amount.setFilter(s -> s.isEmpty() || s.matches("\\d{1,4}"));
        amount.setValue(old);
        amount.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("nekororewards.lootbox.amount")));
        addRenderableWidget(new FlatButton(rightLeft(), rightTop() + 20, rightWidth(), 16, Component.translatable("nekororewards.lootbox.open"), b -> open()));
        addRenderableWidget(new FlatButton(rightLeft(), rightTop() + 38, rightWidth(), 16, Component.translatable("nekororewards.lootbox.max"), b -> {
            int max = Math.max(1, Math.min(Lootboxes.MAX_OPEN, owned() / Math.max(1, costCount())));
            amount.setValue(String.valueOf(max));
        }));
    }

    private void open() {
        int n;
        try {
            n = Integer.parseInt(amount.getValue());
        } catch (NumberFormatException e) {
            n = 1;
        }
        n = Math.max(1, Math.min(Lootboxes.MAX_OPEN, n));
        ClientRewards.send("open:" + box, 0, n, false);
    }

    private HolderLookup.Provider registries() {
        return minecraft.level != null ? minecraft.level.registryAccess() : null;
    }

    private ItemStack costStack() {
        CompoundTag info = ClientRewards.lootInfo;
        HolderLookup.Provider reg = registries();
        if (info == null || reg == null || !info.contains("cost")) return ItemStack.EMPTY;
        return ItemStack.parseOptional(reg, info.getCompound("cost"));
    }

    private int costCount() {
        CompoundTag info = ClientRewards.lootInfo;
        return info == null ? 1 : Math.max(1, info.getInt("cost_count"));
    }

    private int owned() {
        ItemStack cost = costStack();
        if (cost.isEmpty() || minecraft.player == null) return Lootboxes.MAX_OPEN;
        int n = 0;
        for (ItemStack s : minecraft.player.getInventory().items) if (ItemStack.isSameItemSameComponents(s, cost)) n += s.getCount();
        return n;
    }

    // ----- rows: result lines, then the reward list

    private record Row(ItemStack icon, Component text, Component right, int color, CompoundTag entry) { }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        HolderLookup.Provider reg = registries();
        if (reg == null) return rows;
        CompoundTag result = ClientRewards.lootResult;
        if (result != null && box.equals(result.getString("box"))) {
            rows.add(new Row(ItemStack.EMPTY, Component.translatable("nekororewards.lootbox.opened", result.getInt("opened")), null, 0xFFFFFF, null));
            for (Tag t : result.getList("list", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                ItemStack icon = ItemStack.parseOptional(reg, c.getCompound("icon"));
                int r = c.getInt("rarity");
                rows.add(new Row(icon, line(icon, c.getString("label"), c.getInt("count")), null, COLORS[Math.min(r, 5)], null));
            }
            rows.add(new Row(ItemStack.EMPTY, Component.empty(), null, 0, null));
        }
        CompoundTag info = ClientRewards.lootInfo;
        if (info == null || !box.equals(info.getString("box"))) return rows;
        rows.add(new Row(ItemStack.EMPTY, Component.translatable("nekororewards.lootbox.rewards"), null, 0xFFFFFF, null));
        for (Tag t : info.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            ItemStack icon = ItemStack.parseOptional(reg, e.getCompound("icon"));
            int r = Math.min(e.getInt("rarity"), 5);
            Component text = e.getString("name").isEmpty() ? line(icon, "", Math.max(1, e.getInt("count"))) : Component.literal(e.getString("name"));
            rows.add(new Row(icon, text, Component.literal(chance(e.getDouble("chance"))), COLORS[r], e));
        }
        return rows;
    }

    private static Component line(ItemStack icon, String label, int count) {
        Component name = !label.isEmpty() ? Component.literal(label) : icon.getHoverName();
        return count > 1 ? Component.literal(count + " x ").append(name) : name.copy();
    }

    private static String chance(double c) {
        double p = c * 100;
        if (p >= 10) return String.format(Locale.ROOT, "%.1f%%", p);
        if (p >= 0.01) return String.format(Locale.ROOT, "%.2f%%", p);
        return "<0.01%";
    }

    @Override
    protected int contentHeight() {
        return rows().size() * ROW;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        List<Row> rows = rows();
        if (rows.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("nekororewards.lootbox.loading"), contentLeft() + contentWidth() / 2, contentTop() + 4, 0xAAAAAA);
            return;
        }
        int x = contentLeft() + 4, right = contentRight() - 6;
        Row hovered = null;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = contentTop() - scroll + i * ROW;
            if (y + ROW < contentTop() || y > contentBottom()) continue;
            boolean over = row.entry != null && inContent(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW;
            if (over) {
                g.fill(contentLeft(), y, contentRight(), y + ROW, 0x30FFFFFF);
                hovered = row;
            }
            int tx = x;
            if (!row.icon.isEmpty()) {
                g.renderItem(row.icon, x, y + 1);
                tx = x + 20;
            }
            g.drawString(font, row.text, tx, y + 5, row.color);
            if (row.right != null) g.drawString(font, row.right, right - font.width(row.right), y + 5, row.color);
        }
        if (hovered != null) tooltip(contents(hovered));
    }

    private List<Component> contents(Row row) {
        List<Component> lines = new ArrayList<>();
        CompoundTag e = row.entry;
        int r = Math.min(e.getInt("rarity"), 5);
        lines.add(row.text.copy().withStyle(s -> s.withColor(COLORS[r])));
        lines.add(Component.translatable("nekororewards.rarity." + Lootboxes.RARITIES[r]).withStyle(s -> s.withColor(COLORS[r])));
        HolderLookup.Provider reg = registries();
        List<Tag> list = e.getList("contents", Tag.TAG_COMPOUND);
        if (list.size() > 1) lines.add(Component.translatable("nekororewards.lootbox.one_of").withStyle(ChatFormatting.GRAY));
        if (list.size() > 1 || e.getInt("more") > 0) {
            for (Tag t : list) {
                CompoundTag c = (CompoundTag) t;
                ItemStack icon = c.contains("icon") && reg != null ? ItemStack.parseOptional(reg, c.getCompound("icon")) : ItemStack.EMPTY;
                lines.add(Component.literal("• ").append(line(icon, c.getString("label"), c.getInt("count"))).withStyle(ChatFormatting.GRAY));
            }
            if (e.getInt("more") > 0) lines.add(Component.translatable("nekororewards.lootbox.more", e.getInt("more")).withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        // under the buttons of the right panel: the price and how many the player has
        ItemStack cost = costStack();
        if (cost.isEmpty()) return;
        int x = rightLeft(), y = rightTop() + 60;
        g.drawString(font, Component.translatable("nekororewards.lootbox.cost"), x, y, 0xAAAAAA);
        g.renderItem(cost, x, y + 10);
        g.drawString(font, Component.literal(costCount() + " x"), x + 20, y + 14, 0xFFFFFF);
        g.drawString(font, Component.translatable("nekororewards.lootbox.have", owned()), x, y + 32, 0xAAAAAA);
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y + 10 && mouseY < y + 26) {
            g.renderTooltip(font, cost.getHoverName(), mouseX, mouseY);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (amount != null && amount.isFocused() && (keyCode == 257 || keyCode == 335)) {
            open();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
