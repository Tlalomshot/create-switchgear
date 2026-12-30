package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.switchgear.Switchgear;
import com.switchgear.client.PlcScreen;
import com.switchgear.plc.PlcDevice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The window of a PLC with its list of programs. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class PlcShots {
    private static final BlockPos PANEL = new BlockPos(0, -59, 2);
    private static int ticks;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"plc".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 30 -> Shots.server(level -> {
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, level.players().getFirst(), PANEL, Switchgear.DEVICES.get("plc").toStack(), 7);
            });
            case 60 -> {
                for (var attachment : ((ElectricalPanelBlockEntity) mc.level.getBlockEntity(PANEL)).getAttachments())
                    if (attachment instanceof PlcDevice plc)
                        PlcScreen.open(plc);
                press("switchgear.ladder.text");
            }
            case 70 -> Shots.shot("plc_1");
            case 71 -> press("switchgear.plc.templates");
            case 80 -> Shots.shot("plc_2");
            case 81 -> press("switchgear.plc.template.star_delta");
            case 90 -> Shots.shot("plc_3");
            case 91 -> press("switchgear.plc.use");
            case 100 -> Shots.shot("plc_4");
            // The longest text in the smallest window.
            case 101 -> { mc.options.guiScale().set(2); mc.getWindow().setWindowed(640, 480); mc.resizeDisplay(); press("switchgear.plc.templates"); }
            case 110 -> press("switchgear.plc.template.reversing");
            case 120 -> Shots.shot("plc_5");
            case 130 -> mc.stop();
            default -> { }
        }
    }

    private static void press(String key) {
        for (var child : java.util.List.copyOf(Minecraft.getInstance().screen.children()))
            if (child instanceof Button button && button.getMessage().equals(Component.translatable(key))) {
                button.onPress();
                return;
            }
        throw new IllegalStateException("no button " + key);
    }
}
