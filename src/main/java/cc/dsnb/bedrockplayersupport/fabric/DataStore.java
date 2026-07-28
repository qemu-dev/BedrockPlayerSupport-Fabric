package cc.dsnb.bedrockplayersupport.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class DataStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private StoredData data;

    public DataStore(Path directory) {
        this.file = directory.resolve("data.json");
        this.data = load();
    }

    public synchronized boolean setHome(
            ServerPlayer player,
            String requestedName,
            boolean publicHome,
            int maximumHomes
    ) {
        String key = normalize(requestedName);
        if (key.isBlank()) {
            return false;
        }
        PlayerHomes playerHomes = data.players.computeIfAbsent(
                player.getStringUUID(),
                ignored -> new PlayerHomes()
        );
        playerHomes.playerName = player.getGameProfile().name();
        if (!playerHomes.homes.containsKey(key) && playerHomes.homes.size() >= maximumHomes) {
            return false;
        }
        playerHomes.homes.put(key, SavedLocation.from(player, requestedName.trim(), publicHome));
        save();
        return true;
    }

    public synchronized List<NamedLocation> homes(UUID playerUuid) {
        PlayerHomes playerHomes = data.players.get(playerUuid.toString());
        if (playerHomes == null) {
            return List.of();
        }
        return playerHomes.homes.values().stream()
                .map(location -> new NamedLocation(location.name, location))
                .toList();
    }

    public synchronized boolean deleteHome(UUID playerUuid, String name) {
        PlayerHomes playerHomes = data.players.get(playerUuid.toString());
        if (playerHomes == null) {
            return false;
        }
        boolean removed = playerHomes.homes.remove(normalize(name)) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    public synchronized boolean toggleHomePublic(UUID playerUuid, String name) {
        PlayerHomes playerHomes = data.players.get(playerUuid.toString());
        if (playerHomes == null) {
            return false;
        }
        SavedLocation location = playerHomes.homes.get(normalize(name));
        if (location == null) {
            return false;
        }
        location.publicHome = !location.publicHome;
        save();
        return location.publicHome;
    }

    public synchronized List<PublicHome> publicHomes() {
        List<PublicHome> result = new ArrayList<>();
        data.players.forEach((uuid, playerHomes) -> playerHomes.homes.values().stream()
                .filter(location -> location.publicHome)
                .forEach(location -> result.add(new PublicHome(
                        playerHomes.playerName,
                        location.name,
                        location
                ))));
        return result;
    }

    public synchronized void setWarp(String requestedName, ServerPlayer player) {
        String key = normalize(requestedName);
        data.warps.put(key, SavedLocation.from(player, requestedName.trim(), true));
        save();
    }

    public synchronized boolean deleteWarp(String name) {
        boolean removed = data.warps.remove(normalize(name)) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    public synchronized List<NamedLocation> warps() {
        return data.warps.values().stream()
                .map(location -> new NamedLocation(location.name, location))
                .toList();
    }

    public synchronized void save() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to save " + file, exception);
        }
    }

    private StoredData load() {
        try {
            Files.createDirectories(file.getParent());
            if (Files.notExists(file)) {
                return new StoredData();
            }
            try (Reader reader = Files.newBufferedReader(file)) {
                StoredData loaded = GSON.fromJson(reader, StoredData.class);
                if (loaded == null) {
                    return new StoredData();
                }
                if (loaded.players == null) loaded.players = new LinkedHashMap<>();
                if (loaded.warps == null) loaded.warps = new LinkedHashMap<>();
                loaded.players.values().forEach(playerHomes -> {
                    if (playerHomes.homes == null) playerHomes.homes = new LinkedHashMap<>();
                });
                return loaded;
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load " + file, exception);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public record NamedLocation(String name, SavedLocation location) {
    }

    public record PublicHome(String ownerName, String homeName, SavedLocation location) {
    }

    private static final class StoredData {
        private Map<String, PlayerHomes> players = new LinkedHashMap<>();
        private Map<String, SavedLocation> warps = new LinkedHashMap<>();
    }

    private static final class PlayerHomes {
        private String playerName = "Unknown";
        private Map<String, SavedLocation> homes = new LinkedHashMap<>();
    }

    public static final class SavedLocation {
        public String name;
        public String world;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public boolean publicHome;

        public static SavedLocation from(
                ServerPlayer player,
                String name,
                boolean publicHome
        ) {
            SavedLocation location = new SavedLocation();
            Identifier worldId = player.level().dimension().identifier();
            location.name = name;
            location.world = worldId.toString();
            location.x = player.getX();
            location.y = player.getY();
            location.z = player.getZ();
            location.yaw = player.getYRot();
            location.pitch = player.getXRot();
            location.publicHome = publicHome;
            return location;
        }
    }
}
