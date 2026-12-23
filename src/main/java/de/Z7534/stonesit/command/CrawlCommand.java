package de.Z7534.stonesit.command;

import de.Z7534.stonesit.config.StoneSitConfig;
import de.Z7534.stonesit.manager.CrawlManager;
import de.Z7534.stonesit.util.EnvironmentUtil;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

public final class CrawlCommand implements CommandExecutor, TabCompleter {

    private final StoneSitConfig config;
    private final CrawlManager crawlManager;
    private final EnvironmentUtil environmentUtil;

    public CrawlCommand(StoneSitConfig config, CrawlManager crawlManager, EnvironmentUtil environmentUtil) {
        this.config = config;
        this.crawlManager = crawlManager;
        this.environmentUtil = environmentUtil;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            config.sendMessage(sender, "only-players");
            return true;
        }

        if (!EnvironmentUtil.hasPermission(player, "stonesit.crawl", "stonesit.pose.*", "stonesit.*", "GSit.Crawl", "GSit.Pose.*", "GSit.*")) {
            config.sendMessage(player, "no-permission");
            return true;
        }

        if (crawlManager.isCrawling(player)) {
            crawlManager.stopCrawl(player);
            return true;
        }

        if (!player.isValid() || player.isSneaking() || !player.isOnGround() || player.getVehicle() != null
                || player.isSleeping() || player.isFlying() || player.isGliding() || player.isInWater()
                || player.getGameMode() == GameMode.SPECTATOR) {
            config.sendMessage(player, "action-crawl-now-error");
            return true;
        }

        if (!environmentUtil.isEntityInAllowedWorld(player)) {
            config.sendMessage(player, "action-crawl-world-error");
            return true;
        }

        if (!environmentUtil.canUseInLocation(player.getLocation(), player)) {
            config.sendMessage(player, "action-crawl-region-error");
            return true;
        }

        if (!crawlManager.startCrawl(player)) {
            config.sendMessage(player, "action-crawl-error");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String @NotNull [] args) {
        return Collections.emptyList();
    }
}
