package com.switchgear.client;

import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorCoil;
import com.george_vi.electroenergetics.content.ElectricHumSoundInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public class ContactorClient {
    /** Moves in and down, which uncovers the green position flag behind it. */
    private static final float TRAVEL = 0.9f / 16f;

    public static void tick(ContactorAttachment contactor) {
        float target = contactor.closed ? 1 : 0;
        if (contactor.armature < 0)
            contactor.armature = target;
        contactor.prevArmature = contactor.armature;
        contactor.armature = Mth.approach(contactor.armature, target, 0.5f);

        if (contactor.shownVoltage < ContactorCoil.DROP_OUT || !contactor.closed)
            return; // the sound fades out by itself
        ElectricHumSoundInstance sound = (ElectricHumSoundInstance) contactor.hum;
        if (sound == null || sound.isStopped()) {
            sound = new ElectricHumSoundInstance(contactor.pos);
            contactor.hum = sound;
            Minecraft.getInstance().getSoundManager().play(sound);
        }
        sound.keepAlive();
        sound.setPitch(1.2f - contactor.size.ordinal() * 0.1f);
        sound.setVolume(0.08f);
    }

    public static void render(ContactorAttachment contactor, BlockState state, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.solid());
        CachedBuffers.partial(PanoPartialModels.CONTACTOR.get(contactor.size), state)
                .light(light)
                .renderInto(ms, consumer);
        float pulledIn = Mth.clamp(Mth.lerp(partialTicks, contactor.prevArmature, contactor.armature), 0, 1);
        CachedBuffers.partial(PanoPartialModels.CONTACTOR_ARMATURE.get(contactor.size), state)
                .translate(0, -pulledIn * TRAVEL, pulledIn * TRAVEL)
                .light(light)
                .renderInto(ms, consumer);
        PanelText.draw(ms, buffer, contactor.size.amps + "A", 8, 7.6f, 1.3f, 0xff26282b, light,
                // The bigger housings are deeper.
                contactor.size.ordinal() * 0.3f);
    }
}