package cc.dsnb.bedrockplayersupport.fabric;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class CommandRegistrar {
    private CommandRegistrar() {
    }

    public static void register(BedrockPlayerSupport mod) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            LiteralCommandNode<CommandSourceStack> adminRoot = dispatcher.register(
                    literal("bedrockplayersupport")
                            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                            .then(literal("status").executes(context -> {
                                context.getSource().sendSuccess(
                                        () -> Component.literal(
                                                "BedrockPlayerSupport Fabric 3.2.0 | HuskHomes optional | Minecraft 26.1.2"
                                        ),
                                        false
                                );
                                return 1;
                            }))
                            .then(literal("reload").executes(context -> {
                                mod.reload();
                                context.getSource().sendSuccess(
                                        () -> Component.literal("BedrockPlayerSupport configuration reloaded."),
                                        false
                                );
                                return 1;
                            }))
                            .then(literal("setwarp")
                                    .then(argument("name", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                ServerPlayer player =
                                                        context.getSource().getPlayerOrException();
                                                String name = StringArgumentType.getString(context, "name").trim();
                                                if (name.isBlank()) {
                                                    return 0;
                                                }
                                                mod.dataStore().setWarp(name, player);
                                                mod.message(player, "Warp 已保存。", "Warp saved.");
                                                return 1;
                                            })))
                            .then(literal("delwarp")
                                    .then(argument("name", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                String name = StringArgumentType.getString(context, "name");
                                                boolean deleted = mod.dataStore().deleteWarp(name);
                                                context.getSource().sendSuccess(
                                                        () -> Component.literal(
                                                                deleted ? "Warp deleted." : "Warp not found."
                                                        ),
                                                        false
                                                );
                                                return deleted ? 1 : 0;
                                            })))
            );
            dispatcher.register(
                    literal("bps")
                            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                            .redirect(adminRoot)
            );

            registerFormCommand(dispatcher, mod, "tpgui", mod::openTeleportForm);
            registerFormCommand(dispatcher, mod, "msggui", mod::openMessageForm);
            registerFormCommand(dispatcher, mod, "homegui", mod::openHomeForm);
            registerFormCommand(dispatcher, mod, "phomegui", mod::openPublicHomeForm);
            registerFormCommand(dispatcher, mod, "warpgui", mod::openWarpForm);
            registerFormCommand(dispatcher, mod, "kitgui", mod::openKitForm);
            registerFormCommand(dispatcher, mod, "paygui", mod::openMoneyForm);
            registerFormCommand(dispatcher, mod, "pointsgui", mod::openPointsForm);
            registerFormCommand(dispatcher, mod, "backgui", mod::openBackForm);

            dispatcher.register(literal("bpsaccept").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                mod.teleportRequests().accept(player);
                return 1;
            }));
            dispatcher.register(literal("bpsdeny").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                mod.teleportRequests().deny(player);
                return 1;
            }));
        });
    }

    private static void registerFormCommand(
            com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher,
            BedrockPlayerSupport mod,
            String command,
            Consumer<ServerPlayer> action
    ) {
        dispatcher.register(literal(command).executes(context -> {
            ServerPlayer player = context.getSource().getPlayerOrException();
            if (!mod.isBedrock(player)) {
                mod.message(player, "此命令仅供基岩版玩家使用。", "This command is only available to Bedrock players.");
                return 0;
            }
            action.accept(player);
            return 1;
        }));
    }
}
