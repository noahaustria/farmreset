package de.recqu.farmreset;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class FarmResetPlugin extends JavaPlugin {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private volatile boolean resetting = false;
    private boolean resetAllowed = true;

    private String worldName;
    private World.Environment environment;
    private ZoneId zone;
    private DayOfWeek day;
    private LocalTime time;
    private boolean kickAll;

    private ZonedDateTime nextReset;
    private BossBar bar;
    private BukkitTask ticker;

    private File dataFile;
    private YamlConfiguration data;
    private int resetCounter;
    private NamespacedKey epochKey;

    // ------------------------------------------------------------------ Lifecycle

    @Override
    public void onEnable() {
        saveDefaultConfig();
        epochKey = new NamespacedKey(this, "reset_epoch");

        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        resetCounter = data.getInt("reset-counter", 0);

        loadSettings();

        getCommand("resetfarm").setExecutor(new ResetCommand(this));
        getServer().getPluginManager().registerEvents(new ResetListener(this), this);

        nextReset = computeNext(ZonedDateTime.now(zone));

        if (getConfig().getBoolean("bossbar.enabled", true)) {
            bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showBossBar(bar);
            }
        }

        ticker = Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);

        // Erst nach dem kompletten Serverstart: Welt laden/erstellen + verpassten Reset nachholen
        Bukkit.getScheduler().runTask(this, () -> {
            if (resetAllowed && Bukkit.getWorld(worldName) == null) {
                createFarmWorld();
            }
            ZonedDateTime now = ZonedDateTime.now(zone);
            long prev = previousSlot(now).toEpochSecond();
            long last = data.getLong("last-slot", -1L);
            if (last < 0) {
                data.set("last-slot", prev);
                saveData();
            } else if (last < prev) {
                data.set("last-slot", prev);
                saveData();
                if (getConfig().getBoolean("catch-up-missed-reset", true) && resetAllowed) {
                    getLogger().info("Geplanter Reset wurde verpasst - wird jetzt nachgeholt.");
                    startReset();
                }
            }
        });

        getLogger().info("FarmReset aktiv. Welt: " + worldName + " | naechster Reset: " + nextReset);
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.cancel();
        if (bar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(bar);
            }
        }
        saveData();
    }

    private void loadSettings() {
        FileConfiguration c = getConfig();
        worldName = c.getString("world", "farmwelt").trim();

        try {
            environment = World.Environment.valueOf(c.getString("environment", "NORMAL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            getLogger().warning("Ungueltige 'environment' in config.yml - nutze NORMAL.");
            environment = World.Environment.NORMAL;
        }
        try {
            zone = ZoneId.of(c.getString("timezone", "Europe/Berlin"));
        } catch (Exception e) {
            getLogger().warning("Ungueltige 'timezone' in config.yml - nutze Europe/Berlin.");
            zone = ZoneId.of("Europe/Berlin");
        }
        try {
            day = DayOfWeek.valueOf(c.getString("reset-day", "FRIDAY").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            getLogger().warning("Ungueltiger 'reset-day' in config.yml - nutze FRIDAY.");
            day = DayOfWeek.FRIDAY;
        }
        try {
            time = LocalTime.parse(c.getString("reset-time", "12:00"));
        } catch (Exception e) {
            getLogger().warning("Ungueltige 'reset-time' in config.yml - nutze 12:00.");
            time = LocalTime.of(12, 0);
        }
        kickAll = !"FARMWORLD".equalsIgnoreCase(c.getString("kick-scope", "ALL"));

        resetAllowed = true;
        if (!worldName.matches("[A-Za-z0-9_.\\-]+")) {
            getLogger().severe("Ungueltiger Weltname '" + worldName + "' - Reset deaktiviert.");
            resetAllowed = false;
        } else if (worldName.equalsIgnoreCase(Bukkit.getWorlds().get(0).getName())) {
            getLogger().severe("Die Farmwelt darf NICHT die Hauptwelt des Servers sein - Reset deaktiviert!");
            resetAllowed = false;
        }
    }

    // ------------------------------------------------------------------ Zeitplan

    private ZonedDateTime computeNext(ZonedDateTime now) {
        ZonedDateTime cand = now.with(TemporalAdjusters.nextOrSame(day)).with(time);
        if (!cand.isAfter(now)) cand = cand.plusWeeks(1);
        return cand;
    }

    private ZonedDateTime previousSlot(ZonedDateTime now) {
        ZonedDateTime cand = now.with(TemporalAdjusters.previousOrSame(day)).with(time);
        if (cand.isAfter(now)) cand = cand.minusWeeks(1);
        return cand;
    }

    private void tick() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        if (!resetting && !now.isBefore(nextReset)) {
            data.set("last-slot", nextReset.toEpochSecond());
            saveData();
            nextReset = computeNext(now);
            getLogger().info("Geplanter Reset startet. Naechster Reset: " + nextReset);
            startReset();
        }
        updateBar(now);
    }

    // ------------------------------------------------------------------ Bossbar

    private void updateBar(ZonedDateTime now) {
        if (bar == null) return;
        if (resetting) {
            bar.name(msg("bossbar-resetting", "<red>Farmwelt wird gerade zur\u00fcckgesetzt ..."));
            bar.progress(1f);
            bar.color(BossBar.Color.RED);
            return;
        }
        long secs = Math.max(0, Duration.between(now, nextReset).getSeconds());
        String text = getConfig().getString("messages.bossbar",
                "<gold>Farmwelt wird in <yellow>{time}</yellow> zur\u00fcckgesetzt")
                .replace("{time}", formatTime(secs));
        bar.name(MM.deserialize(text));
        bar.progress((float) Math.min(1.0, Math.max(0.0, secs / (7.0 * 86400.0))));
        bar.color(secs < 3600 ? BossBar.Color.RED : secs < 86400 ? BossBar.Color.YELLOW : BossBar.Color.GREEN);
    }

    static String formatTime(long s) {
        long days = s / 86400;
        long hours = (s % 86400) / 3600;
        long mins = (s % 3600) / 60;
        long secs = s % 60;
        if (days >= 1) {
            return days + (days == 1 ? " Tag" : " Tagen");
        }
        if (hours >= 1) {
            String r = hours + (hours == 1 ? " Stunde" : " Stunden");
            if (mins > 0) r += " und " + mins + (mins == 1 ? " Minute" : " Minuten");
            return r;
        }
        if (mins >= 1) {
            return mins + (mins == 1 ? " Minute" : " Minuten");
        }
        return secs + (secs == 1 ? " Sekunde" : " Sekunden");
    }

    public void showBar(Player p) {
        if (bar != null) p.showBossBar(bar);
    }

    // ------------------------------------------------------------------ Reset

    /** Startet den Reset. Muss im Haupt-Thread aufgerufen werden. */
    public boolean startReset() {
        if (resetting || !resetAllowed) return false;
        resetting = true;
        updateBar(ZonedDateTime.now(zone));

        World farm = Bukkit.getWorld(worldName);
        Component kick = kickMessage();
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            if (kickAll || (farm != null && p.getWorld().equals(farm))) {
                p.kick(kick);
            }
        }
        Bukkit.getScheduler().runTaskLater(this, () -> finishReset(0), 40L);
        return true;
    }

    private void finishReset(int attempt) {
        World world = Bukkit.getWorld(worldName);
        File folder;

        if (world != null) {
            List<Player> left = new ArrayList<>(world.getPlayers());
            if (!left.isEmpty()) {
                if (attempt < 5) {
                    for (Player p : left) p.kick(kickMessage());
                    Bukkit.getScheduler().runTaskLater(this, () -> finishReset(attempt + 1), 20L);
                    return;
                }
                Location fallback = Bukkit.getWorlds().get(0).getSpawnLocation();
                for (Player p : left) p.teleport(fallback);
            }
            folder = world.getWorldFolder();
            if (!Bukkit.unloadWorld(world, false)) {
                getLogger().severe("Farmwelt konnte nicht entladen werden - Reset abgebrochen!");
                resetting = false;
                return;
            }
        } else {
            folder = new File(Bukkit.getWorldContainer(), worldName);
        }

        final Path target = folder.toPath().toAbsolutePath().normalize();
        final Path container = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        if (!target.startsWith(container) || target.equals(container)) {
            getLogger().severe("Unsicherer Weltpfad (" + target + ") - Loeschen abgebrochen!");
            resetting = false;
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            boolean ok = deleteWithRetry(target);
            Bukkit.getScheduler().runTask(this, () -> recreate(ok));
        });
    }

    private boolean deleteWithRetry(Path path) {
        for (int i = 0; i < 5; i++) {
            try {
                if (Files.exists(path)) deleteRecursive(path);
            } catch (IOException e) {
                getLogger().warning("Loeschen fehlgeschlagen (Versuch " + (i + 1) + "): " + e.getMessage());
            }
            if (!Files.exists(path)) return true;
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return !Files.exists(path);
    }

    private static void deleteRecursive(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void recreate(boolean deletedOk) {
        if (!deletedOk) {
            getLogger().severe("Der Weltordner konnte nicht komplett geloescht werden (Datei gesperrt?).");
        }
        World w = createFarmWorld();
        if (w == null) {
            getLogger().severe("Neue Farmwelt konnte NICHT erstellt werden!");
        } else {
            resetCounter++;
            data.set("reset-counter", resetCounter);
            saveData();

            for (String cmd : getConfig().getStringList("after-reset-commands")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{world}", worldName));
            }
            getLogger().info("Farmwelt '" + worldName + "' wurde zurueckgesetzt und ist wieder offen.");
        }
        resetting = false;
        updateBar(ZonedDateTime.now(zone));
    }

    private World createFarmWorld() {
        WorldCreator wc = new WorldCreator(worldName).environment(environment);
        wc.generateStructures(getConfig().getBoolean("generate-structures", true));
        String seed = getConfig().getString("seed", "");
        if (seed != null && !seed.isBlank()) {
            try {
                wc.seed(Long.parseLong(seed.trim()));
            } catch (NumberFormatException e) {
                wc.seed(seed.trim().hashCode());
            }
        }
        return wc.createWorld();
    }

    // ------------------------------------------------------------------ Helfer

    public Location safeSpawn(World world) {
        Location spawn = world.getSpawnLocation();
        if (world.getEnvironment() == World.Environment.NORMAL) {
            return world.getHighestBlockAt(spawn).getLocation().add(0.5, 1, 0.5);
        }
        return spawn;
    }

    public boolean isFarmWorld(World w) {
        return w != null && w.getName().equalsIgnoreCase(worldName);
    }

    public boolean isResetting() { return resetting; }
    public boolean isResetAllowed() { return resetAllowed; }
    public boolean isKickAll() { return kickAll; }
    public int getResetCounter() { return resetCounter; }
    public NamespacedKey getEpochKey() { return epochKey; }

    public Component kickMessage() {
        return msg("kick", "<red>Farm wird zur\u00fcckgesetzt, probiere es sp\u00e4ter erneut");
    }

    public Component msg(String key, String def) {
        return MM.deserialize(getConfig().getString("messages." + key, def));
    }

    private void saveData() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("data.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }
}
