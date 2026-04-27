package com.example.examplemod;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class LandridgeNetwork {
    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ExampleMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private LandridgeNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(FactionSyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FactionSyncPacket::encode)
                .decoder(FactionSyncPacket::decode)
                .consumerMainThread(FactionSyncPacket::handle)
                .add();
    }
}
