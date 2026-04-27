package com.example.examplemod;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod(ExampleMod.MODID)
public class ExampleMod {
    public static final String MODID = "landbridge";

    public ExampleMod() {
        LandridgeNetwork.register();
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new CustomNpcBridge());
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        FactionCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        FactionSyncService.onServerTick(event);
    }

    @Mod.EventBusSubscriber(modid = ExampleMod.MODID, value = Dist.CLIENT)
    public static class ClientEvents {

        @SubscribeEvent
        public static void onRender(RenderGuiOverlayEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null || mc.getConnection() == null) return;

            if (!mc.options.keyPlayerList.isDown()) return;
            if (!event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id())) return;

            event.setCanceled(true);

            GuiGraphics gui = event.getGuiGraphics();
            List<FactionSyncPacket.FactionData> factions = FactionClientData.getFactions();
            int width = 320;
            int height = calculateHeight(factions);
            int x = (event.getWindow().getGuiScaledWidth() - width) / 2;
            int y = 4;

            drawPanel(gui, x, y, width, height);
            gui.drawString(mc.font, "Фракции", x + 10, y + 7, 0xFFE6B8, false);

            if (factions.isEmpty()) {
                gui.drawString(mc.font, "Команды не найдены", x + 10, y + 22, 0xD8D8D8, false);
                return;
            }

            int rowY = y + 22;
            for (FactionSyncPacket.FactionData faction : factions) {
                rowY = drawFaction(gui, mc, faction, x + 6, rowY, width - 12);
            }
        }

        private static void drawPanel(GuiGraphics gui, int x, int y, int width, int height) {
            gui.fill(x, y, x + width, y + height, 0x4A050607);
            gui.fill(x, y, x + width, y + 1, 0x80D6A75E);
            gui.fill(x, y + height - 1, x + width, y + height, 0x60D6A75E);
            gui.fill(x, y, x + 1, y + height, 0x55D6A75E);
            gui.fill(x + width - 1, y, x + width, y + height, 0x55D6A75E);
        }

        private static int drawFaction(GuiGraphics gui, Minecraft mc, FactionSyncPacket.FactionData faction, int x, int y, int width) {
            int headerHeight = 18;
            int playerLineHeight = 10;
            int playerCount = Math.max(1, faction.players().size());
            int blockHeight = headerHeight + 4 + playerCount * playerLineHeight;

            gui.fill(x, y, x + width, y + blockHeight, 0x38000000);
            gui.fill(x, y, x + width, y + 1, 0x55FFFFFF);
            gui.fill(x, y + headerHeight, x + width, y + headerHeight + 1, 0x30FFFFFF);

            int nameWidth = width - 150;
            String factionName = trimToWidth(mc, faction.displayName(), nameWidth);
            gui.drawString(mc.font, factionName, x + 6, y + 5, 0xFFFFFF, false);

            String trust = "Очки: " + faction.trust();
            String online = "Онлайн: " + countOnlinePlayers(faction) + "/" + faction.players().size();
            gui.drawString(mc.font, trust, x + width - 142, y + 5, 0xFFE6B8, false);
            gui.drawString(mc.font, online, x + width - 82, y + 5, 0xCFE8FF, false);

            int playerY = y + headerHeight + 4;
            if (faction.players().isEmpty()) {
                gui.drawString(mc.font, "Нет известных игроков", x + 8, playerY, 0xB8B8B8, false);
                return y + blockHeight + 4;
            }

            for (FactionSyncPacket.PlayerData player : faction.players()) {
                int dotColor = player.online() ? 0xFF5BE067 : 0xFF777777;
                gui.fill(x + 8, playerY + 3, x + 12, playerY + 7, dotColor);

                String playerName = trimToWidth(mc, player.name(), width - 80);
                gui.drawString(mc.font, playerName, x + 18, playerY, 0xEDEDED, false);
                String score = Integer.toString(player.trust());
                gui.drawString(mc.font, score, x + width - 8 - mc.font.width(score), playerY, 0xD7F0C2, false);
                playerY += playerLineHeight;
            }

            return y + blockHeight + 4;
        }

        private static int calculateHeight(List<FactionSyncPacket.FactionData> factions) {
            int height = 28;

            if (factions.isEmpty()) {
                return 42;
            }

            for (FactionSyncPacket.FactionData faction : factions) {
                height += 22 + Math.max(1, faction.players().size()) * 10;
            }

            return height;
        }

        private static int countOnlinePlayers(FactionSyncPacket.FactionData faction) {
            int count = 0;

            for (FactionSyncPacket.PlayerData player : faction.players()) {
                if (player.online()) {
                    count++;
                }
            }

            return count;
        }

        private static String trimToWidth(Minecraft mc, String text, int maxWidth) {
            if (mc.font.width(text) <= maxWidth) {
                return text;
            }

            String suffix = "...";
            int suffixWidth = mc.font.width(suffix);
            String trimmed = text;

            while (!trimmed.isEmpty() && mc.font.width(trimmed) + suffixWidth > maxWidth) {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }

            return trimmed + suffix;
        }
    }
}
