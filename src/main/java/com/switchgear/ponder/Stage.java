package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelNodeState;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.ponder.WireConnectionInstructions;
import com.george_vi.electroenergetics.ponder.WirePonderElement;
import com.george_vi.electroenergetics.simulation.WireType;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What all scenes have in common. They start on an empty plate, and everything on it is placed by the scene.
 * Panels face the viewer. As in a panel, x grows to the left.
 */
class Stage {
    static final ElectricalPanelSlot FULL = ElectricalPanelSlot.FULL_SLOT;
    static final ElectricalPanelSlot LEFT = ElectricalPanelSlot.HALF_LEFT;
    static final ElectricalPanelSlot RIGHT = ElectricalPanelSlot.HALF_RIGHT;
    /** Terminals of devices with four columns: 1 to 4 from left to right. */
    static final int[] TOP = {6, 4, 2, 0};
    static final int[] BOTTOM = {19, 17, 15, 13};
    /** The same with three columns. */
    static final int[] TOP3 = {5, 3, 1};
    static final int[] BOTTOM3 = {18, 16, 14};

    /** English and Turkish by key, in the order of the scenes. The language files are written from this. */
    static final Map<String, String[]> TEXTS = new LinkedHashMap<>();

    final CreateSceneBuilder scene;
    final SceneBuildingUtil util;
    private final WireConnectionInstructions wires;
    private final String id;
    private int texts;

    Stage(SceneBuilder builder, SceneBuildingUtil util, String id, String en, String tr) {
        this.scene = new CreateSceneBuilder(builder);
        this.util = util;
        this.id = id;
        wires = new WireConnectionInstructions(builder);
        TEXTS.put("switchgear.ponder." + id + ".header", new String[]{en, tr});
        scene.title(id, en);
        scene.addInstruction(ponder -> com.switchgear.client.WireTagClient.SCENE.clear());
        scene.configureBasePlate(1, 0, 5);
        scene.scaleSceneView(1.15f);
        scene.showBasePlate();
        scene.idle(5);
    }

    /** For scenes with nothing but panels, whose details are small. */
    Stage close() {
        scene.scaleSceneView(1.75f);
        scene.setSceneOffsetY(-1.2f);
        return this;
    }

    // ---- things on the stage

    void block(BlockPos pos, BlockState state) {
        scene.world().setBlock(pos, state, false);
    }

    void show(BlockPos from, BlockPos to) {
        scene.world().showSection(util.select().fromTo(from, to), Direction.DOWN);
        scene.idle(12);
    }

    void show(BlockPos pos) {
        show(pos, pos);
    }

    /** Panels next to each other from left to right, with a wall behind them. */
    BlockPos[] panels(int count) {
        return panels(count, 2);
    }

    BlockPos[] panels(int count, int y) {
        BlockPos[] panels = new BlockPos[count];
        int left = 3 + count / 2;
        for (int i = 0; i < count; i++) {
            panels[i] = new BlockPos(left - i, y, 3);
            for (int h = 1; h <= y; h++)
                block(new BlockPos(left - i, h, 4), Blocks.SMOOTH_STONE.defaultBlockState());
            block(panels[i], CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        }
        show(new BlockPos(left - count + 1, 1, 3), new BlockPos(left, y, 4));
        return panels;
    }

    /** Rows of panels above each other. @return them by row, from the top, and by column, from the left */
    BlockPos[][] grid(int columns, int rows) {
        BlockPos[][] panels = new BlockPos[rows][columns];
        int left = 3 + columns / 2;
        for (int row = 0; row < rows; row++)
            for (int i = 0; i < columns; i++) {
                panels[row][i] = new BlockPos(left - i, rows - row, 3);
                block(panels[row][i].south(), Blocks.SMOOTH_STONE.defaultBlockState());
                block(panels[row][i], CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH)
                        .setValue(ElectricalPanelBlock.TOP, row == 0).setValue(ElectricalPanelBlock.BOTTOM, row == rows - 1));
                rail(panels[row][i]);
            }
        show(new BlockPos(left - columns + 1, 1, 3), new BlockPos(left, rows, 4));
        return panels;
    }

    /** @param ducts bits of {@link com.switchgear.duct.Edge} */
    void ducts(BlockPos panel, int ducts) {
        scene.world().modifyBlockEntity(panel, ElectricalPanelBlockEntity.class, be -> be.setData(Switchgear.WIRE_DUCTS, ducts));
    }

    void rail(BlockPos panel) {
        scene.world().modifyBlockEntity(panel, ElectricalPanelBlockEntity.class, be -> be.setData(Switchgear.DIN_RAIL, true));
    }

