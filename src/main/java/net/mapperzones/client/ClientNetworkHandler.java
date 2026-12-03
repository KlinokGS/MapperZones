package net.mapperzones.client;

import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ClientNetworkHandler {
    private static final Map<UUID, SnapshotAssembly> SNAPSHOTS = new HashMap<>();
    private static final long SNAPSHOT_TIMEOUT_MS = 60_000L;
    private static final int MAX_SNAPSHOT_CHUNKS = 4096;

    private static final class SnapshotAssembly {
        final String[][] parts = new String[3][];
        final int[] expected = { -1, -1, -1 };
        int received;
        long lastUpdated = System.currentTimeMillis();
    }
    private ClientNetworkHandler() {
    }

    public static void acceptSnapshotChunk(UUID id, int part, int index, int count, String data) {
        if (id == null || part < 0 || part > 2 || count < 1 || count > MAX_SNAPSHOT_CHUNKS
                || index < 0 || index >= count || data == null) return;

        String[] completed = null;
        synchronized (SNAPSHOTS) {
            long now = System.currentTimeMillis();
            SNAPSHOTS.entrySet().removeIf(entry -> now - entry.getValue().lastUpdated > SNAPSHOT_TIMEOUT_MS);
            if (!SNAPSHOTS.containsKey(id) && SNAPSHOTS.size() >= 32) {
                UUID oldest = SNAPSHOTS.entrySet().stream()
                        .min(java.util.Comparator.comparingLong(entry -> entry.getValue().lastUpdated))
                        .map(Map.Entry::getKey).orElse(null);
                if (oldest != null) SNAPSHOTS.remove(oldest);
            }

            SnapshotAssembly assembly = SNAPSHOTS.computeIfAbsent(id, ignored -> new SnapshotAssembly());
            assembly.lastUpdated = now;
            if (assembly.expected[part] == -1) {
                assembly.expected[part] = count;
                assembly.parts[part] = new String[count];
            } else if (assembly.expected[part] != count) {
                SNAPSHOTS.remove(id);
                return;
            }

            if (assembly.parts[part][index] == null) {
                assembly.parts[part][index] = data;
                assembly.received++;
            }
            int totalExpected = 0;
            boolean allPartsStarted = true;
            for (int expected : assembly.expected) {
                if (expected < 0) allPartsStarted = false;
                else totalExpected += expected;
            }
            if (allPartsStarted && assembly.received == totalExpected) {
                completed = new String[3];
                for (int i = 0; i < 3; i++) completed[i] = String.join("", assembly.parts[i]);
                SNAPSHOTS.remove(id);
            }
        }

        if (completed != null) load(completed[0], completed[1], completed[2]);
    }

    public static void load(String zones, String globals, String players) {
        ClientData.load(zones, globals, players);
        // A data snapshot may arrive while the player is moving around the world.
        // Keep local wand points intact: they are the user's in-progress selection,
        // not server-owned zone data. Explicit wand actions clear them when needed.
        if (Minecraft.getInstance().screen instanceof VariableScreen variables) {
            variables.onDataSynced();
        }
    }

    public static void openGui() {
        Minecraft.getInstance().setScreen(new ZoneListScreen());
    }
}
