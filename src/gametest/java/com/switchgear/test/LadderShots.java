package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.client.PlcScreen;
import com.switchgear.plc.PlcDevice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Builds a ladder with clicks, like a player. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class LadderShots {
    private static final BlockPos PANEL = new BlockPos(0, -59, 2);
    private static final BlockPos BATTERY = new BlockPos(2, -60, 2);
    private static final String PROGRAM = "# Motor start stop\n# I1: START, I2: STOP, Q1: MOTOR, Q2: FAN\nQ1 = (I1 OR Q1 OR NOT M8) AND NOT I2\n# Fan 10 s later\nT1 = TON(Q1, 10)\n"
            + "Q2 = T1 AND NOT C1\nC1 = CTU(RISE(I3), H1, 5)\nM2 = RISE(I1 AND I2)\n";
    /** The first cell of the first rung. */
    private static final int X = 61;
    private static final int Y = 54;
    private static final int CELL = 46;
    private static int ticks;
    /** Clicks go to what has been drawn, and several ticks can come before the next picture. */
    private static boolean drawn;

    @SubscribeEvent
    public static void drawn(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        drawn = true;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"ladder".equals(System.getProperty("switchgear.shots")) || !Shots.ready() || !drawn)
            return;
        drawn = false;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> { mc.getWindow().setWindowed(1440, 810); mc.options.guiScale().set(3); mc.resizeDisplay(); }
            case 30 -> Shots.server(level -> {
                level.setBlockAndUpdate(PANEL.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                DuctShots.insert(level, PANEL, "plc", 8, 8);
                level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
                level.players().getFirst().teleportTo(level, 0.5, -60, 0, 0, 0);
            });
            case 45 -> Shots.server(level -> {
                DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 24;
                PlcDevice plc = (PlcDevice) DuctShots.device(level, PANEL, true);
                Shots.connect(level, new InWorldNode(1, BATTERY), plc.node(PlcDevice.L));
                Shots.connect(level, new InWorldNode(0, BATTERY), plc.node(PlcDevice.M));
                plc.setSource(PROGRAM);
            });
            case 75 -> open();
            case 95 -> { expect(PROGRAM); Shots.shot("ladder_1"); }
            case 96 -> click(X + CELL + 23, Y);
            case 100 -> Shots.shot("ladder_2");
            // A closed contact behind the last one, then with another address.
            case 101 -> { tool("closed"); click(X + CELL + 40, Y); }
            case 103 -> { press(Component.literal("M")); press(Component.literal("3")); expect("Q1 = (I1 VEYA Q1 VEYA DEĞİL M8) VE DEĞİL I2 VE DEĞİL M3\n", "Q1 = (I1 OR Q1 OR NOT M8) AND NOT I2 AND NOT M3\n"); }
            // A branch around two of them, dragged.
            case 105 -> { tool("branch"); drag(X + CELL + 23, Y, X + 2 * CELL + 23, Y); expect("VE ((DEĞİL I2 VE DEĞİL M3) VEYA I3)\n", "AND ((NOT I2 AND NOT M3) OR I4)\n", "AND ((NOT I2 AND NOT M3) OR I3)\n", "VE ((DEĞİL I2 VE DEĞİL M3) VEYA I4)\n"); }
            case 110 -> Shots.shot("ladder_3");
            case 111 -> type("Guard");
            case 115 -> { expect("# I4: Guard\n", "# I3: Guard\n"); Shots.shot("ladder_4"); }
            // Taking back: the name, the branch, two steps of the address and the contact.
            case 116 -> { mc.screen.setFocused(null); for (int i = 0; i < 5; i++) undo(); expect(PROGRAM); }
            case 118 -> { tool("delete"); click(X + 23, Y); expect("(Q1 VEYA DEĞİL M8)", "(Q1 OR NOT M8)"); undo(); expect(PROGRAM); }
            case 120 -> { tool("timer"); mc.screen.mouseScrolled(200, 100, 0, -50); }
            case 122 -> click(200, mc.screen.height - 32);
            case 125 -> { expect("T2 = TON("); Shots.shot("ladder_5"); }
            case 126 -> press(Component.literal("TOF"));
            case 127 -> { expect("T2 = TOF("); press(Component.translatable("switchgear.ladder.save")); }
            case 145 -> { expect("T2 = TOF("); if (!device().source.contains("T2 = TOF(")) throw new IllegalStateException("not saved"); Shots.shot("ladder_6"); }
            case 146 -> { mc.screen.mouseScrolled(200, 100, 0, 50); }
            case 148 -> click(200, 28);
            case 151 -> Shots.shot("ladder_7");
            case 152 -> press(Component.translatable("switchgear.ladder.text"));
            case 157 -> Shots.shot("ladder_8");
            case 158 -> press(Component.translatable("switchgear.plc.templates"));
            case 160 -> press(Component.translatable("switchgear.plc.template.traffic_light"));
            case 162 -> press(Component.translatable("switchgear.plc.use"));
            case 164 -> press(Component.translatable("switchgear.ladder.ladder"));
            case 168 -> Shots.shot("ladder_9");
            // The first Esc only warns.
            case 169 -> { mc.screen.onClose(); if (!(mc.screen instanceof PlcScreen)) throw new IllegalStateException("closed without a warning"); }
            case 172 -> Shots.shot("ladder_10");
            case 173 -> { mc.screen.onClose(); if (mc.screen != null) throw new IllegalStateException("did not close"); }
            // The smallest window.
            case 175 -> { mc.options.guiScale().set(2); mc.getWindow().setWindowed(640, 480); mc.resizeDisplay(); open(); }
            case 185 -> click(X + 23, Y);
            case 190 -> Shots.shot("ladder_11");
            case 200 -> mc.stop();
            default -> { }
        }
    }

    private static PlcDevice device() {
        for (var attachment : ((ElectricalPanelBlockEntity) Minecraft.getInstance().level.getBlockEntity(PANEL)).getAttachments())
            if (attachment instanceof PlcDevice plc)
                return plc;
        throw new IllegalStateException("no PLC");
    }

    private static void open() {
        PlcScreen.open(device());
    }

    private static void click(double x, double y) {
        drag(x, y, x, y);
    }

    private static void drag(double x, double y, double toX, double toY) {
        var screen = Minecraft.getInstance().screen;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(toX, toY, 0);
    }

    private static void press(Component label) {
        for (var child : java.util.List.copyOf(Minecraft.getInstance().screen.children()))
            if (child instanceof Button button && button.active && button.getMessage().equals(label)) {
                button.onPress();
                return;
            }
        throw new IllegalStateException("no button " + label);
    }

    private static void tool(String name) {
        press(Component.translatable("switchgear.ladder.tool." + name));
    }

    private static void type(String text) {
        for (var child : Minecraft.getInstance().screen.children())
            if (child instanceof EditBox box) {
                Minecraft.getInstance().screen.setFocused(box);
                for (char c : text.toCharArray())
                    Minecraft.getInstance().screen.charTyped(c, 0);
            }
    }

    private static void undo() {
        // Ctrl cannot be held from here.
        try {
            var method = PlcScreen.class.getDeclaredMethod("undo");
            method.setAccessible(true);
            method.invoke(Minecraft.getInstance().screen);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One of these has to be in the program of the window. */
    private static void expect(String... parts) {
        try {
            var field = PlcScreen.class.getDeclaredField("text");
            field.setAccessible(true);
            String text = (String) field.get(Minecraft.getInstance().screen);
            for (String part : parts)
                if (text.contains(part))
                    return;
            throw new IllegalStateException("tick " + ticks + ": expected " + parts[0] + " in\n" + text);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}