import com.google.gson.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Paints every model in the style of Create: Electro Energetics: one texel per pixel of the model, and its colors.
 * tools/govde holds the bare shapes, whose old texture coordinates only tell what an element is made of.
 *
 * java -cp gson.jar Gorunum.java (project) (extracted jar of Electro Energetics)
 */
public class Gorunum {
    // Colors of Electro Energetics, dark to light.
    static final int[] ZINC = {0x494848, 0x595858, 0x707570, 0x828784, 0x8f9691, 0x9aa49d, 0xa8b3ab, 0xb4c1b8};
    static final int[] BAKELITE = {0x19191c, 0x222227, 0x2b2b2e, 0x2b2b2e, 0x353438, 0x3f3e42};
    static final int[] WHITE = {0x757171, 0xa4a2a2, 0xb2b2b3, 0xcececf, 0xe9e9e9, 0xe9e9e9};
    static final int[] COPPER = {0x5b2924, 0x793b2b, 0x904931, 0x9a5038, 0xb26247, 0xc26b4c, 0xd67b5b};
    static final int[] BROWN = {0x261b13, 0x34261c, 0x403022, 0x463525, 0x4c3a28};
    static final int[] IRON = {0x3a3e3c, 0x404543, 0x494c4a, 0x505351, 0x60635f, 0x707570};
    static final int[] CABLE = {0x181714, 0x23201d, 0x2c2924, 0x322e28};
    static final int[] CREAM = {0xb8a888, 0xdccfae, 0xeadfc4, 0xf6eeda};
    static final int[] BRASS = {0x7d5230, 0x9b6e3a, 0xc08f48, 0xdcb35c, 0xeccb78};
    static final int[] BLUE = {0x2f315b, 0x313969, 0x334177, 0x354a85, 0x375393, 0x395ca1, 0x3b65af};
    static final int[] GREEN = {0x1d3e2a, 0x1f462c, 0x224e31, 0x255634, 0x285e39, 0x2a673d, 0x2d6f40};
    static final int[] GRAY = {0x595959, 0x636361, 0x6d6d69, 0x777771, 0x80807b, 0x8a8a83, 0x94948b};
    static final int[] ORANGE = {0x8e4f34, 0x9b5a34, 0xa96634, 0xb67134, 0xc37c36, 0xd08736, 0xde9236};
    static final int[] RED = {0x4d1b2d, 0x5b2135, 0x6a2033, 0x772434, 0x832836, 0x902d36, 0x9c3137};
    static final int[] TINT = {0x9a9a9a, 0xb2b2b3, 0xcececf, 0xdcdcdc, 0xe9e9e9};
    static final int[] LENS = {0xcececf, 0xe9e9e9, 0xffffff};

    static final int DARK = 0x2b2b2e;

    /** Where a pixel lies on a face. The left edge of a north face is the high x of the model. */
    record Spot(String model, String face, int x, int y, int w, int h) {
        boolean front() { return face.equals("north"); }
        boolean edge() { return x == 0 || y == 0 || x == w - 1 || y == h - 1; }
    }

    interface Paint { int at(Spot s); }

    static int tone(int[] ramp, double t) {
        return ramp[(int) Math.round(Math.max(0, Math.min(1, t)) * (ramp.length - 1))];
    }

    static double noise(int x, int y, int seed) {
        long n = x * 374761393L + y * 668265263L + seed * 1274126177L;
        n = (n ^ (n >>> 13)) * 1274126177L;
        return ((n ^ (n >>> 16)) & 1023) / 1023d;
    }

    /** Dark rim, light middle, and blotches two pixels wide. */
    static int solid(int[] ramp, Spot s) {
        int small = Math.min(s.w, s.h);
        if (small <= 1)
            return tone(ramp, s.w > s.h ? 0.65 - 0.3 * s.x / Math.max(1, s.w - 1) : 0.65 - 0.3 * s.y / Math.max(1, s.h - 1));
        if (small == 2)
            return tone(ramp, s.w <= s.h && s.x == 1 || s.w > s.h && s.y == 1 ? 0.38 : 0.78);
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        boolean corner = (s.x == 0 || s.x == s.w - 1) && (s.y == 0 || s.y == s.h - 1);
        double t = corner ? 0 : d == 0 ? (s.y == 0 ? 0.28 : 0.14) : small == 3 ? 0.8 : d == 1 ? 0.55 : 0.72;
        if (d > 0) {
            double blot = noise(s.x / 2, s.y, s.w * 31 + s.h);
            t += blot > 0.8 ? 0.14 : blot < 0.2 ? -0.12 : 0;
        }
        return tone(ramp, t);
    }

    static Paint of(int[] ramp) { return s -> solid(ramp, s); }

    /** Lit things: a light corner and a darker rest. */
    static Paint light(int bright, int mid, int dark) {
        return s -> !s.front() ? dark : s.x == 0 && s.y == 0 ? bright : s.x == s.w - 1 && s.y == s.h - 1 ? dark : mid;
    }

    /** Clamp with a screw, like the ones of the energy meter. */
    static Paint terminal(int[] metal) {
        return s -> {
            boolean side = s.x == 0 || s.x == s.w - 1;
            if (s.face.equals("up") || s.face.equals("down"))
                return side ? tone(ZINC, s.y == 0 ? 0.15 : 0.35) : s.y == s.h / 2 ? tone(metal, 0) : tone(metal, 0.85);
            if (s.front())
                return side ? tone(ZINC, s.y == 0 ? 0.3 : 0.15) : tone(metal, s.y == 0 ? 1 : 0.6);
            return tone(ZINC, s.y == 0 ? 0.3 : 0.15);
        };
    }

    static Paint laminated() {
        return s -> s.edge() ? 0x4a4949 : s.x % 2 == 0 ? 0x6e6d66 : s.y % 5 == 4 ? 0x4a4949 : 0x545353;
    }

    static Paint winding(boolean vertical) {
        return s -> {
            int across = vertical ? s.y : s.x, n = vertical ? s.w : s.h, along = vertical ? s.x : s.y;
            if (along == 0 || along == n - 1)
                return tone(COPPER, across % 2 == 0 ? 0.35 : 0.1);
            return tone(COPPER, across % 2 == 0 ? (along == n / 2 ? 1 : 0.8) : 0.3);
        };
    }

    /** Coordinates of a pixel on the front plate, which has its middle at x 8 and reaches from y 5 to 11. */
    static boolean in(Spot s, double x1, double y1, double x2, double y2) {
        double x = 8 + s.w / 2d - s.x - 0.5, y = 11 - s.y - 0.5;
        return s.front() && x > x1 && x < x2 && y > y1 && y < y2;
    }

    static int plate(Spot s, double x1, double x2) {
        double x = 8 + s.w / 2d - s.x - 0.5;
        return s.y == 0 ? CREAM[3] : x < x1 + 1 || x > x2 - 1 ? CREAM[1] : CREAM[2];
    }

    /** The front plates, by device. */
    static int front(Spot s) {
        String id = s.model;
        double x = 8 + s.w / 2d - s.x - 0.5;
        // Where one module ends and the next one begins.
        boolean groove = (x == 9.5 || x == 5.5) && s.y != 0;
        if (id.startsWith("contactor")) {
            if (in(s, 7, 9, 9, 10)) return 0x5ad16a;
            if (in(s, 6, 8, 10, 10)) return BAKELITE[0];
            if (in(s, 5, 6, 11, 8)) return plate(s, 5, 11);
            // The bigger ones have more brass.
            if (in(s, 11, 9, id.contains("25") ? 12 : 13, 10) || id.contains("95") && in(s, 3, 9, 5, 10)) return BRASS[3];
            return solid(BAKELITE, s);
        }
        if (id.startsWith("thermal_relay"))
            return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : in(s, 4, 9, 7, 11) ? BAKELITE[0] : solid(BAKELITE, s);
        if (id.startsWith("rcd"))
            return in(s, 12, 9, 13, 11) ? (id.contains("300") ? ORANGE[5] : BLUE[6]) : in(s, 4, 9, 6, 10) ? 0x757171
                    : in(s, 8, 5, 12, 9) ? (s.y == 2 ? 0xa52c3c : s.y == 5 ? 0x50b85e : BAKELITE[1]) : solid(WHITE, s);
        if (id.startsWith("transformer"))
            return in(s, 5, 9, 13, 11) ? plate(s, 5, 13) : laminated().at(s);
        switch (id) {
            case "breaker_3p": return groove ? WHITE[1] : solid(WHITE, s);
            case "surge_arrester": return s.x % 3 == 2 && s.y > 1 ? WHITE[1] : solid(WHITE, s);
            case "terminal_block": return x == 10.5 || x == 7.5 || x == 5.5 ? BROWN[0] : solid(BROWN, s);
            case "mccb", "fuse_base": return groove ? BAKELITE[0] : solid(BAKELITE, s);
            case "busbar", "phase_lamps", "plc": return solid(BAKELITE, s);
            case "soft_starter": return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : solid(IRON, s);
            case "inverter": return solid(IRON, s);
            case "time_relay": return in(s, 8, 9, 12, 11) ? plate(s, 8, 12) : solid(ZINC, s);
            case "aux_relay_24v", "aux_relay_220v":
                if (in(s, 7, 9, 12, 11)) return plate(s, 7, 12);
                if (in(s, 5, 6, 11, 8)) {
                    int c = s.x - 2;
                    return c == 0 || c == 5 ? ZINC[0] : tone(COPPER, c % 2 == 1 ? 0.95 : 0.45);
                }
                return in(s, 12, 9, 13, 11) ? (id.contains("220") ? RED[6] : BLUE[6]) : solid(ZINC, s);
            default:
                if (id.startsWith("smps") && in(s, 6, 9, 13, 11)) return plate(s, 6, 13);
                return solid(ZINC, s);
        }
    }

    static int[] base(String id) {
        if (id.matches("contactor.*|thermal.*|mccb|fuse_base|plc|busbar|phase_lamps")) return BAKELITE;
        if (id.matches("breaker_3p|rcd.*")) return WHITE;
        if (id.matches("inverter|soft_starter")) return IRON;
        if (id.equals("terminal_block")) return BROWN;
        return ZINC;
    }

    static int[] motorColor(String id) {
        if (id.startsWith("single")) return ORANGE;
        if (id.contains("690v")) return RED;
        if (id.matches(".*_(1_5|3|5)kw")) return GRAY;
        return id.matches(".*_(20|30|40|50|75|110|160)kw") ? GREEN : BLUE;
    }

    static final Paint HOLE = s -> s.front() ? 0x19191c : 0x222227;
    static final Paint DISPLAY = s -> s.edge() ? BAKELITE[1] : 0x16201f;

    /** @param key old texture coordinates of the element */
    static Paint material(String id, String texture, String key, JsonObject e) {
        if (texture.equals("parts")) {
            switch (key) {
                case "0,0": return s -> !s.front() ? 0x545353 : s.y == 0 || s.y == s.h - 1 || s.x == 0 || s.x == s.w - 1 || s.x == s.w / 2 || s.x == s.w / 2 - 1 ? (s.x % 2 == 0 ? 0x6e6d66 : 0x545353) : winding(true).at(new Spot(s.model, s.face, s.x < s.w / 2 ? s.x - 1 : s.x - s.w / 2 - 1, s.y, s.w / 2 - 2, s.h));
                case "4.75,0": return s -> s.front() && s.y == s.h / 2 && s.x % 3 == 1 ? 0x757171 : solid(COPPER, s);
                case "10.25,0": return DISPLAY;
                case "0,2.5": return id.contains("breaker") || id.contains("mccb") || true ? of(BAKELITE) : null;
                case "2.25,2.5": return s -> !s.front() ? 0x222227 : s.edge() ? 0x494848 : s.y == 1 ? 0xa52c3c : s.y == s.h - 2 ? 0x50b85e : 0x19191c;
                case "5,2.5": return s -> !s.front() ? 0x222227 : s.x == s.w / 2 && s.y < 2 ? 0xe9e9e9 : solid(BAKELITE, s);
                case "7,2.5": return light(0xc63f51, 0xa52c3c, 0x772434);
                case "8.75,2.5": return light(0x5ad16a, 0x50b85e, 0x285e39);
                case "10.5,2.5": return light(0x3b65af, 0x395ca1, 0x313969);
                case "12.5,2.5": return light(0xec9e37, 0xd08736, 0x9b5a34);
                case "14.25,2.5": return light(0x676161, 0x595858, 0x3f3e42);
                case "0,4.75": return light(0xff7a78, 0xd8404a, 0x902d36);
                case "1.5,4.75": return light(0xf6ee7a, 0xdcda36, 0xa98f2a);
                case "3,4.75": return light(0x8fd8ff, 0x3fa4e8, 0x395ca1);
                case "4.5,4.75": return light(0xa8f0a8, 0x5ad16a, 0x2d6f40);
                case "6,4.75": return light(0x595858, 0x3f3e42, 0x2b2b2e);
                case "7.5,4.75", "10.75,4.75": return light(0xd8404a, 0xc63f51, 0x902d36);
                case "9.25,4.75": return light(0x5ad16a, 0x5ad16a, 0x2d6f40);
                case "12.25,4.75", "0,7.5": return s -> {
                    if (s.y == 0 || s.y == s.h - 1) return tone(COPPER, s.x == 0 ? 1 : 0.6);
                    if (key.equals("0,7.5") && s.front() && s.y == 1) return 0xc63f51;
                    return s.x == s.w - 1 ? WHITE[2] : s.x == 0 ? WHITE[4] : WHITE[3];
                };
                case "0,10.75": return s -> s.front() && s.x % 2 == 1 && s.y > 0 && s.y < s.h - 1 && s.x < s.w - 1 ? 0x353438 : solid(ZINC, s);
                case "7.5,10.75": return of(BAKELITE);
                case "5,10.75": return of(ZINC);
                case "0,13": return winding(true);
                case "1.5,13": return s -> s.x % 2 == 0 ? 0x6e6d66 : 0x4a4949;
                case "3.5,13": return core(0x6b4329, 0x4c3a28);
                case "4.5,13": return core(0x353438, 0x222227);
                case "5.5,13": return core(0xa4a2a2, 0x757171);
                case "6.5,13": return core(0x395ca1, 0x313969);
                case "7.5,13": return s -> s.y / 1 % 2 == 0 ? GREEN[6] : 0xd1c62c;
                case "9,13": return of(BAKELITE);
            }
        }
        if (texture.equals("panel_door")) {
            switch (key) {
                case "0,0": return id.equals("door_plate_dyed") ? s -> doorPlate(TINT, s) : s -> doorPlate(ZINC, s);
                case "8,0": return s -> s.edge() ? 0x595858 : noise(s.x / 2, s.y, 3) > 0.8 ? 0x707372 : 0x626362;
                // The terminals of the switch, the LED and the fan.
                case "0,9": return s -> (s.front() || s.face.equals("up")) && (s.x == 3 || s.x == 5 || s.x == 10 || s.x == 12) ? COPPER[s.front() ? 4 : 6] : solid(ZINC, s);
                case "8.25,0.25": return id.startsWith("door_fan_guard") ? of(IRON) : e.getAsJsonArray("to").get(2).getAsDouble() - e.getAsJsonArray("from").get(2).getAsDouble() < 0.3 ? of(IRON) : of(ZINC);
                case "0.25,10.25": return s -> 0x222227;
                case "0,10": return of(BAKELITE);
                case "2.5,10.5": return of(LENS);
                case "4,10": return of(BRASS);
                case "5,10": return s -> s.front() && s.y == 0 ? 0xe9e9e9 : solid(RED, s);
                case "6.5,10.5": return light(0xa8f0a8, 0x5ad16a, 0x50b85e);
            }
        }
        if (texture.startsWith("fan_"))
            return of(Map.of("fan_dc_12v", GRAY, "fan_dc_24v", BLUE, "fan_dc_36v", GREEN, "fan_dc_48v", ORANGE,
                    "fan_ac_120v", WHITE, "fan_ac_220v", BRASS, "fan_ac_380v", RED).get(texture));
        if (texture.equals("socket")) {
            switch (key) {
                case "0,0": return s -> s.front() && s.y == 0 && s.x > 0 && s.x < s.w - 1 ? ZINC[6] : solid(ZINC, s);
                case "8.25,0.25": return of(RED);
                case "8.25,4.25": return s -> s.edge() ? RED[1] : 0x353438;
                case "0.25,10.25": return HOLE;
                case "12,0": return of(WHITE);
                case "12,8": return s -> s.edge() ? WHITE[0] : WHITE[2];
                case "2,10": return of(COPPER);
                case "4,10": return of(BAKELITE);
                case "6,10": return of(BLUE);
                case "8,10": return s -> (s.x + s.y) % 2 == 0 ? GREEN[6] : 0xd1c62c;
            }
        }
        if (texture.equals("cable")) {
            int[] ramp = id.startsWith("cord") ? new int[]{0x6b3f2c, 0x8e4f34, 0xa96634, 0xb67134} : CABLE;
            return s -> {
                boolean end = s.face.equals("north") || s.face.equals("south");
                boolean lying = s.face.equals("up") || s.face.equals("down");
                int across = lying ? s.x : s.y, along = lying ? s.y : s.x;
                if (end) return s.edge() ? ramp[1] : COPPER[5];
                return ramp[across == 0 ? 2 : across == (lying ? s.w : s.h) - 1 ? 0 : noise(along / 2, across, 5) > 0.6 ? 3 : 2];
            };
        }
        // What is left are the housings.
        switch (key) {
            case "0,0": return of(base(id));
            case "0,6.5": return s -> s.front() ? front(s) : solid(base(id), s);
            case "8.5,0": return terminal(COPPER);
            case "10.5,2.5": return terminal(WHITE);
            case "10.5,0": return s -> s.front() ? s.y == 0 ? BRASS[4] : BRASS[2] : BRASS[1];
            case "0,11.5": return id.contains("dial") || id.contains("thermal")
                    ? s -> !s.front() ? WHITE[1] : s.x == s.w / 2 && s.y < 2 ? 0xa52c3c : solid(WHITE, s) : of(BAKELITE);
            case "3,11.5": return id.contains("rcd") ? light(0x3b65af, 0x395ca1, 0x313969) : light(0xc63f51, 0xa52c3c, 0x772434);
            case "5,11.5": return light(0xec9e37, 0xde9236, 0xa96634);
        }
        throw new IllegalStateException(id + ": unknown element " + texture + " " + key);
    }

