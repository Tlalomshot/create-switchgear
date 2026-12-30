package com.switchgear.test;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.foundation.utility.BlockHelper;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.FanKind;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceBlockEntity;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a schematic of Create takes along. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class SchematicTests {
    private static final BlockPos DOOR = new BlockPos(1, 2, 2), FAN_DOOR = DOOR.east(), SOURCE = new BlockPos(4, 2, 2), SENSOR = new BlockPos(5, 2, 2), MOTOR = new BlockPos(7, 2, 3), HOME = new BlockPos(3, 2, 3);
    private static final Vec3i SIZE = new Vec3i(8, 1, 3);
    private static final int UP = 2;

    /** The same way as a schematic table, a file, and the printer. @return the copied world */
    private static SchematicLevel copy(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(0, 2, 1)), to = from.above(UP);
        StructureTemplate saved = new StructureTemplate(), loaded = new StructureTemplate();
        saved.fillFromWorld(level, from, SIZE, true, null);
        loaded.load(level.holderLookup(Registries.BLOCK), saved.save(new CompoundTag()));
        SchematicLevel schematic = new SchematicLevel(to, level);
        loaded.placeInWorld(schematic, to, to, new StructurePlaceSettings(), schematic.getRandom(), 2);
        for (BlockPos pos : BlockPos.betweenClosed(to, to.offset(SIZE).offset(-1, -1, -1))) {
            var state = schematic.getBlockState(pos);
            if (!state.isAir())
                BlockHelper.placeSchematicBlock(level, state, pos.immutable(), ItemStack.EMPTY, BlockHelper.prepareBlockEntityData(schematic, state, schematic.getBlockEntity(pos)));
        }
        return schematic;
    }

    private static boolean needs(SchematicLevel schematic, BlockPos pos, ItemLike item) {
        return ItemRequirement.of(schematic.getBlockState(pos), schematic.getBlockEntity(pos)).getRequiredItems().stream().anyMatch(one -> one.stack.is(item.asItem()));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aSchematicTakesTheSettingsAlong(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.panel(DOOR.south(), "aux_relay_24v");
        PanelDucts.put(PanelDucts.panel(helper.getLevel(), helper.absolutePos(DOOR.south())), Edge.TOP);
        for (BlockPos door : new BlockPos[]{DOOR, FAN_DOOR})
            helper.setBlock(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        helper.setBlock(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
        helper.setBlock(SENSOR, Switchgear.FIELD.get(FieldKind.PHOTO_SENSOR).get().defaultBlockState());
        helper.setBlock(HOME, Switchgear.HOME_PANELS.get(com.switchgear.home.HomePanelKind.values()[0]).get().defaultBlockState());
        kit.use(HOME, Switchgear.DEVICES.get("mcb_1p").toStack());
        MotorKind single = java.util.Arrays.stream(MotorKind.values()).filter(kind -> !kind.threePhase()).findFirst().orElseThrow();
        kit.motor(MOTOR, single);
        SchematicLevel[] schematic = new SchematicLevel[1];
        helper.startSequence().thenExecuteAfter(8, () -> {
            DoorState door = kit.device(DOOR, DoorDevice.class).state;
            door.lower = DoorButton.SELECTOR;
            door.lowerPosition = 2;
            door.hasLed = door.ledBurnt = door.hasLamp = true;
            door.ledVoltage = 1;
            door.color = net.minecraft.world.item.DyeColor.BLUE;
            door.label = "Pump";
            door.lock = 7;
            kit.device(FAN_DOOR, DoorDevice.class).state.fan = FanKind.values()[0];
            kit.device(SOURCE, ThreePhaseSourceDevice.class).reversed = true;
            ((ThreePhaseSourceBlockEntity) helper.getBlockEntity(SOURCE)).voltage.setValue(((ThreePhaseSourceBlockEntity) helper.getBlockEntity(SOURCE)).voltage.getValue() + 1);
            kit.device(SENSOR, FieldDevice.class).setting = 1;
            kit.motor(MOTOR).reversed = true;
            kit.use(MOTOR, Switchgear.MOTOR_FAN.toStack());
            kit.use(MOTOR, Switchgear.MOTOR_SENSOR.toStack());
        }).thenExecuteAfter(12, () -> schematic[0] = copy(helper)).thenExecuteAfter(8, () -> {
            DoorState door = kit.device(DOOR.above(UP), DoorDevice.class).state;
            helper.assertTrue(door.lower == DoorButton.SELECTOR && door.lowerPosition == 2, "the selector is " + door.lower + " at " + door.lowerPosition);
            helper.assertTrue(door.hasLed && !door.ledBurnt && door.ledVoltage == 1 && door.hasLamp, "the LED or the lamp is gone or burnt");
            helper.assertTrue(door.color == net.minecraft.world.item.DyeColor.BLUE && "Pump".equals(door.label), "paint or label is gone");
            helper.assertTrue(door.lock == 0, "nobody has a key for the copy");
            helper.assertTrue(((DoorBlockEntity) helper.getBlockEntity(DOOR.above(UP))).state == door, "players see something else");
            helper.assertTrue(kit.device(FAN_DOOR.above(UP), DoorDevice.class).state.fan == FanKind.values()[0], "the fan is gone");
            for (int id : new int[]{0, 1, 2, 3, 13, 14, 15})
                helper.assertTrue(InfrastructureSavedData.load(helper.getLevel()).hasNode(kit.node(DOOR.above(UP), id)), "no terminal " + id);
            helper.assertTrue((PanelDucts.get(PanelDucts.panel(helper.getLevel(), helper.absolutePos(DOOR.south().above(UP)))) & Edge.TOP.bit()) != 0, "the duct is gone");
            ThreePhaseSourceDevice source = kit.device(SOURCE.above(UP), ThreePhaseSourceDevice.class);
            helper.assertTrue(source.reversed, "the order of the phases is lost");
            helper.assertTrue(source.voltage == kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage, "the source has " + source.voltage + " V");
            helper.assertTrue(kit.device(SENSOR.above(UP), FieldDevice.class).setting == 1, "the sensor is at " + kit.device(SENSOR.above(UP), FieldDevice.class).setting);
            helper.assertTrue(kit.motor(MOTOR.above(UP)).reversed, "the motor turns the other way");
            helper.assertTrue(kit.attachment(HOME) != null && kit.attachment(HOME.above(UP)).type == kit.attachment(HOME).type, "the home panel is empty");
            for (com.switchgear.motor.MotorAddon addon : com.switchgear.motor.MotorAddon.values())
                helper.assertTrue(addon.isOn(helper.getLevel(), helper.absolutePos(MOTOR.above(UP))) && InfrastructureSavedData.load(helper.getLevel()).hasNode(kit.node(MOTOR.above(UP), addon.node)), addon + " is gone");
            // The original stays as it is.
            helper.assertTrue(kit.device(DOOR, DoorDevice.class).state.lock == 7 && kit.device(DOOR, DoorDevice.class).state.ledBurnt, "the original has changed");
            // In survival, the cannon must not give anything for free.
            BlockPos copy = helper.absolutePos(DOOR.above(UP));
            for (ItemLike item : new ItemLike[]{Switchgear.DOOR_BUTTONS.get(DoorButton.SELECTOR).get(), Switchgear.DOOR_LED.get(), Switchgear.CABINET_LAMP.get()})
                helper.assertTrue(needs(schematic[0], copy, item), item + " is not on the list of materials");
            helper.assertTrue(needs(schematic[0], copy.east(), Switchgear.FANS.get(FanKind.values()[0]).get()), "the fan is not on the list of materials");
        }).thenSucceed();
    }
}