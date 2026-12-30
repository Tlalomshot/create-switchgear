package com.switchgear.elevator;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.elevator.ElevatorColumn;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorContraption;
import com.switchgear.Switchgear;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.Pole;
import com.switchgear.device.RmsMeter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Locale;

/**
 * Drives an elevator of Create. That one only knows the last call, this one collects all of them and serves them on the way.
 * Calls from the cabin and from the contacts of Create join the others.
 */
public class ElevatorControllerDevice extends PanelDevice {
    public enum State {
        NO_POWER, NO_ELEVATOR, OCCUPIED, STOPPED, RECALL, MOVING, READY
    }

    public static final int L = 3;
    public static final int M = 7;
    /** A voltage here keeps the car where it is, or sends it to the lowest floor. */
    public static final int STOP = 2;
    public static final int RECALL = 6;
    /** [s] with open doors */
    public static final int[] WAITS = {2, 3, 5, 8, 12, 20};
    /** [blocks] that a moving car needs to stop */
    private static final int BRAKING = 3;
    private static final int GONG_TICKS = 20;

    private final RmsMeter supply = new RmsMeter();
    private final RmsMeter stopInput = new RmsMeter();
    private final RmsMeter recallInput = new RmsMeter();
    /** 13-14 is closed while the car has to move, 23-24 for a second when it arrives. */
    public final Pole[] contacts = {new Pole(1, 5), new Pole(0, 4)};
    public final ElevatorQueue queue = new ElevatorQueue();
    private ElevatorColumn.ColumnCoords column;
    /** Whether the player chose this elevator, or it has worked with it. A copy out of a schematic still knows the one of the original. */
    private boolean sure;
    /** Whether the column was moved together with this copy. */
    private boolean moved;
    /** [ticks] without a car. When a world loads, the car comes a bit later. */
    private int empty;
    private static final int PATIENCE = 60;
    private AbstractContraptionEntity car;
    /** Where the car was sent. Something else as target of the elevator is a call that did not come from here. */
    private Integer commanded;
    private boolean travelling;
    private int braking = BRAKING;
    private int wait;
    private int gong;
    /** [ticks] Game time at which it ran last. */
    long seen = Long.MIN_VALUE;

    public State state = State.NO_POWER;
    /** Name of the floor where the car is. */
    public String floor = "";
    /** 1 = up, -1 = down */
    public int arrow;
    public int waiting;

    public ElevatorControllerDevice(PanelAttachmentType type) {
        super(type, "elevator_controller", new String[]{"arrive_1", "run_1", "elevator_stop", "l_plus", "arrive_2", "run_2", "elevator_recall", "m"},
                new int[]{WAITS.length}, new int[]{2}, 1);
    }

    /** @return the elevator it belongs to, or null */
    public ElevatorColumn.ColumnCoords column() {
        return column;
    }

