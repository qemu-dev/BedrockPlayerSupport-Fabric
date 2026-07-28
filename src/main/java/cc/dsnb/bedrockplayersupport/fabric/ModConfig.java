package cc.dsnb.bedrockplayersupport.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path DIRECTORY = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("bedrock-player-support");
    private static final Path FILE = DIRECTORY.resolve("config.json");

    public String language = "zh_CN";
    public boolean bedrockOnly = true;
    public Teleport teleport = new Teleport();
    public Homes homes = new Homes();
    public Warps warps = new Warps();
    public Features features = new Features();
    public Commands commands = new Commands();
    public Auth auth = new Auth();
    public List<String> joinCommands = new ArrayList<>();
    public List<String> quitCommands = new ArrayList<>();
    public List<Kit> kits = new ArrayList<>();

    public static ModConfig load() {
        try {
            Files.createDirectories(DIRECTORY);
            if (Files.notExists(FILE)) {
                ModConfig config = defaults();
                config.save();
                return config;
            }
            try (Reader reader = Files.newBufferedReader(FILE)) {
                ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
                if (loaded == null) {
                    loaded = defaults();
                }
                loaded.repairNulls();
                loaded.save();
                return loaded;
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load " + FILE, exception);
        }
    }

    public void save() {
        try {
            Files.createDirectories(DIRECTORY);
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to save " + FILE, exception);
        }
    }

    public boolean chinese() {
        return language != null && language.equalsIgnoreCase("zh_CN");
    }

    public static Path directory() {
        return DIRECTORY;
    }

    private static ModConfig defaults() {
        ModConfig config = new ModConfig();
        config.joinCommands.add("[CONSOLE] say Welcome Bedrock player %playerName%");
        config.quitCommands.add("[CONSOLE] say Bedrock player %playerName% left the server");
        config.kits.add(new Kit("starter", "kit starter"));
        return config;
    }

    private void repairNulls() {
        if (language == null) language = "zh_CN";
        if (teleport == null) teleport = new Teleport();
        if (homes == null) homes = new Homes();
        if (warps == null) warps = new Warps();
        if (features == null) features = new Features();
        if (commands == null) commands = new Commands();
        if (auth == null) auth = new Auth();
        if (joinCommands == null) joinCommands = new ArrayList<>();
        if (quitCommands == null) quitCommands = new ArrayList<>();
        if (kits == null) kits = new ArrayList<>();
    }

    public static final class Teleport {
        public boolean enabled = true;
        public int requestTimeoutSeconds = 60;
    }

    public static final class Homes {
        public boolean enabled = true;
        public boolean publicHomesEnabled = true;
        public int maximumPerPlayer = 10;
    }

    public static final class Warps {
        public boolean enabled = true;
    }

    public static final class Features {
        public boolean messageForm = true;
        public boolean kitForm = true;
        public boolean moneyForm = false;
        public boolean pointsForm = false;
        public boolean backAfterDeathForm = true;
        public int backFormDelayTicks = 20;
        public boolean joinCommandsEnabled = false;
        public boolean quitCommandsEnabled = false;
    }

    public static final class Commands {
        public String message = "msg %playerName% %message%";
        public String money = "pay %playerName% %amount%";
        public String points = "points pay %playerName% %amount%";
        public String tpa = "tpa %playerName%";
        public String tpaHere = "tpahere %playerName%";
        public String tpaAccept = "tpaccept";
        public String tpaDeny = "tpdecline";
        public String setHome = "sethome %name%";
        public String home = "home %name%";
        public String deleteHome = "delhome %name%";
        public String publicHome = "phome %name%";
        public String warp = "warp %name%";
    }

    public static final class Auth {
        public boolean enabled = false;
        public int delayTicks = 20;
        public List<String> consoleCommands = new ArrayList<>(List.of("forcelogin %playerName%"));
    }

    public static final class Kit {
        public String name;
        public String command;

        public Kit() {
        }

        public Kit(String name, String command) {
            this.name = name;
            this.command = command;
        }
    }
}
