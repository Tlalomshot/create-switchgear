package com.switchgear.test;

import com.switchgear.Switchgear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The creative tab from top to bottom. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class CreativeTabShots {
    private static int ticks;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"tab".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 30)
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
        if (ticks < 40 || !(mc.screen instanceof CreativeModeInventoryScreen screen))
            return;
        try {
            if (ticks == 40) {
                var select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
                select.setAccessible(true);
                select.invoke(screen, Switchgear.TAB.get());
            }
            int step = (ticks - 50) / 10;
            if (ticks >= 50 && step < 8 && ticks % 10 == 0) {
                var field = CreativeModeInventoryScreen.class.getDeclaredField("scrollOffs");
                field.setAccessible(true);
                int rows = screen.getMenu().items.size() / 9 - 5;
                float scroll = Math.min(1, step * 5f / rows);
                field.setFloat(screen, scroll);
                screen.getMenu().scrollTo(scroll);
            }
            if (ticks >= 55 && step < 8 && ticks % 10 == 5)
                Shots.shot("tab_" + step);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        if (ticks == 140)
            mc.stop();
    }
}
