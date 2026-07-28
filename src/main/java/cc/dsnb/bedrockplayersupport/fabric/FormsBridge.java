package cc.dsnb.bedrockplayersupport.fabric;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

interface FormsBridge {
    boolean isBedrock(UUID uuid);

    void openTeleportForm(ServerPlayer player);

    void openIncomingTeleportForm(
            String requesterName,
            ServerPlayer target,
            TeleportRequestManager.Type type,
            boolean huskHomesRequest
    );

    void openMessageForm(ServerPlayer player);

    void openHomeForm(ServerPlayer player);

    void openPublicHomeForm(ServerPlayer player);

    void openWarpForm(ServerPlayer player);

    void openKitForm(ServerPlayer player);

    void openMoneyForm(ServerPlayer player);

    void openPointsForm(ServerPlayer player);

    void openBackForm(ServerPlayer player);
}
