package cc.dsnb.bedrockplayersupport.fabric;

import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TeleportRequestManager {
    private final BedrockPlayerSupport mod;
    private final Map<UUID, Request> requestsByTarget = new HashMap<>();

    public TeleportRequestManager(BedrockPlayerSupport mod) {
        this.mod = mod;
    }

    public void request(ServerPlayer requester, ServerPlayer target, Type type) {
        if (requester.getUUID().equals(target.getUUID())) {
            mod.message(requester, "不能向自己发送传送请求。", "You cannot request teleportation to yourself.");
            return;
        }
        long expiresAt = System.currentTimeMillis()
                + Math.max(5, mod.config().teleport.requestTimeoutSeconds) * 1000L;
        requestsByTarget.put(target.getUUID(), new Request(requester.getUUID(), type, expiresAt));
        mod.message(
                requester,
                "已向 " + target.getGameProfile().name() + " 发送传送请求。",
                "Teleport request sent to " + target.getGameProfile().name() + "."
        );
        if (mod.formsAvailable() && mod.isBedrock(target)) {
            mod.forms().openIncomingTeleportForm(
                    requester.getGameProfile().name(),
                    target,
                    type,
                    false
            );
        } else {
            mod.message(
                    target,
                    requester.getGameProfile().name()
                            + " 向你发送了传送请求。使用 /bpsaccept 接受，/bpsdeny 拒绝。",
                    requester.getGameProfile().name()
                            + " sent you a teleport request. Use /bpsaccept or /bpsdeny."
            );
        }
    }

    public void accept(ServerPlayer target) {
        Request request = validRequest(target);
        if (request == null) {
            return;
        }
        ServerPlayer requester = mod.server().getPlayerList().getPlayer(request.requester());
        if (requester == null) {
            mod.message(target, "请求玩家已离线。", "The requesting player is offline.");
            return;
        }
        if (request.type() == Type.TPA) {
            mod.teleport(requester, DataStore.SavedLocation.from(target, "target", false));
        } else {
            mod.teleport(target, DataStore.SavedLocation.from(requester, "requester", false));
        }
        mod.message(target, "已接受传送请求。", "Teleport request accepted.");
        mod.message(requester, "传送请求已被接受。", "Your teleport request was accepted.");
    }

    public void deny(ServerPlayer target) {
        Request request = requestsByTarget.remove(target.getUUID());
        if (request == null) {
            mod.message(target, "当前没有待处理的传送请求。", "You have no pending teleport request.");
            return;
        }
        ServerPlayer requester = mod.server().getPlayerList().getPlayer(request.requester());
        if (requester != null) {
            mod.message(requester, "对方拒绝了传送请求。", "Your teleport request was denied.");
        }
        mod.message(target, "已拒绝传送请求。", "Teleport request denied.");
    }

    public void clear(UUID playerUuid) {
        requestsByTarget.remove(playerUuid);
        requestsByTarget.entrySet().removeIf(entry -> entry.getValue().requester().equals(playerUuid));
    }

    private Request validRequest(ServerPlayer target) {
        Request request = requestsByTarget.remove(target.getUUID());
        if (request == null) {
            mod.message(target, "当前没有待处理的传送请求。", "You have no pending teleport request.");
            return null;
        }
        if (request.expiresAt() < System.currentTimeMillis()) {
            mod.message(target, "传送请求已过期。", "The teleport request has expired.");
            return null;
        }
        return request;
    }

    public enum Type {
        TPA,
        TPA_HERE
    }

    private record Request(UUID requester, Type type, long expiresAt) {
    }
}
