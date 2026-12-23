package de.Z7534.stonesit.listener;

import de.Z7534.stonesit.config.StoneSitConfig;
import de.Z7534.stonesit.manager.CrawlManager;
import de.Z7534.stonesit.util.EnvironmentUtil;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityToggleSwimEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

import java.util.Locale;

public final class CrawlListener implements Listener {

    private final StoneSitConfig config;
    private final CrawlManager crawlManager;

    public CrawlListener(StoneSitConfig config, CrawlManager crawlManager) {
        this.config = config;
        this.crawlManager = crawlManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityToggleSwim(EntityToggleSwimEvent event) {
        if (event.getEntity() instanceof Player player && !event.isSwimming() && crawlManager.isCrawling(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!crawlManager.isCrawling(player)) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()
                || !from.getWorld().equals(to.getWorld())) {
            crawlManager.updateCrawlPosition(player, to);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) {
            return;
        }
        Player player = event.getPlayer();
        if (crawlManager.isCrawling(player) && config.isGetUpSneak()) {
            crawlManager.stopCrawl(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && crawlManager.isCrawling(player) && config.isGetUpDamage()) {
            crawlManager.stopCrawl(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!crawlManager.isCrawling(player)) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked != null) {
            crawlManager.refreshBarrierIfMatches(player, clicked.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (crawlManager.isCrawling(event.getPlayer())) {
            crawlManager.stopCrawl(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        if (crawlManager.isCrawling(event.getPlayer())) {
            crawlManager.stopCrawl(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (crawlManager.isCrawling(event.getEntity())) {
            crawlManager.stopCrawl(event.getEntity());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (crawlManager.isCrawling(event.getPlayer())) {
            crawlManager.stopCrawl(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (event.getNewGameMode() == GameMode.SPECTATOR && crawlManager.isCrawling(event.getPlayer())) {
            crawlManager.stopCrawl(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityMount(EntityMountEvent event) {
        if (event.getEntity() instanceof Player player && crawlManager.isCrawling(player)) {
            crawlManager.stopCrawl(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!crawlManager.isCrawling(player)) {
            return;
        }
        if (EnvironmentUtil.hasPermission(player, "stonesit.bypass.command", "stonesit.bypass.*", "GSit.Bypass.Command", "GSit.Bypass.*")) {
            return;
        }
        String raw = event.getMessage().trim();
        if (raw.startsWith("/")) {
            raw = raw.substring(1);
        }
        String baseCmd = raw.split("\\s+")[0].toLowerCase(Locale.ROOT);
        int colonIdx = baseCmd.indexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < baseCmd.length()) {
            baseCmd = baseCmd.substring(colonIdx + 1);
        }
        if (config.getCommandBlacklist().contains(baseCmd)) {
            event.setCancelled(true);
            config.sendMessage(player, "action-blocked-error");
        }
    }
}