    static Paint core(int bright, int dark) { return s -> s.x == s.w - 1 ? dark : bright; }

    /** Pressed sheet metal with rivets, like the panel behind it. */
    static int doorPlate(int[] ramp, Spot s) {
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        if (Math.min(s.w, s.h) < 4) return tone(ramp, 0.4);
        if (d == 0) return tone(ramp, s.y == 0 || s.x == 0 ? 0.55 : 0.2);
        if (d == 1) return tone(ramp, Math.min(s.x, s.w - 1 - s.x) == 1 && Math.min(s.y, s.h - 1 - s.y) == 1 ? 0.1 : 0.72);
        if (d == 2) return tone(ramp, s.y == 2 || s.x == 2 ? 0.3 : 0.86);
        double blot = noise(s.x / 3, s.y / 2, 11);
        return tone(ramp, blot > 0.75 ? 0.72 : 0.57);
    }

    // ---- details that the bare shapes do not have

    static void box(List<Part> out, String texture, Paint paint, double... c) {
        JsonObject e = new JsonObject();
        JsonArray from = new JsonArray(), to = new JsonArray();
        for (int i = 0; i < 3; i++) { from.add(c[i]); to.add(c[i + 3]); }
        e.add("from", from);
        e.add("to", to);
        JsonObject faces = new JsonObject();
        for (String f : new String[]{"north", "east", "south", "west", "up", "down"}) faces.add(f, new JsonObject());
        e.add("faces", faces);
        out.add(new Part(e, texture, paint));
    }

    /** The devices that are clipped onto the rail. */
    static boolean onRail(String id) {
        return id.matches("contactor_\\d+a|thermal_relay|rcd_\\d+ma|breaker_3p|mccb|fuse_base|cable_entry|aux_relay_.*|soft_starter|inverter"
                + "|time_relay|phase_relay|surge_arrester|busbar|terminal_block|phase_lamps|plc");
    }

    /** Tab that releases the device from the rail. */
    static void foot(String id, List<Part> out, double x) {
        box(out, id, of(ORANGE), x - 1, 1.2, 12.6, x + 1, 2, 14);
    }

    /** The old housings filled the panel to its back, where the rail is now. */
    static void makeRoom(String id, String key, JsonObject e) {
        if (!onRail(id) && !id.startsWith("transformer_3p"))
            return;
        JsonArray from = e.getAsJsonArray("from"), to = e.getAsJsonArray("to");
        if (key.equals("0,0") && onRail(id)) to.set(2, new JsonPrimitive(14));
        if ((key.equals("8.5,0") || key.equals("10.5,2.5")) && onRail(id)) to.set(2, new JsonPrimitive(14.4));
        if (key.equals("0,6.5")) {
            from.set(0, new JsonPrimitive(2));
            to.set(0, new JsonPrimitive(14));
        }
    }

    // ---- half as wide devices, modelled in the right half of the panel

    static void half(String id, List<Part> out) {
        boolean transformer = id.startsWith("transformer");
        box(out, id, of(ZINC), 2, 4, 10, 8, 12, 14);
        box(out, id, s -> !s.front() ? solid(ZINC, s) : s.y < 2 ? (s.y == 0 ? CREAM[3] : s.x == 0 || s.x == s.w - 1 ? CREAM[1] : CREAM[2])
                : transformer ? laminated().at(s) : solid(ZINC, s), 2, 5, 8.6, 8, 11, 10);
        for (double x : new double[]{2.1, 5.1})
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        foot(id, out, 5);
    }

    static void coilHalf(List<Part> out, double dx, double dy) {
        box(out, "parts", s -> !s.front() ? 0x545353 : s.x == 0 || s.x == s.w - 1 ? (s.y % 2 == 0 ? 0x6e6d66 : 0x4a4949)
                : winding(true).at(new Spot(s.model(), s.face(), s.x - 1, s.y, s.w - 2, s.h)), 6 + dx, 6 + dy, 7.8, 10 + dx, 10 + dy, 8.9);
    }

    static void grilleHalf(List<Part> out, double dx, double dy) {
        box(out, "parts", s -> s.front() && s.y % 2 == 1 && s.x > 0 && s.x < s.w - 1 ? 0x353438 : solid(ZINC, s), 6 + dx, 6 + dy, 8.2, 10 + dx, 10 + dy, 8.9);
    }

    static void rails(Path shapes, Map<Path, JsonObject> models) throws Exception {
        JsonObject display = JsonParser.parseString(Files.readString(shapes.resolve("item").resolve("plc.json"))).getAsJsonObject().getAsJsonObject("display");
        List<String> ids = new ArrayList<>();
        try (var files = Files.list(shapes.resolve("block"))) {
            files.map(p -> p.getFileName().toString().replace(".json", "")).filter(id -> id.matches("transformer_\\d\\d\\d_.*|smps_.*")).sorted().forEach(ids::add);
        }
        for (String id : ids) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            half(id, block);
            half(id, item);
            if (id.startsWith("transformer")) coilHalf(item, -2.3, -1);
            else grilleHalf(item, -2.3, -1);
            models.put(Path.of("block", id + ".json"), model(id, block, null, true));
            models.put(Path.of("item", id + ".json"), item(id, item, 3, 0, display));
        }
        List<Part> coil = new ArrayList<>(), grille = new ArrayList<>();
        coilHalf(coil, 0, 0);
        grilleHalf(grille, 0, 0);
        models.put(Path.of("block", "part", "coil_half.json"), model("coil_half", coil, null, true));
        models.put(Path.of("block", "part", "grille_half.json"), model("grille_half", grille, null, true));

        // The rail: a hat profile with slots for the screws.
        for (boolean item : new boolean[]{false, true}) {
            List<Part> rail = new ArrayList<>();
            Paint web = s -> s.front() && s.y == s.h / 2 && s.x % 4 != 0 && s.x % 4 != 3 ? 0x353438 : solid(ZINC, s);
            Paint lip = s -> s.front() ? (s.y == 0 ? ZINC[7] : ZINC[4]) : ZINC[5];
            box(rail, "rail", web, 2, 6.5, 15.2, 14, 9.5, 15.6);
            box(rail, "rail", lip, 2, 9.5, 14.4, 14, 9.9, 15.6);
            box(rail, "rail", lip, 2, 6.1, 14.4, 14, 6.5, 15.6);
            box(rail, "rail", lip, 2, 9.9, 14.2, 14, 10.9, 14.6);
            box(rail, "rail", lip, 2, 5.1, 14.2, 14, 6.1, 14.6);
            if (item) models.put(Path.of("item", "din_rail.json"), item("din_rail", rail, 0, -6.5, display));
            else models.put(Path.of("block", "din_rail.json"), model("din_rail", rail, null, true));
            // The same profile where the walls of two panels would be.
            for (int side = 0; side < 2 && !item; side++) {
                List<Part> end = new ArrayList<>();
                for (Part p : rail) {
                    JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
                    box(end, "rail", p.paint == web ? plain(ZINC[4]) : p.paint, side == 0 ? 14 : 0, a.get(1).getAsDouble(), a.get(2).getAsDouble(), side == 0 ? 16 : 2, b.get(1).getAsDouble(), b.get(2).getAsDouble());
                }
                models.put(Path.of("block", side == 0 ? "din_rail_left.json" : "din_rail_right.json"), model("din_rail_end", end, null, true));
            }
        }

