package com.example.examplemod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.network.PacketDistributor;

public final class FactionSyncService {
    private static final String TRUST_OBJECTIVE = "trust";
    private static int ticksUntilSync = 20;

    private FactionSyncService() {
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        ticksUntilSync--;
        if (ticksUntilSync > 0) return;

        ticksUntilSync = 20;
        rememberOnlineMembers(event.getServer());
        sendToAll(event.getServer());
    }

    public static void sendToAll(MinecraftServer server) {
        if (server.getPlayerList().getPlayerCount() == 0) return;

        LandridgeNetwork.CHANNEL.send(
                PacketDistributor.ALL.noArg(),
                new FactionSyncPacket(buildSnapshot(server))
        );
    }

    private static List<FactionSyncPacket.FactionData> buildSnapshot(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective trustObjective = scoreboard.getObjective(TRUST_OBJECTIVE);
        Set<String> onlineNames = getOnlineNames(server);
        FactionMemberData memberData = FactionMemberData.get(server);
        memberData.cleanInvalidMembers();
        List<FactionSyncPacket.FactionData> factions = new ArrayList<>();

        for (PlayerTeam team : scoreboard.getPlayerTeams()) {
            List<FactionSyncPacket.PlayerData> players = new ArrayList<>();

            for (String playerName : memberData.getMembers(team.getName())) {
                if (!FactionMemberData.isValidName(playerName)) {
                    continue;
                }

                players.add(new FactionSyncPacket.PlayerData(
                        playerName,
                        getScore(scoreboard, trustObjective, playerName),
                        onlineNames.contains(playerName)
                ));
            }

            players.sort(Comparator.comparing(FactionSyncPacket.PlayerData::name));
            factions.add(new FactionSyncPacket.FactionData(
                    team.getName(),
                    team.getDisplayName().getString(),
                    getScore(scoreboard, trustObjective, team.getName()),
                    players
            ));
        }

        factions.sort(Comparator.comparing(faction -> faction.displayName().toLowerCase()));
        return factions;
    }

    public static void rememberOnlineMembers(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        FactionMemberData memberData = FactionMemberData.get(server);
        memberData.cleanInvalidMembers();

        memberData.retainOnlyValidVanillaMembers(getVanillaMembersByTeam(scoreboard));

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PlayerTeam team = scoreboard.getPlayersTeam(player.getScoreboardName());
            if (team != null) {
                memberData.rememberMember(team.getName(), player.getScoreboardName());
            } else {
                memberData.forgetMemberEverywhere(player.getScoreboardName());
            }
        }
    }

    private static Set<String> getOnlineNames(MinecraftServer server) {
        Set<String> names = new LinkedHashSet<>();

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            names.add(player.getScoreboardName());
        }

        return names;
    }

    private static Map<String, Set<String>> getVanillaMembersByTeam(Scoreboard scoreboard) {
        Map<String, Set<String>> membersByTeam = new LinkedHashMap<>();

        for (PlayerTeam team : scoreboard.getPlayerTeams()) {
            Set<String> members = new LinkedHashSet<>();

            for (String memberName : team.getPlayers()) {
                if (FactionMemberData.isValidName(memberName)) {
                    members.add(memberName);
                }
            }

            membersByTeam.put(team.getName(), members);
        }

        return membersByTeam;
    }

    private static int getScore(Scoreboard scoreboard, Objective objective, String owner) {
        if (objective == null || !scoreboard.hasPlayerScore(owner, objective)) {
            return 0;
        }

        return scoreboard.getOrCreatePlayerScore(owner, objective).getScore();
    }
}
