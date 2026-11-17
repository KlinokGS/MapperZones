package net.mapperzones.api;

import net.mapperzones.data.MapperData;
import net.mapperzones.zone.TriggerZone;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Public server-side integration API for MapperZones. */
public final class MapperZonesAPI {
    private MapperZonesAPI() {}

    /** Returns whether a player is inside the named enabled zone. */
    public static boolean isPlayerInside(ServerPlayer player, String zoneName) {
        if (player == null || zoneName == null || zoneName.isBlank()) return false;
        TriggerZone zone = findZone(player, zoneName);
        return zone != null && zone.enabled && zone.dimension.equals(player.level().dimension().location()) && zone.contains(player);
    }

    /** Returns names of all enabled zones currently containing the player. */
    public static List<String> getPlayerZones(ServerPlayer player) {
        if (player == null) return List.of();
        List<String> result = new ArrayList<>();
        for (TriggerZone zone : MapperData.get(player.serverLevel()).zones.values()) {
            if (zone.enabled && zone.dimension.equals(player.level().dimension().location()) && zone.contains(player)) result.add(zone.name);
        }
        return List.copyOf(result);
    }

    /** Returns the first enabled zone containing the player, or an empty string. */
    public static String getZoneAt(ServerPlayer player) {
        List<String> zones = getPlayerZones(player);
        return zones.isEmpty() ? "" : zones.get(0);
    }

    /** Returns whether the named zone exists and is enabled. */
    public static boolean isZoneEnabled(ServerPlayer player, String zoneName) {
        if (player == null || zoneName == null || zoneName.isBlank()) return false;
        TriggerZone zone = findZone(player, zoneName);
        return zone != null && zone.enabled;
    }

    /** Returns whether the named zone exists, regardless of enabled state. */
    public static boolean zoneExists(ServerPlayer player, String zoneName) {
        return player != null && zoneName != null && !zoneName.isBlank() && findZone(player, zoneName) != null;
    }

    private static TriggerZone findZone(ServerPlayer player, String name) {
        return MapperData.get(player.serverLevel()).zones.get(name.toLowerCase(Locale.ROOT));
    }
}
