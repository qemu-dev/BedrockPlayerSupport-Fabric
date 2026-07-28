package cc.dsnb.bedrockplayersupport.fabric;

import net.minecraft.world.InteractionResult;
import net.william278.huskhomes.HuskHomes;
import net.william278.huskhomes.api.BaseHuskHomesAPI;
import net.william278.huskhomes.api.FabricHuskHomesAPI;
import net.william278.huskhomes.event.ReceiveTeleportRequestCallback;
import net.william278.huskhomes.position.Home;
import net.william278.huskhomes.position.Warp;
import net.william278.huskhomes.teleport.TeleportRequest;
import net.william278.huskhomes.user.User;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Field;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

final class HuskHomesIntegration implements HuskHomesBridge {
    private final BedrockPlayerSupport mod;
    private final FabricHuskHomesAPI api;
    private final HuskHomes plugin;

    private HuskHomesIntegration(BedrockPlayerSupport mod) throws ReflectiveOperationException {
        this.mod = mod;
        this.api = FabricHuskHomesAPI.getInstance();

        Field pluginField = BaseHuskHomesAPI.class.getDeclaredField("plugin");
        pluginField.setAccessible(true);
        this.plugin = (HuskHomes) pluginField.get(api);

        ReceiveTeleportRequestCallback.EVENT.register(event -> {
            if (event.isCancelled() || event.isIgnored()) {
                return InteractionResult.PASS;
            }
            ServerPlayer recipient = api.getServerPlayerEntity(event.getRecipient());
            if (!mod.isBedrock(recipient) || !mod.formsAvailable()) {
                return InteractionResult.PASS;
            }
            TeleportRequest request = event.getRequest();
            TeleportRequestManager.Type type = request.getType() == TeleportRequest.Type.TPA
                    ? TeleportRequestManager.Type.TPA
                    : TeleportRequestManager.Type.TPA_HERE;
            mod.server().execute(() -> mod.openHuskHomesTeleportRequestForm(
                    request.getRequesterName(),
                    recipient,
                    type
            ));
            return InteractionResult.PASS;
        });
    }

    static HuskHomesBridge create(BedrockPlayerSupport mod) {
        try {
            HuskHomesBridge integration = new HuskHomesIntegration(mod);
            BedrockPlayerSupport.LOGGER.info(
                    "HuskHomes Fabric API detected; homes, warps and teleport requests will use HuskHomes."
            );
            return integration;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            BedrockPlayerSupport.LOGGER.warn("Unable to initialize HuskHomes integration.", exception);
            return null;
        }
    }

    @Override
    public List<String> onlinePlayerNames(ServerPlayer viewer) {
        return plugin.getUserList().stream()
                .filter(user -> !user.getUuid().equals(viewer.getUUID()))
                .map(User::getName)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    @Override
    public CompletableFuture<List<Entry>> homes(ServerPlayer player) {
        return api.getUserHomes(api.adaptUser(player)).thenApply(homes -> homes.stream()
                .sorted(Comparator.comparing(Home::getName, String.CASE_INSENSITIVE_ORDER))
                .map(home -> new Entry(home.getName(), home.getIdentifier()))
                .toList());
    }

    @Override
    public CompletableFuture<List<Entry>> publicHomes() {
        return api.getPublicHomes().thenApply(homes -> homes.stream()
                .sorted(Comparator.comparing(Home::getIdentifier, String.CASE_INSENSITIVE_ORDER))
                .map(home -> new Entry(
                        home.getOwner().getName() + " / " + home.getName(),
                        home.getIdentifier()
                ))
                .toList());
    }

    @Override
    public CompletableFuture<List<Entry>> warps() {
        return api.getWarps().thenApply(warps -> warps.stream()
                .sorted(Comparator.comparing(Warp::getName, String.CASE_INSENSITIVE_ORDER))
                .map(warp -> new Entry(warp.getName(), warp.getIdentifier()))
                .toList());
    }
}
