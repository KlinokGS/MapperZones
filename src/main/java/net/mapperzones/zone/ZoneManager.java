package net.mapperzones.zone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraftforge.registries.ForgeRegistries;
import net.mapperzones.data.MapperData;

import java.util.*;

public final class ZoneManager {
    private static final PriorityQueue<RedstoneRestore> REDSTONE = new PriorityQueue<>(Comparator.comparingLong(RedstoneRestore::at));
    private static final Map<UUID, Long> FREEZE_UNTIL = new HashMap<>();
    private static final Set<String> REPORTED_CONDITION_ERRORS = new HashSet<>();

    private record RedstoneRestore(long at, ResourceLocation dim, BlockPos pos, BlockState old) {
    }

    private ZoneManager() {
    }

    public static void tick(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        MapperData data = MapperData.get(overworld);
        long now = server.overworld().getGameTime();
        int processedScheduled = 0;
        for (int i = data.pendingActions.size() - 1; i >= 0 && processedScheduled < 200; i--) {
            CompoundTag pending = data.pendingActions.get(i);
            if (pending.getLong("at") > now) continue;
            UUID playerId;
            try { playerId = UUID.fromString(pending.getString("player")); }
            catch (IllegalArgumentException ex) { data.pendingActions.remove(i); data.dirty(); continue; }
            ServerPlayer scheduledPlayer = server.getPlayerList().getPlayer(playerId);
            if (scheduledPlayer == null || !scheduledPlayer.isAlive()) continue; // run when the player is online again
            data.pendingActions.remove(i);
            data.dirty();
            processedScheduled++;
            try { executeAction(scheduledPlayer, data, pending.getString("action")); }
            catch (Exception ex) {
                String action = pending.getString("action");
                net.mapperzones.MapperZonesMod.LOGGER.warn("Scheduled action failed for {}: {}", scheduledPlayer.getGameProfile().getName(), action, ex);
                if (net.mapperzones.config.MapperZonesSettings.actionErrorsInChat())
                    scheduledPlayer.sendSystemMessage(net.minecraft.network.chat.Component.literal("Action failed for " + scheduledPlayer.getGameProfile().getName() + ": " + action));
            }
        }
        RedstoneRestore r;
        int guard = 0;
        while ((r = REDSTONE.peek()) != null && r.at <= now && guard++ < 200) {
            REDSTONE.poll();
            ServerLevel l = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, r.dim));
            if (l != null && l.hasChunkAt(r.pos) && l.getBlockState(r.pos).is(Blocks.REDSTONE_BLOCK))
                l.setBlock(r.pos, r.old, 3);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Long frozen = FREEZE_UNTIL.get(player.getUUID());
            if (frozen != null) {
                if (frozen <= now) FREEZE_UNTIL.remove(player.getUUID());
                else {
                    player.setDeltaMovement(0, player.getDeltaMovement().y < 0 ? player.getDeltaMovement().y : 0, 0);
                    player.hurtMarked = true;
                }
            }
        }
        if (now % 5 != 0) return;
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) online.add(player.getUUID());
        for (TriggerZone z : new ArrayList<>(data.zones.values())) {
            // Disabled zones must not retain stale occupancy state.
            if (!z.enabled) {
                z.currentlyInside.clear();
                z.nextStayAt.clear();
                continue;
            }
            // A player who logged out must not remain marked as inside indefinitely.
            z.currentlyInside.removeIf(id -> {
                if (!online.contains(id)) { z.nextStayAt.remove(id); return true; }
                return false;
            });
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID id = player.getUUID();
                boolean was = z.currentlyInside.contains(id);
                boolean sameDimension = z.dimension.equals(player.level().dimension().location());
                boolean inside = sameDimension && z.contains(player);
                if (inside && !was) {
                    z.currentlyInside.add(id);
                    // The first stay event is scheduled relative to this player's entry time.
                    z.nextStayAt.put(id, now + Math.max(1, z.stayInterval));
                    if (canTrigger(z, player, data, now, "enter")) runActions(player, data, z, z.enterActions);
                } else if (!inside && was) {
                    z.currentlyInside.remove(id);
                    z.nextStayAt.remove(id);
                    // Dimension changes count as leaving the old zone.
                    if (canTrigger(z, player, data, now, "exit")) runActions(player, data, z, z.exitActions);
                } else if (inside && was && now >= z.nextStayAt.getOrDefault(id, now + Math.max(1, z.stayInterval))) {
                    long interval = Math.max(1, z.stayInterval);
                    // Advance from the previous deadline, avoiding drift caused by the 5-tick scan.
                    long next = z.nextStayAt.getOrDefault(id, now) + interval;
                    while (next <= now) next += interval;
                    z.nextStayAt.put(id, next);
                    if (canTrigger(z, player, data, now, "stay")) runActions(player, data, z, z.stayActions);
                }
            }
        }
        FREEZE_UNTIL.keySet().removeIf(id -> !online.contains(id));
        for (TriggerZone z : data.zones.values()) {
            z.nextStayAt.keySet().removeIf(id -> !online.contains(id));
            z.eventLastTriggered.keySet().removeIf(key -> {
                int split = key.indexOf(':');
                if (split < 0) return true;
                try { return !online.contains(UUID.fromString(key.substring(0, split))); }
                catch (IllegalArgumentException ex) { return true; }
            });
        }
    }

    private static boolean canTrigger(TriggerZone z, ServerPlayer p, MapperData d, long now, String event) {
        String oneTimeKey = p.getUUID() + ":" + event;
        if (z.oneTime && z.oneTimeEvents.contains(oneTimeKey)) return false;
        String cooldownKey = p.getUUID() + ":" + event + ":" + z.name.toLowerCase(Locale.ROOT);
        long last = z.eventLastTriggered.getOrDefault(cooldownKey, Long.MIN_VALUE / 2);
        if (now - last < z.cooldownTicks) return false;
        if (!conditionsPass(z, p, d, event)) return false;
        z.eventLastTriggered.put(cooldownKey, now);
        z.lastTriggered.put(p.getUUID(), now); // retained for compatibility with existing commands
        if (z.oneTime) {
            z.oneTimeEvents.add(oneTimeKey);
            if (event.equals("enter")) z.triggeredPlayers.add(p.getUUID());
            d.dirty();
        }
        return true;
    }

    /** Restore temporary blocks and clear session-only work when the integrated/dedicated server stops. */
    public static void onServerStopping(MinecraftServer server) {
        RedstoneRestore restore;
        while ((restore = REDSTONE.poll()) != null) {
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, restore.dim));
            if (level != null && level.hasChunkAt(restore.pos) && level.getBlockState(restore.pos).is(Blocks.REDSTONE_BLOCK))
                level.setBlock(restore.pos, restore.old, 3);
        }
        FREEZE_UNTIL.clear();
    }

    /** Drop transient per-session state as soon as a player disconnects. */
    public static void onPlayerLogout(UUID playerId, MapperData data) {
        FREEZE_UNTIL.remove(playerId);
        synchronized (REPORTED_CONDITION_ERRORS) {
            REPORTED_CONDITION_ERRORS.removeIf(key -> key.startsWith(playerId + "|"));
        }
        for (TriggerZone zone : data.zones.values()) {
            zone.currentlyInside.remove(playerId);
            zone.nextStayAt.remove(playerId);
            String prefix = playerId + ":";
            zone.eventLastTriggered.keySet().removeIf(key -> key.startsWith(prefix));
        }
    }

    public static boolean conditionsPass(TriggerZone z, ServerPlayer p, MapperData d) {
        return conditionsPass(z, p, d, null);
    }

    /**
     * Conditions without a prefix apply to every event. Event-specific conditions use
     * action.enter:, action.stay: or action.exit: and are evaluated only for that event.
     */
    private static boolean conditionsPass(TriggerZone z, ServerPlayer p, MapperData d, String event) {
        // Each applicable configured line is an independent requirement; expressions within a line may use && and ||.
        for (String raw : z.conditions) {
            String c = raw.trim();
            if (c.isEmpty()) continue;
            java.util.regex.Matcher eventCondition = java.util.regex.Pattern
                    .compile("(?i)^action\\.(enter|stay|exit)\\s*:\\s*(.*)$").matcher(c);
            if (eventCondition.matches()) {
                String targetEvent = eventCondition.group(1).toLowerCase(Locale.ROOT);
                if (event == null || !targetEvent.equals(event)) continue;
                c = eventCondition.group(2).trim();
                if (c.isEmpty()) return false;
            } else if (c.regionMatches(true, 0, "action.", 0, 7)) {
                // A malformed action-scoped condition should fail closed, not silently act as a global condition.
                reportConditionError(z, p, raw, new IllegalArgumentException("Invalid action condition prefix"));
                return false;
            }
            try {
                // Preserve the original shorthand conditions for existing zone files.
                String[] a = c.split("\\s+", 5);
                if (!c.contains("&&") && !c.contains("||")) {
                switch (a[0].toLowerCase(Locale.ROOT)) {
                    case "item" -> {
                        if (a.length < 2) return false;
                        ResourceLocation id = ResourceLocation.tryParse(a[1]);
                        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return false;
                        boolean found = p.getInventory().items.stream().anyMatch(st -> !st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).equals(id));
                        if (!found) return false;
                        continue;
                    }
                    case "team" -> {
                        if (a.length < 2 || p.getTeam() == null || !p.getTeam().getName().equals(a[1])) return false;
                        continue;
                    }
                    case "time" -> {
                        if (a.length < 3 || !compare(p.level().getDayTime() % 24000, a[1], Double.parseDouble(a[2]))) return false;
                        continue;
                    }
                    case "weather" -> {
                        if (a.length < 2) return false;
                        boolean ok = switch (a[1].toLowerCase(Locale.ROOT)) {
                            case "clear" -> !p.level().isRaining();
                            case "rain" -> p.level().isRaining() && !p.level().isThundering();
                            case "thunder" -> p.level().isThundering();
                            default -> false;
                        };
                        if (!ok) return false;
                        continue;
                    }
                    case "dim" -> {
                        if (a.length < 2 || !p.level().dimension().location().toString().equals(a[1])) return false;
                        continue;
                    }
                    case "var" -> {
                        if (a.length < 5) return false;
                        String varKey = a[1].equalsIgnoreCase("player") ? "player." + a[2] : a[2];
                        if (!d.hasVariable(p.getUUID(), varKey)) return false;
                        String val = d.variable(p.getUUID(), varKey);
                        String op = a[3], rhs = String.join(" ", Arrays.copyOfRange(a, 4, a.length));
                        if (!compareValues(val, op, rhs)) return false;
                        continue;
                    }
                    default -> { /* New expression syntax below. */ }
                }
                }
                if (!new ConditionParser(c, p, d).parse()) return false;
            } catch (Exception ex) {
                reportConditionError(z, p, raw, ex);
                return false;
            }
        }
        return true;
    }

    private static void reportConditionError(TriggerZone zone, ServerPlayer player, String expression, Exception error) {
        String playerName = player.getGameProfile().getName();
        // Conditions can be evaluated every tick; log/report each broken expression once per player/zone to avoid spam.
        String key = player.getUUID() + "|" + zone.name.toLowerCase(Locale.ROOT) + "|" + expression;
        synchronized (REPORTED_CONDITION_ERRORS) {
            if (!REPORTED_CONDITION_ERRORS.add(key)) return;
        }
        net.mapperzones.MapperZonesMod.LOGGER.warn("Condition error for {} in zone '{}': {}", playerName, zone.name, expression, error);
        String detail = error.getMessage();
        if (detail == null || detail.isBlank()) detail = error.getClass().getSimpleName();
        zone.lastError = ("Condition error | Player: " + playerName + " | " + expression + " | " + detail);
        if (zone.lastError.length() > 1000) zone.lastError = zone.lastError.substring(0, 1000);
        net.mapperzones.data.MapperData.get(player.serverLevel()).dirty();
        net.mapperzones.network.ModNetwork.sync(player);
        if (!net.mapperzones.config.MapperZonesSettings.actionErrorsInChat()) return;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Condition error for " + playerName + " in zone '" + zone.name + "': " + expression + " (" + detail + ")"));
    }

    private static String normalizeVariableKey(String key) {
        if (key == null) return "";
        if (key.regionMatches(true, 0, "var.global.", 0, 11)) return "global." + key.substring(11);
        if (key.regionMatches(true, 0, "var.player.", 0, 11)) return "player." + key.substring(11);
        return key;
    }

    private static boolean compareValues(String left, String op, String right) {
        try { return compare(Double.parseDouble(left), op, Double.parseDouble(right)); }
        catch (NumberFormatException ignored) {
            int cmp = left.compareTo(right);
            return switch (op) {
                case "==" -> left.equals(right);
                case "!=" -> !left.equals(right);
                case ">" -> cmp > 0;
                case "<" -> cmp < 0;
                case ">=" -> cmp >= 0;
                case "<=" -> cmp <= 0;
                default -> false;
            };
        }
    }

    /** Small expression parser for player/global variables, comparisons, parentheses, && and ||. */
    private static final class ConditionParser {
        private static final java.util.regex.Pattern TOKEN = java.util.regex.Pattern.compile(
                "\\s*(blockAt\\([-+]?\\d+\\s*,\\s*[-+]?\\d+\\s*,\\s*[-+]?\\d+\\)\\.[A-Za-z_]+|>=|<=|==|!=|&&|\\|\\||[()!<>]|\"(?:\\\\.|[^\"])*\"|'(?:\\\\.|[^'])*'|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)|[A-Za-z_][A-Za-z0-9_./:-]*)");
        private final List<String> tokens = new ArrayList<>();
        private final ServerPlayer player;
        private final MapperData data;
        private int index;

        ConditionParser(String expression, ServerPlayer player, MapperData data) {
            this.player = player;
            this.data = data;
            expression = expression.trim();
            java.util.regex.Matcher matcher = TOKEN.matcher(expression);
            int end = 0;
            while (end < expression.length()) {
                matcher.region(end, expression.length());
                if (!matcher.lookingAt()) throw new IllegalArgumentException("Unexpected token near: " + expression.substring(end));
                tokens.add(matcher.group(1));
                end = matcher.end();
            }
            if (tokens.isEmpty()) throw new IllegalArgumentException("Empty condition");
        }

        boolean parse() {
            boolean result = parseOr(true);
            if (index != tokens.size()) throw new IllegalArgumentException("Unexpected token: " + tokens.get(index));
            return result;
        }

        // Consume every token to validate syntax, but skip resolving values on branches
        // whose result is already determined by boolean short-circuit semantics.
        private boolean parseOr(boolean evaluate) {
            boolean value = parseAnd(evaluate);
            while (take("||")) {
                boolean evaluateRight = evaluate && ConditionLogic.shouldEvaluateRightForOr(value);
                boolean right = parseAnd(evaluateRight);
                if (evaluate) value = value || right;
            }
            return evaluate && value;
        }

        private boolean parseAnd(boolean evaluate) {
            boolean value = parseComparison(evaluate);
            while (take("&&")) {
                boolean evaluateRight = evaluate && ConditionLogic.shouldEvaluateRightForAnd(value);
                boolean right = parseComparison(evaluateRight);
                if (evaluate) value = value && right;
            }
            return evaluate && value;
        }

        private boolean parseComparison(boolean evaluate) {
            Object left = parseAtom(evaluate);
            if (index < tokens.size() && Set.of("==", "!=", ">", "<", ">=", "<=").contains(tokens.get(index))) {
                String op = tokens.get(index++);
                Object right = parseAtom(evaluate);
                return evaluate && compareObjects(left, op, right);
            }
            return evaluate && truthy(left);
        }

        private Object parseAtom(boolean evaluate) {
            if (take("!")) {
                Object value = parseAtom(evaluate);
                return evaluate && !truthy(value);
            }
            if (take("(")) {
                boolean value = parseOr(evaluate);
                if (!take(")")) throw new IllegalArgumentException("Missing closing parenthesis");
                return value;
            }
            if (index >= tokens.size()) throw new IllegalArgumentException("Expected value");
            String token = tokens.get(index++);
            if (token.equalsIgnoreCase("exists") && take("(")) {
                if (index >= tokens.size()) throw new IllegalArgumentException("Expected variable name in exists(...)");
                String variableName = tokens.get(index++);
                if (!take(")")) throw new IllegalArgumentException("Missing ')' after exists(...)");
                return evaluate && data.hasVariable(player.getUUID(), normalizeVariableKey(variableName));
            }
            if ((token.startsWith("\"") && token.endsWith("\"")) || (token.startsWith("'") && token.endsWith("'")))
                return token.substring(1, token.length() - 1).replace("\\\"", "\"").replace("\\'", "'");
            if (token.equalsIgnoreCase("true")) return true;
            if (token.equalsIgnoreCase("false")) return false;
            try { return Double.parseDouble(token); } catch (NumberFormatException ignored) { }
            return evaluate ? resolve(token) : Boolean.FALSE;
        }

        private Object resolve(String key) {
            String k = key.toLowerCase(Locale.ROOT);
            if (k.startsWith("var.global.")) {
                String name = key.substring("var.global.".length());
                if (!data.globalVars.containsKey(name)) throw new IllegalArgumentException("Unknown global variable: " + name);
                return data.globalVars.get(name);
            }
            if (k.startsWith("var.player.")) {
                String name = key.substring("var.player.".length());
                if (!data.playerVars.getOrDefault(player.getUUID(), Map.of()).containsKey(name)) throw new IllegalArgumentException("Unknown player variable: " + name);
                return data.playerVars.get(player.getUUID()).get(name);
            }
            if (k.startsWith("blockat(")) return readBlockProperty(key, player.serverLevel());
            return switch (k) {
                // Backwards-compatible aliases.
                case "health", "player.health" -> (double) player.getHealth();
                case "max_health", "player.max_health" -> (double) player.getMaxHealth();
                case "absorption", "player.absorption" -> (double) player.getAbsorptionAmount();
                case "food", "player.food" -> (double) player.getFoodData().getFoodLevel();
                case "saturation", "player.saturation" -> (double) player.getFoodData().getSaturationLevel();
                case "level", "player.level" -> (double) player.experienceLevel;
                case "player.experience" -> (double) player.experienceProgress;
                case "player.name" -> player.getGameProfile().getName();
                case "player.gamemode" -> player.gameMode.getGameModeForPlayer().getName();
                case "player.uuid" -> player.getUUID().toString();
                case "player.x" -> player.getX();
                case "player.y" -> player.getY();
                case "player.z" -> player.getZ();
                case "player.dimension" -> player.level().dimension().location().toString();
                case "player.armor" -> (double) player.getArmorValue();
                case "player.air" -> (double) player.getAirSupply();
                case "player.max_air" -> (double) player.getMaxAirSupply();
                case "player.on_ground" -> player.onGround();
                case "player.sprinting" -> player.isSprinting();
                case "player.sneaking" -> player.isCrouching();
                case "player.alive" -> player.isAlive();
                case "player.in_water" -> player.isInWater();
                case "player.underwater" -> player.isUnderWater();
                case "player.invisible" -> player.isInvisible();
                case "player.sleeping" -> player.isSleeping();
                case "player.team" -> player.getTeam() == null ? "" : player.getTeam().getName();
                case "time" -> (double) (player.level().getDayTime() % 24000);
                case "dimension", "dim" -> player.level().dimension().location().toString();
                case "weather" -> player.level().isThundering() ? "thunder" : player.level().isRaining() ? "rain" : "clear";
                default -> {
                    if (k.startsWith("global.")) {
                        String name = key.substring(7);
                        if (!data.globalVars.containsKey(name)) throw new IllegalArgumentException("Unknown global variable: " + name);
                        yield data.globalVars.get(name);
                    }
                    if (k.startsWith("player.")) {
                        String name = key.substring(7);
                        if (!data.playerVars.getOrDefault(player.getUUID(), Map.of()).containsKey(name))
                            throw new IllegalArgumentException("Unknown player variable: " + name);
                        yield data.playerVars.get(player.getUUID()).get(name);
                    }
                    if (data.globalVars.containsKey(key)) yield data.globalVars.get(key);
                    if (data.playerVars.getOrDefault(player.getUUID(), Map.of()).containsKey(key))
                        yield data.playerVars.get(player.getUUID()).get(key);
                    if (Set.of("north", "south", "east", "west", "up", "down", "x", "y", "z", "upper", "lower", "left", "right").contains(k)) yield k;
                    throw new IllegalArgumentException("Unknown variable: " + key);
                }
            };
        }

        private Object readBlockProperty(String expression, ServerLevel level) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^blockAt\\((-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\)\\.([A-Za-z_]+)$").matcher(expression);
            if (!m.matches()) throw new IllegalArgumentException("Invalid blockAt expression");
            BlockPos pos = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            if (!level.hasChunkAt(pos)) throw new IllegalArgumentException("Block chunk is not loaded");
            BlockState state = level.getBlockState(pos);
            Property<?> property = findBlockProperty(state, m.group(4));
            if (property == null) throw new IllegalArgumentException("Block does not support property: " + m.group(4));
            Comparable<?> value = state.getValue(property);
            if (value instanceof Boolean b) return b;
            return value.toString().toLowerCase(Locale.ROOT);
        }

        private boolean compareObjects(Object left, String op, Object right) {
            if (left instanceof Boolean || right instanceof Boolean) {
                boolean l = truthy(left), r = truthy(right);
                return switch (op) { case "==" -> l == r; case "!=" -> l != r; default -> false; };
            }
            if (left instanceof Number ln && right instanceof Number rn)
                return compare(ln.doubleValue(), op, rn.doubleValue());
            String l = String.valueOf(left), r = String.valueOf(right);
            return compareValues(l, op, r);
        }

        private boolean truthy(Object value) {
            if (value instanceof Boolean b) return b;
            if (value instanceof Number n) return n.doubleValue() != 0.0;
            return value != null && !String.valueOf(value).isEmpty() && !String.valueOf(value).equalsIgnoreCase("false");
        }

        private boolean take(String expected) {
            if (index < tokens.size() && tokens.get(index).equals(expected)) { index++; return true; }
            return false;
        }
    }

    private static boolean compare(double x, String op, double y) {
        return switch (op) {
            case "==" -> x == y;
            case "!=" -> x != y;
            case ">" -> x > y;
            case "<" -> x < y;
            case ">=" -> x >= y;
            case "<=" -> x <= y;
            default -> false;
        };
    }

    public static void runActions(ServerPlayer p, MapperData data, List<String> actions) {
        runActions(p, data, null, actions);
    }

    private static void runActions(ServerPlayer p, MapperData data, TriggerZone zone, List<String> actions) {
        for (String a : new ArrayList<>(actions))
            try {
                executeAction(p, data, a);
            } catch (Exception ex) {
                net.mapperzones.MapperZonesMod.LOGGER.warn("Action failed for {}: {}", p.getGameProfile().getName(), a, ex);
                if (zone != null) {
                    String detail = ex.getMessage();
                    if (detail == null || detail.isBlank()) detail = ex.getClass().getSimpleName();
                    zone.lastError = "Action error | Player: " + p.getGameProfile().getName() + " | " + a + " | " + detail;
                    if (zone.lastError.length() > 1000) zone.lastError = zone.lastError.substring(0, 1000);
                    data.dirty();
                    net.mapperzones.network.ModNetwork.sync(p);
                }
                if (net.mapperzones.config.MapperZonesSettings.actionErrorsInChat())
                    p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Action failed for " + p.getGameProfile().getName() + ": " + a));
            }
    }

    public static void executeAction(ServerPlayer p, MapperData data, String raw) {
        if (raw == null || raw.isBlank()) return;
        String input = raw.trim();
        java.util.regex.Matcher varSet = java.util.regex.Pattern.compile("(?i)^var\\.player\\.([A-Za-z_][A-Za-z0-9_-]*)\\.set\\s*(?:==|=)\\s*(.+)$").matcher(input);
        if (varSet.matches()) {
            String name = varSet.group(1);
            String value = expandActionValue(p, data, varSet.group(2).trim());
            Map<String, String> vars = data.playerVars.computeIfAbsent(p.getUUID(), ignored -> new java.util.LinkedHashMap<>());
            if (!value.equals(vars.get(name))) { vars.put(name, value); data.dirty(); }
            return;
        }
        java.util.regex.Matcher varRemove = java.util.regex.Pattern.compile("(?i)^var\\.player\\.([A-Za-z_][A-Za-z0-9_-]*)\\.remove$").matcher(input);
        if (varRemove.matches()) {
            Map<String, String> vars = data.playerVars.get(p.getUUID());
            if (vars != null && vars.remove(varRemove.group(1)) != null) {
                if (vars.isEmpty()) data.playerVars.remove(p.getUUID());
                data.dirty();
            }
            return;
        }
        java.util.regex.Matcher blockSet = java.util.regex.Pattern.compile("(?i)^blockAt\\((-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\)\\.([A-Za-z_]+)\\s*=\\s*([A-Za-z0-9_-]+)$").matcher(input);
        if (blockSet.matches()) {
            setBlockProperty(p, p.serverLevel(), Integer.parseInt(blockSet.group(1)), Integer.parseInt(blockSet.group(2)), Integer.parseInt(blockSet.group(3)), blockSet.group(4), blockSet.group(5));
            return;
        }
        String[] a = input.split("\\s+");
        String type = a[0].toLowerCase(Locale.ROOT);
        String tail = input.length() > a[0].length() ? input.substring(a[0].length()).trim() : "";
        // Accept both legacy whitespace syntax (sound minecraft:...) and compact
        // builder syntax (sound:minecraft:...). Only known action prefixes are split;
        // resource identifiers such as minecraft:flame remain intact.
        int colon = a[0].indexOf(':');
        if (colon > 0) {
            String prefix = a[0].substring(0, colon).toLowerCase(Locale.ROOT);
            if (Set.of("command", "sound", "particle", "effect", "teleport", "freeze", "inventory", "redstone", "zone", "delay").contains(prefix)) {
                type = prefix;
                String firstValue = a[0].substring(colon + 1);
                tail = firstValue + (tail.isEmpty() ? "" : " " + tail);
                if (type.equals("command")) {
                    runCommand(p, tail, data);
                    return;
                }
                a = (type + (tail.isEmpty() ? "" : " " + tail)).split("\\s+");
            }
        }
        switch (type) {
            case "delay" -> {
                int split = tail.indexOf(' ');
                if (split > 0) {
                    int ticks = Math.max(1, Math.min(72000, Integer.parseInt(tail.substring(0, split))));
                    String delayed = tail.substring(split + 1).trim();
                    if (!delayed.isEmpty()) {
                        if (data.pendingActions.size() >= 10000) {
                            net.mapperzones.MapperZonesMod.LOGGER.warn("MapperZones scheduled-action limit reached; dropping delayed action");
                            return;
                        }
                        CompoundTag pending = new CompoundTag();
                        pending.putLong("at", p.getServer().overworld().getGameTime() + ticks);
                        pending.putString("player", p.getUUID().toString());
                        pending.putString("action", delayed);
                        data.pendingActions.add(pending);
                        data.dirty();
                    }
                }
            }
            case "command" -> runCommand(p, tail, data);
            case "sound" -> {
                if (a.length < 2) return;
                ResourceLocation id = ResourceLocation.tryParse(a[1]);
                SoundEvent snd = id == null ? null : ForgeRegistries.SOUND_EVENTS.getValue(id);
                if (snd != null) {
                    float vol = a.length > 2 ? Float.parseFloat(a[2]) : 1f, pitch = a.length > 3 ? Float.parseFloat(a[3]) : 1f;
                    p.level().playSound(null, p.blockPosition(), snd, net.minecraft.sounds.SoundSource.PLAYERS, vol, pitch);
                }
            }
            case "particle" -> {
                if (a.length < 2) return;
                ResourceLocation id = ResourceLocation.tryParse(a[1]);
                ParticleType<?> typeP = id == null ? null : BuiltInRegistries.PARTICLE_TYPE.get(id);
                int count = a.length > 2 ? Math.max(1, Math.min(200, Integer.parseInt(a[2]))) : 12;
                if (typeP instanceof SimpleParticleType simple)
                    p.serverLevel().sendParticles(simple, p.getX(), p.getY() + 1, p.getZ(), count, .35, .5, .35, .02);
            }
            case "effect" -> {
                if (a.length < 2) return;
                ResourceLocation id = ResourceLocation.tryParse(a[1]);
                MobEffect effect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
                if (effect != null)
                    p.addEffect(new MobEffectInstance(effect, (a.length > 2 ? Integer.parseInt(a[2]) : 5) * 20, a.length > 3 ? Integer.parseInt(a[3]) : 0));
            }
            case "teleport" -> {
                if (a.length >= 4)
                    p.teleportTo(Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]));
            }
            case "freeze" -> {
                int ticks = a.length > 1 ? Math.max(1, Math.min(12000, Integer.parseInt(a[1]))) : 20;
                FREEZE_UNTIL.merge(p.getUUID(), p.getServer().overworld().getGameTime() + ticks, Math::max);
            }
            case "inventory" -> {
                if (a.length < 2) return;
                UUID id = p.getUUID();
                if (a[1].equalsIgnoreCase("save")) {
                    CompoundTag t = new CompoundTag();
                    t.put("items", p.getInventory().save(new ListTag()));
                    data.savedInventories.put(id, t);
                    data.dirty();
                } else if (a[1].equalsIgnoreCase("restore")) {
                    CompoundTag t = data.savedInventories.get(id);
                    if (t != null && t.contains("items", 9)) {
                        p.getInventory().clearContent();
                        p.getInventory().load(t.getList("items", 10));
                        p.inventoryMenu.broadcastChanges();
                    }
                }
            }
            case "redstone" -> {
                if (a.length < 5) return;
                BlockPos pos = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                int ticks = Math.max(1, Math.min(72000, Integer.parseInt(a[4])));
                ServerLevel l = p.serverLevel();
                BlockState old = l.getBlockState(pos);
                l.setBlock(pos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                if (REDSTONE.size() >= 10000) {
                    // Avoid leaving an untracked temporary block behind when overloaded.
                    l.setBlock(pos, old, 3);
                    net.mapperzones.MapperZonesMod.LOGGER.warn("MapperZones temporary-redstone limit reached; refusing action");
                    return;
                }
                REDSTONE.add(new RedstoneRestore(p.getServer().overworld().getGameTime() + ticks, l.dimension().location(), pos, old));
            }
            case "zone" -> {
                if (a.length < 3) return;
                // Use the same case-insensitive name normalization as commands and GUI.
                final String zoneName = a[2];
                String zoneKey = zoneName.toLowerCase(Locale.ROOT);
                TriggerZone z = data.zones.get(zoneKey);
                if (z == null) {
                    // Older/imported zone data may have a key that differs from the display name.
                    z = data.zones.values().stream()
                            .filter(candidate -> candidate.name.equalsIgnoreCase(zoneName))
                            .findFirst().orElse(null);
                }
                if (z == null) {
                    net.mapperzones.MapperZonesMod.LOGGER.warn("MapperZones: zone action references unknown zone '{}': {}", a[2], raw);
                    return;
                }
                switch (a[1].toLowerCase(Locale.ROOT)) {
                    case "enable" -> z.enabled = true;
                    case "disable" -> { z.enabled = false; z.currentlyInside.clear(); z.nextStayAt.clear(); }
                    case "reset" -> {
                        z.triggeredPlayers.clear();
                        z.oneTimeEvents.clear();
                        z.lastTriggered.clear();
                        z.eventLastTriggered.clear();
                        z.currentlyInside.clear();
                        z.nextStayAt.clear();
                    }
                    default -> {
                        net.mapperzones.MapperZonesMod.LOGGER.warn("MapperZones: unknown zone action '{}': {}", a[1], raw);
                        return;
                    }
                }
                data.dirty();
                // Zone state is authoritative on the server, but boundaries and labels are
                // rendered from the client snapshot. Refresh all connected operators/clients.
                for (ServerPlayer online : p.getServer().getPlayerList().getPlayers()) {
                    net.mapperzones.network.ModNetwork.sync(online);
                }
            }
            default -> {
                if (raw.startsWith("command:")) runCommand(p, raw.substring(8), data);
            }
        }
    }

    private static Property<?> findBlockProperty(BlockState state, String requested) {
        String name = requested.equalsIgnoreCase("direction") ? "facing" : requested;
        for (Property<?> property : state.getProperties())
            if (property.getName().equalsIgnoreCase(name)) return property;
        return null;
    }

    private static String expandActionValue(ServerPlayer player, MapperData data, String rawValue) {
        String value = rawValue.trim();
        if (value.length() >= 2 && value.startsWith("(") && value.endsWith(")")) value = value.substring(1, value.length() - 1).trim();
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'"))))
            value = value.substring(1, value.length() - 1);
        value = data.expand(player.getUUID(), value);
        value = value.replace("${player.name}", player.getGameProfile().getName()).replace("${player.uuid}", player.getUUID().toString());
        return value;
    }

    private static void setBlockProperty(ServerPlayer actor, ServerLevel level, int x, int y, int z, String requested, String value) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.hasChunkAt(pos)) throw new IllegalArgumentException("Block chunk is not loaded at " + pos);
        BlockState state = level.getBlockState(pos);
        Property<?> property = findBlockProperty(state, requested);
        if (property == null) throw new IllegalArgumentException("Block " + state.getBlock() + " does not support property " + requested);
        setPropertyValue(actor, level, pos, state, property, value);
    }

    private static <T extends Comparable<T>> void setPropertyValue(ServerPlayer actor, ServerLevel level, BlockPos pos, BlockState state, Property<T> property, String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        Optional<T> parsed = property.getValue(normalized);
        if (parsed.isEmpty()) throw new IllegalArgumentException("Invalid value '" + value + "' for property " + property.getName());

        // Use the vanilla door operation rather than directly editing OPEN. The
        // vanilla method updates both halves and emits the correct block updates/sound.
        // Direct state writes can appear to work on the server but leave doors closed
        // or immediately reset, especially for iron doors without redstone power.
        if (state.getBlock() instanceof DoorBlock
                && property.getName().equalsIgnoreCase("open")
                && state.hasProperty(BlockStateProperties.OPEN)) {
            ((DoorBlock) state.getBlock()).setOpen(actor, level, state, pos, Boolean.parseBoolean(normalized));
            return;
        }

        BlockState changed = state.setValue(property, parsed.get());
        level.setBlock(pos, changed, 3);
    }

    private static void runCommand(ServerPlayer p, String cmd, MapperData d) {
        // Editor soft-wrapping is visual only, but normalize line separators defensively
        // before dispatch so a command can never pass a visual/accidental newline into
        // Brigadier (for example, making /say split its message across chat lines).
        String expanded = expand(d, p, cmd)
                .replace("\r\n", " ")
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim();
        if (expanded.startsWith("/")) expanded = expanded.substring(1);
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), expanded);
    }

    public static String expand(MapperData d, ServerPlayer p, String text) {
        String out = text;
        // Built-in player properties available to action placeholders.
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("name", p.getGameProfile().getName());
        properties.put("uuid", p.getUUID().toString());
        properties.put("gamemode", p.gameMode.getGameModeForPlayer().getName());
        properties.put("health", Double.toString(p.getHealth()));
        properties.put("max_health", Double.toString(p.getMaxHealth()));
        properties.put("absorption", Double.toString(p.getAbsorptionAmount()));
        properties.put("food", Integer.toString(p.getFoodData().getFoodLevel()));
        properties.put("saturation", Float.toString(p.getFoodData().getSaturationLevel()));
        properties.put("level", Integer.toString(p.experienceLevel));
        properties.put("experience", Float.toString(p.experienceProgress));
        properties.put("x", Double.toString(p.getX()));
        properties.put("y", Double.toString(p.getY()));
        properties.put("z", Double.toString(p.getZ()));
        properties.put("dimension", p.level().dimension().location().toString());
        properties.put("armor", Integer.toString(p.getArmorValue()));
        properties.put("air", Integer.toString(p.getAirSupply()));
        properties.put("max_air", Integer.toString(p.getMaxAirSupply()));
        properties.put("on_ground", Boolean.toString(p.onGround()));
        properties.put("sprinting", Boolean.toString(p.isSprinting()));
        properties.put("sneaking", Boolean.toString(p.isCrouching()));
        properties.put("alive", Boolean.toString(p.isAlive()));
        properties.put("in_water", Boolean.toString(p.isInWater()));
        properties.put("underwater", Boolean.toString(p.isUnderWater()));
        properties.put("invisible", Boolean.toString(p.isInvisible()));
        properties.put("sleeping", Boolean.toString(p.isSleeping()));
        properties.put("team", p.getTeam() == null ? "" : p.getTeam().getName());
        for (var e : d.globalVars.entrySet()) out = out.replace("${" + e.getKey() + "}", e.getValue());
        for (var e : d.playerVars.getOrDefault(p.getUUID(), Map.of()).entrySet())
            out = out.replace("${player." + e.getKey() + "}", e.getValue());
        // Built-in properties take precedence over custom variables with reserved names.
        for (var e : properties.entrySet()) {
            out = out.replace("${player." + e.getKey() + "}", e.getValue());
        }
        return out;
    }
}
