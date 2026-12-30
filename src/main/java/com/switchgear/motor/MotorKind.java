package com.switchgear.motor;

import com.switchgear.PanoConfig;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import net.minecraft.core.Direction;

/**
 * The housings grow with the power, and even the smallest one is wider than the shaft in its middle.
 * tools/Gorunum.java builds the models from the same numbers.
 */
public enum MotorKind {
    KW_1_5("three_phase_motor_1_5kw", 1500, 9, 5, 14),
    KW_3("three_phase_motor_3kw", 3000, 9.5f, 4.5f, 14.5f),
    KW_5("three_phase_motor_5kw", 5000, 10, 4, 15),
    /** The first motor of this mod, which is why its id has no power in it. */
    THREE_PHASE("three_phase_motor", 7500, 10.5f, 3.5f, 15.5f),
    KW_10("three_phase_motor_10kw", 10_000, 11, 3, 16),
    KW_15("three_phase_motor_15kw", 15_000, 11.5f, 2, 16),
    KW_20("three_phase_motor_20kw", 20_000, 12, 2, 20),
    KW_30("three_phase_motor_30kw", 30_000, 12.5f, 2, 24),
    KW_40("three_phase_motor_40kw", 40_000, 13, 2, 28),
    KW_50("three_phase_motor_50kw", 50_000, 13.5f, 2, 32),
    SINGLE_0_37("single_phase_motor_0_37kw", 370, 8, 6, 13.5f),
    SINGLE_0_75("single_phase_motor_0_75kw", 750, 8.5f, 5.5f, 14),
    SINGLE_1_1("single_phase_motor_1_1kw", 1100, 9, 5, 14.5f),
    SINGLE_1_5("single_phase_motor_1_5kw", 1500, 9.5f, 4.5f, 15),
    /** The first one, without its power in the id. */
    SINGLE_PHASE("single_phase_motor", 2200, 10, 4, 15.5f),
    SINGLE_3("single_phase_motor_3kw", 3000, 10.5f, 3.5f, 16),

    /** With a brake behind the fan, which holds the shaft while there is no voltage. */
    BRAKE_1_5("three_phase_brake_motor_1_5kw", 1500, 9, 5, 16),
    BRAKE_5("three_phase_brake_motor_5kw", 5000, 10, 3, 16),
    BRAKE_10("three_phase_brake_motor_10kw", 10_000, 11, 2, 19),
    BRAKE_20("three_phase_brake_motor_20kw", 20_000, 12, 2, 23),

    /** With windings for 690 V: delta at 690 V, star for the start. The pumps save the number of their motor, so new ones belong at the end. */
    HV_55("three_phase_motor_690v_55kw", 55_000, 13.8f, 1.7f, 32),
    HV_75("three_phase_motor_690v_75kw", 75_000, 14.1f, 1.4f, 32),
    HV_90("three_phase_motor_690v_90kw", 90_000, 14.4f, 1.1f, 32),
    /** Three blocks long. */
    HV_132("three_phase_motor_690v_132kw", 132_000, 14.5f, 1.1f, 42),
    HV_200("three_phase_motor_690v_200kw", 200_000, 14.6f, 1.1f, 45),
    HV_315("three_phase_motor_690v_315kw", 315_000, 14.8f, 1.1f, 48),

    /** Too much for wires and contactors, made for the main breaker and the thick bus. */
    BIG_75("three_phase_motor_75kw", 75_000, 13.8f, 1.7f, 32),
    BIG_110("three_phase_motor_110kw", 110_000, 14.2f, 1.4f, 32),
    BIG_160("three_phase_motor_160kw", 160_000, 14.6f, 1.1f, 32),

    /** Two speeds with one winding, see {@link TwoSpeedWinding}. The power is that of the higher one. */
    DAHLANDER_5("three_phase_dahlander_motor_5kw", 5000, 10, 4, 15),
    DAHLANDER_10("three_phase_dahlander_motor_10kw", 10_000, 11, 3, 16),
    DAHLANDER_20("three_phase_dahlander_motor_20kw", 20_000, 12, 2, 20),

    /** The ends of the rotor winding are at K, L and M, see {@link SlipRingRotor}. */
    SLIP_RING_20("three_phase_slip_ring_motor_20kw", 20_000, 12, 2, 24),
    SLIP_RING_50("three_phase_slip_ring_motor_50kw", 50_000, 13.5f, 2, 32),
    SLIP_RING_110("three_phase_slip_ring_motor_110kw", 110_000, 14.2f, 1.4f, 32),