    void device(BlockPos panel, ElectricalPanelSlot slot, ItemStack item) {
        scene.world().modifyBlockEntity(panel, ElectricalPanelBlockEntity.class, be -> {
            PanelAttachmentType type = PanelAttachmentType.getForItem(item);
            if (type != null)
                be.getAttachments()[slot.ordinal()] = type.createNew(panel, com.switchgear.compat.Cee.nodesFor(type.mode, panel, slot), be.getLevel(), slot, Direction.NORTH,
                        be.getLevel().registryAccess());
        });
    }

    void device(BlockPos panel, String id) {
        device(panel, FULL, item(id));
    }

    static ItemStack item(String id) {
        return Switchgear.DEVICES.get(id).toStack();
    }

    /** Changes what a device would save, as if this had happened in the world. */
    void change(BlockPos panel, ElectricalPanelSlot slot, Consumer<CompoundTag> change) {
        scene.world().modifyBlockEntity(panel, ElectricalPanelBlockEntity.class, be -> {
            PanelAttachment device = be.getAttachments()[slot.ordinal()];
            if (device == null)
                return;
            CompoundTag tag = new CompoundTag();
            device.write(tag, true, be.getLevel().registryAccess());
            change.accept(tag);
            device.read(tag, true, be.getLevel().registryAccess());
        });
    }

    void change(BlockPos panel, Consumer<CompoundTag> change) {
        change(panel, FULL, change);
    }

    /** With its shaft towards the viewer. */
    void motor(BlockPos pos, MotorKind kind) {
        block(pos, Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        for (int i = 1; i < kind.length(); i++)
            block(pos.south(i), Switchgear.MOTOR_REAR.get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH)
                    .setValue(com.switchgear.motor.MotorRearBlock.TAIL, i == 2 ? kind.tail() : 0));
        show(pos, pos.south(kind.length() - 1));
    }

    void turn(BlockPos motor, float rpm) {
        scene.world().setKineticSpeed(util.select().position(motor), rpm);
    }

    void box(BlockPos motor, boolean open, int wired) {
        scene.world().modifyBlockEntity(motor, MotorBlockEntity.class, be -> {
            be.boxOpen = open;
            be.wired = wired;
        });
    }

    // ---- wires

    static InWorldNode node(BlockPos pos, int id) {
        return new InWorldNode(id, pos);
    }

    ElementLink<WirePonderElement> wire(InWorldNode a, InWorldNode b) {
        return wire(a, b, CEEWireTypes.COPPER.get());
    }

    ElementLink<WirePonderElement> wire(InWorldNode a, InWorldNode b, WireType type) {
        return wires.createConnection(a, b, type);
    }

    /** A number on a wire between these two */
    void tag(InWorldNode a, InWorldNode b, String text, boolean yellow) {
        var wire = new com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection(a, b);
        scene.addInstruction(ponder -> com.switchgear.client.WireTagClient.SCENE.put(wire, new com.switchgear.wiretag.WireTag(wire, text, yellow)));
    }

    void cut(ElementLink<WirePonderElement> wire) {
        wires.removeConnection(wire);
    }

    /** From the lower terminals of a device to U, V and W. */
    void wireMotor(BlockPos panel, int[] terminals, BlockPos motor) {
        for (int i = 0; i < 3; i++)
            wire(node(panel, terminals[i]), node(motor, i));
        scene.idle(10);
    }

    // ---- words

    /** A point on the front of a device, in pixels of the panel. */
    static Vec3 at(BlockPos panel, double x, double y) {
        return Vec3.atLowerCornerOf(panel).add(x / 16, y / 16, 8.6 / 16);
    }

    static Vec3 front(BlockPos panel) {
        return at(panel, 8, 8);
    }

    static Vec3 terminal(BlockPos panel, int node) {
        return Vec3.atLowerCornerOf(panel).add(ElectricalPanelNodeState.configurator.getNodePos(Direction.NORTH, node));
    }

    void say(Vec3 target, String en, String tr) {
        texts++;
        TEXTS.put("switchgear.ponder." + id + ".text_" + texts, new String[]{en, tr});
        // Time to read the longer one.
        int time = 40 + Math.max(en.length(), tr.length());
        scene.overlay().showText(time).text(en).pointAt(target).placeNearTarget().attachKeyFrame();
        scene.idle(time + 10);
    }

    void click(Vec3 target, ItemStack item) {
        var input = scene.overlay().showControls(target, Pointing.DOWN, 25).rightClick();
        if (!item.isEmpty())
            input.withItem(item);
        scene.idle(18);
    }

    void click(Vec3 target) {
        click(target, ItemStack.EMPTY);
    }

    void sneakClick(Vec3 target, ItemStack item) {
        scene.overlay().showControls(target, Pointing.DOWN, 25).rightClick().whileSneaking().withItem(item);
        scene.idle(18);
    }

    void idle(int ticks) {
        scene.idle(ticks);
    }

    void end() {
        scene.idle(20);
        scene.markAsFinished();
    }
}
