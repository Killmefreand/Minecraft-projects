package com.example.examplemod;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record FactionSyncPacket(List<FactionData> factions) {
    public static void encode(FactionSyncPacket packet, FriendlyByteBuf buffer) {
        buffer.writeCollection(packet.factions, FactionSyncPacket::writeFaction);
    }

    public static FactionSyncPacket decode(FriendlyByteBuf buffer) {
        return new FactionSyncPacket(buffer.readList(FactionSyncPacket::readFaction));
    }

    public static void handle(FactionSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> FactionClientData.update(packet.factions));
        context.get().setPacketHandled(true);
    }

    private static void writeFaction(FriendlyByteBuf buffer, FactionData faction) {
        buffer.writeUtf(faction.teamName);
        buffer.writeUtf(faction.displayName);
        buffer.writeVarInt(faction.trust);
        buffer.writeCollection(faction.players, FactionSyncPacket::writePlayer);
    }

    private static FactionData readFaction(FriendlyByteBuf buffer) {
        String teamName = buffer.readUtf();
        String displayName = buffer.readUtf();
        int trust = buffer.readVarInt();
        List<PlayerData> players = buffer.readList(FactionSyncPacket::readPlayer);
        return new FactionData(teamName, displayName, trust, players);
    }

    private static void writePlayer(FriendlyByteBuf buffer, PlayerData player) {
        buffer.writeUtf(player.name);
        buffer.writeVarInt(player.trust);
        buffer.writeBoolean(player.online);
    }

    private static PlayerData readPlayer(FriendlyByteBuf buffer) {
        return new PlayerData(buffer.readUtf(), buffer.readVarInt(), buffer.readBoolean());
    }

    public record FactionData(String teamName, String displayName, int trust, List<PlayerData> players) {
    }

    public record PlayerData(String name, int trust, boolean online) {
    }
}
