package de.Z7534.stonesit.hook;

import de.Z7534.stonesit.util.EnvironmentUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Optionale Reflection-Anbindung an Ztone (Claims-Modul), sodass Stonesit komplett
 * eigenstaendig baut und laeuft, aber auf Servern mit Ztone alle Claim-Sit- & Ban-Regeln prueft.
 */
public final class ZtoneClaimsHook {

    public static final String PERMISSION_BYPASS_SIT = "claims.admin.bypass.sit";

    public enum ClaimCheckResult {
        ALLOWED,
        BANNED,
        NO_SIT_PERMISSION
    }

    private Plugin getZtone() {
        Plugin p = Bukkit.getPluginManager().getPlugin("Ztone");
        return (p != null && p.isEnabled()) ? p : null;
    }

    private Object getClaimsModule(Plugin ztone) throws Exception {
        Object cfg = ztone.getClass().getMethod("getConfigManager").invoke(ztone);
        if (cfg != null) {
            boolean enabled = (boolean) cfg.getClass().getMethod("isClaimsEnabled").invoke(cfg);
            if (!enabled) return null;
        }
        return ztone.getClass().getMethod("getClaims").invoke(ztone);
    }

    private Object getClaimAt(Object claimsModule, Location location) throws Exception {
        Object claimManager = claimsModule.getClass().getMethod("getClaimManager").invoke(claimsModule);
        if (claimManager == null) return null;
        return claimManager.getClass().getMethod("getClaimAt", Location.class).invoke(claimManager, location);
    }

    private boolean hasStaffClaimBypass(Object claimsModule, Player player) throws Exception {
        Object bypassManager = claimsModule.getClass().getMethod("getBypassManager").invoke(claimsModule);
        if (bypassManager == null) return false;
        return (boolean) bypassManager.getClass().getMethod("isActive", Player.class).invoke(bypassManager, player);
    }

    private boolean hasClaimSitPermission(Object claim, UUID playerUuid) throws Exception {
        Class<?> permClass = Class.forName("de.Z7534.ztone.claims.model.ClaimPermission");
        Object sitEnum = Enum.valueOf((Class<Enum>) permClass.asSubclass(Enum.class), "SIT");
        Method hasPerm = claim.getClass().getMethod("hasPermission", UUID.class, permClass);
        return (boolean) hasPerm.invoke(claim, playerUuid, sitEnum);
    }

    public boolean hasClaimAt(Location location) {
        Plugin ztone = getZtone();
        if (ztone == null || location == null) return false;
        try {
            Object claims = getClaimsModule(ztone);
            return claims != null && getClaimAt(claims, location) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean isBannedAt(Player player, Location location) {
        Plugin ztone = getZtone();
        if (ztone == null || player == null || location == null) return false;
        try {
            Object claims = getClaimsModule(ztone);
            if (claims == null) return false;
            Object claim = getClaimAt(claims, location);
            if (claim == null) return false;
            if (hasStaffClaimBypass(claims, player)) return false;
            return (boolean) claim.getClass().getMethod("isBanned", UUID.class).invoke(claim, player.getUniqueId());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean canUseInClaim(Player player, Location location, boolean trustedRegionOnly) {
        Plugin ztone = getZtone();
        if (ztone == null || player == null || location == null) return true;
        try {
            Object claims = getClaimsModule(ztone);
            if (claims == null) return true;
            if (hasStaffClaimBypass(claims, player)) return true;

            Object claim = getClaimAt(claims, location);
            if (claim == null) return true;

            UUID uuid = player.getUniqueId();
            if ((boolean) claim.getClass().getMethod("isBanned", UUID.class).invoke(claim, uuid)) {
                return false;
            }

            boolean bypassClaimSit = player.hasPermission(PERMISSION_BYPASS_SIT)
                    || EnvironmentUtil.hasPermission(player, "stonesit.bypass.region", "stonesit.bypass.*", "GSit.ByPass.Region", "GSit.ByPass.*");
            if (bypassClaimSit) return true;

            if (!hasClaimSitPermission(claim, uuid)) {
                return false;
            }

            if (trustedRegionOnly) {
                boolean isOwnerOrManager = (boolean) claim.getClass().getMethod("isOwnerOrManager", UUID.class).invoke(claim, uuid);
                boolean isTrusted = (boolean) claim.getClass().getMethod("isTrusted", UUID.class).invoke(claim, uuid);
                if (isOwnerOrManager || isTrusted) return true;

                UUID owner = (UUID) claim.getClass().getMethod("owner").invoke(claim);
                boolean clanTrust = (boolean) claim.getClass().getMethod("isClanTrustEnabled").invoke(claim);
                if (clanTrust && (boolean) ztone.getClass().getMethod("isSameClan", UUID.class, UUID.class).invoke(ztone, owner, uuid)) {
                    return true;
                }
                boolean allyTrust = (boolean) claim.getClass().getMethod("isAllyTrustEnabled").invoke(claim);
                if (allyTrust && (boolean) ztone.getClass().getMethod("isAlly", UUID.class, UUID.class).invoke(ztone, owner, uuid)) {
                    return true;
                }
                return false;
            }
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public ClaimCheckResult checkPlayerSitInClaim(Player player, Location location) {
        Plugin ztone = getZtone();
        if (ztone == null || player == null || location == null) return ClaimCheckResult.ALLOWED;
        try {
            Object claims = getClaimsModule(ztone);
            if (claims == null) return ClaimCheckResult.ALLOWED;
            Object claim = getClaimAt(claims, location);
            if (claim == null) return ClaimCheckResult.ALLOWED;
            if (hasStaffClaimBypass(claims, player)) return ClaimCheckResult.ALLOWED;

            UUID uuid = player.getUniqueId();
            if ((boolean) claim.getClass().getMethod("isBanned", UUID.class).invoke(claim, uuid)) {
                return ClaimCheckResult.BANNED;
            }

            if (!player.hasPermission(PERMISSION_BYPASS_SIT)
                    && !EnvironmentUtil.hasPermission(player, "stonesit.bypass.region", "stonesit.bypass.*", "GSit.ByPass.Region", "GSit.ByPass.*")
                    && !hasClaimSitPermission(claim, uuid)) {
                return ClaimCheckResult.NO_SIT_PERMISSION;
            }
            return ClaimCheckResult.ALLOWED;
        } catch (Throwable ignored) {
            return ClaimCheckResult.ALLOWED;
        }
    }

    public void evictFromClaimIfRestricted(Player player) {
        Plugin ztone = getZtone();
        if (ztone == null || player == null) return;
        try {
            ztone.getClass().getMethod("evictFromClaimIfRestricted", Player.class).invoke(ztone, player);
        } catch (Throwable ignored) {
        }
    }
}
