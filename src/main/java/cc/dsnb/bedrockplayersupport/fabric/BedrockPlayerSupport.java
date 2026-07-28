package cc.dsnb.bedrockplayersupport.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class BedrockPlayerSupport implements ModInitializer {
    public static final String MOD_ID = "bedrockplayersupport";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private final AtomicReference<ModConfig> config = new AtomicReference<>();
    private final Map<UUID, DataStore.SavedLocation> deathLocations = new java.util.HashMap<>();
    private final Set<UUID> bedrockPlayers = new java.util.HashSet<>();

    private DataStore dataStore;
    private MinecraftServer server;
    private BedrockDetector bedrockDetector;
    private FormsBridge forms;
    private HuskHomesBridge huskHomes;
    private TeleportRequestManager teleportRequests;

    @Override
    public void onInitialize() {
        config.set(ModConfig.load());
        dataStore = new DataStore(ModConfig.directory());
        CommandRegistrar.register(this);

        ServerLifecycleEvents.SERVER_STARTED.register(startedServer -> {
            server = startedServer;
            bedrockDetector = BedrockDetector.create();
            teleportRequests = new TeleportRequestManager(this);
            forms = createFormsBridge();
            if (classAvailable("net.william278.huskhomes.api.FabricHuskHomesAPI")) {
                huskHomes = HuskHomesIntegration.create(this);
            }
            LOGGER.info("BedrockPlayerSupport Fabric initialized for Minecraft 26.1.2");
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(stoppingServer -> dataStore.save());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, joinedServer) -> {
            ServerPlayer player = handler.getPlayer();
            schedule(2, () -> {
                if (player.hasDisconnected() || !isBedrock(player)) {
                    return;
                }
                bedrockPlayers.add(player.getUUID());
                ModConfig current = config();
                if (current.features.joinCommandsEnabled) {
                    runConfiguredCommands(player, current.joinCommands);
                }
                if (current.auth.enabled) {
                    schedule(current.auth.delayTicks, () -> {
                        if (player.hasDisconnected()) {
                            return;
                        }
                        current.auth.consoleCommands.forEach(command -> executeConsoleCommand(
                                replacePlayer(command, player)
                        ));
                    });
                }
            });
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, disconnectedServer) -> {
            ServerPlayer player = handler.getPlayer();
            boolean wasBedrock = bedrockPlayers.remove(player.getUUID()) || isBedrock(player);
            if (wasBedrock && config().features.quitCommandsEnabled) {
                runConfiguredCommands(player, config().quitCommands);
            }
            if (teleportRequests != null) {
                teleportRequests.clear(player.getUUID());
            }
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (alive || !config().features.backAfterDeathForm || !isBedrock(newPlayer)) {
                return;
            }
            DataStore.SavedLocation deathLocation =
                    DataStore.SavedLocation.from(oldPlayer, "death", false);
            deathLocations.put(newPlayer.getUUID(), deathLocation);
            schedule(config().features.backFormDelayTicks, () -> {
                if (!newPlayer.hasDisconnected() && formsAvailable()) {
                    forms().openBackForm(newPlayer);
                }
            });
        });
    }

    public void reload() {
        config.set(ModConfig.load());
    }

    public ModConfig config() {
        return config.get();
    }

    public DataStore dataStore() {
        return dataStore;
    }

    public MinecraftServer server() {
        return server;
    }

    public FormsBridge forms() {
        return forms;
    }

    public TeleportRequestManager teleportRequests() {
        return teleportRequests;
    }

    public HuskHomesBridge huskHomes() {
        return huskHomes;
    }

    public boolean formsAvailable() {
        return forms != null;
    }

    public boolean isBedrock(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (bedrockDetector != null && bedrockDetector.isBedrock(uuid)) {
            return true;
        }
        FormsBridge currentForms = forms;
        return currentForms != null && currentForms.isBedrock(uuid);
    }

    public void openTeleportForm(ServerPlayer player) {
        openForm(player, forms -> forms.openTeleportForm(player));
    }

    public void openMessageForm(ServerPlayer player) {
        openForm(player, forms -> forms.openMessageForm(player));
    }

    public void openHomeForm(ServerPlayer player) {
        openForm(player, forms -> forms.openHomeForm(player));
    }

    public void openPublicHomeForm(ServerPlayer player) {
        openForm(player, forms -> forms.openPublicHomeForm(player));
    }

    public void openWarpForm(ServerPlayer player) {
        openForm(player, forms -> forms.openWarpForm(player));
    }

    public void openKitForm(ServerPlayer player) {
        openForm(player, forms -> forms.openKitForm(player));
    }

    public void openMoneyForm(ServerPlayer player) {
        openForm(player, forms -> forms.openMoneyForm(player));
    }

    public void openPointsForm(ServerPlayer player) {
        openForm(player, forms -> forms.openPointsForm(player));
    }

    public void openBackForm(ServerPlayer player) {
        openForm(player, forms -> forms.openBackForm(player));
    }

    void openHuskHomesTeleportRequestForm(
            String requesterName,
            ServerPlayer target,
            TeleportRequestManager.Type type
    ) {
        if (forms != null && isBedrock(target)) {
            forms.openIncomingTeleportForm(requesterName, target, type, true);
        }
    }

    public void teleportToDeath(ServerPlayer player) {
        DataStore.SavedLocation location = deathLocations.get(player.getUUID());
        if (location == null) {
            message(player, "没有可返回的死亡位置。", "No death location is available.");
            return;
        }
        teleport(player, location);
    }

    public boolean teleport(ServerPlayer player, DataStore.SavedLocation location) {
        Identifier worldId = Identifier.tryParse(location.world);
        if (worldId == null) {
            message(player, "目标维度无效。", "The target dimension is invalid.");
            return false;
        }
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, worldId);
        var targetWorld = server.getLevel(key);
        if (targetWorld == null) {
            message(player, "目标维度当前不可用。", "The target dimension is not available.");
            return false;
        }
        player.teleportTo(
                targetWorld,
                location.x,
                location.y,
                location.z,
                Set.of(),
                location.yaw,
                location.pitch,
                false
        );
        return true;
    }

    public void executePlayerCommand(ServerPlayer player, String command) {
        String normalized = normalizeCommand(command);
        if (!normalized.isBlank()) {
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), normalized);
        }
    }

    public void executeConsoleCommand(String command) {
        String normalized = normalizeCommand(command);
        if (!normalized.isBlank()) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), normalized);
        }
    }

    public void schedule(int ticks, Runnable task) {
        long delayMillis = Math.max(0, ticks) * 50L;
        CompletableFuture.delayedExecutor(delayMillis, TimeUnit.MILLISECONDS)
                .execute(() -> {
                    MinecraftServer currentServer = server;
                    if (currentServer != null && currentServer.isRunning()) {
                        currentServer.execute(task);
                    }
                });
    }

    public void message(ServerPlayer player, String chinese, String english) {
        player.sendSystemMessage(Component.literal(config().chinese() ? chinese : english));
    }

    public String localized(String chinese, String english) {
        return config().chinese() ? chinese : english;
    }

    private FormsBridge createFormsBridge() {
        if (!classAvailable("org.geysermc.cumulus.form.Form")) {
            LOGGER.info("Cumulus form API not detected; Bedrock form commands are unavailable.");
            return null;
        }
        boolean floodgateForms = bedrockDetector != null && bedrockDetector.formsAvailable();
        boolean backendGeyser = classAvailable("org.geysermc.geyser.api.GeyserApi");
        if (!floodgateForms && !backendGeyser) {
            LOGGER.info("Neither Floodgate form forwarding nor backend Geyser API is available.");
            return null;
        }
        try {
            LOGGER.info(
                    "Bedrock forms are enabled (Floodgate forwarding: {}, backend Geyser: {}).",
                    floodgateForms,
                    backendGeyser
            );
            return new GeyserForms(this);
        } catch (LinkageError | RuntimeException exception) {
            LOGGER.warn("Unable to initialize Geyser form integration.", exception);
            return null;
        }
    }

    private void openForm(ServerPlayer player, Consumer<FormsBridge> action) {
        FormsBridge currentForms = forms;
        if (currentForms == null) {
            message(
                    player,
                    "未检测到可用的 Floodgate/Geyser 表单接口，无法发送表单。",
                    "No Floodgate/Geyser form transport is available."
            );
            return;
        }
        action.accept(currentForms);
    }

    boolean sendFloodgateForm(UUID uuid, Object form) {
        return bedrockDetector != null && bedrockDetector.sendForm(uuid, form);
    }

    private void runConfiguredCommands(ServerPlayer player, Iterable<String> commands) {
        for (String configured : commands) {
            if (configured == null || configured.isBlank()) {
                continue;
            }
            String command = replacePlayer(configured, player);
            if (command.regionMatches(true, 0, "[CONSOLE]", 0, 9)) {
                executeConsoleCommand(command.substring(9).trim());
            } else if (command.regionMatches(true, 0, "[PLAYER]", 0, 8)) {
                executePlayerCommand(player, command.substring(8).trim());
            } else {
                LOGGER.warn("Ignoring command without [CONSOLE] or [PLAYER] prefix: {}", configured);
            }
        }
    }

    private String replacePlayer(String command, ServerPlayer player) {
        return command.replace("%playerName%", player.getGameProfile().name());
    }

    private static String normalizeCommand(String command) {
        if (command == null) {
            return "";
        }
        String trimmed = command.trim();
        return trimmed.startsWith("/") ? trimmed.substring(1) : trimmed;
    }

    private static boolean classAvailable(String className) {
        try {
            Class.forName(className, false, BedrockPlayerSupport.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException exception) {
            return false;
        }
    }
}
