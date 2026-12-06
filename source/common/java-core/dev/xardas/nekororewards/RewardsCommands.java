package dev.xardas.nekororewards;

import java.util.Collection;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /rewards (/n rewards, /nekoro rewards rewards) opens the rewards screen. Operators: rewards reset <players> forgets
 * everything a player earned and claimed, rewards count <players> counts today at once (as if the player had been
 * online long enough; for testing).
 */
public final class RewardsCommands {
    private RewardsCommands() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        NekoroCommands.register(dispatcher, "rewards", "rewards", true, name -> Commands.literal(name)
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    PlayerRewards data = RewardsHolder.of(player);
                    if (Platform.INSTANCE.hasMod(player)) {
                        data.requestSync(player, true);
                    } else {
                        player.sendSystemMessage(Component.translatableWithFallback("nekororewards.chat.no_mod",
                                "You have %s rewards waiting. Claiming them needs Nekoro Rewards in your game.",
                                data.pendingCount()).withStyle(ChatFormatting.GOLD));
                    }
                    return 1;
                })
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                            Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
                            for (ServerPlayer p : players) RewardsHolder.of(p).reset();
                            ctx.getSource().sendSuccess(() -> Component.literal("Rewards reset for " + players.size() + " player(s)"), true);
                            return players.size();
                        })))
                .then(Commands.literal("count").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                            Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
                            for (ServerPlayer p : players) RewardsHolder.of(p).countNow(p);
                            ctx.getSource().sendSuccess(() -> Component.literal("Today counted for " + players.size() + " player(s)"), true);
                            return players.size();
                        }))));
    }
}
