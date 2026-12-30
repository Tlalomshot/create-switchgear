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
        NeoForge.EVENT_BUS.addListener(CableEnds::tick);
        NeoForge.EVENT_BUS.addListener(WireDucts::tick);
        NeoForge.EVENT_BUS.addListener(CableEnds::render);
        NeoForge.EVENT_BUS.addListener(GuideClient::tick);
        NeoForge.EVENT_BUS.addListener(NamePlateClient::onUse);
        NeoForge.EVENT_BUS.addListener(PendantClient::tick);
        NeoForge.EVENT_BUS.addListener(WireTagClient::tick);
        NeoForge.EVENT_BUS.addListener(WireTagClient::render);
        NeoForge.EVENT_BUS.addListener(WireTagClient::leave);
        bus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) -> event.registerAboveAll(Switchgear.rl("pendant"), PendantClient::hud));
        NeoForge.EVENT_BUS.addListener(HomePanelDoor::onStage);
        NeoForge.EVENT_BUS.addListener(SliderClient::onKey);
        NeoForge.EVENT_BUS.addListener(SliderClient::tick);
        NeoForge.EVENT_BUS.addListener(SliderClient::tooltip);
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerBlockEntityRenderer(Switchgear.MOTOR_BLOCK_ENTITY.get(), MotorRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.DOOR_BLOCK_ENTITY.get(), DoorRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.FIELD_BLOCK_ENTITY.get(), FieldRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.CLUTCH_BLOCK_ENTITY.get(), ClutchRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.REDUCER_BLOCK_ENTITY.get(), ClutchRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.PULLEY_BLOCK_ENTITY.get(), com.simibubi.create.content.contraptions.elevator.ElevatorPulleyRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.SERVO_BLOCK_ENTITY.get(), ServoRenderer::new);
            event.registerBlockEntityRenderer(Switchgear.PENDANT_BLOCK_ENTITY.get(), PendantClient.Renderer::new);
            event.registerBlockEntityRenderer(Switchgear.SOURCE_BLOCK_ENTITY.get(), com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer::new);
        });
        bus.addListener(JoinedPanelModel::wrap);
        bus.addListener(MotorShake::wrap);
        bus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) -> {
            event.register(SliderClient.PICKER);
            PendantClient.KEYS.forEach(event::register);
        });
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> Switchgear.MOTORS.values().forEach(motor ->
                net.minecraft.client.renderer.item.ItemProperties.register(motor.get().asItem(), Switchgear.rl("style"),
                        (stack, level, entity, seed) -> com.switchgear.motor.MotorStyle.of(stack).ordinal()))));
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(Switchgear.DOOR.get().asItem(), Switchgear.rl("style"),
                (stack, level, entity, seed) -> com.switchgear.door.DoorStyle.of(stack).ordinal())));
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> java.util.stream.Stream.concat(Switchgear.SOCKETS.values().stream().map(block -> block.get().asItem()), Switchgear.PLUGS.values().stream().map(plug -> plug.get()))
                .forEach(item -> net.minecraft.client.renderer.item.ItemProperties.register(item, Switchgear.rl("style"),
                        (stack, level, entity, seed) -> com.switchgear.socket.SocketStyle.of(stack).ordinal()))));
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> java.util.stream.Stream.concat(Switchgear.LAMPS.values().stream(), Switchgear.LIGHT_SWITCHES.values().stream())
                .forEach(block -> net.minecraft.client.renderer.item.ItemProperties.register(block.get().asItem(), Switchgear.rl("style"),
                        (stack, level, entity, seed) -> com.switchgear.light.HomeStyle.of(stack).ordinal()))));
        bus.addListener((FMLClientSetupEvent event) -> PonderIndex.addPlugin(new PanoPonder()));
        // The belt and its coil are those of Create.
        bus.addListener((FMLClientSetupEvent event) ->
                SimpleBlockEntityVisualizer.builder(Switchgear.PULLEY_BLOCK_ENTITY.get())
                        .factory(com.simibubi.create.content.contraptions.elevator.ElevatorPulleyVisual::new)
                        .skipVanillaRender(be -> true)
                        .apply());
        bus.addListener((FMLClientSetupEvent event) ->
                SimpleBlockEntityVisualizer.builder(Switchgear.MOTOR_BLOCK_ENTITY.get())
                        .factory(OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF))
                        // Flywheel turns the shaft, the terminal box is left to the renderer.
                        .skipVanillaRender(be -> false)
                        .apply());
    }
}