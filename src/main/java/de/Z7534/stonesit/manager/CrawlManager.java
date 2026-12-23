package de.Z7534.stonesit.manager;

import de.Z7534.stonesit.Stonesit;
import de.Z7534.stonesit.config.StoneSitConfig;
import de.Z7534.stonesit.model.StopReason;
import de.Z7534.stonesit.util.EnvironmentUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Verwaltet das Kriechen (/crawl) ueber clientseitige Fake-Barrier-Bloecke
 * sowie erzwungene Swimming-Pose (1-Block-Tunnel-tauglich).
 */
public final class CrawlManager {

    private static final BlockData BARRIER_DATA = Material.BARRIER.createBlockData();

    private final Stonesit plugin;
    private final StoneSitConfig config;
    private final SitManager sitManager;
    private final EnvironmentUtil environmentUtil;

    private final Map<UUID, CrawlSession> activeCrawls = new ConcurrentHashMap<>();
    private BukkitTask syncTask;

    public CrawlManager(Stonesit plugin, StoneSitConfig config, SitManager sitManager, EnvironmentUtil environmentUtil) {
        this.plugin = plugin;
        this.config = config;
        this.sitManager = sitManager;
        this.environmentUtil = environmentUtil;
    }

    public boolean isCrawling(Player player) {
        return player != null && activeCrawls.containsKey(player.getUniqueId());
    }

    public boolean startCrawl(Player player) {
        if (player == null || !player.isValid() || !player.isOnline()) {
            return false;
        }
        if (isCrawling(player)) {
            return true;
        }

        // Andere Sitz-/Pose-Zustaende sauber beenden
        sitManager.stopAllForPlayer(player, StopReason.SWITCH);

        CrawlSession session = new CrawlSession();
        activeCrawls.put(player.getUniqueId(), session);

        player.setSwimming(true);
        applyBarrierAbove(player, player.getLocation(), session);

        if (config.isCustomMessage()) {
            config.sendActionBar(player, "action-crawl-info");
        }

        ensureSyncTaskRunning();
        return true;
    }

    public boolean stopCrawl(Player player) {
        if (player == null) {
            return false;
        }
        CrawlSession session = activeCrawls.remove(player.getUniqueId());
        if (session == null) {
            return false;
        }

        restoreBarrier(player, session.barrierLocation);
        session.barrierLocation = null;

        if (player.isOnline() && player.isValid()) {
            player.setSwimming(false);
        }

        stopSyncTaskIfIdle();
        return true;
    }

    public void updateCrawlPosition(Player player, Location to) {
        if (player == null || to == null) {
            return;
        }
        CrawlSession session = activeCrawls.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        if (!canContinueCrawling(player, to)) {
            stopCrawl(player);
            return;
        }

        if (!player.isSwimming()) {
            player.setSwimming(true);
        }

        applyBarrierAbove(player, to, session);
    }

    public void refreshBarrierIfMatches(Player player, Location clickedBlockLoc) {
        if (player == null || clickedBlockLoc == null) {
            return;
        }
        CrawlSession session = activeCrawls.get(player.getUniqueId());
        if (session == null || session.barrierLocation == null) {
            return;
        }
        if (sameBlock(session.barrierLocation, clickedBlockLoc)) {
            Location resendLoc = session.barrierLocation.clone();
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (isCrawling(player) && player.isOnline()) {
                        player.sendBlockChange(resendLoc, BARRIER_DATA);
                    }
                });
            }
        }
    }

    public void stopAllCrawls() {
        for (UUID uuid : new ArrayList<>(activeCrawls.keySet())) {
            CrawlSession session = activeCrawls.remove(uuid);
            if (session == null) continue;
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                restoreBarrier(player, session.barrierLocation);
                player.setSwimming(false);
            }
        }
        activeCrawls.clear();
        stopSyncTaskIfIdle();
    }

    private boolean canContinueCrawling(Player player, Location loc) {
        if (!player.isOnline() || !player.isValid() || player.isDead()) {
            return false;
        }
        if (player.isFlying() || player.isGliding() || player.isInWater() || player.getVehicle() != null
                || player.isSleeping() || player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        if (!environmentUtil.isEntityInAllowedWorld(player)) {
            return false;
        }
        return environmentUtil.canUseInLocation(loc, player);
    }

    private void applyBarrierAbove(Player player, Location loc, CrawlSession session) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        Block above = loc.getBlock().getRelative(BlockFace.UP);
        Location newAboveLoc = above.getLocation();

        if (session.barrierLocation != null && !sameBlock(session.barrierLocation, newAboveLoc)) {
            restoreBarrier(player, session.barrierLocation);
            session.barrierLocation = null;
        }

        if (above.isPassable()) {
            if (session.barrierLocation == null || !sameBlock(session.barrierLocation, newAboveLoc)) {
                session.barrierLocation = newAboveLoc;
            }
            player.sendBlockChange(newAboveLoc, BARRIER_DATA);
        } else if (session.barrierLocation != null) {
            restoreBarrier(player, session.barrierLocation);
            session.barrierLocation = null;
        }
    }

    private void restoreBarrier(Player player, Location barrierLoc) {
        if (player == null || !player.isOnline() || barrierLoc == null || barrierLoc.getWorld() == null) {
            return;
        }
        if (!barrierLoc.getWorld().equals(player.getWorld())) {
            return;
        }
        if (!barrierLoc.getWorld().isChunkLoaded(barrierLoc.getBlockX() >> 4, barrierLoc.getBlockZ() >> 4)) {
            return;
        }
        player.sendBlockChange(barrierLoc, barrierLoc.getBlock().getBlockData());
    }

    private void ensureSyncTaskRunning() {
        if (syncTask != null || !plugin.isEnabled()) {
            return;
        }
        syncTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (activeCrawls.isEmpty()) {
                stopSyncTaskIfIdle();
                return;
            }
            for (UUID uuid : new ArrayList<>(activeCrawls.keySet())) {
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    activeCrawls.remove(uuid);
                    continue;
                }
                updateCrawlPosition(player, player.getLocation());
            }
        }, 5L, 5L);
    }

    private void stopSyncTaskIfIdle() {
        if (activeCrawls.isEmpty() && syncTask != null) {
            syncTask.cancel();
            syncTask = null;
        }
    }

    private static boolean sameBlock(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null) {
            return false;
        }
        return a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private static final class CrawlSession {
        Location barrierLocation;
    }
}
