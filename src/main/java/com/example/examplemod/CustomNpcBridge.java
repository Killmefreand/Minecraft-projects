package com.example.examplemod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

public final class CustomNpcBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String NPC_INTERACT_EVENT = "noppes.npcs.api.event.NpcEvent$InteractEvent";
    private static final String DIALOG_OPEN_EVENT = "noppes.npcs.api.event.DialogEvent$OpenEvent";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("landbridge_npc_rules.json");

    private RulesConfig cachedConfig;
    private long cachedModifiedTime = Long.MIN_VALUE;
    private final Map<String, Long> lastDeniedMessages = new LinkedHashMap<>();

    public CustomNpcBridge() {
        LOGGER.info("[Landbridge NPC Bridge] Initializing. Config path: {}", CONFIG_PATH);
        RulesConfig config = loadConfig();
        LOGGER.info("[Landbridge NPC Bridge] Ready. Loaded {} NPC faction rule(s). CustomNPCs loaded now: {}",
                config.npcFactions.size(), isCustomNpcLoaded());
    }

    @SubscribeEvent
    public void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        LOGGER.info("[Landbridge NPC Bridge] Saw Forge EntityInteract targetClass={} cancelable={}",
                event.getTarget().getClass().getName(), event.isCancelable());
        handleEntityAccess(event, event.getTarget(), player);
    }

    @SubscribeEvent
    public void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        LOGGER.info("[Landbridge NPC Bridge] Saw Forge EntityInteractSpecific targetClass={} cancelable={}",
                event.getTarget().getClass().getName(), event.isCancelable());
        handleEntityAccess(event, event.getTarget(), player);
    }

    @SubscribeEvent
    public void onCustomNpcEvent(Event event) {
        String eventName = event.getClass().getName();
        if (eventName.startsWith("noppes.npcs")) {
            LOGGER.info("[Landbridge NPC Bridge] Saw CustomNPC event: {} cancelable={}",
                    eventName, event.isCancelable());
        }

        if (!isCustomNpcLoaded()) {
            if (eventName.startsWith("noppes.npcs")) {
                LOGGER.info("[Landbridge NPC Bridge] Ignoring {} because CustomNPCs is not marked loaded.", eventName);
            }
            return;
        }

        if (NPC_INTERACT_EVENT.equals(eventName) || DIALOG_OPEN_EVENT.equals(eventName)) {
            handleNpcAccess(event);
        } else if (eventName.startsWith("noppes.npcs")) {
            LOGGER.info("[Landbridge NPC Bridge] CustomNPC event {} is not an access event; skipping.", eventName);
        }
    }

    private void handleEntityAccess(PlayerInteractEvent event, Entity target, ServerPlayer player) {
        if (!isCustomNpcLoaded()) {
            LOGGER.info("[Landbridge NPC Bridge] Forge interaction ignored because CustomNPCs is not loaded.");
            return;
        }

        if (!isLikelyCustomNpc(target)) {
            LOGGER.info("[Landbridge NPC Bridge] Target is not a CustomNPC entity. Allowing.");
            return;
        }

        String npcFaction = getNpcFactionName(target);
        if (isBlank(npcFaction)) {
            LOGGER.info("[Landbridge NPC Bridge] Forge interaction: NPC has no faction. Allowing.");
            return;
        }

        FactionRule rule = getRuleForFaction(npcFaction);
        if (rule == null) {
            LOGGER.info("[Landbridge NPC Bridge] Forge interaction: no rule for faction '{}'. Allowing.", npcFaction);
            return;
        }

        if (rule.allowAll) {
            LOGGER.info("[Landbridge NPC Bridge] Forge interaction: faction '{}' allowAll=true. Allowing.", npcFaction);
            return;
        }

        PlayerTeam playerTeam = player.getScoreboard().getPlayersTeam(player.getScoreboardName());
        String playerTeamName = playerTeam != null ? playerTeam.getName() : "<none>";
        boolean allowed = isPlayerAllowed(player, rule);
        LOGGER.info("[Landbridge NPC Bridge] Forge interaction: npcFaction='{}' player='{}' vanillaTeam='{}' allowedTeams={} allowed={}",
                npcFaction, player.getScoreboardName(), playerTeamName, Arrays.toString(rule.allowedTeams), allowed);
        if (allowed) {
            return;
        }

        cancelInteraction(event);
        String message = isBlank(rule.denyMessage)
                ? "Этот NPC не говорит с твоей командой."
                : formatMessage(rule.denyMessage, playerTeam, playerTeamName, npcFaction);
        sendNpcLine(target, player, message);
        player.closeContainer();
        LOGGER.info("[Landbridge NPC Bridge] Forge interaction denied. Message='{}'", message);
    }

    private void handleNpcAccess(Event event) {
        LOGGER.info("[Landbridge NPC Bridge] Handling access event: {}", event.getClass().getName());
        Object npcApi = getFieldValue(event, "npc");
        Object playerApi = getFieldValue(event, "player");
        if (npcApi == null || playerApi == null) {
            LOGGER.warn("[Landbridge NPC Bridge] Missing npc/player field. npc={}, player={}, eventClass={}",
                    npcApi != null, playerApi != null, event.getClass().getName());
            return;
        }

        String npcFaction = getNpcFactionName(npcApi);
        if (isBlank(npcFaction)) {
            LOGGER.info("[Landbridge NPC Bridge] NPC has no CustomNPC faction or faction name is blank. Allowing.");
            return;
        }

        RulesConfig config = loadConfig();
        String normalizedFaction = normalize(npcFaction);
        FactionRule rule = getRuleForFaction(npcFaction);
        LOGGER.info("[Landbridge NPC Bridge] NPC faction='{}' normalized='{}' ruleFound={}",
                npcFaction, normalizedFaction, rule != null);
        if (rule == null) {
            LOGGER.info("[Landbridge NPC Bridge] No rule for NPC faction '{}'. Allowing.", npcFaction);
            return;
        }

        if (rule.allowAll) {
            LOGGER.info("[Landbridge NPC Bridge] Rule for '{}' has allowAll=true. Allowing.", npcFaction);
            return;
        }

        ServerPlayer player = callServerPlayer(playerApi, "getMCEntity");
        if (player == null) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not resolve ServerPlayer from CustomNPC player API. Allowing.");
            return;
        }

        PlayerTeam playerTeam = player.getScoreboard().getPlayersTeam(player.getScoreboardName());
        String playerTeamName = playerTeam != null ? playerTeam.getName() : "<none>";
        boolean allowed = isPlayerAllowed(player, rule);
        LOGGER.info("[Landbridge NPC Bridge] Player='{}' vanillaTeam='{}' allowedTeams={} allowed={}",
                player.getScoreboardName(), playerTeamName, Arrays.toString(rule.allowedTeams), allowed);
        if (allowed) {
            LOGGER.info("[Landbridge NPC Bridge] Access allowed.");
            return;
        }

        if (event.isCancelable()) {
            event.setCanceled(true);
            LOGGER.info("[Landbridge NPC Bridge] Event canceled.");
        } else {
            LOGGER.warn("[Landbridge NPC Bridge] Event is not cancelable; trying to close GUI after deny.");
        }
        String message = isBlank(rule.denyMessage)
                ? "Этот NPC не говорит с твоей командой."
                : formatMessage(rule.denyMessage, playerTeam, playerTeamName, npcFaction);
        sendNpcLine(npcApi, player, message);
        callVoid(playerApi, "closeGui", new Class<?>[0]);
        LOGGER.info("[Landbridge NPC Bridge] Access denied. Message='{}'", message);
    }

    private FactionRule getRuleForFaction(String npcFaction) {
        RulesConfig config = loadConfig();
        return config.npcFactions.get(normalize(npcFaction));
    }

    private boolean isLikelyCustomNpc(Entity target) {
        return target.getClass().getName().startsWith("noppes.npcs.entity.");
    }

    private void cancelInteraction(PlayerInteractEvent event) {
        if (event.isCancelable()) {
            event.setCanceled(true);
        }

        event.setCancellationResult(InteractionResult.FAIL);
        LOGGER.info("[Landbridge NPC Bridge] Forge interaction canceled.");
    }

    private boolean isCustomNpcLoaded() {
        return ModList.get().isLoaded("customnpcs");
    }

    private boolean isPlayerAllowed(ServerPlayer player, FactionRule rule) {
        PlayerTeam team = player.getScoreboard().getPlayersTeam(player.getScoreboardName());
        if (team == null) {
            return true;
        }

        if (rule.allowedTeams == null) {
            return false;
        }

        String playerTeam = normalize(team.getName());
        return Arrays.stream(rule.allowedTeams)
                .map(CustomNpcBridge::normalize)
                .anyMatch(playerTeam::equals);
    }

    private String formatMessage(String message, PlayerTeam playerTeam, String playerTeamName, String npcFaction) {
        String teamDisplayName = playerTeam != null ? playerTeam.getDisplayName().getString() : playerTeamName;
        return message
                .replace("{team}", teamDisplayName)
                .replace("<team>", teamDisplayName)
                .replace("%team%", teamDisplayName)
                .replace("{team_id}", playerTeamName)
                .replace("<team_id>", playerTeamName)
                .replace("%team_id%", playerTeamName)
                .replace("{npc_faction}", npcFaction);
    }

    private String getNpcFactionName(Object npcApi) {
        Object factionApi = callObject(npcApi, "getFaction");
        if (factionApi == null) {
            return "";
        }

        return callString(factionApi, "getName");
    }

    private RulesConfig loadConfig() {
        try {
            createDefaultConfigIfMissing();
            long modifiedTime = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
            if (cachedConfig != null && cachedModifiedTime == modifiedTime) {
                LOGGER.info("[Landbridge NPC Bridge] Using cached config with {} rule(s).",
                        cachedConfig.npcFactions.size());
                return cachedConfig;
            }

            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                RulesConfig config = GSON.fromJson(reader, RulesConfig.class);
                cachedConfig = config != null ? config : new RulesConfig();
                if (ensureDefaultRules(cachedConfig)) {
                    saveConfig(cachedConfig);
                    modifiedTime = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
                }
                cachedModifiedTime = modifiedTime;
                LOGGER.info("[Landbridge NPC Bridge] Loaded config from {} with {} rule(s).",
                        CONFIG_PATH, cachedConfig.npcFactions.size());
                return cachedConfig;
            }
        } catch (IOException exception) {
            LOGGER.error("[Landbridge NPC Bridge] Failed to load config {}. Using fallback empty config.",
                    CONFIG_PATH, exception);
            return cachedConfig != null ? cachedConfig : new RulesConfig();
        }
    }

    private void createDefaultConfigIfMissing() throws IOException {
        if (Files.exists(CONFIG_PATH)) {
            LOGGER.info("[Landbridge NPC Bridge] Config already exists: {}", CONFIG_PATH);
            return;
        }

        Files.createDirectories(CONFIG_PATH.getParent());
        RulesConfig config = new RulesConfig();
        ensureDefaultRules(config);
        saveConfig(config);
        LOGGER.info("[Landbridge NPC Bridge] Created default config: {}", CONFIG_PATH);
    }

    private void saveConfig(RulesConfig config) throws IOException {
        try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
            GSON.toJson(config, writer);
        }
        LOGGER.info("[Landbridge NPC Bridge] Saved config: {}", CONFIG_PATH);
    }

    private boolean ensureDefaultRules(RulesConfig config) {
        boolean changed = false;
        if (config.npcFactions == null) {
            config.npcFactions = new LinkedHashMap<>();
            changed = true;
        }

        changed |= addRuleIfMissing(config, "flowers", new String[] { "flowers" },
                "Я говорю только с кланом Цветов.");
        changed |= addRuleIfMissing(config, "wolfs", new String[] { "wolfs", "wolves" },
                "Я говорю только с кланом Волков.");
        changed |= addRuleIfMissing(config, "wolves", new String[] { "wolfs", "wolves" },
                "Я говорю только с кланом Волков.");
        changed |= addRuleIfMissing(config, "blue", new String[] { "blue" },
                "Я не говорю с представителями {team}.");
        changed |= addRuleIfMissing(config, "red", new String[] { "red" },
                "Я не говорю с представителями {team}.");
        changed |= addNeutralRuleIfMissing(config, "neutral");
        changed |= addNeutralRuleIfMissing(config, "neutrals");
        changed |= addNeutralRuleIfMissing(config, "neitral");
        return changed;
    }

    private boolean addRuleIfMissing(RulesConfig config, String factionName, String[] allowedTeams, String denyMessage) {
        String key = normalize(factionName);
        if (config.npcFactions.containsKey(key)) {
            return false;
        }

        FactionRule rule = new FactionRule();
        rule.allowedTeams = allowedTeams;
        rule.denyMessage = denyMessage;
        config.npcFactions.put(key, rule);
        return true;
    }

    private boolean addNeutralRuleIfMissing(RulesConfig config, String factionName) {
        String key = normalize(factionName);
        if (config.npcFactions.containsKey(key)) {
            return false;
        }

        FactionRule rule = new FactionRule();
        rule.allowAll = true;
        config.npcFactions.put(key, rule);
        return true;
    }

    private static Object getFieldValue(Object target, String name) {
        try {
            Field field = target.getClass().getField(name);
            return field.get(target);
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not read public field '{}' from {}.",
                    name, target.getClass().getName(), exception);
            return null;
        }
    }

    private static int callInt(Object target, String methodName, int fallback) {
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            return value instanceof Number number ? number.intValue() : fallback;
        } catch (ReflectiveOperationException exception) {
            return fallback;
        }
    }

    private static Object callObject(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            return method.invoke(target);
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not call {}.{}().",
                    target.getClass().getName(), methodName, exception);
            return null;
        }
    }

    private static String callString(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            return value instanceof String text ? text : "";
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not call {}.{}() as String.",
                    target.getClass().getName(), methodName, exception);
            return "";
        }
    }

    private static ServerPlayer callServerPlayer(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            return value instanceof ServerPlayer player ? player : null;
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not call {}.{}() as ServerPlayer.",
                    target.getClass().getName(), methodName, exception);
            return null;
        }
    }

    private static void callVoid(Object target, String methodName, Class<?>[] parameterTypes, Object... args) {
        try {
            Method method = target.getClass().getMethod(methodName, parameterTypes);
            method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not call {}.{} with {} arg(s).",
                    target.getClass().getName(), methodName, args.length, exception);
        }
    }

    private void sendNpcLine(Object npcApi, ServerPlayer player, String message) {
        long now = player.serverLevel().getGameTime();
        Long lastTime = lastDeniedMessages.get(player.getScoreboardName());
        if (lastTime != null && now - lastTime < 20) {
            LOGGER.info("[Landbridge NPC Bridge] Deny message throttled for player '{}'.", player.getScoreboardName());
            return;
        }

        lastDeniedMessages.put(player.getScoreboardName(), now);
        try {
            Class<?> lineClass = Class.forName("noppes.npcs.controllers.data.Line");
            Object line = lineClass.getConstructor(String.class).newInstance(message);
            Method sayMethod = npcApi.getClass().getMethod("say", Player.class, lineClass);
            sayMethod.invoke(npcApi, player, line);
            LOGGER.info("[Landbridge NPC Bridge] Sent NPC line bubble.");
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("[Landbridge NPC Bridge] Could not send NPC line bubble; falling back to system message.",
                    exception);
            player.sendSystemMessage(Component.literal(message));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }

        StringBuilder normalized = new StringBuilder();
        String lower = value.trim().toLowerCase();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                normalized.append(c);
            }
        }

        return normalized.toString();
    }

    private static final class RulesConfig {
        Map<String, FactionRule> npcFactions = new LinkedHashMap<>();
    }

    private static final class FactionRule {
        boolean allowAll;
        String[] allowedTeams;
        String denyMessage;
    }
}
