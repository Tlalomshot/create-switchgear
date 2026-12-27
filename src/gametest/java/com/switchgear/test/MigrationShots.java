package com.switchgear.test;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import com.switchgear.door.DoorDevice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Opens the copy of a world from before the mod got its new name, loads every chunk and saves all of it again. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class MigrationShots {
    private static boolean opening;
    private static int ticks;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"migrate".equals(System.getProperty("switchgear.shots")))
            return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!opening && mc.screen instanceof TitleScreen) {
                opening = true;
                mc.createWorldOpenFlows().openWorld("goc", () -> { });
            } else if (opening && mc.screen != null && ticks++ % 40 == 0)
                LogUtils.getLogger().info("[goc] screen {}", mc.screen);
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null)
            return;
        if (ticks < 1000)
            ticks = 1000;
        switch (++ticks - 1000) {
            case 40 -> Shots.server(MigrationShots::loadAll);
            case 140 -> Shots.shot("goc");
            case 160 -> Shots.server(level -> {
                report(level, "after 6 s");
                level.getServer().saveEverything(false, true, true);
                LogUtils.getLogger().info("[goc] saved");
            });
            case 240 -> mc.stop();
            default -> { }
        }
    }

    private static void loadAll(ServerLevel level) {
        int chunks = 0;
        File[] regions = level.getServer().getWorldPath(LevelResource.ROOT).resolve("region").toFile().listFiles((dir, name) -> name.endsWith(".mca"));
        for (File file : regions) {
            String[] name = file.getName().split("\\.");
            if (file.length() < 8192)
                continue;
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                for (int i = 0; i < 1024; i++) {
                    in.seek(i * 4L);
                    if (in.readInt() == 0)
                        continue;
                    level.getChunk(Integer.parseInt(name[1]) * 32 + i % 32, Integer.parseInt(name[2]) * 32 + i / 32).setUnsaved(true);
                    chunks++;
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        LogUtils.getLogger().info("[goc] {} chunks", chunks);
        report(level, "opened");
        for (var device : DevicesSavedData.load(level).getDevices())
            if (device instanceof DoorDevice || device instanceof ElectricalPanelDevice) {
                BlockPos pos = device.pos;
                Shots.look(pos.getX() + 0.5, pos.getY(), pos.getZ() + 6, Direction.NORTH.toYRot(), 10);
                break;
            }
    }

    private static void report(ServerLevel level, String when) {
        int own = 0, attachments = 0;
        for (var device : DevicesSavedData.load(level).getDevices()) {
            if (device.getClass().getName().startsWith("com.switchgear"))
                own++;
            if (device instanceof ElectricalPanelDevice panel)
                for (var attachment : panel.attachments)
                    if (attachment != null && attachment.getClass().getName().startsWith("com.switchgear"))
                        attachments++;
        }
        LogUtils.getLogger().info("[goc] {}: {} devices, {} of this mod, {} panel attachments, {} nodes", when,
                DevicesSavedData.load(level).getDevices().size(), own, attachments, InfrastructureSavedData.load(level).getNodes().size());
    }
}