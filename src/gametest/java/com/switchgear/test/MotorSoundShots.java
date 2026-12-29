package com.switchgear.test;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;

/** Writes down which sounds of the motors really got a channel while the pictures are taken. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class MotorSoundShots {
    @SubscribeEvent
    public static void played(PlaySoundSourceEvent event) {
        if (!System.getProperty("switchgear.shots", "").isEmpty() && event.getSound().getLocation().getPath().startsWith("motor/"))
            System.out.println("MOTOR " + event.getSound().getLocation().getPath() + " volume " + event.getSound().getVolume() + " pitch " + event.getSound().getPitch());
    }
}