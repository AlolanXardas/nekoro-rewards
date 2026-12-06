package dev.xardas.nekororewards.api;

import dev.xardas.nekorolibrary.client.NekoroMenus;

import net.minecraft.client.gui.screens.Screen;

import dev.xardas.nekororewards.client.ClientRewards;

/** Client side only: for the menus of other Nekoro mods (found by name through reflection). Keep the names stable. */
public final class RewardsClientApi {
    private RewardsClientApi() { }

    /** The Rewards menu (asks the server for fresh data); Escape goes back to parent. */
    public static Screen menu(Screen parent) {
        return ClientRewards.menu(parent);
    }

    /** The inventory dot in the Nekoro menus' dot list: green with rewards to claim, else 0. */
    public static int dotColor() {
        return ClientRewards.known && ClientRewards.waiting > 0 ? 0xFF55E055 : 0;
    }

    public static java.util.List<net.minecraft.network.chat.Component> dotTooltip() {
        if (!ClientRewards.known || ClientRewards.waiting <= 0) return java.util.List.of();
        return java.util.List.of(net.minecraft.network.chat.Component.translatable("nekororewards.dot.waiting", ClientRewards.waiting)
                .withStyle(net.minecraft.ChatFormatting.GREEN));
    }

    /** Adds this mod's menu to the Nekoro menus (Nekoro Library); called from the client setup. */
    public static void register() {
        NekoroMenus.register(NekoroMenus.Menu.of("rewards", 30, RewardsClientApi::menu).dot(RewardsClientApi::dotColor, RewardsClientApi::dotTooltip));
    }
}
