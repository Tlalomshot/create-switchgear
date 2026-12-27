package com.switchgear.test;

import com.switchgear.Switchgear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.ModListScreen;
import net.neoforged.neoforge.client.gui.widget.ModListWidget;

/** This mod in the list of mods, with its logo. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ModListShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"modlist".equals(System.getProperty("switchgear.shots")))
            return;
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.getOverlay() == null && mc.screen instanceof TitleScreen title) {
                mc.setScreen(new ModListScreen(title));
                ticks = 0;
            }
            return;
        }
        ticks++;
        if (ticks == 20 && mc.screen instanceof ModListScreen screen)
            for (var child : screen.children())
                if (child instanceof ModListWidget list)
                    for (var entry : list.children())
                        if (entry.getInfo().getModId().equals(Switchgear.ID))
                            screen.setSelected(entry);
        if (ticks == 40)
            Shots.shot("modlist");
        if (ticks == 60)
            mc.stop();
    }
}
