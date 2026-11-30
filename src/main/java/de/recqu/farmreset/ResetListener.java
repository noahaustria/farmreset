package de.recqu.farmreset;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class ResetListener implements Listener {

    private final FarmResetPlugin plugin;

    public ResetListener(FarmResetPlugin plugin) {
        this.plugin = plugin;
    }

    /** Waehrend des Resets (ein paar Sekunden) niemanden auf den Server lassen, wenn alle gekickt werden. */
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (plugin.isResetting() && plugin.isKickAll()) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, plugin.kickMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.showBar(p);

        if (!plugin.isFarmWorld(p.getWorld())) return;

        if (plugin.isResetting()) {
            p.kick(plugin.kickMessage());
            return;
        }

        // Spieler hat sich vor einem Reset in der Farmwelt ausgeloggt -> sicher zum Spawn der neuen Welt
        Integer stored = p.getPersistentDataContainer().get(plugin.getEpochKey(), PersistentDataType.INTEGER);
        boolean stale = stored == null ? plugin.getResetCounter() > 0 : stored != plugin.getResetCounter();
        if (stale) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) {
                    p.teleport(plugin.safeSpawn(p.getWorld()));
                }
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (plugin.isFarmWorld(p.getWorld())) {
            PersistentDataContainer pdc = p.getPersistentDataContainer();
            pdc.set(plugin.getEpochKey(), PersistentDataType.INTEGER, plugin.getResetCounter());
        }
    }

    /** Waehrend des Resets niemand in die Farmwelt teleportieren (auch nicht per Portal). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Location to = e.getTo();
        if (plugin.isResetting() && to != null && plugin.isFarmWorld(to.getWorld())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(plugin.msg("farm-closed",
                    "<red>Farm wird zur\u00fcckgesetzt, probiere es sp\u00e4ter erneut"));
        }
    }
}