    /** With DC for the rotor, see {@link SynchronousRotor}. */
    SYNCHRONOUS_20("three_phase_synchronous_motor_20kw", 20_000, 12, 2, 24),
    SYNCHRONOUS_50("three_phase_synchronous_motor_50kw", 50_000, 13.5f, 2, 32),
    SYNCHRONOUS_110("three_phase_synchronous_motor_110kw", 110_000, 14.2f, 1.4f, 32);

    private static final double EFFICIENCY = 0.85;

    public final String id;
    /** Mechanical power at full speed. */
    public final int watts;
    /** Per phase, at 230 V. */
    public final double amps;
    /** Pixels of the model: diameter of the body, its front and its rear end. */
    public final float width;
    public final float front;
    public final float rear;
    /** The terminal box: half of its width, its length, its front, floor and upper edge. */
    public final float boxHalf;
    public final float boxLength;
    public final float boxFront;
    public final float boxFloor;
    public final float boxTop;
    /** The studs inside of the box, which are what one clicks on. The node after them is the middle of the box. */
    public final NodeConfigurator studs;
    /** The two terminals of an {@link Encoder}, on the left of the box. */
    public final NodeConfigurator encoder;
    /** Those of a {@link MotorAddon}: of the fan on the other side of the box, and of the sensor in front of it. */
    public final NodeConfigurator fan;
    public final NodeConfigurator sensor;
    /** Where the cores leave the gland at the back of the box, which is where the wires begin. */
    public final NodeConfigurator exits;
    public final String[] nodeNames;

    MotorKind(String id, int watts, float width, float front, float rear) {
        this.id = id;
        this.watts = watts;
        this.width = width;
        this.front = front;
        this.rear = rear;
        boolean single = id.startsWith("single");
        this.amps = watts / (EFFICIENCY * 230 * (single ? 1 : 3));
        this.nodeNames = single ? new String[]{"l", "n", "pe"} : isTwoSpeed() ? new String[]{"1u", "1v", "1w", "pe", "2u", "2v", "2w"}
                : isSlipRing() ? new String[]{"u", "v", "w", "pe", "ring_k", "ring_l", "ring_m"} : isSynchronous() ? new String[]{"u", "v", "w", "pe", "field_plus", "field_minus"} : new String[]{"u", "v", "w", "pe", "u2", "v2", "w2"};
        float top = 8 + width / 2;
        this.boxHalf = single ? 3 : 4;
        this.boxLength = single ? 5 : 6;
        // Slip rings and the generator for the excitation are in front of the housing.
        this.boxFront = front + 1.5f + (isSlipRing() || isSynchronous() ? 5 : 0);
        // The box of the big motors is sunk into the body, so that they fit into one block.
        this.boxFloor = Math.min(top, 13.6f);
        this.boxTop = Math.min(15.5f, boxFloor + 2.4f);
        // The middle of the studs
        float height = boxFloor + 1;
        NodeConfigurator.Builder studs = new NodeConfigurator.Builder();
        if (single)
            studs.add(6.6f, height, boxFront + 1.8f).add(9.4f, height, boxFront + 1.8f);
        else
            studs.add(5.6f, height, boxFront + 2).add(8, height, boxFront + 2).add(10.4f, height, boxFront + 2);
        studs.add(8 - boxHalf + 1.4f, height, boxFront + boxLength - 1.5f);
        // The other ends of the windings, in the order of a real terminal board: W2, U2, V2 behind U, V, W.
        if (!single)
            studs.add(8.9f, height, boxFront + 4.5f).add(10.6f, height, boxFront + 4.5f);
        if (nodeNames.length > 6)
            studs.add(7.2f, height, boxFront + 4.5f);
        studs.add(8, (boxFloor + boxTop) / 2, boxFront + boxLength / 2);
        this.studs = studs.simple(Direction.NORTH);
        float exit = Math.max(boxFloor + 1, top + 0.4f);
        NodeConfigurator.Builder exits = new NodeConfigurator.Builder();
        int count = nodeNames.length;
        for (int i = 0; i < count; i++) {
            // The earth is the one next to its stud.
            int column = i == earthNode() ? 0 : i < earthNode() ? i + 1 : i;
            exits.add(8 + (column - (count - 1) / 2f) * (single ? 0.8f : 0.55f), exit, boxFront + boxLength + 0.8f);
        }
        this.exits = exits.simple(Direction.NORTH);
        float side = 8 - boxHalf - 1, above = Math.min(15.4f, 8 + width * 0.44f + 0.9f) - 0.6f;
        this.encoder = new NodeConfigurator.Builder().add(side, above, boxFront + 1.6f).add(side, above, boxFront + 3.8f).simple(Direction.NORTH);
        this.fan = new NodeConfigurator.Builder().add(16 - side, above, boxFront + 1.6f).add(16 - side, above, boxFront + 3.8f).simple(Direction.NORTH);
        this.sensor = new NodeConfigurator.Builder().add(7.1f, boxFloor + 1.2f, boxFront - 1.2f).add(8.9f, boxFloor + 1.2f, boxFront - 1.2f).simple(Direction.NORTH);
    }

