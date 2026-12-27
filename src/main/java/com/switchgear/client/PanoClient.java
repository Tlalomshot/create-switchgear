package com.switchgear.client;

import com.switchgear.Switchgear;
import com.switchgear.ponder.PanoPonder;
import net.createmod.ponder.foundation.PonderIndex;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

public class PanoClient {
    public static void init(IEventBus bus) {
        // Partial models must be created before the first resource reload.
        PanoPartialModels.init();
        NeoForge.EVENT_BUS.addListener(CableSweeper::tick);
        NeoForge.EVENT_BUS.addListener(SliderClient::onKey);
        NeoForge.EVENT_BUS.addListener(SliderClient::tick);
        NeoForge.EVENT_BUS.addListener(SliderClient::tooltip);
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerBlockEntityRenderer(Switchgear.MOTOR_BLOCK_ENTITY.get(), MotorRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.DOOR_BLOCK_ENTITY.get(), DoorRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.FIELD_BLOCK_ENTITY.get(), FieldRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.CLUTCH_BLOCK_ENTITY.get(), ClutchRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.REDUCER_BLOCK_ENTITY.get(), ClutchRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.SERVO_BLOCK_ENTITY.get(), ServoRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.SOURCE_BLOCK_ENTITY.get(), com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer::new);
        });
        bus.addListener(JoinedPanelModel::wrap);
        bus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) -> event.register(SliderClient.PICKER));
        bus.addListener((FMLClientSetupEvent event) -> PonderIndex.addPlugin(new PanoPonder()));
        bus.addListener((FMLClientSetupEvent event) ->
                SimpleBlockEntityVisualizer.builder(Switchgear.MOTOR_BLOCK_ENTITY.get())
                        .factory(OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF))
                        // Flywheel turns the shaft, the terminal box is left to the renderer.
                        .skipVanillaRender(be -> false)
                        .apply());
    }
}