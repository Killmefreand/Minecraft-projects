package com.example.examplemod;

import java.util.List;

public final class FactionClientData {
    private static List<FactionSyncPacket.FactionData> factions = List.of();

    private FactionClientData() {
    }

    public static synchronized void update(List<FactionSyncPacket.FactionData> newFactions) {
        factions = List.copyOf(newFactions);
    }

    public static synchronized List<FactionSyncPacket.FactionData> getFactions() {
        return factions;
    }
}
