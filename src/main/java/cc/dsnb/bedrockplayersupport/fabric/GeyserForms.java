package cc.dsnb.bedrockplayersupport.fabric;

import net.minecraft.server.level.ServerPlayer;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class GeyserForms implements FormsBridge {
    private final BedrockPlayerSupport mod;

    public GeyserForms(BedrockPlayerSupport mod) {
        this.mod = mod;
    }

    @Override
    public boolean isBedrock(UUID uuid) {
        return backendConnection(uuid) != null;
    }

    @Override
    public void openTeleportForm(ServerPlayer player) {
        if (!mod.config().teleport.enabled) {
            mod.message(player, "传送表单已关闭。", "The teleport form is disabled.");
            return;
        }
        List<ServerPlayer> localTargets = mod.server().getPlayerList().getPlayers().stream()
                .filter(candidate -> !candidate.getUUID().equals(player.getUUID()))
                .toList();
        HuskHomesBridge huskHomes = mod.huskHomes();
        List<String> names = huskHomes == null
                ? localTargets.stream().map(target -> target.getGameProfile().name()).toList()
                : huskHomes.onlinePlayerNames(player);
        if (names.isEmpty()) {
            mod.message(player, "没有其他在线玩家。", "There are no other online players.");
            return;
        }
        CustomForm form = CustomForm.builder()
                .title(mod.localized("传送请求", "Teleport request"))
                .dropdown(
                        mod.localized("传送类型", "Teleport type"),
                        List.of(
                                mod.localized("传送到对方", "Teleport to player"),
                                mod.localized("邀请对方传送过来", "Teleport player here")
                        )
                )
                .dropdown(mod.localized("选择玩家", "Choose player"), names)
                .validResultHandler(response -> mod.server().execute(() -> {
                    int targetIndex = response.asDropdown(1);
                    if (targetIndex < 0 || targetIndex >= names.size()) {
                        return;
                    }
                    TeleportRequestManager.Type type = response.asDropdown(0) == 0
                            ? TeleportRequestManager.Type.TPA
                            : TeleportRequestManager.Type.TPA_HERE;
                    if (huskHomes != null) {
                        String command = type == TeleportRequestManager.Type.TPA
                                ? mod.config().commands.tpa
                                : mod.config().commands.tpaHere;
                        mod.executePlayerCommand(
                                player,
                                command.replace("%playerName%", names.get(targetIndex))
                        );
                    } else {
                        mod.teleportRequests().request(player, localTargets.get(targetIndex), type);
                    }
                }))
                .build();
        send(player.getUUID(), form);
    }

    @Override
    public void openIncomingTeleportForm(
            String requesterName,
            ServerPlayer target,
            TeleportRequestManager.Type type,
            boolean huskHomesRequest
    ) {
        String content = type == TeleportRequestManager.Type.TPA
                ? mod.localized(
                        requesterName + " 请求传送到你的位置。",
                        requesterName + " wants to teleport to you."
                )
                : mod.localized(
                        requesterName + " 邀请你传送到其位置。",
                        requesterName + " wants you to teleport to them."
                );
        ModalForm form = ModalForm.builder()
                .title(mod.localized("收到传送请求", "Teleport request received"))
                .content(content)
                .button1(mod.localized("接受", "Accept"))
                .button2(mod.localized("拒绝", "Deny"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    if (huskHomesRequest) {
                        mod.executePlayerCommand(
                                target,
                                response.clickedButtonId() == 0
                                        ? mod.config().commands.tpaAccept
                                        : mod.config().commands.tpaDeny
                        );
                    } else if (response.clickedButtonId() == 0) {
                        mod.teleportRequests().accept(target);
                    } else {
                        mod.teleportRequests().deny(target);
                    }
                }))
                .build();
        send(target.getUUID(), form);
    }

    @Override
    public void openMessageForm(ServerPlayer player) {
        if (!mod.config().features.messageForm) {
            mod.message(player, "消息表单已关闭。", "The message form is disabled.");
            return;
        }
        List<ServerPlayer> targets = otherPlayers(player);
        if (targets.isEmpty()) {
            mod.message(player, "没有其他在线玩家。", "There are no other online players.");
            return;
        }
        CustomForm form = CustomForm.builder()
                .title(mod.localized("发送私聊消息", "Send private message"))
                .dropdown(
                        mod.localized("选择玩家", "Choose player"),
                        targets.stream().map(target -> target.getGameProfile().name()).toList()
                )
                .input(mod.localized("消息内容", "Message"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    int targetIndex = response.asDropdown(0);
                    String message = clean(response.asInput(1));
                    if (targetIndex < 0 || targetIndex >= targets.size() || message.isBlank()) {
                        return;
                    }
                    String command = mod.config().commands.message
                            .replace("%playerName%", targets.get(targetIndex).getGameProfile().name())
                            .replace("%message%", message);
                    mod.executePlayerCommand(player, command);
                }))
                .build();
        send(player.getUUID(), form);
    }

    @Override
    public void openHomeForm(ServerPlayer player) {
        if (!mod.config().homes.enabled) {
            mod.message(player, "Home 功能已关闭。", "Homes are disabled.");
            return;
        }
        HuskHomesBridge huskHomes = mod.huskHomes();
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(mod.localized("Home 管理", "Home manager"))
                .button(mod.localized("设置当前位置为 Home", "Set home here"))
                .button(mod.localized("传送到 Home", "Go to home"))
                .button(mod.localized("删除 Home", "Delete home"));
        if (huskHomes == null) {
            builder.button(mod.localized("切换公开状态", "Toggle public status"));
        }
        SimpleForm form = builder
                .validResultHandler(response -> mod.server().execute(() -> {
                    switch (response.clickedButtonId()) {
                        case 0 -> openSetHomeForm(player);
                        case 1 -> openHomeList(player, HomeAction.TELEPORT);
                        case 2 -> openHomeList(player, HomeAction.DELETE);
                        case 3 -> openHomeList(player, HomeAction.TOGGLE_PUBLIC);
                        default -> {
                        }
                    }
                }))
                .build();
        send(player.getUUID(), form);
    }

    @Override
    public void openPublicHomeForm(ServerPlayer player) {
        if (!mod.config().homes.publicHomesEnabled) {
            mod.message(player, "公共 Home 功能已关闭。", "Public homes are disabled.");
            return;
        }
        HuskHomesBridge huskHomes = mod.huskHomes();
        if (huskHomes != null) {
            openCommandList(
                    player,
                    mod.localized("公共 Home", "Public homes"),
                    huskHomes.publicHomes(),
                    mod.config().commands.publicHome,
                    "当前没有公开 Home。",
                    "There are no public homes."
            );
            return;
        }
        List<DataStore.PublicHome> homes = mod.dataStore().publicHomes();
        if (homes.isEmpty()) {
            mod.message(player, "当前没有公开 Home。", "There are no public homes.");
            return;
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(mod.localized("公共 Home", "Public homes"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    int index = response.clickedButtonId();
                    if (index >= 0 && index < homes.size()) {
                        mod.teleport(player, homes.get(index).location());
                    }
                }));
        homes.forEach(home -> builder.button(home.ownerName() + " / " + home.homeName()));
        send(player.getUUID(), builder.build());
    }

    @Override
    public void openWarpForm(ServerPlayer player) {
        if (!mod.config().warps.enabled) {
            mod.message(player, "Warp 功能已关闭。", "Warps are disabled.");
            return;
        }
        HuskHomesBridge huskHomes = mod.huskHomes();
        if (huskHomes != null) {
            openCommandList(
                    player,
                    mod.localized("传送点", "Warps"),
                    huskHomes.warps(),
                    mod.config().commands.warp,
                    "管理员尚未设置 Warp。",
                    "No warps have been configured."
            );
            return;
        }
        List<DataStore.NamedLocation> warps = mod.dataStore().warps();
        if (warps.isEmpty()) {
            mod.message(player, "管理员尚未设置 Warp。", "No warps have been configured.");
            return;
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(mod.localized("传送点", "Warps"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    int index = response.clickedButtonId();
                    if (index >= 0 && index < warps.size()) {
                        mod.teleport(player, warps.get(index).location());
                    }
                }));
        warps.forEach(warp -> builder.button(warp.name()));
        send(player.getUUID(), builder.build());
    }

    @Override
    public void openKitForm(ServerPlayer player) {
        if (!mod.config().features.kitForm) {
            mod.message(player, "礼包表单已关闭。", "The kit form is disabled.");
            return;
        }
        List<ModConfig.Kit> kits = mod.config().kits.stream()
                .filter(kit -> kit != null && kit.name != null && kit.command != null)
                .toList();
        if (kits.isEmpty()) {
            mod.message(player, "配置中没有礼包。", "No kits are configured.");
            return;
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(mod.localized("礼包", "Kits"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    int index = response.clickedButtonId();
                    if (index >= 0 && index < kits.size()) {
                        mod.executePlayerCommand(player, kits.get(index).command);
                    }
                }));
        kits.forEach(kit -> builder.button(kit.name));
        send(player.getUUID(), builder.build());
    }

    @Override
    public void openMoneyForm(ServerPlayer player) {
        if (!mod.config().features.moneyForm) {
            mod.message(player, "经济支付表单已关闭。", "The money form is disabled.");
            return;
        }
        openPaymentForm(
                player,
                mod.localized("经济支付", "Money payment"),
                mod.config().commands.money
        );
    }

    @Override
    public void openPointsForm(ServerPlayer player) {
        if (!mod.config().features.pointsForm) {
            mod.message(player, "点券支付表单已关闭。", "The points form is disabled.");
            return;
        }
        openPaymentForm(
                player,
                mod.localized("点券支付", "Points payment"),
                mod.config().commands.points
        );
    }

    @Override
    public void openBackForm(ServerPlayer player) {
        ModalForm form = ModalForm.builder()
                .title(mod.localized("返回死亡位置", "Return to death location"))
                .content(mod.localized("是否返回上一次死亡位置？", "Return to your last death location?"))
                .button1(mod.localized("返回", "Return"))
                .button2(mod.localized("取消", "Cancel"))
                .validResultHandler(response -> {
                    if (response.clickedButtonId() == 0) {
                        mod.server().execute(() -> mod.teleportToDeath(player));
                    }
                })
                .build();
        send(player.getUUID(), form);
    }

    private void openSetHomeForm(ServerPlayer player) {
        CustomForm form = CustomForm.builder()
                .title(mod.localized("设置 Home", "Set home"))
                .input(mod.localized("Home 名称", "Home name"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    String name = clean(response.asInput(0));
                    if (name.isBlank()) {
                        mod.message(player, "请输入有效的 Home 名称。", "Enter a valid home name.");
                        return;
                    }
                    if (mod.huskHomes() != null) {
                        mod.executePlayerCommand(
                                player,
                                mod.config().commands.setHome.replace("%name%", name)
                        );
                        return;
                    }
                    boolean saved = mod.dataStore().setHome(
                            player,
                            name,
                            false,
                            Math.max(1, mod.config().homes.maximumPerPlayer)
                    );
                    if (saved) {
                        mod.message(player, "Home 已保存。", "Home saved.");
                    } else {
                        mod.message(player, "名称无效或已达到 Home 数量上限。", "Invalid name or home limit reached.");
                    }
                }))
                .build();
        send(player.getUUID(), form);
    }

    private void openHomeList(ServerPlayer player, HomeAction action) {
        HuskHomesBridge huskHomes = mod.huskHomes();
        if (huskHomes != null) {
            String command = action == HomeAction.DELETE
                    ? mod.config().commands.deleteHome
                    : mod.config().commands.home;
            String title = action == HomeAction.DELETE
                    ? mod.localized("删除 Home", "Delete home")
                    : mod.localized("选择 Home", "Choose home");
            openCommandList(
                    player,
                    title,
                    huskHomes.homes(player),
                    command,
                    "你还没有 Home。",
                    "You do not have any homes."
            );
            return;
        }
        List<DataStore.NamedLocation> homes = mod.dataStore().homes(player.getUUID());
        if (homes.isEmpty()) {
            mod.message(player, "你还没有 Home。", "You do not have any homes.");
            return;
        }
        String title = switch (action) {
            case TELEPORT -> mod.localized("选择 Home", "Choose home");
            case DELETE -> mod.localized("删除 Home", "Delete home");
            case TOGGLE_PUBLIC -> mod.localized("切换公开状态", "Toggle public status");
        };
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(title)
                .validResultHandler(response -> mod.server().execute(() -> {
                    int index = response.clickedButtonId();
                    if (index < 0 || index >= homes.size()) {
                        return;
                    }
                    DataStore.NamedLocation selected = homes.get(index);
                    switch (action) {
                        case TELEPORT -> mod.teleport(player, selected.location());
                        case DELETE -> {
                            mod.dataStore().deleteHome(player.getUUID(), selected.name());
                            mod.message(player, "Home 已删除。", "Home deleted.");
                        }
                        case TOGGLE_PUBLIC -> {
                            boolean publicHome =
                                    mod.dataStore().toggleHomePublic(player.getUUID(), selected.name());
                            mod.message(
                                    player,
                                    publicHome ? "Home 已设为公开。" : "Home 已设为私有。",
                                    publicHome ? "Home is now public." : "Home is now private."
                            );
                        }
                    }
                }));
        homes.forEach(home -> builder.button(
                home.name() + (home.location().publicHome
                        ? mod.localized(" [公开]", " [public]")
                        : "")
        ));
        send(player.getUUID(), builder.build());
    }

    private void openCommandList(
            ServerPlayer player,
            String title,
            CompletableFuture<List<HuskHomesBridge.Entry>> entriesFuture,
            String commandTemplate,
            String emptyChinese,
            String emptyEnglish
    ) {
        entriesFuture.whenComplete((entries, error) -> mod.server().execute(() -> {
            if (player.hasDisconnected()) {
                return;
            }
            if (error != null) {
                BedrockPlayerSupport.LOGGER.warn("Unable to load data from HuskHomes.", error);
                mod.message(player, "无法读取 HuskHomes 数据。", "Unable to load HuskHomes data.");
                return;
            }
            if (entries == null || entries.isEmpty()) {
                mod.message(player, emptyChinese, emptyEnglish);
                return;
            }
            SimpleForm.Builder builder = SimpleForm.builder()
                    .title(title)
                    .validResultHandler(response -> mod.server().execute(() -> {
                        int index = response.clickedButtonId();
                        if (index < 0 || index >= entries.size()) {
                            return;
                        }
                        mod.executePlayerCommand(
                                player,
                                commandTemplate.replace("%name%", entries.get(index).argument())
                        );
                    }));
            entries.forEach(entry -> builder.button(entry.label()));
            send(player.getUUID(), builder.build());
        }));
    }

    private void openPaymentForm(ServerPlayer player, String title, String commandTemplate) {
        List<ServerPlayer> targets = otherPlayers(player);
        if (targets.isEmpty()) {
            mod.message(player, "没有其他在线玩家。", "There are no other online players.");
            return;
        }
        CustomForm form = CustomForm.builder()
                .title(title)
                .dropdown(
                        mod.localized("选择玩家", "Choose player"),
                        targets.stream().map(target -> target.getGameProfile().name()).toList()
                )
                .input(mod.localized("金额", "Amount"))
                .validResultHandler(response -> mod.server().execute(() -> {
                    int targetIndex = response.asDropdown(0);
                    String amount = clean(response.asInput(1));
                    if (targetIndex < 0 || targetIndex >= targets.size() || !validAmount(amount)) {
                        mod.message(player, "请输入有效的正数金额。", "Enter a valid positive amount.");
                        return;
                    }
                    String command = commandTemplate
                            .replace("%playerName%", targets.get(targetIndex).getGameProfile().name())
                            .replace("%amount%", amount);
                    mod.executePlayerCommand(player, command);
                }))
                .build();
        send(player.getUUID(), form);
    }

    private List<ServerPlayer> otherPlayers(ServerPlayer player) {
        return mod.server().getPlayerList().getPlayers().stream()
                .filter(candidate -> !candidate.getUUID().equals(player.getUUID()))
                .toList();
    }

    private void send(UUID uuid, Form form) {
        if (mod.sendFloodgateForm(uuid, form)) {
            return;
        }
        Object connection = backendConnection(uuid);
        if (connection == null) {
            BedrockPlayerSupport.LOGGER.debug("No form transport is available for player {}", uuid);
            return;
        }
        try {
            Class<?> connectionApi = Class.forName(
                    "org.geysermc.geyser.api.connection.GeyserConnection"
            );
            Method sendForm = connectionApi.getMethod("sendForm", Form.class);
            sendForm.invoke(connection, form);
        } catch (ClassNotFoundException | IllegalAccessException | InvocationTargetException | NoSuchMethodException
                 | LinkageError | RuntimeException exception) {
            BedrockPlayerSupport.LOGGER.debug("Backend Geyser form delivery failed", exception);
        }
    }

    private Object backendConnection(UUID uuid) {
        try {
            Class<?> apiClass = Class.forName("org.geysermc.geyser.api.GeyserApi");
            Object api = apiClass.getMethod("api").invoke(null);
            if (api == null) {
                return null;
            }
            return apiClass.getMethod("connectionByUuid", UUID.class).invoke(api, uuid);
        } catch (ClassNotFoundException | IllegalAccessException | InvocationTargetException
                 | NoSuchMethodException | LinkageError | RuntimeException exception) {
            BedrockPlayerSupport.LOGGER.debug("Backend Geyser API is not ready", exception);
            return null;
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean validAmount(String amount) {
        if (!amount.matches("[0-9]+(?:\\.[0-9]{1,2})?")) {
            return false;
        }
        try {
            return Double.parseDouble(amount) > 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private enum HomeAction {
        TELEPORT,
        DELETE,
        TOGGLE_PUBLIC
    }
}
