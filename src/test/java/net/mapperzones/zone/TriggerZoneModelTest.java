package net.mapperzones.zone;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TriggerZoneModelTest {
    @Test
    void computesInclusiveBoxDimensions() {
        TriggerZone zone = new TriggerZone("gate",
                new BlockPos(-4, 10, 2), new BlockPos(3, 14, 8),
                new ResourceLocation("minecraft", "overworld"));
        assertEquals(8, zone.getSizeX());
        assertEquals(5, zone.getSizeY());
        assertEquals(7, zone.getSizeZ());
    }

    @Test
    void jsonRoundTripPreservesZoneConfiguration() {
        TriggerZone zone = new TriggerZone("village_gate",
                new BlockPos(1, 2, 3), new BlockPos(8, 9, 10),
                new ResourceLocation("minecraft", "overworld"));
        zone.shape = TriggerZone.Shape.CYLINDER;
        zone.enabled = false;
        zone.oneTime = true;
        zone.stayInterval = 60;
        zone.cooldownTicks = 100;
        zone.enterActions.add("command say hello");
        zone.conditions.add("player.health > 5");

        JsonObject saved = zone.toJson();
        TriggerZone loaded = TriggerZone.fromJson(saved);

        assertEquals(zone.name, loaded.name);
        assertEquals(zone.pos1, loaded.pos1);
        assertEquals(zone.pos2, loaded.pos2);
        assertEquals(zone.dimension, loaded.dimension);
        assertEquals(zone.shape, loaded.shape);
        assertEquals(zone.enabled, loaded.enabled);
        assertEquals(zone.oneTime, loaded.oneTime);
        assertEquals(zone.stayInterval, loaded.stayInterval);
        assertEquals(zone.cooldownTicks, loaded.cooldownTicks);
        assertEquals(zone.enterActions, loaded.enterActions);
        assertEquals(zone.conditions, loaded.conditions);
    }
}