    public boolean running() {
        return state == State.MOVING || state == State.RECALL && travelling;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[L], nodes[M], ElectricalProperties.resistor(5_000));
        bridges.bridge(nodes[STOP], nodes[M], ElectricalProperties.resistor(20_000));
        bridges.bridge(nodes[RECALL], nodes[M], ElectricalProperties.resistor(20_000));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[L], nodes[M]));
        stopInput.add(results.getVoltageAt(nodes[STOP], nodes[M]));
        recallInput.add(results.getVoltageAt(nodes[RECALL], nodes[M]));
        State before = state;
        String floorBefore = floor;
        int arrowBefore = arrow, waitingBefore = waiting;
        control();
        waiting = queue.size();
        if (state != before || !floor.equals(floorBefore) || arrow != arrowBefore || waiting != waitingBefore)
            markChanged();
        if (gong > 0)
            gong--;
        boolean[] closed = {running(), gong > 0};
        for (int i = 0; i < 2; i++) {
            contacts[i].measure(this, results);
            contacts[i].set(this, closed[i]);
        }
        sync(supply.get());
    }

    private void idle(State reason) {
        state = reason;
        commanded = null;
        travelling = false;
        arrow = 0;
        floor = "";
        car = null;
        braking = BRAKING;
    }

    /** The own pulley says how many blocks its car needs now, so that it does not stop too hard. */
    public void needsToBrake(int blocks) {
        braking = Math.max(BRAKING, blocks);
    }

    private void control() {
        if (!com.switchgear.device.ControlVoltage.isOn(supply.get())) {
            queue.clear();
            idle(State.NO_POWER);
            return;
        }
        boolean search = level.getGameTime() % 20 == 0;
        empty = car == null ? empty + 1 : 0;
        if (search && !sure && empty > PATIENCE) {
            // The own shaft of a copy may come later than its panel, so it keeps looking.
            boolean fits = moved && column != null && ElevatorColumn.get(level, column) != null && Elevators.isFree(level, column, this);
            ElevatorColumn.ColumnCoords closest = fits ? null : Elevators.shaftAt(level, pos, this);
            if (closest != null)
                column = closest;
        }
        if (column == null && search)
            column = Elevators.shaftAt(level, pos, this);        ElevatorColumn shaft = column == null ? null : ElevatorColumn.get(level, column);
        if (shaft != null && (car == null || !car.isAlive()) && (search || car != null))
            car = Elevators.car(level, column);
        if (shaft == null || car == null || !(car.getContraption() instanceof ElevatorContraption elevator)) {
            idle(State.NO_ELEVATOR);
            // It may have been torn down, and another one is close.
            if (shaft == null && search) {
                column = null;
                sure = false;
            }
            return;
        }
        if (!Elevators.claim(level, column, this)) {
            queue.clear();
            idle(State.OCCUPIED);
            return;
        }
        if (!sure) {
            sure = true;
            markChanged();
        }
        seen = level.getGameTime();

        List<Integer> floors = shaft.getContacts().stream().map(BlockPos::getY).sorted().toList();
        if (floors.isEmpty())
            return;
        double height = car.getY() + elevator.getContactYOffset();
        int target = shaft.getTargetedYLevel();
        if (commanded != null && target != commanded) {
            queue.addCabin(target);
            travelling = true;
        }
        commanded = target;

        boolean stop = com.switchgear.device.ControlVoltage.isOn(stopInput.get(), 9);
        boolean recall = !stop && com.switchgear.device.ControlVoltage.isOn(recallInput.get(), 9);
        if (stop || recall)
            queue.clear();
        if (recall)
            queue.addCabin(floors.getFirst());
        queue.keep(call -> floors.contains(call) && !elevator.isTargetUnreachable(call));

        boolean standing = elevator.arrived && Math.abs(height - target) < 0.1;
        if (!standing) {
            travelling = true;
            if (!stop) {
                int better = recall ? floors.getFirst() : queue.onTheWay(height, target, braking);
                if (better != target)
                    send(shaft, better);
            }
        } else if (travelling) {
            travelling = false;
            queue.arrived(target);
            wait = WAITS[settings[0]] * 20;
            gong = GONG_TICKS;
            level.playSound(null, shaft.contactAt(target), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.2f);
        } else if (wait > 0) {
            wait--;
        } else if (!stop) {
            queue.arrived(target);
            Integer next = queue.next(target);
            if (next != null)
                send(shaft, next);
        }

        int closest = floors.getFirst();
        for (int y : floors)
            if (Math.abs(y - height) < Math.abs(closest - height))
                closest = y;
        floor = Elevators.name(level, shaft.contactAt(closest));
        arrow = travelling ? (int) Math.signum(commanded - height) : 0;
        state = stop ? State.STOPPED : recall ? State.RECALL : travelling ? State.MOVING : State.READY;
    }

    private void send(ElevatorColumn shaft, int y) {
        BlockPos contact = shaft.contactAt(y);
        if (!level.isLoaded(contact) || !(level.getBlockState(contact).getBlock() instanceof ElevatorContactBlock block))
            return;
        block.callToContactAndUpdate(shaft, level.getBlockState(contact), level, contact, false);
        commanded = y;
        travelling = true;
    }

    /** From a call station. @return whether the call was taken */
    public boolean call(int y, boolean upwards) {
        if (state != State.READY && state != State.MOVING)
            return false;
        if (!travelling && commanded != null && commanded == y) {
            // The car is already here, so the doors stay open for longer.
            wait = WAITS[settings[0]] * 20;
            return true;
        }
        queue.addHall(y, upwards);
        return true;
    }

    // ---- interaction

    @Override
    protected int settingAt(double x, double y) {
        return 0;
    }

    @Override
    protected String settingName(int setting) {
        return "elevator_wait";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(WAITS[choice] + " s");
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.elevator.wait", WAITS[settings[0]]);
    }

    @Override
    public void onInserted(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        super.onInserted(stack, player, hand, hitResult);
        BlockPos contact = stack.get(Switchgear.ELEVATOR_CONTACT.get());
        if (contact != null && level.isLoaded(contact)) {
            column = ElevatorContactBlock.getColumnCoords(level, contact);
            sure = true;
        }
    }

    @Override
    protected void save(CompoundTag tag) {
        if (column != null)
            tag.put("Column", column.write());
        if (sure)
            tag.putLong("At", pos.asLong());
        tag.put("Queue", queue.write());
        if (commanded != null)
            tag.putInt("Commanded", commanded);
        tag.putBoolean("Travelling", travelling);
        tag.putInt("Wait", wait);
        tag.putInt("State", state.ordinal());
        tag.putString("Floor", floor);
        tag.putInt("Arrow", arrow);
        tag.putInt("Waiting", waiting);
        tag.put("Supply", supply.write());
        for (int i = 0; i < 2; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        column = tag.contains("Column") ? ElevatorColumn.ColumnCoords.read(tag.getCompound("Column")) : null;
        BlockPos at = tag.contains("At") ? BlockPos.of(tag.getLong("At")) : null;
        sure = column != null && pos.equals(at);
        moved = column != null && at != null && !sure;
        if (moved)
            column = new ElevatorColumn.ColumnCoords(column.x() + pos.getX() - at.getX(), column.z() + pos.getZ() - at.getZ(), column.side());
        queue.read(tag.getCompound("Queue"));
        commanded = tag.contains("Commanded") ? tag.getInt("Commanded") : null;
        travelling = tag.getBoolean("Travelling");
        wait = tag.getInt("Wait");
        state = State.values()[Math.clamp(tag.getInt("State"), 0, State.values().length - 1)];
        floor = tag.getString("Floor");
        arrow = tag.getInt("Arrow");
        waiting = tag.getInt("Waiting");
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 2; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    // ---- looks

    /** What a display shows: the floor, with an arrow while the car moves. */
    public static String display(String floor, int arrow) {
        return (arrow > 0 ? "\u25b2 " : arrow < 0 ? "\u25bc " : "") + (floor.isBlank() ? "-" : floor);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.4);
        boolean works = state.ordinal() >= State.STOPPED.ordinal();
        v.text(works ? display(floor, arrow) : state == State.NO_POWER ? "--" : "E1", 8, 10.1, 1.4,
                state == State.STOPPED ? 0xffff7060 : works ? 0xffffc040 : 0xffff7060, 0.4);
        v.part("button_gray", 11, 6.8);
        v.text(Integer.toString(WAITS[settings[0]]), 11, 7.2, 0.8, 0xffffffff, 0.6);
        v.part(running() ? "lamp_yellow" : "lamp_off", 8, 6.8);
        v.part(state == State.READY || state == State.MOVING ? "lamp_green" : state == State.NO_POWER ? "lamp_off" : "lamp_red", 5, 6.8);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, "elevator." + state.name().toLowerCase(Locale.ROOT), state == State.READY || state == State.MOVING ? ChatFormatting.GREEN
                : state == State.NO_POWER || state == State.RECALL ? ChatFormatting.GOLD : ChatFormatting.RED);
        if (com.switchgear.device.ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        if (state.ordinal() >= State.STOPPED.ordinal()) {
            addValue(tooltip, "elevator_floor", display(floor, arrow));
            addValue(tooltip, "elevator_calls", Integer.toString(waiting));
        } else if (state == State.NO_ELEVATOR) {
            addHint(tooltip, "elevator_hint");
        }
    }
}