    public boolean threePhase() {
        return nodeNames.length > 3;
    }

    /** Terminal of the housing. The ones before it feed the winding, the ones after it are the other ends of the windings. */
    public int earthNode() {
        return threePhase() ? 3 : 2;
    }

    /** Painted red. */
    public boolean isHighVoltage() {
        return id.contains("690v");
    }

    /** [A] in a line at the voltage it is made for in star */
    public double lineAmps() {
        return isHighVoltage() ? amps / Math.sqrt(3) : amps;
    }

    /** What their housing looks like, see motorColor in tools/Gorunum.java. */
    public enum Paint {
        GRAY, BLUE, GREEN, RED, ORANGE, YELLOW, TEAL
    }

    public Paint paint() {
        return isSlipRing() ? Paint.YELLOW : isSynchronous() ? Paint.TEAL : !threePhase() ? Paint.ORANGE : isHighVoltage() ? Paint.RED : isGreen() ? Paint.GREEN : isBlue() ? Paint.BLUE : Paint.GRAY;
    }

    /** By their paint: gray up to 5 kW, blue, and green from 20 kW. */
    public boolean isBlue() {
        return threePhase() && watts >= 7500 && watts < 20_000;
    }

    public boolean isGreen() {
        return threePhase() && watts >= 20_000 && !isHighVoltage();
    }

    public boolean isSlipRing() {
        return id.contains("slip_ring");
    }

    public boolean isSynchronous() {
        return id.contains("synchronous");
    }

    /** Whether its windings can be joined in star and in delta. */
    public boolean hasSixEnds() {
        return threePhase() && !isTwoSpeed() && !isSlipRing() && !isSynchronous();
    }

    /** For star at 400 V and delta at 230 V. The bigger ones are for star at 690 V and delta at 400 V. */
    public boolean isSmall() {
        return hasSixEnds() && watts <= 3000;
    }

    public boolean isTwoSpeed() {
        return id.contains("dahlander");
    }

    public boolean isBig() {
        return watts >= 75_000 && !isHighVoltage();
    }

    public boolean hasBrake() {
        return id.contains("brake");
    }

    /** At full voltage. Single phase motors run half as fast. */
    public int ratedRpm() {
        return threePhase() ? 256 : 128;
    }

    /** [RPM] that a motor with a cage loses at full load: 5 % at 1.5 kW, and less for the bigger ones. */
    public double slip() {
        return ratedRpm() * 0.05 * Math.pow(1500d / watts, 0.25);
    }

    /** Whether the motor needs more blocks behind the first one. */
    public boolean isLong() {
        return rear > 16;
    }

    /** [blocks] including the first one */
    public int length() {
        return rear > 32 ? 3 : rear > 16 ? 2 : 1;
    }

    /** Which model the third block has, or 0 without one. A model cannot reach further than two blocks. */
    public int tail() {
        return length() < 3 ? 0 : ordinal() - HV_132.ordinal() + 1;
    }

    /** [SU] at full speed */
    public double stress() {
        return watts * PanoConfig.STRESS_PER_WATT.get();
    }

    /** RPM per tick at full voltage. Bigger rotors take longer, one second at 7.5 kW and two at 50 kW. */
    public double acceleration() {
        return 13 * Math.pow(7500d / watts, 0.3);
    }
}