        // The comb: an insulated bar, and pins that reach into the clamps.
        Paint bar = s -> s.face().equals("down") ? COPPER[4] : s.y == 0 ? 0x494848 : s.y == s.h - 1 ? 0x222227 : 0x353438;
        List<Part> unit = new ArrayList<>(), pin = new ArrayList<>(), comb = new ArrayList<>();
        box(unit, "rail", bar, 0, 13.6, 10, 1, 15.6, 11.6);
        box(pin, "rail", of(COPPER), -0.5, 12.6, 10.6, 0.5, 13.6, 12.1);
        models.put(Path.of("block", "comb_bar.json"), model("comb_bar", unit, null, true));
        models.put(Path.of("block", "comb_pin.json"), model("comb_pin", pin, null, true));
        box(comb, "rail", s -> s.front() && s.y == 1 && s.w > 4 && s.x % 3 == 1 ? new int[]{0x6b4329, 0x222227, 0xa4a2a2, 0x395ca1}[s.x / 3 % 4] : bar.at(s), 1, 8, 7, 15, 11, 9);
        for (double x = 2; x < 15; x += 3) box(comb, "rail", of(COPPER), x, 5, 7.5, x + 1, 8, 8.5);
        models.put(Path.of("item", "comb_busbar.json"), item("comb_busbar", comb, 0, 0, display));
    }

    static JsonObject item(String id, List<Part> parts, double dx, double dz, JsonObject display) {
        JsonObject model = model(id, parts, null, true);
        for (JsonElement e : model.getAsJsonArray("elements"))
            for (String end : new String[]{"from", "to"}) {
                JsonArray c = e.getAsJsonObject().getAsJsonArray(end);
                c.set(0, new JsonPrimitive(Math.round((c.get(0).getAsDouble() + dx) * 1000) / 1000d));
                c.set(2, new JsonPrimitive(Math.round((c.get(2).getAsDouble() + dz) * 1000) / 1000d));
            }
        model.addProperty("gui_light", "front");
        model.add("display", display);
        return model;
    }

    static void details(String id, List<Part> out) {
        if (onRail(id))
            foot(id, out, 8);
        if (id.matches("inverter|soft_starter"))
            for (int x = 3; x < 13; x += 2)
                box(out, id, of(IRON), x + 0.5, 11, 8.8, x + 1.5, 12, 10);
        else if (id.matches("contactor_\\d+a"))
            for (int x = 3; x < 13; x += 3)
                box(out, id, of(BAKELITE), x, 11, 9, x + 1, 12, 10);
        else if (id.matches("breaker_3p|mccb"))
            for (double x : new double[]{2, 5.5, 9.5, 13})
                box(out, id, of(id.equals("mccb") ? BAKELITE : WHITE), x, 12, 11, x + 1, 13, 14);
        else if (id.equals("surge_arrester"))
            for (double x : new double[]{3, 5.5, 8, 10.5})
                box(out, id, of(BROWN), x, 11, 9, x + 2, 11.8, 10);
    }

    // ---- motors: built from the same numbers as in MotorKind.java

    /** id, width, front, rear */
    static final Object[][] MOTORS = {
            {"three_phase_motor_1_5kw", 9, 5, 14}, {"three_phase_motor_3kw", 9.5, 4.5, 14.5}, {"three_phase_motor_5kw", 10, 4, 15},
            {"three_phase_motor", 10.5, 3.5, 15.5}, {"three_phase_motor_10kw", 11, 3, 16}, {"three_phase_motor_15kw", 11.5, 2, 16},
            {"three_phase_motor_20kw", 12, 2, 20}, {"three_phase_motor_30kw", 12.5, 2, 24}, {"three_phase_motor_40kw", 13, 2, 28},
            {"three_phase_motor_50kw", 13.5, 2, 32},
            {"single_phase_motor_0_37kw", 8, 6, 13.5}, {"single_phase_motor_0_75kw", 8.5, 5.5, 14}, {"single_phase_motor_1_1kw", 9, 5, 14.5},
            {"single_phase_motor_1_5kw", 9.5, 4.5, 15}, {"single_phase_motor", 10, 4, 15.5}, {"single_phase_motor_3kw", 10.5, 3.5, 16},
            {"three_phase_brake_motor_1_5kw", 9, 5, 16}, {"three_phase_brake_motor_5kw", 10, 3, 16},
            {"three_phase_brake_motor_10kw", 11, 2, 19}, {"three_phase_brake_motor_20kw", 12, 2, 23},
            {"three_phase_motor_690v_55kw", 13.8, 1.7, 32}, {"three_phase_motor_690v_75kw", 14.1, 1.4, 32}, {"three_phase_motor_690v_90kw", 14.4, 1.1, 32},
            {"three_phase_motor_690v_132kw", 14.5, 1.1, 42}, {"three_phase_motor_690v_200kw", 14.6, 1.1, 45}, {"three_phase_motor_690v_315kw", 14.8, 1.1, 48},
            {"three_phase_motor_75kw", 13.8, 1.7, 32}, {"three_phase_motor_110kw", 14.2, 1.4, 32}, {"three_phase_motor_160kw", 14.6, 1.1, 32},
            {"three_phase_dahlander_motor_5kw", 10, 4, 15}, {"three_phase_dahlander_motor_10kw", 11, 3, 16}, {"three_phase_dahlander_motor_20kw", 12, 2, 20}};

    static int[] shades(int[] ramp, int from, int to) { return Arrays.copyOfRange(ramp, from, to); }

    /** Around the shaft. The upper part leaves a gap for a sunken terminal box between z gap0 and gap1. */
    static void octagon(List<Part> out, String id, Paint paint, double w, double z0, double z1, double floor, double gap0, double gap1) {
        double h = w / 2, a = w * 0.32, d = w * 0.42;
        box(out, id, paint, 8 - h, 8 - a, z0, 8 + h, 8 + a, z1);
        box(out, id, paint, 8 - d, 8 - d, z0 + 0.03, 8 + d, Math.min(8 + d, floor), z1 - 0.03);
        upright(out, id, paint, 8 - a, 8 + a, 8 - h, 8 + h, z0 + 0.06, z1 - 0.06, floor, gap0, gap1);
    }

    static void upright(List<Part> out, String id, Paint paint, double x0, double x1, double y0, double y1, double z0, double z1,
                        double floor, double gap0, double gap1) {
        if (y1 <= floor || gap1 <= z0 || gap0 >= z1) {
            box(out, id, paint, x0, y0, z0, x1, y1, z1);
            return;
        }
        box(out, id, paint, x0, y0, z0, x1, floor, z1);
        if (gap0 > z0) box(out, id, paint, x0, floor, z0, x1, y1, gap0);
        if (gap1 < z1) box(out, id, paint, x0, floor, gap1, x1, y1, z1);
    }

    static void motor(String id, double w, double f, double r, List<Part> out, List<Part> lid) {
        boolean single = id.startsWith("single");
        int[] ramp = motorColor(id);
        double h = w / 2, top = 8 + h, half = single ? 3 : 4, length = single ? 5 : 6;
        double floor = Math.min(top, 13.6), upper = Math.min(15.5, floor + 2.4), zb = f + 1.5, ze = zb + length;
        double z0 = f + 1.5, z1 = r - 2.5;
        double x0 = 8 - half, x1 = 8 + half;

        // Bearing cover, end shield with bolts, body, fan cover.
        octagon(out, id, of(IRON), 7, f - 1, f, 99, 0, 0);
        Paint shield = of(shades(ramp, 1, 6));
        octagon(out, id, shield, w, f, z0, floor, zb, ze);
        for (double x : new double[]{-1, 1}) for (double y : new double[]{-1, 1})
            box(out, id, of(ZINC), 8 + x * w * 0.36 - 0.5, 8 + y * w * 0.36 - 0.5, f - 0.4, 8 + x * w * 0.36 + 0.5, 8 + y * w * 0.36 + 0.5, f);
        octagon(out, id, of(shades(ramp, 0, 3)), w - 1.5, z0, z1, floor, zb, ze);
        Paint cover = s -> {
            if (s.face.equals("south")) return s.edge() ? 0x404543 : (s.x + s.y) % 2 == 0 ? 0x19191c : 0x505351;
            return solid(IRON, s);
        };
        octagon(out, id, cover, w - 0.3, z1, r, floor, zb, ze);

        if (id.contains("brake")) {
            // The brake, with a lever to open it by hand.
            octagon(out, id, of(RED), w + 0.1, r - 1.7, r - 0.6, floor, zb, ze);
            box(out, id, of(ZINC), 8 + h - 0.2, 8, r - 1.6, 8 + h + 0.8, 11.5, r - 0.7);
            box(out, id, of(RED), 8 + h - 0.3, 11.5, r - 1.8, 8 + h + 0.9, 12.7, r - 0.5);
        }

        if (id.contains("dahlander"))
            // Two bands for two speeds.
            for (double z : new double[]{z1 - 1.5, z1 - 3.2})
                octagon(out, id, of(ORANGE), w + 0.3, z, z + 0.8, floor, zb, ze);
        if (id.matches(".*motor_(75|110|160|690v_132|690v_200|690v_315)kw")) {
            // It is too heavy for feet alone: two beams, and eyes to lift it.
            for (double side : new double[]{-1, 1}) {
                double x = 8 + side * w * 0.36;
                box(out, id, of(IRON), x - 1.1, 0, z0 - 0.6, x + 1.1, 1.3, z1 + 0.6);
                box(out, id, of(BRASS), 8 + side * (h - 0.6) - 0.5, 8 + w * 0.3, z1 - 1.6, 8 + side * (h - 0.6) + 0.5, 8 + w * 0.3 + 2, z1 - 0.6);
            }
            octagon(out, id, r > 32 ? of(BRASS) : of(ORANGE), w + 0.2, z1 - 3.4, z1 - 2.4, floor, zb, ze);
            if (r > 32) octagon(out, id, of(BRASS), w + 0.2, 20, 21, floor, zb, ze);
        }

        // Cooling fins, long ones on the sides and upright ones above and below.
        Paint fin = s -> {
            boolean side = s.face.equals("north") || s.face.equals("south");
            int along = s.face.equals("up") || s.face.equals("down") ? s.y : s.x;
            return side ? ramp[2] : ramp[noise(along / 3, s.h, s.w) > 0.7 ? 6 : noise(along / 2, s.w, 3) < 0.25 ? 4 : 5];
        };
        for (int i = -2; i <= 2; i++) {
            double c = i * w * 0.145;
            box(out, id, fin, 8 - h, 8 + c - 0.4, z0, 8 + h, 8 + c + 0.4, z1);
            upright(out, id, fin, 8 + c - 0.4, 8 + c + 0.4, 8 - h, top, z0, z1, floor, zb, ze);
        }

        // Feet.
        for (double z : new double[]{z0 + 0.2, z1 - 2.2}) {
            box(out, id, of(IRON), 8 - h - 0.8, 0, z, 8 + h + 0.8, 1, z + 2);
            box(out, id, of(shades(ramp, 0, 5)), 8 - w * 0.36, 1, z + 0.3, 8 + w * 0.36, 8 - w * 0.36, z + 1.7);
        }

        // Name plate.
        Paint plate = s -> s.edge() ? BRASS[1] : s.y % 2 == 1 && s.x % 4 != 0 ? 0x7d5230 : BRASS[3];
        double pz = (z0 + z1) / 2, pl = Math.min(5, z1 - z0 - 0.6);
        for (double side : single ? new double[]{-1} : new double[]{-1, 1})
            box(out, id, plate, 8 + side * h - 0.1, 6.5, pz - pl / 2, 8 + side * h + 0.1, 9.5, pz + pl / 2);
        if (single)
            box(out, id, of(BAKELITE), top - 1.4, 8.6, z0 + 0.3, top + 1.4, 11.4, z1 - 0.3);
        if (ze + 4 < z1)
            box(out, id, of(BRASS), 7.3, top - 0.2, ze + 2.6, 8.7, Math.min(16, top + 1.2), ze + 3.6);

        // Terminal box.
        Paint wall = s -> s.y == 0 ? ZINC[6] : solid(ZINC, s);
        Paint inside = s -> 0x353438;
        box(out, id, inside, x0, floor - 0.3, zb, x1, floor + 0.3, ze);
        box(out, id, wall, x0, floor, zb, x1, upper, zb + 0.6);
        box(out, id, wall, x0, floor, ze - 0.6, x1, upper, ze);
        box(out, id, wall, x0, floor, zb + 0.6, x0 + 0.6, upper, ze - 0.6);
        box(out, id, wall, x1 - 0.6, floor, zb + 0.6, x1, upper, ze - 0.6);
        double zs = zb + (single ? 1.8 : 2);
        double[] studs = single ? new double[]{6.6, 9.4} : new double[]{5.6, 8, 10.4};
        box(out, id, of(WHITE), x0 + 0.7, floor + 0.3, zs - 0.9, x1 - 0.7, floor + 0.7, zs + 0.9);
        for (double x : studs)
            box(out, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, floor + 0.7, zs - 0.5, x + 0.5, floor + 1.3, zs + 0.5);
        if (!single) {
            // The other ends of the windings.
            box(out, id, of(WHITE), 6.5, floor + 0.3, ze - 2.3, x1 - 0.7, floor + 0.7, ze - 0.7);
            for (double x : new double[]{7.2, 8.9, 10.6})
                box(out, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, floor + 0.7, ze - 2, x + 0.5, floor + 1.3, ze - 1);
        }
        double px = x0 + 1.4, pz1 = ze - 1.5;
        box(out, id, s -> (s.x + s.y) % 2 == 0 ? GREEN[6] : 0xd1c62c, px - 0.8, floor + 0.3, pz1 - 0.8, px + 0.8, floor + 0.7, pz1 + 0.8);
        box(out, id, s -> s.face.equals("up") ? BRASS[4] : BRASS[2], px - 0.45, floor + 0.7, pz1 - 0.45, px + 0.45, floor + 1.3, pz1 + 0.45);

        // Gland for the cable at the back.
        double gy = Math.max(floor + 1, top + 0.4);
        box(out, id, s -> s.face.equals("south") && !(s.x == 0 || s.x == s.w - 1) ? 0x0f0f11 : 0x353438,
                8 - half * 0.5, gy - 0.7, ze, 8 + half * 0.5, Math.min(upper, gy + 0.7), ze + 0.8);

        Paint cap = s -> {
            if (!s.face.equals("up")) return s.face.equals("down") ? solid(IRON, s) : ZINC[s.x % 3 == 0 ? 4 : 5];
            boolean corner = (s.x <= 1 || s.x >= s.w - 2) && (s.y <= 1 || s.y >= s.h - 2) && !s.edge();
            if (corner) return 0x494848;
            // A small warning sign.
            int cx = s.x - s.w / 2, cy = s.y - s.h / 2;
            if (cy == 0 && cx >= -1 && cx <= 1) return cx == 0 ? 0x2b2b2e : 0xd1c62c;
            if (cy == -1 && cx == 0) return 0xd1c62c;
            if (cy == 1 && cx >= -1 && cx <= 1) return 0xd1c62c;
            return solid(ZINC, s);
        };
        box(lid, id, cap, x0 - 0.2, upper, zb - 0.2, x1 + 0.2, upper + 0.5, ze + 0.2);
    }

    /** Where Electro Energetics has the terminals of a panel: the first three from the left, and the lower ends of both rows. */
    static final double[] POLES = {3.5, 6.5, 9.5}, ROWS = {2, 12};

    /** @return how many parts at the beginning are terminals, 0 for devices whose housing is low enough anyway */
    static int terminalParts(String id) {
        if (id.matches("contactor_(185|300|500)a|thermal_relay_big|soft_starter_big|inverter_big")) return 14;
        if (id.matches("shunt_reactor_.*|line_reactor_.*|harmonic_filter|rotor_resistor|spring_breaker_motor")) return 8;
        return id.equals("spring_breaker") ? 6 : 0;
    }

    /** Keeps the housing between the two rows of terminals, so that it does not cover them. The foot below may stay. */
    static void settle(List<Part> parts, int terminals) {
        for (int i = terminals; i < parts.size(); i++) {
            Part p = parts.get(i);
            JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
            double low = a.get(1).getAsDouble(), high = b.get(1).getAsDouble(), tall = high - low;
            if (high <= 2.05 || low >= 4 && high <= 12) continue;
            double y0 = Math.max(low, 4), y1 = Math.min(high, 12);
            if (tall < 1.5) {
                // Rims and edges move, everything else gets shorter.
                y0 = low < 4 ? 4 : 12 - tall;
                y1 = y0 + tall;
            }
            if (y1 - y0 < 0.05) continue;
            List<Part> one = new ArrayList<>();
            box(one, p.texture, p.paint, a.get(0).getAsDouble(), y0, a.get(2).getAsDouble(), b.get(0).getAsDouble(), y1, b.get(2).getAsDouble());
            parts.set(i, one.get(0));
        }
    }

    static JsonObject model(String id, List<Part> parts, JsonArray extra, boolean ao) {
        if (terminalParts(id) > 0) settle(parts, terminalParts(id));
        JsonObject names = new JsonObject();
        JsonArray elements = new JsonArray();
        for (Part p : parts) {
            for (var f : p.json.getAsJsonObject("faces").entrySet()) f.getValue().getAsJsonObject().addProperty("texture", "#" + p.texture);
            names.addProperty(p.texture, "switchgear:block/" + p.texture);
            elements.add(p.json);
            bake(id, p);
        }
        if (extra != null) {
            names.addProperty("shaft", "create:block/axis");
            names.addProperty("shaft_end", "create:block/axis_top");
            elements.addAll(extra);
        }
        names.addProperty("particle", "switchgear:block/" + parts.get(0).texture);
        JsonObject model = new JsonObject();
        if (!ao) model.addProperty("ambientocclusion", false);
        model.add("textures", names);
        model.add("elements", elements);
        return model;
    }

    /** What is between two planes, moved so that the first block behind the motor starts at 0 again. */
    static List<Part> cut(List<Part> parts, double from, double to) {
        List<Part> out = new ArrayList<>();
        double shift = from > 0 ? from : 0;
        for (Part p : parts) {
            JsonArray a = p.json.getAsJsonArray("from"), b = p.json.getAsJsonArray("to");
            double z0 = Math.max(from, a.get(2).getAsDouble()), z1 = Math.min(to, b.get(2).getAsDouble());
            if (z1 - z0 > 0.01)
                box(out, p.texture, p.paint, a.get(0).getAsDouble(), a.get(1).getAsDouble(), z0 - shift, b.get(0).getAsDouble(), b.get(1).getAsDouble(), z1 - shift);
        }
        return out;
    }

    static void motors(Path shapes, Map<Path, JsonObject> models) throws Exception {
        for (Object[] m : MOTORS) {
            String id = (String) m[0];
            double w = ((Number) m[1]).doubleValue(), f = ((Number) m[2]).doubleValue(), r = ((Number) m[3]).doubleValue();
            List<Part> body = new ArrayList<>(), lid = new ArrayList<>();
            motor(id, w, f, r, body, lid);
            // A model ends 32 pixels behind its block, so the third block has one of its own.
            if (r > 32) models.put(Path.of("block", id + "_tail.json"), model(id, cut(body, 32, 48), null, true));
            models.put(Path.of("block", id + ".json"), model(id, cut(body, -16, 32), null, r <= 16));
            models.put(Path.of("block", id + "_lid.json"), model(id, lid, null, true));

            // The item has a closed box, a shaft, and sits in the middle.
            List<Part> item = new ArrayList<>(), itemLid = new ArrayList<>();
            motor(id, w, f, r, item, itemLid);
            item.addAll(itemLid);
            double front = f - 4, shift = 8 - (front + r) / 2;
            box(item, id, of(ZINC), 6, 6, front, 10, 10, f);
            JsonObject shaft = item.remove(item.size() - 1).json;
            for (var face : shaft.getAsJsonObject("faces").entrySet()) {
                boolean end = face.getKey().equals("north") || face.getKey().equals("south");
                JsonObject o = face.getValue().getAsJsonObject();
                o.addProperty("texture", end ? "#shaft_end" : "#shaft");
                o.add("uv", JsonParser.parseString(end ? "[6,6,10,10]" : "[6,0,10,4]"));
                if (face.getKey().equals("east") || face.getKey().equals("west")) o.addProperty("rotation", 90);
            }
            JsonArray extra = new JsonArray();
            extra.add(shaft);
            JsonObject model = model(id, item, extra, true);
            for (JsonElement e : model.getAsJsonArray("elements"))
                for (String end : new String[]{"from", "to"}) {
                    JsonArray c = e.getAsJsonObject().getAsJsonArray(end);
                    c.set(2, new JsonPrimitive(Math.round((c.get(2).getAsDouble() + shift) * 1000) / 1000d));
                    // The longest ones are too long for an item model.
                    for (int i = 0; i < 3 && r > 32; i++)
                        c.set(i, new JsonPrimitive(Math.round((8 + (c.get(i).getAsDouble() - 8) * 0.9) * 1000) / 1000d));
                }
            JsonObject display = JsonParser.parseString(Files.readString(shapes.resolve("item").resolve(id.replace("brake_", "").replace("dahlander_", "").replaceAll("motor_(75|110|160)kw", "motor_50kw").replaceAll("690v_(132|200|315)kw", "690v_90kw") + ".json"))).getAsJsonObject().getAsJsonObject("display");
            double scale = Math.round(680 * Math.min(1.15, 19 / (Math.max(w + 5, r - front) + 4))) / 1000d;
            display.getAsJsonObject("gui").add("scale", JsonParser.parseString("[" + scale + "," + scale + "," + scale + "]"));
            model.addProperty("gui_light", "side");
            model.add("display", display);
            models.put(Path.of("item", id + ".json"), model);
        }
        List<Part> core = new ArrayList<>();
        box(core, "parts", s -> s.face.equals("up") ? 0xffffff : 0xcececf, -0.4, -0.4, 0, 0.4, 0.4, 1);
        models.put(Path.of("block", "part", "motor_core.json"), model("motor_core", core, null, true));
        String[] tails = {"motor_rear", "three_phase_motor_690v_132kw_tail", "three_phase_motor_690v_200kw_tail", "three_phase_motor_690v_315kw_tail"};
        StringBuilder states = new StringBuilder();
        for (int tail = 0; tail < 4; tail++)
            for (int i = 0; i < 6; i++)
                states.append(states.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",tail=" + tail + "\":{\"model\":\"switchgear:block/" + tails[tail] + "\"" + TURNS[i] + "}");
        state("motor_rear", "{\"variants\":{" + states + "}}");
    }

    // ---- contactors for the big motors

    /** @param step 3 to 5, the number of the size. The text of the client expects the front 0.3 pixels further out for each. */
    static void bigContactor(String id, int step, List<Part> out) {
        double front = 8.6 - 0.3 * step, half = 1.1 + 0.1 * (step - 2);
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - half, y, 12, c + half, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        // The coil is on the right.
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(BAKELITE), 1.7, 3, 10, 14.3, 13, 14);
        seen(out, id, of(BAKELITE), 2.2, 3.7, front + 0.8, 13.8, 12.3, 10);
        // Arc chutes with their slots, one for each phase.
        for (double c : POLES)
            for (boolean top : new boolean[]{true, false})
                seen(out, id, s -> s.front() || s.face.equals("up") || s.face.equals("down") ? s.x % 2 == 0 ? BAKELITE[4] : 0x19191c : BAKELITE[2],
                        c - 1.35, top ? 10.9 : 3.4, front + 0.3, c + 1.35, top ? 12.7 : 5.1, 10.4);
        seen(out, id, of(ORANGE), 2, 5.3, front + 0.4, 14, 5.8, front + 1);
        seen(out, id, of(BAKELITE), 3.6, 5.8, front + 0.1, 12.4, 10.7, front + 1);
        seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 5.6, 6, front, 10.4, 7.9, front + 0.4);
        // Shows when the armature is pulled in.
        seen(out, id, plain(0x5ad16a), 5.4, 9.9, front, 10.6, 10.5, front + 0.3);
        // Two more bolts for every size.
        for (int i = 0; i < step - 2; i++)
            for (double x : new double[]{4.1, 11.3})
                seen(out, id, of(BRASS), x, 6.4 + 1.3 * i, front - 0.1, x + 0.7, 7.1 + 1.3 * i, front + 0.3);
    }

    /** Its dial, button and flag are those of the small one, so they have the same places. */
    static void bigThermalRelay(List<Part> out) {
        String id = "thermal_relay_big";
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - 1.3, y, 12, c + 1.3, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(BAKELITE), 1.7, 3, 10, 14.3, 13, 14);
        seen(out, id, of(BAKELITE), 2.1, 3.7, 8.6, 13.9, 12.3, 10);
        seen(out, id, of(ORANGE), 1.9, 11.3, 8.4, 14.1, 11.9, 9);
        seen(out, id, of(ORANGE), 1.9, 4.1, 8.4, 14.1, 4.7, 9);
        // Three current transformers behind the front.
        for (double c : POLES)
            seen(out, id, of(IRON), c - 1.2, 12.3, 9.4, c + 1.2, 13.4, 11.8);
        seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 3.4, 9.1, 8.585, 8.6, 10.8, 8.7);
        seen(out, id, plain(0x353438), 4.5, 5.1, 8.5, 8.1, 8.7, 8.7);
        for (double[] tick : new double[][]{{4.6, 5.2}, {4.4, 6.8}, {4.9, 8.4}, {6.2, 8.8}, {7.5, 8.4}, {8, 6.8}, {7.8, 5.2}})
            seen(out, id, plain(0xe9e6dc), tick[0] - 0.05, tick[1] - 0.15, 8.42, tick[0] + 0.25, tick[1] + 0.15, 8.6);
        seen(out, id, plain(0x353438), 9.8, 5.7, 8.5, 12.4, 8.1, 8.7);
        seen(out, id, HOLE, 9.3, 8.8, 8.55, 12.2, 10.7, 8.75);
    }

    /** Soft starter and converter for the big motors. The controls of the small ones fit on their front. */
    static void bigDrive(String id, int[] accent, List<Part> out) {
        for (double c : POLES)
            for (double y : ROWS) {
                seen(out, id, of(COPPER), c - 1.3, y, 12, c + 1.3, y + 2, 14.4);
                seen(out, id, of(ZINC), c - 0.6, y + 0.4, 11.5, c + 0.6, y + 1.6, 12);
            }
        for (double y : ROWS)
            seen(out, id, terminal(ZINC), 11.6, y, 12, 13.4, y + 2, 14.4);
        seen(out, id, of(IRON), 1.4, 2.4, 10, 14.6, 13.6, 14);
        seen(out, id, of(IRON), 1.8, 3, 8.6, 14.2, 13, 10);
        // Edges in the color of its kind
        for (double x : new double[]{1.5, 13.9})
            seen(out, id, of(accent), x, 2.7, 8.3, x + 0.6, 13.3, 10.2);
        // Heat sink above, the slots of the fans below
        for (int i = 0; i < 8; i++)
            seen(out, id, of(ZINC), 2.6 + 1.4 * i, 11.4, 8.1, 3.2 + 1.4 * i, 13.2, 10.4);
        seen(out, id, s -> s.edge() ? IRON[1] : s.x % 2 == 0 ? 0x19191c : IRON[3], 2.8, 3.3, 8.4, 13.2, 5.3, 8.7);
        if (id.startsWith("soft"))
            seen(out, id, s -> s.edge() ? 0xc9c6bc : 0xe9e6dc, 3.8, 9.1, 8.585, 8.2, 10.8, 8.7);
    }

    static void bigDrives(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (String id : new String[]{"soft_starter_big", "inverter_big"}) {
            boolean soft = id.startsWith("soft");
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            bigDrive(id, soft ? ORANGE : BLUE, block);
            foot(id, block, 8);
            put(models, id, block);
            bigDrive(id, soft ? ORANGE : BLUE, item);
            if (soft) {
                seen(item, id, of(ZINC), 5, 5.8, 7.9, 7.6, 8.4, 8.6);
                seen(item, id, plain(0x395ca1), 10, 6.2, 8.1, 12, 7.8, 8.6);
                seen(item, id, plain(0x5ad16a), 10.8, 9.3, 8.2, 11.8, 10.3, 8.6);
            } else {
                seen(item, id, DISPLAY, 3.4, 8.8, 8.3, 12.6, 10.9, 8.6);
                int[] colors = {0xdcda36, 0x676161, 0x50b85e, 0xa52c3c};
                double[] at = {3.6, 5.8, 9.5, 11.9};
                for (int i = 0; i < 4; i++)
                    seen(item, id, plain(colors[i]), at[i] - 0.9, 6, 8.1, at[i] + 0.9, 7.6, 8.6);
            }
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    static void bigContactors(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        bigDrives(models, show);
        List<Part> relay = new ArrayList<>(), relayItem = new ArrayList<>();
        bigThermalRelay(relay);
        foot("thermal_relay_big", relay, 8);
        put(models, "thermal_relay_big", relay);
        bigThermalRelay(relayItem);
        seen(relayItem, "thermal_relay_big", of(ORANGE), 5, 5.6, 7.9, 7.6, 8.2, 8.6);
        seen(relayItem, "thermal_relay_big", plain(0x395ca1), 10, 6, 8, 12.2, 7.8, 9.2);
        models.put(Path.of("item", "thermal_relay_big.json"), item("thermal_relay_big", relayItem, 0, 0, show.get()));
        int[] amps = {185, 300, 500};
        for (int i = 0; i < 3; i++) {
            String id = "contactor_" + amps[i] + "a";
            double front = 8.6 - 0.3 * (3 + i);
            List<Part> block = new ArrayList<>(), armature = new ArrayList<>(), item = new ArrayList<>();
            bigContactor(id, 3 + i, block);
            foot(id, block, 8);
            put(models, id, block);
            bigContactor(id, 3 + i, item);
            for (List<Part> list : List.of(armature, item)) {
                seen(list, id, of(ORANGE), 5.2, 9.2, front - 1, 10.8, 10.6, front + 0.4);
                seen(list, id, of(BAKELITE), 6.6, 9.5, front - 1.2, 9.4, 10.3, front - 1);
            }
            put(models, id + "_armature", armature);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    // ---- breakers with a spring

    /** Seen from the front: x from left to right. */
    static void seen(List<Part> out, String id, Paint paint, double x1, double y1, double z1, double x2, double y2, double z2) {
        box(out, id, paint, 16 - x2, y1, z1, 16 - x1, y2, z2);
    }

    static Paint plain(int color) {
        int side = (int) ((color >> 16 & 255) * 0.65) << 16 | (int) ((color >> 8 & 255) * 0.65) << 8 | (int) ((color & 255) * 0.65);
        return s -> s.front() ? color : side;
    }

    static void springBreaker(String id, boolean motor, List<Part> out) {
        double[] columns = motor ? new double[]{2.1, 5.1, 8.1} : new double[]{2.6, 6.6, 10.6};
        for (double x : columns)
            for (double y : ROWS)
                seen(out, id, terminal(COPPER), x, y, 11.6, x + 2.8, y + 2, 14.4);
        if (motor) {
            // 24 V for the motor: plus above, minus below.
            seen(out, id, terminal(RED), 11.1, 12, 11.6, 13.9, 14, 14.4);
            seen(out, id, terminal(BLUE), 11.1, 2, 11.6, 13.9, 4, 14.4);
        }
        seen(out, id, of(BAKELITE), 1.6, 3, 9.2, 14.4, 13, 14);
        for (double y : new double[]{3, 12.2})
            seen(out, id, of(ORANGE), 1.4, y, 8.4, 14.6, y + 0.8, 10.4);
        seen(out, id, of(IRON), 2, 3.8, 8.6, 14, 12.2, 9.4);
        // Rims of the buttons and windows.
        for (double y : new double[]{9.1, 6.6})
            seen(out, id, of(BAKELITE), 2.2, y, 8.3, 4.8, y + 2.2, 8.6);
        for (double y : new double[]{7.7, 6.3})
            seen(out, id, of(BAKELITE), 4.9, y, 8.4, 6.9, y + 1.4, 8.6);
        seen(out, id, HOLE, 7.1, 4.3, 8.4, 8.9, 11.7, 8.6);
        seen(out, id, of(ORANGE), 7.6, 4.6, 8.1, 8.4, 11.4, 8.5);
        seen(out, id, DISPLAY, 10.6, 9.9, 8.2, 13.9, 11.6, 8.6);
        if (motor) {
            seen(out, id, s -> s.y % 2 == 0 ? ORANGE[5] : ORANGE[1], 2.5, 4.2, 6.8, 5.5, 6, 8.6);
            seen(out, id, of(BAKELITE), 2.1, 4.3, 7, 2.5, 5.9, 8.6);
            seen(out, id, of(BRASS), 5.7, 4.1, 7, 6.3, 6.1, 8.4);
            seen(out, id, of(BRASS), 5.8, 3.9, 7.3, 6.2, 6.3, 8.1);
        } else {
            seen(out, id, of(BAKELITE), 2.2, 4.2, 8.3, 6.6, 6, 8.6);
            for (double x : new double[]{2.5, 5.8})
                seen(out, id, plain(0x707570), x, 4.85, 8.15, x + 0.5, 5.35, 8.3);
        }
        foot(id, out, 8);
    }

    static void springBreakers(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (boolean motor : new boolean[]{false, true}) {
            String id = motor ? "spring_breaker_motor" : "spring_breaker";
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            springBreaker(id, motor, block);
            springBreaker(id, motor, item);
            put(models, id, block);
            seen(item, id, plain(0xa52c3c), 2.5, 9.4, 8, 4.5, 11, 8.6);
            seen(item, id, plain(0x50b85e), 2.5, 6.9, 8, 4.5, 8.5, 8.6);
            seen(item, id, of(BAKELITE), 5.6, 9.3, 5.4, 10.4, 11, 7.2);
            seen(item, id, of(ORANGE), 5.4, 9.5, 5.6, 5.8, 10.8, 7);
            seen(item, id, of(ORANGE), 10.2, 9.5, 5.6, 10.6, 10.8, 7);
            seen(item, id, plain(0xdcda36), 5.1, 6.5, 8.2, 6.7, 7.5, 8.6);
            seen(item, id, plain(0x5ad16a), 5.1, 7.9, 8.2, 6.7, 8.9, 8.6);
            for (int i = 0; i < 3; i++)
                seen(item, id, plain(new int[]{0x676161, 0xd08736, 0x395ca1}[i]), 11.2, 8 - 1.9 * i, 8.1, 13.2, 9.4 - 1.9 * i, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
        List<Part> handle = new ArrayList<>(), yellow = new ArrayList<>(), dark = new ArrayList<>(), bus = new ArrayList<>();
        seen(handle, "parts", of(BAKELITE), 6, 7.15, 5.8, 10, 8.85, 7.4);
        seen(handle, "parts", of(ORANGE), 5.8, 7.35, 6, 6.2, 8.65, 7.2);
        seen(handle, "parts", of(ORANGE), 9.8, 7.35, 6, 10.2, 8.65, 7.2);
        seen(handle, "parts", of(ORANGE), 7.4, 7.3, 7.2, 8.6, 8.7, 8.6);
        put(models, "part/spring_handle", handle);
        box(yellow, "parts", plain(0xf0c93a), 7.2, 7.5, 8.5, 8.8, 8.5, 8.9);
        put(models, "part/window_yellow", yellow);
        box(dark, "parts", plain(0x353438), 7.2, 7.5, 8.5, 8.8, 8.5, 8.9);
        put(models, "part/window_dark", dark);
        box(bus, "copper_bus", s -> s.x == 0 || s.y == 0 ? COPPER[5] : (s.x + s.y) % 5 == 0 ? COPPER[3] : COPPER[4], -1.5, -0.7, 0, 1.5, 0.7, 8);
        models.put(Path.of("block", "copper_bus_segment.json"), model("copper_bus_segment", bus, null, true));
    }

    // ---- fittings of the door, sensors, signals, and the devices for reactive power

    static final int[] SIGN = {0x8a7a20, 0xa99a28, 0xd1c62c, 0xdcda36};

    static void put(Map<Path, JsonObject> models, String id, List<Part> parts) {
        models.put(Path.of("block", id + ".json"), model(id, parts, null, true));
    }

    /** An item made of the parts of a block, moved to the middle and enlarged. */
    static void icon(Map<Path, JsonObject> models, String id, List<Part> parts, double cx, double cy, double cz, double scale, JsonObject display) {
        JsonObject model = model(id, parts, null, true);
        double[] c = {cx, cy, cz};
        for (JsonElement e : model.getAsJsonArray("elements"))
            for (String end : new String[]{"from", "to"}) {
                JsonArray a = e.getAsJsonObject().getAsJsonArray(end);
                for (int i = 0; i < 3; i++)
                    a.set(i, new JsonPrimitive(Math.round(((a.get(i).getAsDouble() - c[i]) * scale + 8) * 1000) / 1000d));
            }
        model.addProperty("gui_light", "front");
        model.add("display", display);
        models.put(Path.of("item", id + ".json"), model);
    }

    /** Shines in the dark. */
    static void glow(List<Part> parts) {
        for (Part p : parts)
            p.json.add("neoforge_data", JsonParser.parseString("{\"block_light\":15,\"sky_light\":15}"));
    }

    static final String[] CONTROLS = {"door_button_start", "door_button_stop", "door_emergency_stop", "door_button_mushroom", "door_selector", "door_potentiometer"};
    static final int[] LEAF = {0x1f4d2c, 0x285e39, 0x2d6f40, 0x3f9a50, 0x5ad16a};

    static void button(String id, List<Part> out) {
        boolean start = id.endsWith("start");
        if (id.endsWith("mushroom")) {
            box(out, "door_parts", s -> LEAF[1], 7, 4, 11.4, 9, 6, 12.6);
            box(out, "door_parts", s -> !s.front() ? LEAF[s.y == 0 ? 3 : 1] : s.edge() ? LEAF[2] : s.x == 1 && s.y == 1 ? 0xbdf5c4 : LEAF[4], 6, 3, 10.4, 10, 7, 11.4);
            return;
        }
        if (id.endsWith("selector")) {
            box(out, "door_parts", of(BAKELITE), 6.6, 3.6, 11.7, 9.4, 6.4, 12.4);
            box(out, "door_parts", s -> s.front() && s.y < 2 && s.x == s.w / 2 ? 0xffffff : BAKELITE[s.y == 0 ? 5 : 4], 7.3, 2.6, 10.7, 8.7, 7.8, 11.7);
            return;
        }
        if (id.endsWith("potentiometer")) {
            box(out, "door_parts", s -> BAKELITE[s.front() ? s.edge() ? 3 : 4 : 2], 6.4, 3.4, 11, 9.6, 6.6, 12.4);
            box(out, "door_parts", s -> BAKELITE[2], 6.9, 3, 11.3, 9.1, 7, 12.4);
            box(out, "door_parts", s -> BAKELITE[2], 6, 3.9, 11.3, 10, 6.1, 12.4);
            box(out, "door_parts", s -> 0xffffff, 7.7, 4.9, 10.8, 8.3, 7, 11.3);
            return;
        }
        if (id.endsWith("emergency_stop")) {
            box(out, "door_parts", of(RED), 7, 4, 11.4, 9, 6, 12.6);
            box(out, "door_parts", s -> !s.front() ? solid(RED, s) : s.edge() ? RED[2] : s.x == 1 && s.y == 1 ? 0xd8404a : RED[6], 6, 3, 10.4, 10, 7, 11.4);
        } else {
            int[] ramp = start ? new int[]{0x285e39, 0x2d6f40, 0x3f9a50, 0x5ad16a} : new int[]{0x772434, 0x902d36, 0xa52c3c, 0xd8404a};
            box(out, "door_parts", s -> !s.front() ? ramp[1] : s.x == 0 && s.y == 0 ? ramp[3] : start && s.x == s.w / 2 && s.y > 0 && s.y < s.h - 1 ? 0xffffff
                    : !start && s.x == s.w / 2 && s.y == s.h / 2 ? 0xffffff : ramp[2], 6.6, 3.6, 11.9, 9.4, 6.4, 12.6);
        }
    }

    static void buttonBase(String id, List<Part> out) {
        if (id.endsWith("potentiometer")) {
            box(out, "door_parts", s -> s.front() && s.edge() ? ZINC[1] : ZINC[4], 5.2, 2.2, 12.4, 10.8, 7.8, 13);
            // The scale from 0 to 100 %.
            double[][] marks = {{9.9, 2.6}, {10.2, 5}, {9.6, 7.1}, {8, 7.4}, {6.4, 7.1}, {5.8, 5}, {6.1, 2.6}};
            for (int i = 0; i < marks.length; i++) {
                int color = i < 4 ? 0x2b2e2d : 0xa52c3c;
                box(out, "door_parts", s -> color, marks[i][0] - 0.2, marks[i][1] - 0.2, 12.3, marks[i][0] + 0.2, marks[i][1] + 0.2, 12.5);
            }
        } else if (id.endsWith("selector")) {
            box(out, "door_parts", of(ZINC), 5.6, 2.6, 12.4, 10.4, 7.4, 13);
            for (double x : new double[]{9.8, 8, 6.2})
                box(out, "door_parts", s -> 0x2b2e2d, x - 0.2, 6.9, 12.3, x + 0.2, 7.3, 12.5);
        } else if (id.contains("emergency")) box(out, "door_parts", of(SIGN), 5.4, 2.4, 12.6, 10.6, 7.6, 13);
        else box(out, "door_parts", of(ZINC), 6, 3, 12.5, 10, 7, 13);
    }

    static void meter(List<Part> out) {
        box(out, "door_parts", of(BAKELITE), 3, 4, 12.3, 13, 13, 13);
        box(out, "door_parts", s -> s.edge() ? BAKELITE[0] : 0x16201f, 4, 6, 12.1, 12, 12, 12.3);
        for (double x : new double[]{4.5, 7, 9.5})
            box(out, "door_parts", light(0x676161, 0x595858, 0x3f3e42), x, 4.6, 12.1, x + 1.6, 5.6, 12.3);
    }

    static void lamp(boolean on, List<Part> out) {
        List<Part> tube = new ArrayList<>();
        box(out, "door_parts", of(ZINC), 3.6, 14.4, 14.4, 12.4, 15.4, 16);
        box(tube, "door_parts", s -> on ? 0xfff6d8 : s.x == 0 || s.x == s.w - 1 ? 0xa4a2a2 : 0xcececf, 4, 13.8, 14.8, 12, 14.4, 15.6);
        if (on) glow(tube);
        out.addAll(tube);
        for (double x : new double[]{2, 12.8})
            box(out, "door_parts", of(COPPER), x, 13.6, 14.6, x + 1.2, 14.8, 15.8);
    }

    static void lock(List<Part> out) {
        box(out, "door_parts", s -> s.front() && s.x == s.w / 2 && s.y > 0 ? 0x19191c : solid(BRASS, s), 0.6, 8, 12.3, 2.4, 10, 13);
    }

    static void terminals(List<Part> out, double z, double y, double... xs) {
        for (double x : xs)
            box(out, "field", of(COPPER), x - 0.6, y - 0.9, z - 0.6, x + 0.6, y, z + 0.6);
    }

    /** Lamp of the tower between two heights. */
    static void segment(List<Part> out, String color, boolean on, double z0, double z1) {
        int[] bright = color.equals("red") ? new int[]{0xff7a78, 0xf04a50, 0xd8404a} : color.equals("yellow") ? new int[]{0xfff08a, 0xf6e04a, 0xdcda36} : new int[]{0xa8f0a8, 0x6ae07a, 0x5ad16a};
        int[] dull = color.equals("red") ? shades(RED, 0, 4) : color.equals("yellow") ? shades(SIGN, 0, 2) : shades(GREEN, 0, 4);
        List<Part> lens = new ArrayList<>();
        box(lens, "field", s -> on ? bright[(s.x + s.y) % 3] : solid(dull, s), 5.6, 5.6, z0, 10.4, 10.4, z1);
        if (on) glow(lens);
        out.addAll(lens);
    }

    static List<Part> field(String id, int signal) {
        List<Part> out = new ArrayList<>();
        boolean on = signal > 0;
        String f = "field";
        List<Part> lit = new ArrayList<>();
        switch (id) {
            case "float_switch" -> {
                box(out, f, of(ZINC), 5, 5, 11, 11, 10.4, 16);
                box(out, f, of(IRON), 5.5, 5.5, 10.6, 10.5, 9.9, 11);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 8, 10.3, 8.6, 9.2, 10.6);
                box(out, f, of(BRASS), 7.6, 2.5, 13, 8.4, 5, 13.8);
                box(out, f, of(ORANGE), 6, 0.5, 11.4, 10, 3, 15.4);
                terminals(out, 13.5, 11.3, 10, 8, 6);
            }
            case "limit_switch" -> {
                box(out, f, of(BLUE), 5, 4, 11.6, 11, 11.4, 16);
                box(out, f, of(IRON), 6.4, 6.4, 11, 9.6, 9.6, 11.6);
                double z = on ? 10.4 : 9;
                box(out, f, of(ZINC), 7.5, 7.5, z + 0.8, 8.5, 8.5, 11.6);
                box(out, f, of(RED), 6.8, 7.2, z, 9.2, 8.8, z + 0.9);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 4.8, 11.3, 8.6, 6, 11.6);
                terminals(out, 13.5, 12.3, 10, 8, 6);
            }
            case "light_sensor" -> {
                box(out, f, of(WHITE), 5, 5, 13, 11, 10.4, 16);
                box(lit, f, s -> on ? (s.x + s.y) % 3 == 0 ? 0xb8a0e8 : 0x8a78c0 : s.x == 0 || s.y == 0 ? 0xd8f0ff : (s.x + s.y) % 3 == 0 ? 0xa8d8f0 : 0x8fc0e0, 6, 6, 11, 10, 10, 13);
                box(out, f, of(COPPER), 7.4, 7.4, 10.8, 8.6, 8.6, 11);
                terminals(out, 14.5, 11.3, 10, 8, 6);
            }
            case "inductive_sensor" -> {
                box(out, f, of(ZINC), 5, 5, 13, 11, 10.4, 16);
                box(out, f, s -> s.front() ? solid(BRASS, s) : (s.face.equals("up") || s.face.equals("down") ? s.y : s.x) % 2 == 0 ? BRASS[3] : BRASS[1], 6, 6, 8.4, 10, 10, 13);
                box(out, f, of(IRON), 5.4, 5.4, 11.6, 10.6, 10.6, 12.4);
                box(out, f, of(ORANGE), 6.3, 6.3, 7, 9.7, 9.7, 8.4);
                box(lit, f, light(on ? 0xfff08a : 0x595858, on ? 0xf6e04a : 0x3f3e42, on ? 0xdcda36 : 0x2b2b2e), 5.4, 9, 12.7, 6.4, 10, 13);
                terminals(out, 14.5, 11.3, 10, 8, 6);
            }
            case "photo_sensor" -> {
                box(out, f, of(ZINC), 5, 4, 14, 11, 11, 16);
                box(out, f, of(BAKELITE), 5.4, 4.4, 10.4, 10.6, 10.6, 14);
                box(out, f, of(BRASS), 5.8, 4.8, 10, 10.2, 9.4, 10.4);
                box(out, f, light(0xff7a78, 0xc63f51, 0x772434), 6.4, 7.4, 9.6, 9.6, 9, 10);
                box(out, f, light(0x676161, 0x353438, 0x19191c), 6.4, 5.2, 9.6, 9.6, 6.8, 10);
                box(lit, f, light(on ? 0xa8f0a8 : 0x595858, on ? 0x5ad16a : 0x3f3e42, on ? 0x2d6f40 : 0x2b2b2e), 7.4, 9.7, 10.1, 8.6, 10.4, 10.4);
                terminals(out, 14.5, 11.9, 10, 8, 6);
            }
            case "temperature_sensor" -> {
                box(out, f, of(ZINC), 4, 4, 12.4, 12, 12, 16);
                box(out, f, s -> !s.front() ? COPPER[2] : s.edge() ? COPPER[4] : s.y == 1 && s.x > 1 && s.x < s.w - 2 ? s.x < s.w / 2 ? 0x395ca1 : 0xa52c3c : CREAM[2], 4.6, 4.6, 11.8, 11.4, 11.4, 12.4);
                if (on) box(out, f, s -> 0x2b2b2e, 5.6, 7.7, 11.5, 8.4, 8.3, 11.8);
                else box(out, f, s -> 0x2b2b2e, 7.6, 7.7, 11.5, 10.4, 8.3, 11.8);
                box(out, f, of(BRASS), 7.4, 7.4, 11.4, 8.6, 8.6, 11.8);
                box(lit, f, light(on ? 0xff7a78 : 0x595858, on ? 0xf04a50 : 0x3f3e42, on ? 0x902d36 : 0x2b2b2e), 7.4, 5, 11.5, 8.6, 6, 11.8);
                terminals(out, 14.5, 12.9, 10, 8, 6);
            }
            case "elevator_station" -> {
                box(out, f, of(ZINC), 4.6, 2, 14.8, 11.4, 14, 16);
                box(out, f, of(BRASS), 5, 2.4, 14.4, 11, 13.6, 14.8);
                box(out, f, DISPLAY, 5.4, 10, 14.2, 10.6, 13.2, 14.6);
                for (int b = 0; b < 2; b++) {
                    boolean up = b == 0, lamp = (signal >> b & 1) == 1;
                    List<Part> key = new ArrayList<>();
                    box(key, f, s -> lamp ? s.edge() ? 0xd08736 : 0xf6b04a : solid(BAKELITE, s), 6.4, up ? 6.4 : 3, 13.9, 9.6, up ? 9.2 : 5.8, 14.6);
                    if (lamp) glow(key);
                    out.addAll(key);
                }
                terminals(out, 15.2, 14.9, 9.6, 6.4);
            }
            case "siren" -> {
                box(out, f, of(ZINC), 4, 4, 13, 12, 11.4, 16);
                box(out, f, of(RED), 5, 5, 9, 11, 11, 13);
                box(lit, f, s -> !s.front() ? solid(RED, s) : s.edge() ? RED[2] : s.y % 2 == 1 ? 0x19191c : RED[4], 4.4, 4.4, 6, 11.6, 11.6, 9);
                terminals(out, 14.5, 12.3, 9.5, 6.5);
            }
            case "signal_tower" -> {
                box(out, f, of(ZINC), 5, 5, 14, 11, 10.4, 16);
                box(out, f, of(BAKELITE), 6.8, 6.8, 11.6, 9.2, 9.2, 14);
                String[] colors = {"red", "yellow", "green"};
                for (int i = 0; i < 3; i++) {
                    segment(out, colors[i], (signal >> i & 1) == 1, 3 + 3 * i, 5.6 + 3 * i);
                    box(out, f, of(BAKELITE), 5.9, 5.9, 5.6 + 3 * i, 10.1, 10.1, 6 + 3 * i);
                }
                box(out, f, of(BAKELITE), 5.4, 5.4, 2.2, 10.6, 10.6, 3);
                terminals(out, 15, 11.3, 11, 9, 7, 5);
            }
            case "transfer_switch" -> {
                box(out, f, of(ZINC), 1, 2.6, 11, 15, 13.4, 16);
                box(out, f, of(BAKELITE), 2, 4, 10, 14, 12, 11);
                box(out, f, s -> plate(s, 8 - s.w / 2d, 8 + s.w / 2d), 8.6, 10, 9.8, 13, 11.4, 10);
                box(out, f, s -> plate(s, 8 - s.w / 2d, 8 + s.w / 2d), 3, 10, 9.8, 7.4, 11.4, 10);
                box(lit, f, signal == 1 ? light(0xa8f0a8, 0x5ad16a, 0x2d6f40) : light(0x595858, 0x3f3e42, 0x2b2b2e), 9.8, 8, 9.6, 11.8, 9.4, 10);
                box(lit, f, signal == 2 ? light(0xf6ee7a, 0xdcda36, 0xa98f2a) : light(0x595858, 0x3f3e42, 0x2b2b2e), 4.2, 8, 9.6, 6.2, 9.4, 10);
                double lever = signal == 1 ? 9.4 : signal == 2 ? 5 : 7.2;
                box(out, f, HOLE, 4.6, 5, 9.8, 11.4, 6.6, 10);
                box(out, f, of(RED), lever, 4.6, 8.8, lever + 1.6, 7, 10);
                for (double x : new double[]{14.2, 12.6, 11, 9.4, 6.6, 5, 3.4, 1.8}) box(out, f, of(COPPER), x - 0.6, 13.4, 9.4, x + 0.6, 14.9, 13);
                for (double x : new double[]{14.2, 12.6, 11, 9.4, 4.6, 2.6}) box(out, f, of(COPPER), x - 0.6, 1.1, 9.4, x + 0.6, 2.6, 13);
            }
        }
        if (on && !id.equals("light_sensor")) glow(lit);
        out.addAll(lit);
        return out;
    }

    static void capacitor(String id, List<Part> out) {
        half(id, out);
        // Two cans in front of the housing.
        int[] band = id.contains("2_5") ? BLUE : id.contains("10") ? RED : ORANGE;
        box(out, id, s -> s.y == 0 ? 0xb4c1b8 : s.y == s.h - 2 ? band[5] : s.x == 0 ? GRAY[6] : s.x == s.w - 1 ? GRAY[1] : GRAY[4], 2.3, 5, 8.3, 4.8, 9, 8.6);
        box(out, id, s -> s.y == 0 ? 0xb4c1b8 : s.y == s.h - 2 ? band[5] : s.x == 0 ? GRAY[6] : s.x == s.w - 1 ? GRAY[1] : GRAY[4], 5.2, 5, 8.3, 7.7, 9, 8.6);
    }

    static void factorRelay(List<Part> out) {
        String id = "power_factor_relay";
        box(out, id, of(ZINC), 2, 4, 10, 14, 12, 14);
        box(out, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
        for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        foot(id, out, 8);
    }

    static void transformers(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) {
        for (String type : new String[]{"dry", "radiator", "oil"}) {
            String id = "transformer_3p_400_690_" + type;
            boolean oil = type.equals("oil");
            int[] tank = {0x3f4a42, 0x4b584e, 0x57665a, 0x637466, 0x708273, 0x7d9080};
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                box(list, id, of(oil ? tank : ZINC), 2, 4, 10, 14, 12, 15);
                box(list, id, s -> !s.front() ? solid(oil ? tank : ZINC, s) : s.y < 2 ? plate(s, 8 - s.w / 2d, 8 + s.w / 2d)
                        : oil ? solid(tank, s) : laminated().at(s), 2, 5, 8.6, 14, 11, 10);
                for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                    for (double y : new double[]{2, 12})
                        box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.9);
                if (type.equals("radiator")) {
                    for (double x : new double[]{2, 2.8, 12.6, 13.4})
                        box(list, id, of(ZINC), x, 4.6, 7.4, x + 0.5, 9, 10);
                    for (double x = 2.4; x < 13.6; x += 1.4)
                        box(list, id, of(ZINC), x, 11, 8.4, x + 0.6, 12, 10);
                }
                if (oil) {
                    for (double x = 2.2; x < 13.6; x += 1.3)
                        box(list, id, of(tank), x, 4.4, 7.2, x + 0.7, 8.8, 8.6);
                    // Conservator with a gauge, and the oil in it.
                    box(list, id, of(tank), 3.4, 11.1, 8.2, 12.6, 12.6, 10.6);
                    box(list, id, s -> s.x < s.w / 2 ? 0xd9a441 : 0xe9e9e9, 7, 11.5, 8, 9, 12.2, 8.2);
                }
            }
            if (!oil)
                for (double x : new double[]{5.1, 8, 10.9}) {
                    box(item, id, winding(true), x - 1.2, 4.7, 7.6, x + 1.2, 8.9, 8.6);
                }
            put(models, id, block);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }
    }

    /** A square ring of bolts on a flange. */
    static void bolts(List<Part> out, String id, double half, double z) {
        for (double x : new double[]{-half, half}) for (double y : new double[]{-half, half})
            box(out, id, of(BRASS), 8 + x - 0.6, 8 + y - 0.6, z - 0.5, 8 + x + 0.6, 8 + y + 0.6, z);
    }

    static void servo(String style, List<Part> out) {
        String id = style;
        switch (style) {
            // Blue servo behind a big planetary gearbox.
            case "continuous_servo_motor" -> {
                octagon(out, id, of(IRON), 8, 0.8, 2, 99, 0, 0);
                octagon(out, id, s -> s.edge() ? ZINC[2] : (s.x + s.y) % 4 == 0 ? ZINC[4] : ZINC[6], 13, 2, 4, 99, 0, 0);
                octagon(out, id, of(ZINC), 11.6, 4, 7, 99, 0, 0);
                octagon(out, id, s -> s.x % 2 == 0 ? ZINC[2] : ZINC[6], 12.6, 7, 8.4, 99, 0, 0);
                bolts(out, id, 4.3, 2);
                box(out, id, of(BLUE), 4, 4, 8.4, 12, 12, 13.4);
                for (double y = 4.6; y < 11.5; y += 1.7)
                    box(out, id, of(shades(BLUE, 2, 7)), 3.4, y, 8.8, 12.6, y + 0.8, 13);
                box(out, id, of(BAKELITE), 4.6, 4.6, 13.4, 11.4, 11.4, 15.4);
                box(out, id, of(BAKELITE), 6.4, 12, 9.4, 9.6, 14.4, 12.4);
                box(out, id, of(BRASS), 7, 14.4, 10, 9, 15.2, 11.8);
                box(out, id, of(IRON), 2.5, 0, 3, 13.5, 1, 12.6);
                box(out, id, of(IRON), 5, 1, 8.8, 11, 4, 12.6);
            }
            // White joint of a robot arm with a glowing ring.
            default -> {
                octagon(out, id, of(ZINC), 9, 1.2, 2.4, 99, 0, 0);
                octagon(out, id, of(WHITE), 13.6, 2.4, 7, 99, 0, 0);
                List<Part> ring = new ArrayList<>();
                octagon(ring, id, s -> 0x4fb8ff, 14, 7, 8, 99, 0, 0);
                glow(ring);
                out.addAll(ring);
                octagon(out, id, of(WHITE), 13.6, 8, 12.6, 99, 0, 0);
                octagon(out, id, of(GRAY), 11, 12.6, 14.6, 99, 0, 0);
                box(out, id, of(WHITE), 4.6, 0.8, 4, 11.4, 3, 11.4);
                box(out, id, of(GRAY), 3, 0, 3, 13, 0.8, 12.4);
                box(out, id, of(BAKELITE), 6.4, 13.6, 9, 9.6, 15.4, 12);
            }
        }
    }

    static void servos(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        JsonObject turned = show.get();
        turned.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
        for (String id : new String[]{"servo_motor", "continuous_servo_motor"}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                servo(id, list);
                // Terminals at the back.
                box(list, id, of(BAKELITE), 1, 0, 13, 15, 1.6, 15.6);
                for (int x = 2; x <= 14; x += 2)
                    box(list, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.5, 1.6, 13.8, x + 0.5, 2.2, 14.8);
                // Plug for the drive.
                for (double x : new double[]{6.6, 8, 9.4})
                    box(list, id, s -> s.face.equals("up") ? COPPER[6] : COPPER[3], x - 0.45, 15, 10.35, x + 0.45, 15.8, 11.25);
            }
            put(models, id, block);
            icon(models, id, item, 8, 8, 8, 1, turned);
            StringBuilder states = new StringBuilder();
            for (int i = 0; i < 6; i++)
                states.append(i == 0 ? "" : ",").append("\"facing=" + SIDES[i] + "\":{\"model\":\"switchgear:block/" + id + "\"" + TURNS[i] + "}");
            state(id, "{\"variants\":{" + states + "}}");
        }
        // Mark on the flange that shows the angle.
        List<Part> pointer = new ArrayList<>();
        box(pointer, "servo_motor", s -> 0xd8404a, 7.3, 10.6, 0.8, 8.7, 13.6, 1.3);
        put(models, "servo_pointer", pointer);
    }

    static void state(String id, String json) throws Exception {
        Files.writeString(assets.toPath().resolve("blockstates").resolve(id + ".json"), json);
    }

    static final String[] TURNS = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
    static final String[] SIDES = {"north", "east", "south", "west", "up", "down"};

    /** @param motor its numbers if the pump is flanged to one, otherwise null. The body then gets its paint and its width. */
    static void pump(String id, Object[] motor, List<Part> out) {
        pump(id, motor, 0, out);
    }

    /** @param type 0 for the small one, 1 for pools and 2 for the industry. They have a band in the color of their motors. */
    static void pump(String id, Object[] motor, int type, List<Part> out) {
        int[] ramp = motor == null ? type == 0 ? GRAY : type == 1 ? BLUE : GREEN : motorColor((String) motor[0]);
        if (type > 0) {
            box(out, id, of(type == 1 ? BLUE : GREEN), 1.7, 11.6, 3.7, 14.3, 13, 11.3);
            box(out, id, type == 1 ? of(BRASS) : s -> (s.x + s.y) / 2 % 2 == 0 ? 0xdcda36 : 0x222227, 5, 11.4, 3.5, 11, 13.2, 11.5);
        }
        double w = motor == null ? 0 : ((Number) motor[1]).doubleValue(), f = motor == null ? 0 : ((Number) motor[2]).doubleValue();
        Paint paint = of(shades(ramp, 1, 6));
        box(out, id, rim(), 3, 3, 0, 13, 13, 2);
        box(out, id, tube(true), 4, 4, 2, 12, 12, 4);
        // A square housing with the copper frame of the pipes, so that both belong together.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            boolean lit = s.x <= s.w - 1 - s.x && s.y <= s.h - 1 - s.y;
            return d == 0 ? (lit ? PIPE[4] : PIPE[1]) : d == 1 ? (lit ? 0x353438 : PIPE[2]) : noise(s.x / 2, s.y, 9) > 0.7 ? 0x676161 : 0x595858;
        }, 2, 1, 4, 14, 14, 11);
        // The paint of the motor on both sides, and a plug to drain it.
        box(out, id, paint, 1.4, 4, 5.4, 14.6, 11, 9.6);
        box(out, id, of(BRASS), 1.2, 6.8, 6.8, 14.8, 8.2, 8.2);
        for (double x : new double[]{2.6, 12.4}) for (double y : new double[]{1.6, 12.4})
            box(out, id, of(BRASS), x, y, 3.6, x + 1, y + 1, 4);
        box(out, id, rim(), 3, 14, 3, 13, 16, 13);
        if (motor == null) {
            box(out, id, of(IRON), 4.5, 4.5, 11, 11.5, 11.5, 13);
            box(out, id, of(ZINC), 7, 7, 13, 9, 9, 15);
            box(out, id, of(IRON), 3, 0, 3, 13, 1, 13);
            return;
        }
        // The bell between pump and motor. Behind its windows is the coupling.
        Paint bell = s -> {
            boolean ends = s.face.equals("north") || s.face.equals("south");
            int along = s.face.equals("up") || s.face.equals("down") ? s.y : s.x, across = s.face.equals("up") || s.face.equals("down") ? s.x : s.y;
            int length = s.face.equals("up") || s.face.equals("down") ? s.h : s.w, width = s.face.equals("up") || s.face.equals("down") ? s.w : s.h;
            if (!ends && width >= 5 && along > 1 && along < length - 2 && across > 0 && across < width - 1 && Math.abs(across - (width - 1) / 2d) < 1.6)
                return (along / 2) % 2 == 0 ? 0x19191c : 0x353438;
            return solid(shades(ramp, 1, 6), s);
        };
        octagon(out, id, bell, Math.min(w - 0.6, 12), 10.8, 16 + f - 1, 99, 0, 0);
        octagon(out, id, of(ZINC), w + 0.4, 16 + f - 1, 16 + f + 0.2, 99, 0, 0);
        // One base plate for both.
        double h = w / 2 + 0.8;
        box(out, id, of(IRON), 8 - h, 0, 3, 8 + h, 1.02, 16 + f + 2);
    }

    // Colors and proportions of the pipes and casings of Create: square, one texel per pixel, a light frame around a dark middle.
    static final int[] PIPE = {0x8a4632, 0xa1523a, 0xb45f43, 0xc46c4d, 0xd67c5c, 0xe0846c};
    static final int[] WOOD = {0x3f2c18, 0x553b1f, 0x6a4a26, 0x74542c, 0x80602f};

    /** End of a pipe on the front, bent copper on the sides. */
    static Paint rim() {
        return s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            if (s.w == s.h && s.w >= 8)
                return d == 0 ? (s.x == 0 || s.y == 0 ? PIPE[4] : PIPE[3]) : d == 1 ? PIPE[1] : d == 2 ? 0x6b3a2a : 0x3f161e;
            boolean narrowX = s.w < s.h;
            return (narrowX ? s.x : s.y) == 0 ? PIPE[1] : (narrowX ? s.y : s.x) % 9 == 0 ? PIPE[3] : PIPE[4];
        };
    }

    /** Stripes along the pipe. */
    static Paint tube(boolean along) {
        return s -> {
            int across = along == (s.face.equals("up") || s.face.equals("down")) ? s.x : s.y, n = along == (s.face.equals("up") || s.face.equals("down")) ? s.w : s.h;
            return across == 0 || across == n - 1 ? PIPE[1] : across == 1 ? PIPE[5] : across == n / 2 ? PIPE[2] : PIPE[3 + (across + n) % 2];
        };
    }

    /** Frame of andesite alloy, like on every casing of Create. */
    static int frame(Spot s) {
        int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
        boolean light = s.x <= s.w - 1 - s.x && s.y <= s.h - 1 - s.y;
        return d == 0 ? (s.x == s.w - 1 || s.y == s.h - 1 ? 0x4f5150 : 0x646864) : light ? 0xa5b0a8 : 0x7f8782;
    }

    /** Built up from a frame, boards behind it, raised coils and a groove between them. */
    static void clutch(boolean on, List<Part> out) {
        String id = "electric_clutch";
        Paint boards = s -> {
            if (s.face.equals("north") || s.face.equals("south")) {
                // Where the shaft goes in.
                double dx = Math.abs(s.x - 6.5), dy = Math.abs(s.y - 6.5), r = Math.max(dx, dy);
                return r < 3 ? 0x000000 : r < 4 ? (dx > 2 && dy > 2 ? 0x2b2b2e : 0x494848) : r > 5 ? WOOD[0] : tone(WOOD, 0.3 + 0.7 * noise(s.x / 2, s.y, 5));
            }
            boolean flat = s.face.equals("up") || s.face.equals("down");
            int along = flat ? s.y : s.x, across = flat ? s.x : s.y;
            if (along == 6 || along == 7) return across % 3 == 0 ? 0x16283c : 0x1d3a5a;
            return across < 2 || across > 11 ? WOOD[0] : across % 4 == 1 ? WOOD[1] : tone(WOOD, 0.45 + 0.5 * noise(across, along, 7));
        };
        box(out, id, boards, 1, 1, 1, 15, 15, 15);

        // Frame of andesite alloy along all edges.
        Paint bar = s -> {
            if (s.w == s.h) return s.x + s.y == 0 ? 0xa5b0a8 : 0x646864;
            int across = s.w < s.h ? s.x : s.y, along = s.w < s.h ? s.y : s.x;
            return across == 0 ? 0xa5b0a8 : noise(along / 2, s.w, 13) > 0.6 ? 0x7f8782 : 0x646864;
        };
        for (double a : new double[]{0, 14})
            for (double b : new double[]{0, 14}) {
                box(out, id, bar, 0, a, b, 16, a + 2, b + 2);
                box(out, id, bar, a, 2, b, a + 2, 14, b + 2);
                box(out, id, bar, a, b, 2, a + 2, b + 2, 14);
            }

        // Two coils around it, held by dark plates.
        for (double z : new double[]{4, 10}) {
            Paint coil = s -> {
                boolean flat = s.face.equals("up") || s.face.equals("down");
                int across = flat ? s.x : s.y, along = flat ? s.y : s.x;
                return s.face.equals("north") || s.face.equals("south") ? COPPER[1] : COPPER[across % 2 == 0 ? (along == 0 ? 6 : 5) : 2];
            };
            box(out, id, coil, 2, 0.3, z, 14, 15.7, z + 2);
            box(out, id, coil, 0.3, 2, z, 15.7, 14, z + 2);
        }
        for (double z : new double[]{6, 9}) {
            box(out, id, of(BAKELITE), 2, 0.6, z, 14, 15.4, z + 1);
            box(out, id, of(BAKELITE), 0.6, 2, z, 15.4, 14, z + 1);
        }
        for (double x : new double[]{4.5, 9}) {
            box(out, id, of(BAKELITE), x, 15, 6.5, x + 2.5, 16.6, 9.5);
            box(out, id, of(COPPER), x + 0.7, 16.6, 7.4, x + 1.8, 17.2, 8.6);
        }
        if (!on)
            return;
        // The groove between the coils shines.
        List<Part> glow = new ArrayList<>();
        Paint light = s -> ((s.face.equals("up") || s.face.equals("down") ? s.x : s.y) % 3 == 0) ? 0x4fa8e8 : 0x8fd8ff;
        box(glow, id, light, 2, 0.9, 7, 14, 15.1, 9);
        box(glow, id, light, 0.9, 2, 7, 15.1, 14, 9);
        glow(glow);
        out.addAll(glow);
    }

    /** Cast housing with a window to its gears on every side, a small flange for the motor and a big one for the slow shaft. */
    static void reducer(List<Part> out) {
        String id = "gear_reducer";
        Paint shell = s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            return s.w == s.h && s.w > 11 ? frame(s) : d == 0 ? (s.x == 0 || s.y == 0 ? 0xa5b0a8 : 0x646864) : 0x7f8782;
        };
        box(out, id, shell, 1.6, 1.6, 3.4, 14.4, 14.4, 13);
        Paint gears = s -> {
            if (s.edge()) return 0x3a3e3c;
            boolean flat = s.face.equals("up") || s.face.equals("down");
            // Along the shaft, from the big gear at the slow side to the small one at the motor.
            double along = flat ? s.y : s.face.equals("east") ? s.w - 1 - s.x : s.x, across = (flat ? s.x : s.y) - ((flat ? s.w : s.h) - 1) / 2d;
            int length = flat ? s.h : s.w;
            boolean big = along < length / 2d;
            double reach = big ? 4.6 : 2.6;
            if (Math.abs(across) > reach) return 0x19191c;
            return (int) Math.floor(across + 20) % 2 == 0 ? (big ? BRASS[4] : ZINC[7]) : big ? BRASS[1] : ZINC[2];
        };
        box(out, id, gears, 1.1, 3, 4.6, 14.9, 13, 11.8);
        box(out, id, gears, 3, 1.1, 4.6, 13, 14.9, 11.8);
        // Slow side, with an arrow of brass towards it on the edges
        box(out, id, of(IRON), 2.6, 2.6, 0.6, 13.4, 13.4, 3.4);
        for (double x : new double[]{3, 12}) for (double y : new double[]{3, 12})
            box(out, id, of(BRASS), x, y, 0.2, x + 1, y + 1, 0.6);
        box(out, id, of(ZINC), 4.4, 4.4, 13, 11.6, 11.6, 15.5);
    }

    static void valve(boolean open, List<Part> out) {
        String id = "electric_valve";
        for (double z : new double[]{0, 14})
            box(out, id, rim(), 3, 3, z, 13, 13, z + 2);
        box(out, id, tube(true), 4, 4, 2, 12, 12, 14);
        // Square body, framed like a casing.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            return d == 0 ? (s.x == 0 || s.y == 0 ? PIPE[4] : PIPE[1]) : d == 1 && (s.x == 1 || s.y == 1) ? 0x353438 : (s.x + s.y) % 5 == 0 ? 0x676161 : 0x595858;
        }, 2.5, 2.5, 4.5, 13.5, 13, 11.5);
        // Solenoid.
        box(out, id, s -> {
            int d = Math.min(Math.min(s.x, s.w - 1 - s.x), Math.min(s.y, s.h - 1 - s.y));
            if (s.face.equals("up") || s.face.equals("down")) return d < 2 ? frame(s) : 0x494848;
            return s.x == 0 || s.x == s.w - 1 ? 0x646864 : s.x == 1 ? 0xa5b0a8 : COPPER[s.x % 2 == 0 ? 6 : 2];
        }, 4, 13, 4, 12, 16, 12);
        for (double x : new double[]{2, 12}) {
            box(out, id, of(BAKELITE), x, 13, 6.5, x + 2, 14, 9.5);
            box(out, id, of(COPPER), x + 0.5, 14, 7.5, x + 1.5, 14.6, 8.5);
        }
        List<Part> lamp = new ArrayList<>();
        box(lamp, id, open ? light(0xa8f0a8, 0x5ad16a, 0x2d6f40) : light(0xd8404a, 0x902d36, 0x5b2135), 6.5, 15.8, 6.5, 9.5, 16.4, 9.5);
        if (open) glow(lamp);
        out.addAll(lamp);
    }

    static void drives(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        for (boolean on : new boolean[]{false, true}) {
            List<Part> clutch = new ArrayList<>(), valve = new ArrayList<>();
            clutch(on, clutch);
            valve(on, valve);
            put(models, on ? "electric_clutch_on" : "electric_clutch", clutch);
            put(models, on ? "electric_valve_open" : "electric_valve", valve);
        }
        StringBuilder clutches = new StringBuilder();
        for (int i = 0; i < 6; i++)
            for (boolean on : new boolean[]{false, true})
                clutches.append(clutches.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",powered=" + on + "\":{\"model\":\"switchgear:block/electric_clutch" + (on ? "_on" : "") + "\"" + TURNS[i] + "}");
        state("electric_clutch", "{\"variants\":{" + clutches + "}}");
        StringBuilder valves = new StringBuilder();
        for (String[] axis : new String[][]{{"z", ""}, {"x", ",\"y\":90"}, {"y", ",\"x\":270"}})
            for (boolean open : new boolean[]{false, true})
                valves.append(valves.length() == 0 ? "" : ",").append("\"axis=" + axis[0] + ",open=" + open + "\":{\"model\":\"switchgear:block/electric_valve" + (open ? "_open" : "") + "\"" + axis[1] + "}");
        state("electric_valve", "{\"variants\":{" + valves + "}}");

        List<Part> bare = new ArrayList<>();
        pump("motor_pump", null, bare);
        put(models, "motor_pump", bare);
        StringBuilder pumps = new StringBuilder();
        for (int kind = 0; kind <= MOTORS.length; kind++) {
            String name = kind == 0 ? "motor_pump" : "motor_pump_" + MOTORS[kind - 1][0];
            if (kind > 0) {
                List<Part> flanged = new ArrayList<>();
                pump((String) MOTORS[kind - 1][0], MOTORS[kind - 1], flanged);
                models.put(Path.of("block", name + ".json"), model(name, flanged, null, true));
            }
            for (int i = 0; i < 4; i++)
                pumps.append(pumps.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",motor=" + kind + "\":{\"model\":\"switchgear:block/" + name + "\"" + TURNS[i] + "}");
        }
        state("motor_pump", "{\"variants\":{" + pumps + "}}");
        for (int type = 1; type < 3; type++) {
            String own = type == 1 ? "pool_pump" : "industrial_pump";
            List<Part> alone = new ArrayList<>(), ownItem = new ArrayList<>();
            pump("motor_pump", null, type, alone);
            put(models, own, alone);
            StringBuilder states = new StringBuilder();
            for (int kind = 0; kind <= MOTORS.length; kind++) {
                int[] color = kind == 0 ? null : motorColor((String) MOTORS[kind - 1][0]);
                boolean fits = color == GREEN || color == RED || type == 1 && color == BLUE;
                String name = fits ? own + "_" + MOTORS[kind - 1][0] : own;
                if (fits) {
                    List<Part> flanged = new ArrayList<>();
                    pump((String) MOTORS[kind - 1][0], MOTORS[kind - 1], type, flanged);
                    models.put(Path.of("block", name + ".json"), model(name, flanged, null, true));
                }
                for (int i = 0; i < 4; i++)
                    states.append(states.length() == 0 ? "" : ",").append("\"facing=" + SIDES[i] + ",motor=" + kind + "\":{\"model\":\"switchgear:block/" + name + "\"" + TURNS[i] + "}");
            }
            state(own, "{\"variants\":{" + states + "}}");
            pump("motor_pump", null, type, ownItem);
            JsonObject view = show.get();
            view.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
            icon(models, own, ownItem, 8, 8, 8, 1, view);
        }

        List<Part> reducer = new ArrayList<>(), reducerItem = new ArrayList<>();
        reducer(reducer);
        put(models, "gear_reducer", reducer);
        StringBuilder reducers = new StringBuilder();
        for (int i = 0; i < 6; i++)
            reducers.append(i == 0 ? "" : ",").append("\"facing=" + SIDES[i] + "\":{\"model\":\"switchgear:block/gear_reducer\"" + TURNS[i] + "}");
        state("gear_reducer", "{\"variants\":{" + reducers + "}}");
        reducer(reducerItem);
        box(reducerItem, "gear_reducer", of(ZINC), 6, 6, -1, 10, 10, 0.6);
        box(reducerItem, "gear_reducer", of(ZINC), 6, 6, 15.5, 10, 10, 17);
        JsonObject reducerView = show.get();
        reducerView.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.7,0.7,0.7]}"));
        icon(models, "gear_reducer", reducerItem, 8, 8, 8, 0.95, reducerView);

        List<Part> clutchItem = new ArrayList<>(), valveItem = new ArrayList<>(), pumpItem = new ArrayList<>();
        clutch(false, clutchItem);
        valve(false, valveItem);
        pump("motor_pump", null, pumpItem);
        JsonObject turned = show.get();
        turned.add("gui", JsonParser.parseString("{\"rotation\":[22,-140,0],\"scale\":[0.75,0.75,0.75]}"));
        icon(models, "electric_clutch", clutchItem, 8, 8, 8, 1, turned);
        icon(models, "electric_valve", valveItem, 8, 8, 8, 1, turned);
        icon(models, "motor_pump", pumpItem, 8, 8, 8, 1, turned);

        // Marker with the colors of the phases.
        BufferedImage pen = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String[] rows = {"................", "............aa..", "...........aaa..", "..........bba...", ".........bbb....", "........ccb.....", ".......ccc......", "......ddc.......",
                ".....ddd........", "....eed.........", "...eee..........", "...ke...........", "..kk............", "..k.............", "................", "................"};
        Map<Character, Integer> inks = Map.of((char) 97, 0x8a5a34, (char) 98, 0x2b2b2e, (char) 99, 0xa4a2a2, (char) 100, 0x395ca1, (char) 101, 0x8fae2c, (char) 107, 0xe9e9e9);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (rows[y].charAt(x) != (char) 46) pen.setRGB(x, y, 0xff000000 | inks.get(rows[y].charAt(x)));
        ImageIO.write(pen, "png", new File(assets, "textures/item/phase_marker.png"));

    }

    static void cabinet(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        String id = "cabinet";
        Paint louvres = s -> s.front() && s.y > 2 && s.y < s.h - 2 && s.x > 1 && s.x < s.w - 2 ? s.y % 2 == 0 ? 0x353438 : ZINC[6] : solid(ZINC, s);
        List<Part> middle = new ArrayList<>(), left = new ArrayList<>(), right = new ArrayList<>(), item = new ArrayList<>();
        box(middle, id, of(IRON), 0, 1.6, -2, 16, 3, 15);
        box(middle, id, louvres, 0, 3, -3, 16, 16, 16);
        for (boolean high : new boolean[]{true, false}) {
            List<Part> end = high ? left : right;
            double x = high ? 13 : 0.6;
            for (double z : new double[]{-2, 12.4})
                box(end, id, of(IRON), x, 0, z, x + 2.4, 1.6, z + 2.4);
            // The frame goes on below the doors.
            box(end, id, of(ZINC), high ? 15 : 0, 3, -3.2, high ? 16 : 1, 16, -3);
        }
        put(models, "cabinet_base", middle);
        put(models, "cabinet_base_left", left);
        put(models, "cabinet_base_right", right);
        StringBuilder states = new StringBuilder();
        for (int i = 0; i < 4; i++)
            for (String part : new String[]{"", "left", "right"})
                states.append(states.length() == 0 ? "" : ",").append("{\"when\":{\"facing\":\"" + SIDES[i] + "\"" + (part.isEmpty() ? "" : ",\"" + part + "\":\"true\"")
                        + "},\"apply\":{\"model\":\"switchgear:block/cabinet_base" + (part.isEmpty() ? "" : "_" + part) + "\"" + TURNS[i] + "}}");
        state("cabinet_base", "{\"multipart\":[" + states + "]}");

        // A small cabinet.
        for (double x : new double[]{4, 10.6}) for (double z : new double[]{5, 10})
            box(item, id, of(IRON), x, 0, z, x + 1.4, 1, z + 1.4);
        box(item, id, louvres, 3.6, 1, 4.6, 12.4, 5, 12);
        box(item, id, s -> doorPlate(ZINC, s), 3.6, 5, 4.6, 12.4, 15.6, 12);
        box(item, id, of(BRASS), 4.4, 8.6, 4, 5.2, 11.6, 4.6);
        box(item, id, light(0xa8f0a8, 0x5ad16a, 0x2d6f40), 7.4, 12, 4.3, 8.6, 13.2, 4.6);
        icon(models, "cabinet_module", item, 8, 7.8, 8.4, 1, show.get());
    }

    /** Miniature circuit breaker, modelled at the right end of the panel. */
    static void breaker(String id, int poles, int width, List<Part> out) {
        double pitch = (double) width / poles;
        box(out, id, of(WHITE), 2, 4, 10, 2 + width, 12, 14);
        box(out, id, s -> {
            if (!s.front()) return solid(WHITE, s);
            // Where the levers move, and where one pole ends.
            double x = (s.x + 0.5) * width / s.w;
            double own = x % pitch;
            if (s.y >= 2 && s.y <= 4 && Math.abs(own - pitch / 2) < 1) return 0x353438;
            if (s.x > 0 && s.x < s.w - 1 && own < (double) width / s.w && poles > 1) return WHITE[1];
            return solid(WHITE, s);
        }, 2, 5, 8.6, 2 + width, 11, 10);
        for (int i = 0; i < poles; i++) {
            double x = 2 + pitch * (i + 0.5);
            for (double y : new double[]{2, 12})
                box(out, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
        }
        foot(id, out, 2 + width / 2d);
    }

    static void ducts(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        String id = "cable_duct";
        int[] plastic = {0x6d6d69, 0x80807b, 0x94948b, 0xa8a89f, 0xb8b8ae};
        Paint slots = s -> s.x % 2 == 1 && s.y > 0 && s.y < s.h - 1 ? 0x353438 : solid(plastic, s);
        List<Part> block = new ArrayList<>(), item = new ArrayList<>(), cover = new ArrayList<>(), wires = new ArrayList<>();
        for (List<Part> list : List.of(block, item)) {
            box(list, id, of(plastic), 0.5, 4.5, 12.5, 15.5, 11.5, 14);
            box(list, id, slots, 0.5, 4.5, 9.4, 15.5, 5.3, 12.5);
            box(list, id, slots, 0.5, 10.7, 9.4, 15.5, 11.5, 12.5);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
        }
        box(cover, id, s -> s.front() && (s.y == 1 || s.y == s.h - 2) ? plastic[1] : solid(plastic, s), 0.4, 4.4, 8.6, 15.6, 11.6, 9.4);
        box(item, id, s -> s.front() && (s.y == 1 || s.y == s.h - 2) ? plastic[1] : solid(plastic, s), 0.4, 4.4, 8.6, 15.6, 11.6, 9.4);
        int[] colors = {0x6b4329, 0x222227, 0xa4a2a2, 0x395ca1};
        for (int i = 0; i < 4; i++) {
            int c = colors[i];
            box(wires, id, s -> s.y == 0 ? c + 0x101010 : c, 0.5, 9.4 - 1.2 * i, 11, 15.5, 10.3 - 1.2 * i, 12);
        }
        put(models, id, block);
        models.put(Path.of("block", "part", "duct_cover.json"), model("duct_cover", cover, null, true));
        models.put(Path.of("block", "part", "duct_wires.json"), model("duct_wires", wires, null, true));
        models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
    }

    /** @param side 0 up, 1 east, 2 down, 3 west, for a box given for the upper side */
    static void sided(List<Part> out, Paint paint, int side, double x0, double y0, double z0, double x1, double y1, double z1) {
        switch (side) {
            case 0 -> box(out, "tray", paint, x0, y0, z0, x1, y1, z1);
            case 1 -> box(out, "tray", paint, y0, x0, z0, y1, x1, z1);
            case 2 -> box(out, "tray", paint, x0, 16 - y1, z0, x1, 16 - y0, z1);
            default -> box(out, "tray", paint, 16 - y1, x0, z0, 16 - y0, x1, z1);
        }
    }

    static void tray(Map<Path, JsonObject> models, java.util.function.Supplier<JsonObject> show) throws Exception {
        Paint sheet = s -> s.front() && s.x % 3 == 1 && s.y % 3 == 1 ? 0x353438 : solid(ZINC, s);
        String[] names = {"up", "east", "down", "west"};
        List<Part> center = new ArrayList<>(), item = new ArrayList<>(), front = new ArrayList<>();
        for (List<Part> list : List.of(center, item)) {
            box(list, "tray", sheet, 3, 3, 14.8, 13, 13, 15.6);
            box(list, "tray", of(CABLE), 6.5, 6.5, 12.6, 9.5, 9.5, 14.8);
        }
        put(models, "cable_tray", center);
        for (int side = 0; side < 4; side++) {
            List<Part> open = new ArrayList<>(), closed = new ArrayList<>();
            boolean through = side == 1 || side == 3;
            for (List<Part> list : through ? List.of(open, item) : List.of(open)) {
                sided(list, sheet, side, 3, 13, 14.8, 13, 16, 15.6);
                sided(list, of(ZINC), side, 3, 13, 12, 3.7, 16, 14.8);
                sided(list, of(ZINC), side, 12.3, 13, 12, 13, 16, 14.8);
                sided(list, of(CABLE), side, 6.5, 9.5, 12.6, 9.5, 16, 14.8);
            }
            for (List<Part> list : through ? List.of(closed) : List.of(closed, item))
                sided(list, of(ZINC), side, 3, 12.3, 12, 13, 13, 14.8);
            put(models, "cable_tray_" + names[side], open);
            put(models, "cable_tray_" + names[side] + "_closed", closed);
        }
        // Around an inner corner.
        box(front, "tray", of(ZINC), 4, 4, 0, 12, 12, 12.6);
        put(models, "cable_tray_north", front);
        models.put(Path.of("item", "cable_tray.json"), item("cable_tray", item, 0, -5, show.get()));

        StringBuilder states = new StringBuilder();
        String[] facings = {"north", "east", "south", "west", "up", "down"};
        String[] turns = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
        for (int i = 0; i < 6; i++) {
            String[][] parts = new String[10][];
            parts[0] = new String[]{"", "cable_tray"};
            for (int side = 0; side < 4; side++) {
                parts[1 + side * 2] = new String[]{",\"arm_" + names[side] + "\":\"true\"", "cable_tray_" + names[side]};
                parts[2 + side * 2] = new String[]{",\"arm_" + names[side] + "\":\"false\"", "cable_tray_" + names[side] + "_closed"};
            }
            parts[9] = new String[]{",\"arm_north\":\"true\"", "cable_tray_north"};
            for (String[] part : parts)
                states.append(states.length() == 0 ? "" : ",").append("{\"when\":{\"facing\":\"").append(facings[i]).append("\"").append(part[0])
                        .append("},\"apply\":{\"model\":\"switchgear:block/").append(part[1]).append("\"").append(turns[i]).append("}}");
        }
        Files.writeString(assets.toPath().resolve("blockstates").resolve("cable_tray.json"), "{\"multipart\":[" + states + "]}");
    }

    static void extras(Path shapes, Map<Path, JsonObject> models) throws Exception {
        String display = Files.readString(shapes.resolve("item").resolve("plc.json"));
        java.util.function.Supplier<JsonObject> show = () -> JsonParser.parseString(display).getAsJsonObject().getAsJsonObject("display");
        for (String id : CONTROLS) {
            List<Part> cap = new ArrayList<>(), whole = new ArrayList<>();
            button(id, cap);
            put(models, id, cap);
            buttonBase(id, whole);
            button(id, whole);
            // The same on a rail: around the middle of the block, a bit smaller, on the front of a housing.
            for (String part : new String[]{"base_", "head_"}) {
                List<Part> small = new ArrayList<>();
                if (part.equals("base_")) buttonBase(id, small);
                else button(id, small);
                double scale = id.equals("door_selector") || id.equals("door_potentiometer") ? 0.8 : 0.72;
                for (Part p : small)
                    for (String end : new String[]{"from", "to"}) {
                        JsonArray a = p.json.getAsJsonArray(end);
                        double[] c = {8, 5, 13}, to = {8, 8, 8.6};
                        for (int i = 0; i < 3; i++)
                            a.set(i, new JsonPrimitive(Math.round(((a.get(i).getAsDouble() - c[i]) * scale + to[i]) * 1000) / 1000d));
                    }
                put(models, "part/" + part + id, small);
            }
            icon(models, id, whole, 8, 5, 12, 2, show.get());
        }
        for (String[] base : new String[][]{{"door_button_start", "door_button_base"}, {"door_emergency_stop", "door_emergency_base"},
                {"door_selector", "door_knob_base"}, {"door_potentiometer", "door_dial_base"}}) {
            List<Part> parts = new ArrayList<>();
            buttonBase(base[0], parts);
            put(models, base[1], parts);
        }
        List<Part> third = new ArrayList<>();
        box(third, "door_parts", of(BAKELITE), 7, 1.2, 14.7, 9, 1.5, 16);
        box(third, "door_parts", s -> COPPER[5], 7.4, 1.4, 14.9, 8.6, 1.8, 15.9);
        put(models, "door_third_terminal", third);
        for (int width : new int[]{4, 6}) {
            String id = width == 4 ? "rail_control" : "rail_control_wide";
            List<Part> housing = new ArrayList<>();
            box(housing, id, of(ZINC), 2, 4, 10, 2 + width, 12, 14);
            box(housing, id, of(BAKELITE), 2, 5, 8.6, 2 + width, 11, 10);
            for (double x : width == 4 ? new double[]{4} : new double[]{3.5, 6.5})
                for (double y : new double[]{2, 12})
                    box(housing, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
            foot(id, housing, 2 + width / 2d);
            put(models, id, housing);
        }
        List<Part> meter = new ArrayList<>(), meterItem = new ArrayList<>(), strip = new ArrayList<>(), label = new ArrayList<>(), lock = new ArrayList<>();
        meter(meter);
        put(models, "door_meter", meter);
        meter(meterItem);
        box(meterItem, "door_parts", s -> 0x8fe8ff, 6, 9.5, 12, 10, 10.3, 12.1);
        box(meterItem, "door_parts", s -> 0x8fe8ff, 7, 7.6, 12, 10, 8.4, 12.1);
        icon(models, "door_meter", meterItem, 8, 8.5, 12.5, 1.2, show.get());
        box(strip, "door_parts", of(BAKELITE), 1, 1.2, 14.8, 15, 1.5, 16);
        for (int x = 2; x <= 14; x += 2) box(strip, "door_parts", s -> COPPER[5], x - 0.5, 1.4, 14.9, x + 0.5, 1.7, 15.9);
        put(models, "door_meter_terminals", strip);
        box(label, "door_parts", s -> s.edge() ? CREAM[1] : CREAM[2], 2, 13.7, 12.75, 14, 15.4, 13);
        put(models, "door_label", label);
        List<Part> hmi = new ArrayList<>(), hmiItem = new ArrayList<>(), hmiStrip = new ArrayList<>(), touchKey = new ArrayList<>(), dot = new ArrayList<>();
        for (List<Part> list : List.of(hmi, hmiItem)) {
            box(list, "door_parts", of(ZINC), 3, 3.4, 12.4, 13, 13.2, 13);
            box(list, "door_parts", s -> s.edge() ? BAKELITE[0] : 0x10202a, 3.4, 3.8, 12.1, 12.6, 12.8, 12.4);
        }
        put(models, "door_hmi", hmi);
        int[][] colors = {{0x2f9e4c, 0x7af09a}, {0xc23b3b, 0xff8a80}, {0x3a72c4, 0x8ab8ff}, {0xc48a2a, 0xffd27a}};
        for (int i = 0; i < 4; i++) {
            int n = i;
            double kx = i % 2 == 0 ? 10.2 : 5.8, ky = i < 2 ? 8.1 : 5.4;
            box(hmiItem, "door_parts", s -> s.y == 0 ? colors[n][1] : colors[n][0], kx - 2, ky - 1.1, 11.9, kx + 2, ky + 1.1, 12.1);
        }
        box(hmiItem, "door_parts", s -> 0xe6f4fa, 6.6, 11.2, 12, 12, 11.9, 12.1);
        icon(models, "door_hmi", hmiItem, 8, 8.3, 12.5, 1.2, show.get());
        box(hmiStrip, "door_parts", of(BAKELITE), 4, 1.2, 14.8, 12, 1.5, 16);
        for (int x : new int[]{6, 10}) box(hmiStrip, "door_parts", s -> COPPER[5], x - 0.6, 1.4, 14.9, x + 0.6, 1.7, 15.9);
        put(models, "door_hmi_terminals", hmiStrip);
        box(touchKey, "door_parts", s -> s.y == 0 ? 0xffffff : 0xe9e9e9, 6, 6.9, 11.9, 10, 9.1, 12.1);
        put(models, "part/hmi_key", touchKey);
        box(dot, "door_parts", s -> 0xffffff, 7.55, 7.55, 11.9, 8.45, 8.45, 12.1);
        put(models, "part/hmi_lamp", dot);
        lock(lock);
        put(models, "door_lock", lock);
        for (boolean on : new boolean[]{false, true}) {
            List<Part> lamp = new ArrayList<>();
            lamp(on, lamp);
            put(models, on ? "cabinet_lamp_on" : "cabinet_lamp", lamp);
        }
        List<Part> lampItem = new ArrayList<>();
        lamp(false, lampItem);
        icon(models, "cabinet_lamp", lampItem, 8, 14.5, 15.2, 1.2, show.get());

        for (var kind : Map.of("float_switch", 2, "limit_switch", 2, "light_sensor", 2, "inductive_sensor", 2, "photo_sensor", 2, "temperature_sensor", 2, "siren", 1, "signal_tower", 8, "transfer_switch", 3, "elevator_station", 4).entrySet()) {
            String id = kind.getKey();
            StringBuilder states = new StringBuilder();
            String[] facings = {"north", "east", "south", "west", "up", "down"};
            String[] turns = {"", ",\"y\":90", ",\"y\":180", ",\"y\":270", ",\"x\":270", ",\"x\":90"};
            for (int signal = 0; signal < 8; signal++) {
                int shown = Math.min(signal, kind.getValue() - 1);
                if (signal == shown) put(models, signal == 0 ? id : id + "_" + signal, field(id, signal));
                for (int i = 0; i < 6; i++)
                    states.append(states.length() == 0 ? "" : ",").append("\"facing=").append(facings[i]).append(",signal=").append(signal)
                            .append("\":{\"model\":\"switchgear:block/").append(shown == 0 ? id : id + "_" + shown).append("\"").append(turns[i]).append("}");
            }
            Files.writeString(assets.toPath().resolve("blockstates").resolve(id + ".json"), "{\"variants\":{" + states + "}}");
            List<Part> item = field(id, id.equals("signal_tower") ? 7 : 0);
            for (Part p : item) p.json.remove("neoforge_data");
            icon(models, id, item, 8, id.equals("float_switch") ? 6 : 8, id.equals("signal_tower") ? 9 : id.equals("siren") ? 11 : 13, id.equals("transfer_switch") ? 0.95 : 1.3, show.get());
        }

        for (String id : new String[]{"capacitor_2_5kvar", "capacitor_5kvar", "capacitor_10kvar", "thermostat"}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                if (id.startsWith("cap")) capacitor(id, list);
                else half(id, list);
            }
            put(models, id, block);
            if (id.equals("thermostat"))
                box(item, id, s -> s.x == s.w / 2 && s.y == 0 ? 0xa52c3c : solid(WHITE, s), 3.5, 5.5, 8, 6.5, 8.5, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 3, 0, show.get()));
        }
        List<Part> relay = new ArrayList<>(), relayItem = new ArrayList<>();
        factorRelay(relay);
        put(models, "power_factor_relay", relay);
        factorRelay(relayItem);
        box(relayItem, "power_factor_relay", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        for (double x : new double[]{5, 7.5, 10}) box(relayItem, "power_factor_relay", light(0xa8f0a8, 0x5ad16a, 0x2d6f40), x, 6, 8.3, x + 1.2, 7.2, 8.6);
        models.put(Path.of("item", "power_factor_relay.json"), item("power_factor_relay", relayItem, 0, 0, show.get()));

        for (Object[] ups : new Object[][]{{"ups", BLUE}}) {
            String id = (String) ups[0];
            int[] band = (int[]) ups[1];
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            for (List<Part> list : List.of(block, item)) {
                box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
                box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
                box(list, id, of(band), 2, 11, 9, 14, 11.8, 10);
                // Poles of the battery on the sides.
                for (double x : new double[]{2.4, 12.4})
                    box(list, id, of(x < 8 ? RED : BLUE), x, 9, 8.2, x + 1.2, 10.4, 8.6);
                for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                    for (double y : new double[]{2, 12})
                        box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
                foot(id, list, 8);
            }
            put(models, id, block);
            box(item, id, DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
            for (int i = 0; i < 4; i++) box(item, id, s -> 0x5ad16a, 5 + 1.6 * i, 8.7, 8.3, 6.2 + 1.6 * i, 9.9, 8.4);
            box(item, id, of(GREEN), 3.6, 5.8, 8.1, 5.6, 7.4, 8.6);
            box(item, id, of(BLUE), 8, 5.8, 8.1, 10.6, 7.4, 8.6);
            box(item, id, of(GRAY), 11.2, 5.9, 8.1, 12.8, 7.3, 8.6);
            models.put(Path.of("item", id + ".json"), item(id, item, 0, 0, show.get()));
        }

        transformers(models, show);
        servos(models, show);
        drives(models, show);
        cabinet(models, show);
        ducts(models, show);
        tray(models, show);

        // Servo drive: a slim box with fins at the top and the colors of the servos.
        List<Part> drive = new ArrayList<>(), driveItem = new ArrayList<>();
        for (List<Part> list : List.of(drive, driveItem)) {
            String id = "servo_drive";
            box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
            box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
            box(list, id, of(WHITE), 2, 5, 8.3, 14, 5.6, 8.6);
            box(list, id, s -> 0x4fb8ff, 2, 11, 9.2, 14, 11.5, 10);
            for (double x = 2.6; x < 13.4; x += 1.5)
                box(list, id, of(ZINC), x, 11.5, 9.4, x + 0.8, 12.4, 12);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            foot(id, list, 8);
        }
        put(models, "servo_drive", drive);
        box(driveItem, "servo_drive", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        box(driveItem, "servo_drive", s -> 0x8fe8ff, 6, 9, 8.3, 10, 9.7, 8.4);
        int[] keyColors = {0x595858, 0x395ca1, 0xd08736};
        for (int i = 0; i < 3; i++) {
            int c = keyColors[i];
            box(driveItem, "servo_drive", s -> c, 10.2 - 3 * i, 6.1, 8.1, 11.8 - 3 * i, 7.5, 8.6);
        }
        models.put(Path.of("item", "servo_drive.json"), item("servo_drive", driveItem, 0, 0, show.get()));

        springBreakers(models, show);
        bigContactors(models, show);

        // Elevator controller: the same slim box in brass.
        List<Part> lift = new ArrayList<>(), liftItem = new ArrayList<>();
        for (List<Part> list : List.of(lift, liftItem)) {
            String id = "elevator_controller";
            box(list, id, of(IRON), 2, 4, 10, 14, 12, 14);
            box(list, id, of(BAKELITE), 2, 5, 8.6, 14, 11, 10);
            box(list, id, of(BRASS), 2, 11, 9.2, 14, 11.8, 10);
            box(list, id, of(BRASS), 2, 5, 8.3, 14, 5.6, 8.6);
            for (double x : new double[]{2.1, 5.1, 8.1, 11.1})
                for (double y : new double[]{2, 12})
                    box(list, id, terminal(COPPER), x, y, 12, x + 2.8, y + 2, 14.4);
            foot(id, list, 8);
        }
        put(models, "elevator_controller", lift);
        box(liftItem, "elevator_controller", DISPLAY, 4, 8, 8.4, 12, 10.6, 8.6);
        for (int i = 0; i < 4; i++) {
            int half = i;
            box(liftItem, "elevator_controller", s -> 0xffc040, 8 - 0.5 - half * 0.5, 10 - half * 0.45, 8.3, 8 + 0.5 + half * 0.5, 10.4 - half * 0.45, 8.4);
        }
        models.put(Path.of("item", "elevator_controller.json"), item("elevator_controller", liftItem, 0, 0, show.get()));

        for (Object[] mcb : new Object[][]{{"mcb_1p", 1, 4}, {"mcb_2p", 2, 6}, {"mcb_4p", 4, 12}}) {
            List<Part> block = new ArrayList<>(), item = new ArrayList<>();
            breaker((String) mcb[0], (int) mcb[1], (int) mcb[2], block);
            breaker((String) mcb[0], (int) mcb[1], (int) mcb[2], item);
            double pitch = (double) (int) mcb[2] / (int) mcb[1];
            for (int i = 0; i < (int) mcb[1]; i++)
                box(item, (String) mcb[0], s -> !s.front() ? 0x222227 : s.y == s.h - 1 ? 0x50b85e : BAKELITE[4], 2 + pitch * (i + 0.5) - 1.2, 6.8, 7.4, 2 + pitch * (i + 0.5) + 1.2, 8.2, 8.7);
            put(models, (String) mcb[0], block);
            models.put(Path.of("item", mcb[0] + ".json"), item((String) mcb[0], item, 6 - (int) mcb[2] / 2d, 0, show.get()));
        }

        for (boolean asItem : new boolean[]{false, true}) {
            List<Part> io = new ArrayList<>();
            String id = "plc_expansion";
            box(io, id, of(ZINC), 2, 4, 10, 14, 12, 14);
            box(io, id, s -> !s.front() ? solid(BAKELITE, s) : s.y == 1 ? 0x8a5aff : s.y == s.h - 2 && s.x % 2 == 1 ? BAKELITE[0] : solid(BAKELITE, s), 2, 5, 8.6, 14, 11, 10);
            // The plug for its neighbour.
            box(io, id, of(ORANGE), 14, 7, 10.4, 15.6, 9, 12);
            for (double x : new double[]{3.5, 6.5, 9.5, 12.5})
                for (double y : new double[]{2, 12})
                    box(io, id, terminal(COPPER), x - 1.4, y, 12, x + 1.4, y + 2, 14.4);
            foot(id, io, 8);
            if (!asItem) {
                put(models, id, io);
                continue;
            }
            box(io, id, s -> 0x16201f, 4, 8.6, 8.3, 12, 10.4, 8.7);
            for (int i = 0; i < 6; i++) {
                int color = i == 5 ? 0x5ad16a : i == 1 ? 0xd8404a : 0x353438;
                box(io, id, s -> color, 3.7 + i * 1.5 + (i > 2 ? 0.3 : 0), 6.5, 8.3, 4.6 + i * 1.5 + (i > 2 ? 0.3 : 0), 7.4, 8.7);
            }
            models.put(Path.of("item", id + ".json"), item(id, io, 0, 0, show.get()));
        }

        // The key is a flat picture.
        BufferedImage key = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String[] rows = {"................", "..####..........", ".#++++#.........", "#+#..#+#........", "#+#..#+#........", ".#++++#.........", "..#++#..........",
                "...#++#.........", "....#++#........", ".....#++#.......", "......#++#......", ".......#++#.....", "........#+++#...", ".........#+#+#..", "..........#.#...", "................"};
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (rows[y].charAt(x) != (char) 46) key.setRGB(x, y, 0xff000000 | (rows[y].charAt(x) == (char) 35 ? ZINC[1] : (x + y) % 3 == 0 ? ZINC[7] : ZINC[5]));
        ImageIO.write(key, "png", new File(assets, "textures/item/cabinet_key.png"));
    }

    // ---- packing

    static class Part {
        final JsonObject json;
        final String texture;
        final Paint paint;
        Part(JsonObject json, String texture, Paint paint) { this.json = json; this.texture = texture; this.paint = paint; }
    }

    record Tile(int w, int h, int[] pixels, List<Object[]> users) { }

    static final Map<String, LinkedHashMap<String, Tile>> SHEETS = new TreeMap<>();
    static final Map<String, Integer> SIZES = new HashMap<>();
    static File assets;

    static void bake(String id, Part part) {
        JsonArray a = part.json.getAsJsonArray("from"), b = part.json.getAsJsonArray("to");
        double[] size = new double[3];
        for (int i = 0; i < 3; i++) size[i] = Math.abs(b.get(i).getAsDouble() - a.get(i).getAsDouble());
        for (var entry : part.json.getAsJsonObject("faces").entrySet()) {
            String face = entry.getKey();
            double w = face.equals("east") || face.equals("west") ? size[2] : size[0];
            double h = face.equals("up") || face.equals("down") ? size[2] : size[1];
            // Nearly whole sizes should not get an extra row.
            int tw = Math.max(1, (int) Math.ceil(w - 0.15)), th = Math.max(1, (int) Math.ceil(h - 0.15));
            int[] pixels = new int[tw * th];
            for (int y = 0; y < th; y++)
                for (int x = 0; x < tw; x++)
                    pixels[y * tw + x] = 0xff000000 | part.paint.at(new Spot(id, face, x, y, tw, th));
            Tile tile = SHEETS.computeIfAbsent(part.texture, k -> new LinkedHashMap<>())
                    .computeIfAbsent(tw + "x" + th + Arrays.hashCode(pixels), k -> new Tile(tw, th, pixels, new ArrayList<>()));
            tile.users.add(new Object[]{entry.getValue().getAsJsonObject(), Math.min(w, tw), Math.min(h, th)});
        }
    }

    static void pack(String texture, Collection<Tile> tiles) throws Exception {
        List<Tile> sorted = new ArrayList<>(tiles);
        sorted.sort(Comparator.<Tile>comparingInt(t -> -t.h).thenComparingInt(t -> -t.w));
        for (int size = 16; ; size *= 2) {
            if (size > 256) throw new IllegalStateException(texture + " is too big");
            int[][] at = new int[sorted.size()][];
            int x = 0, y = 0, row = 0;
            boolean fits = true;
            for (int i = 0; i < at.length && fits; i++) {
                Tile t = sorted.get(i);
                if (x + t.w > size) { x = 0; y += row; row = 0; }
                fits = t.w <= size && y + t.h <= size;
                at[i] = new int[]{x, y};
                x += t.w;
                row = Math.max(row, t.h);
            }
            if (!fits) continue;
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            // Unused space gets a color of the texture, because distant blocks blur into it.
            for (int px = 0; px < size; px++) for (int py = 0; py < size; py++) image.setRGB(px, py, sorted.get(0).pixels[sorted.get(0).pixels.length / 2]);
            double unit = 16d / size;
            for (int i = 0; i < at.length; i++) {
                Tile t = sorted.get(i);
                image.setRGB(at[i][0], at[i][1], t.w, t.h, t.pixels, 0, t.w);
                for (Object[] user : t.users) {
                    double w = (double) user[1], h = (double) user[2];
                    double u = at[i][0] + (t.w - w) / 2, v = at[i][1] + (t.h - h) / 2;
                    JsonArray uv = new JsonArray();
                    for (double c : new double[]{u, v, u + w, v + h}) uv.add(Math.round(c * unit * 10000) / 10000d);
                    ((JsonObject) user[0]).add("uv", uv);
                }
            }
            ImageIO.write(image, "png", new File(assets, "textures/block/" + texture + ".png"));
            SIZES.put(texture, size);
            return;
        }
    }

    static String trim(double d) { return d == Math.rint(d) ? "" + (long) d : "" + d; }

    static String key(JsonObject faces) {
        JsonObject f = faces.has("north") ? faces.getAsJsonObject("north") : faces.entrySet().iterator().next().getValue().getAsJsonObject();
        JsonArray uv = f.getAsJsonArray("uv");
        return trim(uv.get(0).getAsDouble()) + "," + trim(uv.get(1).getAsDouble());
    }

    public static void main(String[] args) throws Exception {
        assets = new File(args[0], "src/main/resources/assets/switchgear");
        Path shapes = Path.of(args[0], "tools", "govde");
        Map<Path, JsonObject> models = new LinkedHashMap<>();
        List<Path> files;
        try (var walk = Files.walk(shapes)) { files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList(); }
        for (Path file : files) {
            JsonObject model = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String id = file.getFileName().toString().replace(".json", "");
            if (!model.has("elements") || id.contains("phase_motor") || id.matches("transformer_\\d\\d\\d_.*|smps_.*|coil|grille")) continue;
            JsonObject textures = model.getAsJsonObject("textures");
            List<Part> parts = new ArrayList<>();
            JsonArray result = new JsonArray();
            for (JsonElement el : model.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject(), faces = e.getAsJsonObject("faces");
                String ref = faces.entrySet().iterator().next().getValue().getAsJsonObject().get("texture").getAsString().substring(1);
                String texture = textures.get(ref).getAsString().replace("switchgear:block/", "");
                String key = key(faces);
                if (texture.equals(id)) makeRoom(id, key, e);
                result.add(e);
                Paint paint = material(id, texture, key, e);
                parts.add(new Part(e, texture, paint));
            }
            List<Part> more = new ArrayList<>();
            details(id, more);
            for (Part p : more) result.add(p.json);
            parts.addAll(more);
            JsonObject names = new JsonObject();
            for (Part p : parts) {
                for (var f : p.json.getAsJsonObject("faces").entrySet()) f.getValue().getAsJsonObject().addProperty("texture", "#" + p.texture);
                names.addProperty(p.texture, "switchgear:block/" + p.texture);
                bake(id, p);
            }
            names.add("particle", textures.get("particle"));
            model.add("textures", names);
            model.add("elements", result);
            models.put(shapes.relativize(file), model);
        }
        motors(shapes, models);
        rails(shapes, models);
        extras(shapes, models);
        for (var sheet : SHEETS.entrySet()) pack(sheet.getKey(), sheet.getValue().values());
        for (var m : models.entrySet())
            Files.writeString(assets.toPath().resolve("models").resolve(m.getKey()), new Gson().toJson(m.getValue()), StandardCharsets.UTF_8);

        Files.deleteIfExists(assets.toPath().resolve("textures/block/earth_terminal.png"));
        items(new File(args[1], "assets/electroenergetics/textures/item"));
        System.out.println(models.size() + " models, " + SHEETS.size() + " textures " + new TreeMap<>(SIZES));
    }

    // ---- flat items

    static void items(File theirs) throws Exception {
        int[] cores = {0x6b4329, 0x353438, 0xa4a2a2, 0x395ca1, 0xd1c62c};
        // The cable and its spool are the heavily insulated wire of Electro Energetics (MIT) with five cores in it.
        for (String[] pair : new String[][]{{"heavily_insulated_wire", "five_core_cable"}, {"heavily_insulated_wire_spool", "five_core_cable_spool"}}) {
            BufferedImage in = ImageIO.read(new File(theirs, pair[0] + ".png"));
            BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
            int n = 0;
            for (int y = 0; y < in.getHeight(); y++)
                for (int x = 0; x < in.getWidth(); x++) {
                    int c = in.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255;
                    boolean tip = pair[0].endsWith("spool") ? x < 5 && y < 5 : x > 8 && y < 6;
                    out.setRGB(x, y, c >>> 24 > 0 && tip && r > g * 1.35 && r > 70 ? 0xff000000 | cores[n++ % 5] : c);
                }
            ImageIO.write(out, "png", new File(assets, "textures/item/" + pair[1] + ".png"));
        }
        // The spool of the copper bus is that of the iron one, and its bare metal is copper.
        BufferedImage iron = ImageIO.read(new File(theirs, "iron_bus_spool.png")), bus = new BufferedImage(iron.getWidth(), iron.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < iron.getHeight(); y++)
            for (int x = 0; x < iron.getWidth(); x++) {
                int c = iron.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                boolean metal = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 26;
                bus.setRGB(x, y, c >>> 24 > 0 && metal ? 0xff000000 | tone(COPPER, Math.min(1, (r + g + b) / 600d)) : c);
            }
        ImageIO.write(bus, "png", new File(assets, "textures/item/copper_bus_spool.png"));
        // The three phase source is the creative battery with other signs.
        File blocks = new File(theirs.getParentFile(), "block");
        BufferedImage side = ImageIO.read(new File(blocks, "creative_battery_side.png"));
        BufferedImage frame = ImageIO.read(new File(blocks, "creative_battery_positive.png"));
        BufferedImage sign = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), top = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        // "3~"
        String[] glyphs = {"###........", "..#........", "###..##...#", "..#.#..#..#", "###.#...##."};
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int c = side.getRGB(x, y);
                // Without the plate in the middle, so that the sign is readable.
                if (x >= 5 && x <= 10 && y >= 5 && y <= 10) c = side.getRGB(x < 8 ? 2 + (x - 5) % 2 : 12 + (x - 8) % 2, y);
                int gx = x - 3, gy = y - 5;
                if (gy >= 0 && gy < 5 && gx >= 0 && gx < 11 && glyphs[gy].charAt(gx) == (char) 35) c = 0xff2e1430;
                sign.setRGB(x, y, c);
                boolean inside = x >= 2 && x < 14 && y >= 2 && y < 14;
                top.setRGB(x, y, !inside ? frame.getRGB(x, y) : (x + y) % 2 == 0 ? 0xff10101c : 0xff1c1c2c);
            }
        // Seen from above with north at the top, x grows to the right.
        int[][] studs = {{12, 5}, {8, 5}, {4, 5}, {10, 11}, {6, 11}};
        int[] rings = {0xff7a4a30, 0xff5c5c64, 0xffa4a2a2, 0xff395ca1, 0xff5f9a34};
        for (int i = 0; i < 5; i++)
            for (int dx = -2; dx < 2; dx++)
                for (int dy = -2; dy < 2; dy++) {
                    boolean middle = dx >= -1 && dx < 1 && dy >= -1 && dy < 1;
                    if (!middle && (dx == -2 || dx == 1) && (dy == -2 || dy == 1)) continue;
                    top.setRGB(studs[i][0] + dx, studs[i][1] + dy, !middle ? rings[i] : dx == -1 && dy == -1 ? 0xffe0e0e0 : dx + dy == -1 ? 0xffb4b4b4 : 0xff808080);
                }
        ImageIO.write(sign, "png", new File(assets, "textures/block/creative_three_phase_source_side.png"));
        ImageIO.write(top, "png", new File(assets, "textures/block/creative_three_phase_source_top.png"));

        Object[][] links = {{"fuse_link_63a", BLUE}, {"fuse_link_100a", ORANGE}, {"fuse_link_160a", RED}};
        for (Object[] link : links) {
            int[] band = (int[]) link[1];
            BufferedImage out = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 1; y < 15; y++)
                for (int x = 4; x < 12; x++) {
                    boolean blade = y < 3 || y > 12;
                    if (blade && (x < 6 || x > 9)) continue;
                    if ((y == 3 || y == 12) && (x == 4 || x == 11)) continue;
                    double t = x == 4 || x == 11 || blade && (x == 6 || x == 9) ? 0.1 : x < 7 ? 1 : x < 9 ? 0.75 : 0.5;
                    int[] ramp = blade || y < 5 || y > 10 ? COPPER : y == 7 || y == 8 ? band : WHITE;
                    out.setRGB(x, y, 0xff000000 | tone(ramp, y == 12 ? t - 0.25 : t));
                }
            ImageIO.write(out, "png", new File(assets, "textures/block/" + link[0] + ".png"));
        }
    }
}
