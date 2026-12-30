package com.switchgear;

import com.switchgear.cable.CableEntryDevice;
import com.switchgear.cable.CableSpoolItem;
import com.switchgear.cabinet.CabinetBaseBlock;
import com.switchgear.cabinet.CabinetModuleItem;
import com.switchgear.cable.PanoWires;
import com.switchgear.cable.PhaseMarkerItem;
import com.switchgear.client.PanoClient;
import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorItem;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.AuxRelayDevice;
import com.switchgear.device.BreakerDevice;
import com.switchgear.cable.SlimCableEntryDevice;
import com.switchgear.device.CableDuctDevice;
import com.switchgear.device.SlimConnectorDevice;
import com.switchgear.duct.WireDuctDevice;
import com.switchgear.rail.HalfHeightType;
import com.switchgear.device.CapacitorDevice;
import com.switchgear.device.ConnectorDevice;
import com.switchgear.device.ControlDevice;
import com.switchgear.device.Cabinets;
import com.switchgear.device.ThreePhaseTransformerDevice;
import com.switchgear.device.FuseBaseDevice;
import com.switchgear.device.FuseLinkItem;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.McbDevice;
import com.switchgear.device.PhaseRelayDevice;
import com.switchgear.device.PowerFactorRelayDevice;
import com.switchgear.device.PowerSupplyDevice;
import com.switchgear.device.ServoDriveDevice;
import com.switchgear.device.SoftStarterDevice;
import com.switchgear.device.SurgeArresterDevice;
import com.switchgear.device.ThermostatDevice;
import com.switchgear.device.TimeRelayDevice;
import com.switchgear.device.TransformerPanelDevice;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.device.UpsDevice;
import com.switchgear.door.CabinetKeyItem;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.FanItem;
import com.switchgear.door.FanKind;
import com.switchgear.drive.CoilDevice;
import com.switchgear.drive.ElectricClutchBlock;
import com.switchgear.drive.ElectricClutchBlockEntity;
import com.switchgear.drive.ElectricValveBlock;
import com.switchgear.drive.ElectricValveBlockEntity;
import com.switchgear.drive.MotorPumpBlock;
import com.switchgear.drive.MotorPumpBlockEntity;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldBlockEntity;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorItem;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorRearBlock;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcProgramPayload;
import com.switchgear.heater.HeaterBlock;
import com.switchgear.heater.HeaterBlockEntity;
import com.switchgear.heater.HeaterDevice;
import com.switchgear.heater.HeaterKind;
import com.switchgear.servo.ServoBlock;
import com.switchgear.servo.ServoBlockEntity;
import com.switchgear.servo.ServoDevice;
import com.switchgear.servo.ServoKind;
import com.switchgear.socket.PlugItem;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketBlockEntity;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdItem;
import com.switchgear.rail.CombBusbarItem;
import com.switchgear.rail.DinRail;
import com.switchgear.rail.DinRailItem;
import com.switchgear.rail.HalfWidthType;
import com.switchgear.rail.ThirdWidthType;
import com.switchgear.rcd.RcdType;
import com.switchgear.source.ThreePhaseSourceBlock;
import com.switchgear.source.ThreePhaseSourceBlockEntity;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.switchgear.tray.CableTrayBlock;
import com.switchgear.tray.CableTrayBlockEntity;
import com.switchgear.tray.CableTrayDevice;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import com.switchgear.thermal.ThermalRelayAttachment;
import com.switchgear.thermal.ThermalRelayItem;
import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.content.electrical_panel.PanelAttachmentMode;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

@Mod(Switchgear.ID)
public class Switchgear {
    public static final String ID = "switchgear";
    private static final String OLD_ID = "elektrikpanosu";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<PanelAttachmentType> ATTACHMENTS =
            DeferredRegister.create(CEERegistries.PANEL_ATTACHMENT_TYPE, ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final Map<ContactorSize, DeferredItem<ContactorItem>> CONTACTORS = new EnumMap<>(ContactorSize.class);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB;
    public static final Map<ContactorSize, DeferredHolder<PanelAttachmentType, PanelAttachmentType>> CONTACTOR_TYPES =
            new EnumMap<>(ContactorSize.class);

    public static final Map<RcdType, DeferredItem<RcdItem>> RCDS = new EnumMap<>(RcdType.class);

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    /** Index into {@link ThermalRelayAttachment#SETTINGS}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> THERMAL_SETTING =
            COMPONENTS.registerComponentType("thermal_setting", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredItem<ThermalRelayItem> THERMAL_RELAY =
            ITEMS.register("thermal_relay", () -> new ThermalRelayItem(new Item.Properties(), ThermalRelayAttachment.SETTINGS));
    public static final DeferredItem<ThermalRelayItem> THERMAL_RELAY_BIG =
            ITEMS.register("thermal_relay_big", () -> new ThermalRelayItem(new Item.Properties(), ThermalRelayAttachment.BIG_SETTINGS));
    public static final DeferredHolder<PanelAttachmentType, PanelAttachmentType> THERMAL_RELAY_TYPE = ATTACHMENTS.register(
            "thermal_relay", () -> new PanelAttachmentType(ThermalRelayAttachment::new, THERMAL_RELAY, PanelAttachmentMode.FULL_QUAD));
    public static final DeferredHolder<PanelAttachmentType, PanelAttachmentType> THERMAL_RELAY_BIG_TYPE = ATTACHMENTS.register(
            "thermal_relay_big", () -> new PanelAttachmentType(type -> new ThermalRelayAttachment(type, true), THERMAL_RELAY_BIG, PanelAttachmentMode.FULL_QUAD));

    /** Settings of the devices based on PanelDevice. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> SETTINGS = COMPONENTS.registerComponentType(
            "settings", b -> b.persistent(Codec.INT.listOf()).networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16))));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.switchgear.guide.GuideState>> GUIDE_STATE =
            COMPONENTS.registerComponentType("guide", b -> b.persistent(com.switchgear.guide.GuideState.CODEC).networkSynchronized(com.switchgear.guide.GuideState.STREAM_CODEC));
    /** Index into {@link com.switchgear.door.DoorStyle}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DOOR_STYLE =
            COMPONENTS.registerComponentType("door_style", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Index into {@link com.switchgear.socket.SocketStyle}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SOCKET_STYLE =
            COMPONENTS.registerComponentType("socket_style", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Index into {@link com.switchgear.light.HomeStyle}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> HOME_STYLE =
            COMPONENTS.registerComponentType("home_style", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Index into {@link com.switchgear.motor.MotorStyle}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MOTOR_STYLE =
            COMPONENTS.registerComponentType("motor_style", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> PLC_PROGRAM = COMPONENTS.registerComponentType(
            "plc_program", b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Contact of the elevator that a controller was linked with. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.BlockPos>> ELEVATOR_CONTACT = COMPONENTS.registerComponentType(
            "elevator_contact", b -> b.persistent(net.minecraft.core.BlockPos.CODEC).networkSynchronized(net.minecraft.core.BlockPos.STREAM_CODEC));

    /** Items of the devices based on PanelDevice, by id. */
    public static final Map<String, DeferredItem<Item>> DEVICES = new LinkedHashMap<>();
    /** One for every output, from before 0.29. They still work, but cannot be crafted and are not in the creative tab. */
    public static final Map<UpsDevice.Kind, DeferredItem<Item>> OLD_UPS = new EnumMap<>(UpsDevice.Kind.class);
    /** Devices that nobody needs any more. Those that are in a panel still work, but there are no new ones. */
    public static final java.util.Set<String> RETIRED = java.util.Set.of("aux_relay_220v", "smps_12v", "smps_36v", "smps_48v", "transformer_220_12", "transformer_220_36", "transformer_220_48",
            "transformer_380_12", "transformer_380_36", "transformer_380_48", "transformer_380_120", "fan_dc_12v", "fan_dc_36v", "fan_dc_48v");

    public static boolean isRetired(Item item) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace().equals(ID) && RETIRED.contains(id.getPath());
    }

