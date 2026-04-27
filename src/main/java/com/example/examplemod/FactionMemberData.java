package com.example.examplemod;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public class FactionMemberData extends SavedData {
    private static final String DATA_NAME = "landridge_faction_members";
    private final Map<String, Set<String>> membersByTeam = new LinkedHashMap<>();

    public static FactionMemberData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                FactionMemberData::load,
                FactionMemberData::new,
                DATA_NAME
        );
    }

    public static FactionMemberData load(CompoundTag tag) {
        FactionMemberData data = new FactionMemberData();
        ListTag teams = tag.getList("teams", 10);

        for (int i = 0; i < teams.size(); i++) {
            CompoundTag teamTag = teams.getCompound(i);
            String teamName = teamTag.getString("team");
            if (!isValidName(teamName)) {
                continue;
            }

            ListTag members = teamTag.getList("members", 8);
            Set<String> memberNames = data.membersByTeam.computeIfAbsent(teamName, key -> new LinkedHashSet<>());

            for (int j = 0; j < members.size(); j++) {
                String memberName = members.getString(j);
                if (isValidName(memberName)) {
                    memberNames.add(memberName);
                }
            }
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag teams = new ListTag();

        for (Map.Entry<String, Set<String>> entry : membersByTeam.entrySet()) {
            if (!isValidName(entry.getKey())) {
                continue;
            }

            CompoundTag teamTag = new CompoundTag();
            ListTag members = new ListTag();

            teamTag.putString("team", entry.getKey());
            for (String memberName : entry.getValue()) {
                if (!isValidName(memberName)) {
                    continue;
                }

                members.add(StringTag.valueOf(memberName));
            }

            teamTag.put("members", members);
            teams.add(teamTag);
        }

        tag.put("teams", teams);
        return tag;
    }

    public Set<String> getMembers(String teamName) {
        Set<String> cleanMembers = new LinkedHashSet<>();

        for (String memberName : membersByTeam.getOrDefault(teamName, Set.of())) {
            if (isValidName(memberName)) {
                cleanMembers.add(memberName);
            }
        }

        return cleanMembers;
    }

    public void rememberMember(String teamName, String playerName) {
        if (!isValidName(teamName) || !isValidName(playerName)) {
            return;
        }

        removeMemberFromOtherTeams(teamName, playerName);
        Set<String> members = membersByTeam.computeIfAbsent(teamName, key -> new LinkedHashSet<>());
        if (members.add(playerName)) {
            setDirty();
        }
    }

    public void forgetMember(String teamName, String playerName) {
        Set<String> members = membersByTeam.get(teamName);
        if (members != null && members.remove(playerName)) {
            setDirty();
        }
    }

    public void resetTeam(String teamName) {
        if (membersByTeam.remove(teamName) != null) {
            setDirty();
        }
    }

    public void forgetMemberEverywhere(String playerName) {
        if (!isValidName(playerName)) {
            return;
        }

        boolean changed = false;

        for (Set<String> members : membersByTeam.values()) {
            changed |= members.remove(playerName);
        }

        if (changed) {
            setDirty();
        }
    }

    public void retainOnlyValidVanillaMembers(Map<String, Set<String>> vanillaMembersByTeam) {
        boolean changed = false;

        for (Map.Entry<String, Set<String>> entry : membersByTeam.entrySet()) {
            Set<String> validMembers = vanillaMembersByTeam.get(entry.getKey());
            if (validMembers == null) {
                continue;
            }

            changed |= entry.getValue().removeIf(memberName -> !validMembers.contains(memberName));
        }

        if (changed) {
            setDirty();
        }
    }

    public void cleanInvalidMembers() {
        boolean changed = false;

        for (Set<String> members : membersByTeam.values()) {
            changed |= members.removeIf(memberName -> !isValidName(memberName));
        }

        changed |= membersByTeam.keySet().removeIf(teamName -> !isValidName(teamName));

        if (changed) {
            setDirty();
        }
    }

    public static boolean isValidName(String name) {
        return name != null && !name.trim().isEmpty();
    }

    private void removeMemberFromOtherTeams(String teamName, String playerName) {
        boolean changed = false;

        for (Map.Entry<String, Set<String>> entry : membersByTeam.entrySet()) {
            if (entry.getKey().equals(teamName)) {
                continue;
            }

            changed |= entry.getValue().remove(playerName);
        }

        if (changed) {
            setDirty();
        }
    }
}
