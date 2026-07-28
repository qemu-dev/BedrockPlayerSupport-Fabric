package cc.dsnb.bedrockplayersupport.fabric;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.concurrent.CompletableFuture;

interface HuskHomesBridge {
    List<String> onlinePlayerNames(ServerPlayer viewer);

    CompletableFuture<List<Entry>> homes(ServerPlayer player);

    CompletableFuture<List<Entry>> publicHomes();

    CompletableFuture<List<Entry>> warps();

    record Entry(String label, String argument) {
    }
}
