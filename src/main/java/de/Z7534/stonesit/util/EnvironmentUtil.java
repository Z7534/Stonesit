package de.Z7534.stonesit.util;

import de.Z7534.stonesit.Stonesit;
import de.Z7534.stonesit.config.StoneSitConfig;
import de.Z7534.stonesit.hook.WorldGuardHook;
import de.Z7534.stonesit.hook.ZtoneClaimsHook;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Locale;

public final class EnvironmentUtil {

    private final Stonesit plugin;
    private final StoneSitConfig config;
    private final WorldGuardHook worldGuardHook;
    private final ZtoneClaimsHook ztoneClaimsHook;

    public EnvironmentUtil(Stonesit plugin, StoneSitConfig config, WorldGuardHook worldGuardHook, ZtoneClaimsHook ztoneClaimsHook) {
        this.plugin = plugin;
        this.config = config;
        this.worldGuardHook = worldGuardHook;
        this.ztoneClaimsHook = ztoneClaimsHook;
    }

    public boolean isWorldGuardAvailable() {
        return worldGuardHook != null && worldGuardHook.isAvailable();
    }

    public boolean isEntityInAllowedWorld(Entity entity) {
        if (hasPermission(entity, "stonesit.bypass.world", "stonesit.bypass.*", "GSit.ByPass.World", "GSit.ByPass.*")) {
            return true;
        }
        String worldName = entity.getWorld().getName().toLowerCase(Locale.ROOT);
        if (config.getWorldBlacklist().contains(worldName)) {
            return false;
        }
        if (!config.getWorldWhitelist().isEmpty() && !config.getWorldWhitelist().contains(worldName)) {
            return false;
        }
        return true;
    }

    public boolean canUseInWorldGuard(Location location, Player player) {
        if (worldGuardHook == null || !worldGuardHook.isAvailable()) {
            return true;
        }
        if (player != null && hasPermission(player, "stonesit.bypass.region", "stonesit.bypass.*", "GSit.ByPass.Region", "GSit.ByPass.*")) {
            return true;
        }
        return worldGuardHook.canSit(location, player);
    }

    public boolean canUseInLocation(Location location, Player player) {
        if (ztoneClaimsHook != null && !ztoneClaimsHook.canUseInClaim(player, location, config.isTrustedRegionOnly())) {
            return false;
        }
        return canUseInWorldGuard(location, player);
    }

    public static boolean hasPermission(org.bukkit.permissions.Permissible permissible, String... permissions) {
        if (permissible.hasPermission("stonesit.*") || permissible.hasPermission("stonesit.admin") || permissible.hasPermission("GSit.*")) {
            return true;
        }
        for (String perm : permissions) {
            if (permissible.hasPermission(perm)) {
                return true;
            }
        }
        return false;
    }
}