    /** By rating. */
    public static final Map<Integer, DeferredItem<FuseLinkItem>> FUSE_LINKS = new TreeMap<>();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<SimulatedDeviceType<?>> SIMULATED_DEVICES = DeferredRegister.create(CEERegistries.SIMULATED_DEVICE_TYPE, ID);
    /** Second block of the long motors. */
    public static final DeferredBlock<MotorRearBlock> MOTOR_REAR = BLOCKS.register("motor_rear", () -> new MotorRearBlock(
            motorProperties().noLootTable()));
    public static final Map<MotorKind, DeferredBlock<MotorBlock>> MOTORS = new EnumMap<>(MotorKind.class);
    public static final Map<MotorKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<MotorDevice>>> MOTOR_DEVICES =
            new EnumMap<>(MotorKind.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorBlockEntity>> MOTOR_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "motor", () -> BlockEntityType.Builder.of(Switchgear::newMotor,
                    MOTORS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static final DeferredBlock<DoorBlock> DOOR = BLOCKS.register("panel_door", () -> new DoorBlock(motorProperties()
            .lightLevel(state -> state.getValue(DoorBlock.LIT) ? 12 : 0)));
    public static final DeferredItem<?> DOOR_ITEM = ITEMS.register("panel_door", () -> new com.switchgear.door.DoorItem(DOOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> DOOR_SWITCH = ITEMS.registerSimpleItem("door_switch");
    public static final DeferredItem<Item> DOOR_LED = ITEMS.registerSimpleItem("door_led");
    public static final Map<DoorButton, DeferredItem<Item>> DOOR_BUTTONS = new EnumMap<>(DoorButton.class);
    public static final DeferredItem<Item> DOOR_METER = ITEMS.registerSimpleItem("door_meter");
    public static final DeferredItem<Item> DOOR_HMI = ITEMS.registerSimpleItem("door_hmi");
    public static final DeferredItem<Item> CABINET_LAMP = ITEMS.registerSimpleItem("cabinet_lamp");
    public static final DeferredItem<CabinetKeyItem> CABINET_KEY = ITEMS.register("cabinet_key", () -> new CabinetKeyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> KEY_NUMBER =
            COMPONENTS.registerComponentType("key_number", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Sensors, signals and the transfer switch. */
    public static final Map<FieldKind, DeferredBlock<FieldBlock>> FIELD = new EnumMap<>(FieldKind.class);
    public static final Map<FieldKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<FieldDevice>>> FIELD_DEVICES = new EnumMap<>(FieldKind.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FieldBlockEntity>> FIELD_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "field", () -> BlockEntityType.Builder.of(Switchgear::newField, FIELD.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private static FieldBlockEntity newField(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new FieldBlockEntity(FIELD_BLOCK_ENTITY.get(), pos, state);
    }

    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<DoorDevice>> DOOR_DEVICE = SIMULATED_DEVICES.register(
            "panel_door", () -> new SimulatedDeviceType<>(rl("panel_door"), (type, level, pos, data) -> new DoorDevice(level, pos, data, type)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DoorBlockEntity>> DOOR_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "panel_door", () -> BlockEntityType.Builder.of(Switchgear::newDoor, DOOR.get()).build(null));

    public static final DeferredRegister<AttachmentType<?>> DATA = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    /** Whether a panel has a rail. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> DIN_RAIL = DATA.register("din_rail",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    public static final DeferredItem<DinRailItem> DIN_RAIL_ITEM = ITEMS.register("din_rail", () -> new DinRailItem(new Item.Properties()));
    /** The bits of {@link com.switchgear.duct.Edge} where a panel has a wire duct. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> WIRE_DUCTS = DATA.register("wire_ducts",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());
    public static final DeferredItem<com.switchgear.duct.WireDuctItem> WIRE_DUCT = ITEMS.register("wire_duct", () -> new com.switchgear.duct.WireDuctItem(new Item.Properties()));
    public static final DeferredItem<CombBusbarItem> COMB_BUSBAR = ITEMS.register("comb_busbar", () -> new CombBusbarItem(new Item.Properties()));

    public static final DeferredBlock<ThreePhaseSourceBlock> SOURCE = BLOCKS.register("creative_three_phase_source",
            () -> new ThreePhaseSourceBlock(motorProperties().mapColor(MapColor.COLOR_PURPLE)));
    public static final DeferredItem<?> SOURCE_ITEM = ITEMS.registerSimpleBlockItem(SOURCE, new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<ThreePhaseSourceDevice>> SOURCE_DEVICE = SIMULATED_DEVICES.register(
            "creative_three_phase_source", () -> new SimulatedDeviceType<>(rl("creative_three_phase_source"),
                    (type, level, pos, data) -> new ThreePhaseSourceDevice(level, pos, data, type)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThreePhaseSourceBlockEntity>> SOURCE_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "creative_three_phase_source", () -> BlockEntityType.Builder.of(Switchgear::newSource, SOURCE.get()).build(null));

    private static ThreePhaseSourceBlockEntity newSource(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new ThreePhaseSourceBlockEntity(SOURCE_BLOCK_ENTITY.get(), pos, state);
    }

    public static final DeferredBlock<CableTrayBlock> TRAY = BLOCKS.register("cable_tray", () -> new CableTrayBlock(motorProperties()));
    public static final DeferredItem<?> TRAY_ITEM = ITEMS.registerSimpleBlockItem(TRAY);
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<CableTrayDevice>> TRAY_DEVICE = SIMULATED_DEVICES.register(
            "cable_tray", () -> new SimulatedDeviceType<>(rl("cable_tray"), (type, level, pos, data) -> new CableTrayDevice(level, pos, data, type)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableTrayBlockEntity>> TRAY_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "cable_tray", () -> BlockEntityType.Builder.of(Switchgear::newTray, TRAY.get()).build(null));

    private static CableTrayBlockEntity newTray(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new CableTrayBlockEntity(TRAY_BLOCK_ENTITY.get(), pos, state);
    }

    // ---- clutch, valve, pump
    public static final DeferredBlock<ElectricClutchBlock> CLUTCH = BLOCKS.register("electric_clutch", () -> new ElectricClutchBlock(motorProperties()));
    public static final DeferredBlock<ElectricValveBlock> VALVE = BLOCKS.register("electric_valve", () -> new ElectricValveBlock(motorProperties()));
    public static final Map<com.switchgear.drive.PumpKind, DeferredBlock<MotorPumpBlock>> PUMPS = pumps();
    public static final DeferredBlock<MotorPumpBlock> PUMP = PUMPS.get(com.switchgear.drive.PumpKind.MOTOR);

    private static Map<com.switchgear.drive.PumpKind, DeferredBlock<MotorPumpBlock>> pumps() {
        Map<com.switchgear.drive.PumpKind, DeferredBlock<MotorPumpBlock>> pumps = new EnumMap<>(com.switchgear.drive.PumpKind.class);
        for (com.switchgear.drive.PumpKind kind : com.switchgear.drive.PumpKind.values()) {
            DeferredBlock<MotorPumpBlock> block = BLOCKS.register(kind.id, () -> new MotorPumpBlock(motorProperties(), kind));
            pumps.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
        }
        return pumps;
    }

    public static final DeferredItem<?> CLUTCH_ITEM = ITEMS.registerSimpleBlockItem(CLUTCH);
    public static final DeferredItem<?> VALVE_ITEM = ITEMS.registerSimpleBlockItem(VALVE);
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<CoilDevice>> CLUTCH_DEVICE = coil("electric_clutch");
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<CoilDevice>> VALVE_DEVICE = coil("electric_valve");
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricClutchBlockEntity>> CLUTCH_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "electric_clutch", () -> BlockEntityType.Builder.of((pos, state) -> newDrive(pos, state, ElectricClutchBlockEntity.class), CLUTCH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricValveBlockEntity>> VALVE_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "electric_valve", () -> BlockEntityType.Builder.of((pos, state) -> newDrive(pos, state, ElectricValveBlockEntity.class), VALVE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorPumpBlockEntity>> PUMP_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "motor_pump", () -> BlockEntityType.Builder.of((pos, state) -> newDrive(pos, state, MotorPumpBlockEntity.class), PUMPS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static final DeferredBlock<com.switchgear.drive.ReducerBlock> REDUCER = BLOCKS.register("gear_reducer", () -> new com.switchgear.drive.ReducerBlock(motorProperties()));
    public static final DeferredItem<?> REDUCER_ITEM = ITEMS.registerSimpleBlockItem(REDUCER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.switchgear.drive.ReducerBlockEntity>> REDUCER_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "gear_reducer", () -> BlockEntityType.Builder.of(Switchgear::newReducer, REDUCER.get()).build(null));

    public static final DeferredBlock<com.switchgear.drive.HeavyPulleyBlock> PULLEY = BLOCKS.register("electric_elevator_pulley", () -> new com.switchgear.drive.HeavyPulleyBlock(motorProperties()));
    public static final DeferredItem<?> PULLEY_ITEM = ITEMS.registerSimpleBlockItem(PULLEY);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.switchgear.drive.HeavyPulleyBlockEntity>> PULLEY_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "electric_elevator_pulley", () -> BlockEntityType.Builder.of(Switchgear::newPulley, PULLEY.get()).build(null));

    private static com.switchgear.drive.HeavyPulleyBlockEntity newPulley(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new com.switchgear.drive.HeavyPulleyBlockEntity(PULLEY_BLOCK_ENTITY.get(), pos, state);
    }

    private static com.switchgear.drive.ReducerBlockEntity newReducer(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new com.switchgear.drive.ReducerBlockEntity(REDUCER_BLOCK_ENTITY.get(), pos, state);
    }

    private static DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<CoilDevice>> coil(String id) {
        return SIMULATED_DEVICES.register(id, () -> new SimulatedDeviceType<>(rl(id), (type, level, pos, data) -> new CoilDevice(level, pos, data, type)));
    }

    /** The types refer to themselves, which the compiler only allows in a method. */
    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T newDrive(net.minecraft.core.BlockPos pos,
                                                                                             net.minecraft.world.level.block.state.BlockState state, Class<T> type) {
        if (type == ElectricClutchBlockEntity.class)
            return type.cast(new ElectricClutchBlockEntity(CLUTCH_BLOCK_ENTITY.get(), pos, state));
        if (type == ElectricValveBlockEntity.class)
            return type.cast(new ElectricValveBlockEntity(VALVE_BLOCK_ENTITY.get(), pos, state));
        return type.cast(new MotorPumpBlockEntity(PUMP_BLOCK_ENTITY.get(), pos, state));
    }

    // ---- induction heaters
    public static final Map<HeaterKind, DeferredBlock<HeaterBlock>> HEATERS = new EnumMap<>(HeaterKind.class);
    public static final Map<HeaterKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<HeaterDevice>>> HEATER_DEVICES = new EnumMap<>(HeaterKind.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeaterBlockEntity>> HEATER_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "induction_heater", () -> BlockEntityType.Builder.of(Switchgear::newHeater, HEATERS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private static HeaterBlockEntity newHeater(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new HeaterBlockEntity(HEATER_BLOCK_ENTITY.get(), pos, state);
    }

    // ---- servos
    public static final Map<ServoKind, DeferredBlock<ServoBlock>> SERVOS = new EnumMap<>(ServoKind.class);
    public static final Map<ServoKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<ServoDevice>>> SERVO_DEVICES = new EnumMap<>(ServoKind.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ServoBlockEntity>> SERVO_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "servo_motor", () -> BlockEntityType.Builder.of(Switchgear::newServo, SERVOS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private static ServoBlockEntity newServo(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new ServoBlockEntity(SERVO_BLOCK_ENTITY.get(), pos, state);
    }

    // ---- panels for homes
    public static final Map<com.switchgear.home.HomePanelKind, DeferredBlock<com.switchgear.home.HomePanelBlock>> HOME_PANELS = new EnumMap<>(com.switchgear.home.HomePanelKind.class);

    // ---- lamps and light switches
    public static final Map<com.switchgear.light.LampKind, DeferredBlock<com.switchgear.light.LampBlock>> LAMPS = new EnumMap<>(com.switchgear.light.LampKind.class);
    public static final Map<com.switchgear.light.LampKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<com.switchgear.light.LampDevice>>> LAMP_DEVICES = new EnumMap<>(com.switchgear.light.LampKind.class);
    public static final DeferredBlock<com.switchgear.light.LampTopBlock> FLOOR_LAMP_TOP = BLOCKS.register("floor_lamp_top", () -> new com.switchgear.light.LampTopBlock(
            homeProperties().noLootTable().lightLevel(state -> state.getValue(com.switchgear.light.LampBlock.LIGHT))));
    public static final Map<com.switchgear.light.SwitchKind, DeferredBlock<com.switchgear.light.LightSwitchBlock>> LIGHT_SWITCHES = new EnumMap<>(com.switchgear.light.SwitchKind.class);
    public static final Map<com.switchgear.light.SwitchKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<com.switchgear.light.LightSwitchDevice>>> SWITCH_DEVICES = new EnumMap<>(com.switchgear.light.SwitchKind.class);

    /** No tool is needed to move a lamp. */
    private static BlockBehaviour.Properties homeProperties() {
        return BlockBehaviour.Properties.of().strength(0.4f).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    // ---- standing cabinet
    public static final DeferredBlock<CabinetBaseBlock> CABINET_BASE = BLOCKS.register("cabinet_base", () -> new CabinetBaseBlock(motorProperties()));
    public static final DeferredItem<CabinetModuleItem> CABINET_MODULE = ITEMS.register("cabinet_module", () -> new CabinetModuleItem(new Item.Properties()));
    public static final DeferredItem<com.switchgear.motor.EncoderItem> ENCODER = ITEMS.register("encoder", () -> new com.switchgear.motor.EncoderItem(new Item.Properties()));
    public static final DeferredItem<com.switchgear.motor.MotorAddonItem> MOTOR_FAN = ITEMS.register("motor_fan", () -> new com.switchgear.motor.MotorAddonItem(new Item.Properties(), com.switchgear.motor.MotorAddon.FAN));
    public static final DeferredItem<com.switchgear.motor.MotorAddonItem> MOTOR_SENSOR = ITEMS.register("motor_sensor", () -> new com.switchgear.motor.MotorAddonItem(new Item.Properties(), com.switchgear.motor.MotorAddon.SENSOR));
    public static final DeferredItem<com.switchgear.guide.GuideItem> WIRING_GUIDE = ITEMS.register("wiring_guide", () -> new com.switchgear.guide.GuideItem(new Item.Properties().stacksTo(1)));
    /** The panel whose card a pendant talks to, and the hook that a control in the hand belongs to. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.BlockPos>> PENDANT_CARD = COMPONENTS.registerComponentType(
            "pendant_card", b -> b.persistent(net.minecraft.core.BlockPos.CODEC).networkSynchronized(net.minecraft.core.BlockPos.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.BlockPos>> PENDANT_HOME = COMPONENTS.registerComponentType(
            "pendant_home", b -> b.persistent(net.minecraft.core.BlockPos.CODEC).networkSynchronized(net.minecraft.core.BlockPos.STREAM_CODEC));
    public static final DeferredBlock<com.switchgear.pendant.PendantBlock> PENDANT = BLOCKS.register("pendant_control", () -> new com.switchgear.pendant.PendantBlock(
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().strength(1).sound(net.minecraft.world.level.block.SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<com.switchgear.pendant.PendantCableBlock> PENDANT_CABLE = BLOCKS.register("pendant_cable", () -> new com.switchgear.pendant.PendantCableBlock(
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().strength(1).sound(net.minecraft.world.level.block.SoundType.WOOL).noOcclusion().noLootTable()));
    public static final DeferredItem<com.switchgear.pendant.PendantItem> PENDANT_ITEM = ITEMS.register("pendant_control", () -> new com.switchgear.pendant.PendantItem(PENDANT.get(), new Item.Properties()));
    /** Only in the hand of the one who uses a pendant. */
    public static final DeferredItem<com.switchgear.pendant.PendantRemoteItem> PENDANT_REMOTE = ITEMS.register("pendant_remote", () -> new com.switchgear.pendant.PendantRemoteItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.switchgear.pendant.PendantBlockEntity>> PENDANT_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "pendant_control", () -> BlockEntityType.Builder.of(Switchgear::newPendant, PENDANT.get()).build(null));

    private static com.switchgear.pendant.PendantBlockEntity newPendant(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new com.switchgear.pendant.PendantBlockEntity(PENDANT_BLOCK_ENTITY.get(), pos, state);
    }

    /** What the next tag says. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> TAG_TEXT = COMPONENTS.registerComponentType(
            "tag_text", b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    public static final DeferredItem<com.switchgear.wiretag.WireTagItem> WIRE_TAG_WHITE = ITEMS.register("wire_tag_white", () -> new com.switchgear.wiretag.WireTagItem(new Item.Properties(), false));
    public static final DeferredItem<com.switchgear.wiretag.WireTagItem> WIRE_TAG_YELLOW = ITEMS.register("wire_tag_yellow", () -> new com.switchgear.wiretag.WireTagItem(new Item.Properties(), true));

    public static final DeferredItem<PhaseMarkerItem> PHASE_MARKER = ITEMS.register("phase_marker", () -> new PhaseMarkerItem(new Item.Properties().stacksTo(1)));

    /** Mounted on doors. */
    public static final Map<FanKind, DeferredItem<FanItem>> FANS = new EnumMap<>(FanKind.class);

    public static final DeferredItem<com.switchgear.cable.CopperBusItem> COPPER_BUS_SPOOL = ITEMS.register("copper_bus_spool", () -> new com.switchgear.cable.CopperBusItem(new Item.Properties()));
    public static final Map<com.switchgear.cable.CableKind, DeferredItem<Item>> CABLE_PIECES = new EnumMap<>(com.switchgear.cable.CableKind.class);
    public static final Map<com.switchgear.cable.CableKind, DeferredItem<CableSpoolItem>> CABLE_SPOOLS = new EnumMap<>(com.switchgear.cable.CableKind.class);

    static {
        for (com.switchgear.cable.CableKind kind : com.switchgear.cable.CableKind.values()) {
            CABLE_PIECES.put(kind, ITEMS.registerSimpleItem(kind.id + "_cable"));
            CABLE_SPOOLS.put(kind, ITEMS.register(kind.id + "_cable_spool", () -> new CableSpoolItem(new Item.Properties(), kind)));
        }
    }

    public static final DeferredItem<Item> CABLE_PIECE = CABLE_PIECES.get(com.switchgear.cable.CableKind.FIVE);
    public static final DeferredItem<CableSpoolItem> CABLE_SPOOL = CABLE_SPOOLS.get(com.switchgear.cable.CableKind.FIVE);

    /** Terminals of the machine that were clicked so far, in the order of the cores. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> PLUG_NODES = COMPONENTS.registerComponentType(
            "plug_nodes", b -> b.persistent(Codec.INT.listOf()).networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.switchgear.cable.CableDraft>> CABLE_DRAFT = COMPONENTS.registerComponentType(
            "cable_draft", b -> b.persistent(com.switchgear.cable.CableDraft.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(com.switchgear.cable.CableDraft.CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.BlockPos>> PLUG_MACHINE = COMPONENTS.registerComponentType(
            "plug_machine", b -> b.persistent(net.minecraft.core.BlockPos.CODEC).networkSynchronized(net.minecraft.core.BlockPos.STREAM_CODEC));
    public static final Map<SocketKind, DeferredBlock<SocketBlock>> SOCKETS = new EnumMap<>(SocketKind.class);
    public static final Map<SocketKind, DeferredItem<PlugItem>> PLUGS = new EnumMap<>(SocketKind.class);
    public static final Map<SocketKind, DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<SocketDevice>>> SOCKET_DEVICES = new EnumMap<>(SocketKind.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SocketBlockEntity>> SOCKET_BLOCK_ENTITY = BLOCK_ENTITIES.register(
            "socket", () -> BlockEntityType.Builder.of(Switchgear::newSocket, SOCKETS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private static SocketBlockEntity newSocket(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new SocketBlockEntity(SOCKET_BLOCK_ENTITY.get(), pos, state);
    }

    private static DoorBlockEntity newDoor(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new DoorBlockEntity(DOOR_BLOCK_ENTITY.get(), pos, state);
    }

    private static BlockBehaviour.Properties motorProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2).requiresCorrectToolForDrops()
                .sound(SoundType.NETHERITE_BLOCK).noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    private static MotorBlockEntity newMotor(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return new MotorBlockEntity(MOTOR_BLOCK_ENTITY.get(), pos, state);
    }

    private static void device(String id, Function<PanelAttachmentType, PanelAttachment> factory, PanelAttachmentMode mode) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id);
        DEVICES.put(id, item);
        ATTACHMENTS.register(id, () -> new PanelAttachmentType(factory::apply, item, mode));
    }

    private static void thirdDevice(String id, Function<PanelAttachmentType, PanelAttachment> factory) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id);
        DEVICES.put(id, item);
        ATTACHMENTS.register(id, () -> new ThirdWidthType(factory::apply, item));
    }

    private static void slimDevice(String id, Function<PanelAttachmentType, PanelAttachment> factory, int[] top, int[] bottom) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id);
        DEVICES.put(id, item);
        ATTACHMENTS.register(id, () -> new HalfHeightType(factory::apply, item, top, bottom));
    }

    private static void halfDevice(String id, Function<PanelAttachmentType, PanelAttachment> factory) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id);
        DEVICES.put(id, item);
        ATTACHMENTS.register(id, () -> new HalfWidthType(factory::apply, item));
    }

    static {
        for (BreakerDevice.Kind kind : BreakerDevice.Kind.values())
            device(kind.id, type -> new BreakerDevice(type, kind), PanelAttachmentMode.FULL_TRIPLE);
        device(SpringBreakerDevice.Kind.MANUAL.id, type -> new SpringBreakerDevice(type, SpringBreakerDevice.Kind.MANUAL), PanelAttachmentMode.FULL_TRIPLE);
        device(SpringBreakerDevice.Kind.MOTOR.id, type -> new SpringBreakerDevice(type, SpringBreakerDevice.Kind.MOTOR), PanelAttachmentMode.FULL_QUAD);
        for (McbDevice.Kind kind : McbDevice.Kind.values())
            switch (kind) {
                case ONE -> thirdDevice(kind.id, type -> new McbDevice(type, kind));
                case TWO -> halfDevice(kind.id, type -> new McbDevice(type, kind));
                case FOUR -> device(kind.id, type -> new McbDevice(type, kind), PanelAttachmentMode.FULL_QUAD);
            }
        device("fuse_base", FuseBaseDevice::new, PanelAttachmentMode.FULL_TRIPLE);
        for (int amps : new int[]{63, 100, 160})
            FUSE_LINKS.put(amps, ITEMS.register("fuse_link_" + amps + "a", () -> new FuseLinkItem(new Item.Properties(), amps)));
        for (TransformerPanelDevice.Kind kind : TransformerPanelDevice.Kind.values())
            halfDevice(kind.id, type -> new TransformerPanelDevice(type, kind));
        for (PowerSupplyDevice.Kind kind : PowerSupplyDevice.Kind.values())
            halfDevice(kind.id, type -> new PowerSupplyDevice(type, kind));
        for (ThreePhaseTransformerDevice.Kind kind : ThreePhaseTransformerDevice.Kind.values())
            device(kind.id, type -> new ThreePhaseTransformerDevice(type, kind), PanelAttachmentMode.FULL_QUAD);
        device("cable_duct", CableDuctDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("cable_entry", CableEntryDevice::new, PanelAttachmentMode.FULL_TRIPLE);
        slimDevice(SlimConnectorDevice.TERMINALS, type -> new SlimConnectorDevice(type, false), SlimConnectorDevice.COLUMNS, SlimConnectorDevice.COLUMNS);
        slimDevice(SlimConnectorDevice.BUSBAR, type -> new SlimConnectorDevice(type, true), SlimConnectorDevice.COLUMNS, SlimConnectorDevice.COLUMNS);
        slimDevice(SlimCableEntryDevice.ID, SlimCableEntryDevice::new, SlimCableEntryDevice.TOP, SlimCableEntryDevice.BOTTOM);
        ATTACHMENTS.register("wire_duct", () -> new PanelAttachmentType(WireDuctDevice::new, WIRE_DUCT, PanelAttachmentMode.HALF_NONE));
        for (FanKind kind : FanKind.values())
            FANS.put(kind, ITEMS.register(kind.id, () -> new FanItem(new Item.Properties(), kind)));
        for (com.switchgear.home.HomePanelKind kind : com.switchgear.home.HomePanelKind.values()) {
            DeferredBlock<com.switchgear.home.HomePanelBlock> block = BLOCKS.register(kind.id, () -> new com.switchgear.home.HomePanelBlock(motorProperties(), kind));
            HOME_PANELS.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
        }
        for (SocketKind kind : SocketKind.values()) {
            DeferredBlock<SocketBlock> block = BLOCKS.register("socket_" + kind.id, () -> kind == SocketKind.GFCI ? new com.switchgear.socket.GfciBlock(motorProperties()) : new SocketBlock(motorProperties(), kind));
            SOCKETS.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            if (kind.plug() == kind)
                PLUGS.put(kind, ITEMS.register("plug_" + kind.id, () -> new PlugItem(new Item.Properties(), kind)));
            SOCKET_DEVICES.put(kind, SIMULATED_DEVICES.register("socket_" + kind.id, () -> new SimulatedDeviceType<>(rl("socket_" + kind.id),
                    (type, level, pos, data) -> kind == SocketKind.GFCI ? new com.switchgear.socket.GfciDevice(level, pos, data, type) : new SocketDevice(level, pos, data, type, kind))));
        }
        for (com.switchgear.light.LampKind kind : com.switchgear.light.LampKind.values()) {
            // A standing one shines from its upper half.
            DeferredBlock<com.switchgear.light.LampBlock> block = BLOCKS.register(kind.id, () -> new com.switchgear.light.LampBlock(homeProperties().lightLevel(state ->
                    kind == com.switchgear.light.LampKind.FLOOR ? 0 : state.getValue(com.switchgear.light.LampBlock.LIGHT)), kind));
            LAMPS.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            LAMP_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new com.switchgear.light.LampDevice(level, pos, data, type, kind))));
        }
        for (com.switchgear.light.SwitchKind kind : com.switchgear.light.SwitchKind.values()) {
            DeferredBlock<com.switchgear.light.LightSwitchBlock> block = BLOCKS.register(kind.id, () -> new com.switchgear.light.LightSwitchBlock(homeProperties(), kind));
            LIGHT_SWITCHES.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            SWITCH_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new com.switchgear.light.LightSwitchDevice(level, pos, data, type, kind))));
        }
        device("aux_relay_24v", type -> new AuxRelayDevice(type, "aux_relay_24v", 24), PanelAttachmentMode.FULL_QUAD);
        device("aux_relay_220v", type -> new AuxRelayDevice(type, "aux_relay_220v", 230), PanelAttachmentMode.FULL_QUAD);
        device("soft_starter", type -> new SoftStarterDevice(type, false), PanelAttachmentMode.FULL_QUAD);
        device("soft_starter_big", type -> new SoftStarterDevice(type, true), PanelAttachmentMode.FULL_QUAD);
        for (InverterDevice.Size size : InverterDevice.Size.values())
            device(size.id, type -> new InverterDevice(type, size), PanelAttachmentMode.FULL_QUAD);
        device("servo_drive", ServoDriveDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("speed_relay", com.switchgear.device.SpeedRelayDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("thermistor_relay", com.switchgear.device.ThermistorRelayDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("time_relay", TimeRelayDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("phase_relay", PhaseRelayDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("surge_arrester", SurgeArresterDevice::new, PanelAttachmentMode.FULL_QUAD);
        for (ConnectorDevice.Kind kind : ConnectorDevice.Kind.values())
            device(kind.id, type -> new ConnectorDevice(type, kind), PanelAttachmentMode.FULL_QUAD);
        device("plc", PlcDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("plc_expansion", com.switchgear.plc.PlcExpansionDevice::new, PanelAttachmentMode.FULL_QUAD);
        DeferredItem<Item> elevator = ITEMS.register("elevator_controller", () -> new com.switchgear.elevator.ElevatorControllerItem(new Item.Properties()));
        DEVICES.put("elevator_controller", elevator);
        ATTACHMENTS.register("elevator_controller", () -> new PanelAttachmentType(com.switchgear.elevator.ElevatorControllerDevice::new, elevator, PanelAttachmentMode.FULL_QUAD));
        device(com.switchgear.pendant.PendantCardDevice.ID, com.switchgear.pendant.PendantCardDevice::new, PanelAttachmentMode.FULL_QUAD);
        halfDevice("thermostat", ThermostatDevice::new);
        halfDevice("bridge_rectifier", com.switchgear.device.RectifierDevice::new);
        device(UpsDevice.ID, type -> new UpsDevice(type, UpsDevice.NEW_ITEM), PanelAttachmentMode.FULL_QUAD);
        for (UpsDevice.Kind kind : UpsDevice.Kind.values()) {
            DeferredItem<Item> item = ITEMS.registerSimpleItem(kind.id);
            OLD_UPS.put(kind, item);
            ATTACHMENTS.register(kind.id, () -> new PanelAttachmentType(type -> new UpsDevice(type, kind), item, PanelAttachmentMode.FULL_QUAD));
        }
        device("power_factor_relay", PowerFactorRelayDevice::new, PanelAttachmentMode.FULL_QUAD);
        for (CapacitorDevice.Kind kind : CapacitorDevice.Kind.values())
            halfDevice(kind.id, type -> new CapacitorDevice(type, kind));
        for (com.switchgear.device.ShuntReactorDevice.Kind kind : com.switchgear.device.ShuntReactorDevice.Kind.values())
            device(kind.id, type -> new com.switchgear.device.ShuntReactorDevice(type, kind), PanelAttachmentMode.FULL_QUAD);
        for (com.switchgear.device.LineReactorDevice.Kind kind : com.switchgear.device.LineReactorDevice.Kind.values())
            device(kind.id, type -> new com.switchgear.device.LineReactorDevice(type, kind), PanelAttachmentMode.FULL_QUAD);
        device("rotor_resistor", com.switchgear.device.RotorResistorDevice::new, PanelAttachmentMode.FULL_QUAD);
        device("harmonic_filter", com.switchgear.device.HarmonicFilterDevice::new, PanelAttachmentMode.FULL_QUAD);
        for (DoorButton button : DoorButton.values())
        {
            DeferredItem<Item> item = ITEMS.registerSimpleItem(button.id);
            DOOR_BUTTONS.put(button, item);
            ATTACHMENTS.register(button.id, () -> button.turns() ? new HalfWidthType(type -> new ControlDevice(type, button), item)
                    : new ThirdWidthType(type -> new ControlDevice(type, button), item));
        }
        for (FieldKind kind : FieldKind.values()) {
            DeferredBlock<FieldBlock> block = BLOCKS.register(kind.id, () -> new FieldBlock(motorProperties().lightLevel(state ->
                    state.getValue(FieldBlock.SIGNAL) > 0 && kind == FieldKind.SIGNAL_TOWER ? 9 : 0), kind));
            FIELD.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            FIELD_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new FieldDevice(level, pos, data, type, kind))));
        }

        for (HeaterKind kind : HeaterKind.values()) {
            DeferredBlock<HeaterBlock> block = BLOCKS.register(kind.id, () -> new HeaterBlock(motorProperties().lightLevel(HeaterBlock::light), kind));
            HEATERS.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            HEATER_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new HeaterDevice(level, pos, data, type, kind))));
        }
        for (ServoKind kind : ServoKind.values()) {
            DeferredBlock<ServoBlock> block = BLOCKS.register(kind.id, () -> new ServoBlock(motorProperties(), kind));
            SERVOS.put(kind, block);
            ITEMS.registerSimpleBlockItem(block);
            SERVO_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new ServoDevice(level, pos, data, type))));
        }
        for (MotorKind kind : MotorKind.values()) {
            DeferredBlock<MotorBlock> block = BLOCKS.register(kind.id, () -> new MotorBlock(motorProperties(), kind));
            MOTORS.put(kind, block);
            ITEMS.register(kind.id, () -> new MotorItem(block.get(), new Item.Properties()));
            MOTOR_DEVICES.put(kind, SIMULATED_DEVICES.register(kind.id, () -> new SimulatedDeviceType<>(rl(kind.id),
                    (type, level, pos, data) -> new MotorDevice(level, pos, data, type, kind))));
        }

        for (ContactorSize size : ContactorSize.values()) {
            DeferredItem<ContactorItem> item = ITEMS.register(size.id,
                    () -> new ContactorItem(new Item.Properties(), size));
            CONTACTORS.put(size, item);
            CONTACTOR_TYPES.put(size, ATTACHMENTS.register(size.id,
                    () -> new PanelAttachmentType(type -> new ContactorAttachment(type, size), item, PanelAttachmentMode.FULL_QUAD)));
        }
        for (RcdType rcd : RcdType.values()) {
            DeferredItem<RcdItem> item = ITEMS.register(rcd.id, () -> new RcdItem(new Item.Properties(), rcd));
            RCDS.put(rcd, item);
            ATTACHMENTS.register(rcd.id,
                    () -> new PanelAttachmentType(type -> new RcdAttachment(type, rcd), item, PanelAttachmentMode.FULL_QUAD));
        }
        TAB = TABS.register("base", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.switchgear"))
                .icon(() -> CONTACTORS.get(ContactorSize.A40).toStack())
                .displayItems((params, output) -> CreativeSection.all().forEach(section -> section.items().forEach(output::accept)))
                .build());
    }

    public Switchgear(IEventBus bus, Dist dist, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, PanoConfig.SPEC);
        // Boilers do not look at the block state, they have a list.
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(() ->
                HEATERS.values().forEach(heater -> com.simibubi.create.api.boiler.BoilerHeater.REGISTRY.register(heater.get(), com.simibubi.create.api.boiler.BoilerHeater.BLAZE_BURNER))));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel server)
                Cabinets.tick(server);
        });
        bus.addListener((net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent event) ->
                HOME_PANELS.values().forEach(panel -> event.modify(com.george_vi.electroenergetics.CEEBlockEntityTypes.ELECTRICAL_PANEL.get(), panel.get())));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
                com.switchgear.cable.SplitCables.tick(level);
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level)
                com.switchgear.wiretag.WireTags.tick(level);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> sendTags(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) -> sendTags(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) -> sendTags(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(com.switchgear.duct.PanelDucts::onUse);
        NeoForge.EVENT_BUS.addListener(com.switchgear.duct.PanelDucts::onDrops);
        NeoForge.EVENT_BUS.addListener(DinRail::onUse);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, com.switchgear.door.DoorFrame::onUse);
        NeoForge.EVENT_BUS.addListener(com.switchgear.rail.PanelAim::onUse);
        NeoForge.EVENT_BUS.addListener(DinRail::onDrops);
        for (DeferredRegister<?> register : List.of(DATA, COMPONENTS, BLOCKS, PanoWires.TYPES, BLOCK_ENTITIES, SIMULATED_DEVICES, ITEMS, ATTACHMENTS))
            keepOldIds(register);
        DATA.register(bus);
        COMPONENTS.register(bus);
        BLOCKS.register(bus);
        PanoWires.TYPES.register(bus);
        BLOCK_ENTITIES.register(bus);
        SIMULATED_DEVICES.register(bus);
        ITEMS.register(bus);
        ATTACHMENTS.register(bus);
        TABS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToServer(PlcProgramPayload.TYPE, PlcProgramPayload.CODEC, PlcProgramPayload::handle)
                .playToServer(com.switchgear.plc.PlcWatchPayload.TYPE, com.switchgear.plc.PlcWatchPayload.CODEC, com.switchgear.plc.PlcWatchPayload::handle)
                .playToClient(com.switchgear.plc.PlcLivePayload.TYPE, com.switchgear.plc.PlcLivePayload.CODEC, com.switchgear.plc.PlcLivePayload::handle)
                .playToServer(com.switchgear.slider.SliderPayload.TYPE, com.switchgear.slider.SliderPayload.CODEC, com.switchgear.slider.SliderPayload::handle)
                .playToServer(com.switchgear.variant.VariantPayload.TYPE, com.switchgear.variant.VariantPayload.CODEC, com.switchgear.variant.VariantPayload::handle)
                .playToServer(com.switchgear.variant.StylePayload.TYPE, com.switchgear.variant.StylePayload.CODEC, com.switchgear.variant.StylePayload::handle)
                .playToServer(com.switchgear.guide.GuidePayload.TYPE, com.switchgear.guide.GuidePayload.CODEC, com.switchgear.guide.GuidePayload::handle)
                .playToServer(com.switchgear.pendant.PendantPayload.TYPE, com.switchgear.pendant.PendantPayload.CODEC, com.switchgear.pendant.PendantPayload::handle)
                .playToServer(com.switchgear.wiretag.WireTagTextPayload.TYPE, com.switchgear.wiretag.WireTagTextPayload.CODEC, com.switchgear.wiretag.WireTagTextPayload::handle)
                .playToClient(com.switchgear.wiretag.WireTagsPayload.TYPE, com.switchgear.wiretag.WireTagsPayload.CODEC, com.switchgear.wiretag.WireTagsPayload::handle));
        if (dist == Dist.CLIENT)
            PanoClient.init(bus);
    }

    private static void sendTags(net.minecraft.world.entity.player.Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server)
            com.switchgear.wiretag.WireTags.send(server);
    }

    /** Worlds from before 0.20 have everything under the old name of this mod. */
    private static void keepOldIds(DeferredRegister<?> register) {
        for (var entry : register.getEntries())
            register.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_ID, entry.getId().getPath()), entry.getId());
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}