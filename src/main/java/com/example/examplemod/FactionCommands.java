package com.example.examplemod;

import java.util.LinkedHashSet;
import java.util.Set;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

public final class FactionCommands {
    private static final String TRUST_OBJECTIVE = "trust";
    private static final SimpleCommandExceptionType PLAYER_HAS_NO_TEAM = new SimpleCommandExceptionType(
            Component.literal("Player is not in a team.")
    );
    private static final SimpleCommandExceptionType TEAM_NOT_FOUND = new SimpleCommandExceptionType(
            Component.literal("Team not found.")
    );

    private FactionCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("landridge")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("trust")
                        .then(Commands.literal("add")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                                .executes(context -> addTrust(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(context, "player"),
                                                        IntegerArgumentType.getInteger(context, "amount")
                                                )))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                                .executes(context -> removeTrust(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(context, "player"),
                                                        IntegerArgumentType.getInteger(context, "amount")
                                                )))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                                .executes(context -> setTrust(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(context, "player"),
                                                        IntegerArgumentType.getInteger(context, "amount")
                                                )))))
                        .then(Commands.literal("addteam")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (String teamName : context.getSource().getServer().getScoreboard().getTeamNames()) {
                                                builder.suggest(teamName);
                                            }

                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                                .executes(context -> addTeamTrust(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context, "team"),
                                                        IntegerArgumentType.getInteger(context, "amount")
                                                )))))
                        .then(Commands.literal("recalc")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (String teamName : context.getSource().getServer().getScoreboard().getTeamNames()) {
                                                builder.suggest(teamName);
                                            }

                                            return builder.buildFuture();
                                        })
                                        .executes(context -> recalculateTeamTrust(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "team")
                                        ))))
                        .then(Commands.literal("recalconline")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (String teamName : context.getSource().getServer().getScoreboard().getTeamNames()) {
                                                builder.suggest(teamName);
                                            }

                                            return builder.buildFuture();
                                        })
                                        .executes(context -> recalculateOnlineTeamTrust(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "team")
                                        ))))
                        .then(Commands.literal("resetteam")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (String teamName : context.getSource().getServer().getScoreboard().getTeamNames()) {
                                                builder.suggest(teamName);
                                            }

                                            return builder.buildFuture();
                                        })
                                        .executes(context -> resetTeamTrust(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "team")
                                        ))))
                        .then(Commands.literal("forget")
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .executes(context -> forgetPlayer(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "player")
                                        ))))
                        .then(Commands.literal("debug")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (String teamName : context.getSource().getServer().getScoreboard().getTeamNames()) {
                                                builder.suggest(teamName);
                                            }

                                            return builder.buildFuture();
                                        })
                                        .executes(context -> debugTeamTrust(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "team")
                                        ))))
                        .then(Commands.literal("sync")
                                .executes(context -> syncNow(context.getSource())))));
    }

    private static int addTrust(CommandSourceStack source, ServerPlayer player, int amount) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        Objective objective = getOrCreateTrustObjective(scoreboard);
        PlayerTeam team = getPlayersTeamOrThrow(scoreboard, player);
        String playerName = player.getScoreboardName();
        Score playerScore = scoreboard.getOrCreatePlayerScore(playerName, objective);

        FactionMemberData.get(source.getServer()).rememberMember(team.getName(), playerName);
        playerScore.setScore(playerScore.getScore() + amount);
        recalculateTeamTrust(source.getServer(), team, scoreboard, objective);
        FactionSyncService.sendToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Added " + amount + " trust to " + playerName + "."), true);
        return playerScore.getScore();
    }

    private static int removeTrust(CommandSourceStack source, ServerPlayer player, int amount) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        Objective objective = getOrCreateTrustObjective(scoreboard);
        PlayerTeam team = getPlayersTeamOrThrow(scoreboard, player);
        String playerName = player.getScoreboardName();
        Score playerScore = scoreboard.getOrCreatePlayerScore(playerName, objective);

        FactionMemberData.get(source.getServer()).rememberMember(team.getName(), playerName);
        playerScore.setScore(playerScore.getScore() - amount);
        recalculateTeamTrust(source.getServer(), team, scoreboard, objective);
        FactionSyncService.sendToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Removed " + amount + " trust from " + playerName + "."), true);
        return playerScore.getScore();
    }

    private static int setTrust(CommandSourceStack source, ServerPlayer player, int amount) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        Objective objective = getOrCreateTrustObjective(scoreboard);
        PlayerTeam team = getPlayersTeamOrThrow(scoreboard, player);
        String playerName = player.getScoreboardName();
        Score playerScore = scoreboard.getOrCreatePlayerScore(playerName, objective);

        FactionMemberData.get(source.getServer()).rememberMember(team.getName(), playerName);
        playerScore.setScore(amount);
        recalculateTeamTrust(source.getServer(), team, scoreboard, objective);
        FactionSyncService.sendToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Set " + playerName + " trust to " + amount + "."), true);
        return amount;
    }

    private static int addTeamTrust(CommandSourceStack source, String teamName, int amount) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            throw TEAM_NOT_FOUND.create();
        }

        Objective objective = getOrCreateTrustObjective(scoreboard);

        FactionSyncService.rememberOnlineMembers(source.getServer());
        Set<String> memberNames = getKnownTeamMemberNames(source.getServer(), scoreboard, team);
        for (String memberName : memberNames) {
            if (!FactionMemberData.isValidName(memberName)) {
                continue;
            }

            Score playerScore = scoreboard.getOrCreatePlayerScore(memberName, objective);
            playerScore.setScore(playerScore.getScore() + amount);
        }

        recalculateTeamTrust(team, scoreboard, objective, memberNames);
        FactionSyncService.sendToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Added " + amount + " trust to every member of " + teamName + "."), true);
        return memberNames.size();
    }

    private static int recalculateTeamTrust(CommandSourceStack source, String teamName) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            throw TEAM_NOT_FOUND.create();
        }

        Objective objective = getOrCreateTrustObjective(scoreboard);
        FactionSyncService.rememberOnlineMembers(source.getServer());
        Set<String> memberNames = getKnownTeamMemberNames(source.getServer(), scoreboard, team);
        recalculateTeamTrust(team, scoreboard, objective, memberNames);
        FactionSyncService.sendToAll(source.getServer());

        int total = scoreboard.getOrCreatePlayerScore(team.getName(), objective).getScore();
        source.sendSuccess(() -> Component.literal("Recalculated " + team.getName() + " trust to " + total
                + " from " + memberNames.size() + " member(s)."), true);
        return total;
    }

    private static int recalculateOnlineTeamTrust(CommandSourceStack source, String teamName) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            throw TEAM_NOT_FOUND.create();
        }

        Objective objective = getOrCreateTrustObjective(scoreboard);
        Set<String> memberNames = getOnlineTeamMemberNames(source.getServer(), scoreboard, team);
        recalculateTeamTrust(team, scoreboard, objective, memberNames);
        FactionSyncService.sendToAll(source.getServer());

        int total = scoreboard.getOrCreatePlayerScore(team.getName(), objective).getScore();
        source.sendSuccess(() -> Component.literal("Recalculated online " + team.getName() + " trust to " + total
                + " from " + memberNames.size() + " online member(s)."), true);
        return total;
    }

    private static int resetTeamTrust(CommandSourceStack source, String teamName) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            throw TEAM_NOT_FOUND.create();
        }

        Objective objective = getOrCreateTrustObjective(scoreboard);
        FactionSyncService.rememberOnlineMembers(source.getServer());
        Set<String> memberNames = getKnownTeamMemberNames(source.getServer(), scoreboard, team);

        for (String memberName : memberNames) {
            if (!FactionMemberData.isValidName(memberName)) {
                continue;
            }

            scoreboard.getOrCreatePlayerScore(memberName, objective).setScore(0);
        }

        scoreboard.getOrCreatePlayerScore(team.getName(), objective).setScore(0);
        FactionSyncService.sendToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Reset " + team.getName() + " trust and "
                + memberNames.size() + " member score(s) to 0."), true);
        return memberNames.size();
    }

    private static int debugTeamTrust(CommandSourceStack source, String teamName) throws CommandSyntaxException {
        Scoreboard scoreboard = source.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            throw TEAM_NOT_FOUND.create();
        }

        Objective objective = getOrCreateTrustObjective(scoreboard);
        FactionSyncService.rememberOnlineMembers(source.getServer());
        Set<String> memberNames = getKnownTeamMemberNames(source.getServer(), scoreboard, team);
        Set<String> onlineMemberNames = getOnlineTeamMemberNames(source.getServer(), scoreboard, team);
        int storedTeamScore = scoreboard.hasPlayerScore(team.getName(), objective)
                ? scoreboard.getOrCreatePlayerScore(team.getName(), objective).getScore()
                : 0;
        int calculatedTotal = calculateTeamTrust(scoreboard, objective, memberNames);
        int onlineCalculatedTotal = calculateTeamTrust(scoreboard, objective, onlineMemberNames);

        source.sendSuccess(() -> Component.literal("Team id: " + team.getName()
                + " | display: " + team.getDisplayName().getString()), false);
        source.sendSuccess(() -> Component.literal("Raw /team members: " + String.join(", ", team.getPlayers())), false);
        source.sendSuccess(() -> Component.literal("Stored team trust: " + storedTeamScore
                + " | calculated from players: " + calculatedTotal), false);
        source.sendSuccess(() -> Component.literal("Online calculated: " + onlineCalculatedTotal
                + " from " + onlineMemberNames.size() + " online member(s)."), false);

        for (String memberName : memberNames) {
            if (!FactionMemberData.isValidName(memberName)) {
                continue;
            }

            int score = scoreboard.hasPlayerScore(memberName, objective)
                    ? scoreboard.getOrCreatePlayerScore(memberName, objective).getScore()
                    : 0;
            source.sendSuccess(() -> Component.literal("Member " + memberName + " trust " + score), false);
        }

        return calculatedTotal;
    }

    private static int forgetPlayer(CommandSourceStack source, String playerName) {
        FactionMemberData.get(source.getServer()).forgetMemberEverywhere(playerName);
        FactionSyncService.sendToAll(source.getServer());
        source.sendSuccess(() -> Component.literal("Forgot " + playerName + " from Landridge faction member lists."), true);
        return 1;
    }

    private static int syncNow(CommandSourceStack source) {
        FactionSyncService.sendToAll(source.getServer());
        source.sendSuccess(() -> Component.literal("Faction overlay synced."), false);
        return 1;
    }

    private static Objective getOrCreateTrustObjective(Scoreboard scoreboard) {
        Objective objective = scoreboard.getObjective(TRUST_OBJECTIVE);
        if (objective != null) {
            return objective;
        }

        return scoreboard.addObjective(
                TRUST_OBJECTIVE,
                ObjectiveCriteria.DUMMY,
                Component.literal("Trust"),
                ObjectiveCriteria.RenderType.INTEGER
        );
    }

    private static void recalculateTeamTrust(ServerPlayer player, Scoreboard scoreboard, Objective objective)
            throws CommandSyntaxException {
        PlayerTeam team = getPlayersTeamOrThrow(scoreboard, player);
        recalculateTeamTrust(player.getServer(), team, scoreboard, objective);
    }

    private static void recalculateTeamTrust(MinecraftServer server, PlayerTeam team, Scoreboard scoreboard, Objective objective) {
        FactionSyncService.rememberOnlineMembers(server);
        recalculateTeamTrust(team, scoreboard, objective, getKnownTeamMemberNames(server, scoreboard, team));
    }

    private static void recalculateTeamTrust(PlayerTeam team, Scoreboard scoreboard, Objective objective, Set<String> memberNames) {
        String teamName = team.getName();
        int total = calculateTeamTrust(scoreboard, objective, memberNames);

        Score teamScore = scoreboard.getOrCreatePlayerScore(teamName, objective);
        teamScore.setScore(0);
        teamScore.setScore(total);
    }

    private static int calculateTeamTrust(Scoreboard scoreboard, Objective objective, Set<String> memberNames) {
        int total = 0;
        Set<String> teamNames = new LinkedHashSet<>(scoreboard.getTeamNames());

        for (String memberName : memberNames) {
            if (!FactionMemberData.isValidName(memberName)) {
                continue;
            }

            if (teamNames.contains(memberName)) {
                continue;
            }

            if (scoreboard.hasPlayerScore(memberName, objective)) {
                total += scoreboard.getOrCreatePlayerScore(memberName, objective).getScore();
            }
        }

        return total;
    }

    private static Set<String> getTeamMemberNames(MinecraftServer server, Scoreboard scoreboard, PlayerTeam team) {
        Set<String> memberNames = new LinkedHashSet<>(team.getPlayers());
        memberNames.removeIf(memberName -> !FactionMemberData.isValidName(memberName));
        memberNames.removeAll(scoreboard.getTeamNames());

        for (ServerPlayer onlinePlayer : server.getPlayerList().getPlayers()) {
            String playerName = onlinePlayer.getScoreboardName();
            if (!FactionMemberData.isValidName(playerName)) {
                continue;
            }

            PlayerTeam playerTeam = scoreboard.getPlayersTeam(playerName);
            if (playerTeam != null && playerTeam.getName().equals(team.getName())) {
                memberNames.add(playerName);
            }
        }

        return memberNames;
    }

    private static Set<String> getKnownTeamMemberNames(MinecraftServer server, Scoreboard scoreboard, PlayerTeam team) {
        Set<String> memberNames = FactionMemberData.get(server).getMembers(team.getName());
        memberNames.removeIf(memberName -> !FactionMemberData.isValidName(memberName));
        memberNames.removeAll(scoreboard.getTeamNames());

        for (String vanillaMemberName : getTeamMemberNames(server, scoreboard, team)) {
            if (scoreboard.hasPlayerScore(vanillaMemberName, scoreboard.getObjective(TRUST_OBJECTIVE))) {
                memberNames.add(vanillaMemberName);
                FactionMemberData.get(server).rememberMember(team.getName(), vanillaMemberName);
            }
        }

        return memberNames;
    }

    private static Set<String> getOnlineTeamMemberNames(MinecraftServer server, Scoreboard scoreboard, PlayerTeam team) {
        Set<String> memberNames = new LinkedHashSet<>();

        for (ServerPlayer onlinePlayer : server.getPlayerList().getPlayers()) {
            String playerName = onlinePlayer.getScoreboardName();
            if (!FactionMemberData.isValidName(playerName)) {
                continue;
            }

            PlayerTeam playerTeam = scoreboard.getPlayersTeam(playerName);
            if (playerTeam != null && playerTeam.getName().equals(team.getName())) {
                memberNames.add(playerName);
            }
        }

        return memberNames;
    }

    private static PlayerTeam getPlayersTeamOrThrow(Scoreboard scoreboard, ServerPlayer player) throws CommandSyntaxException {
        PlayerTeam team = scoreboard.getPlayersTeam(player.getScoreboardName());
        if (team == null) {
            throw PLAYER_HAS_NO_TEAM.create();
        }

        return team;
    }
}
