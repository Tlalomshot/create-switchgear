package com.switchgear.plc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A small language of logic equations that run from top to bottom in every tick.
 * <pre>
 * Q1 = (I1 OR Q1) AND NOT I2    # start-stop
 * T1 = TON(Q1, 3)               # on delay in seconds, also TOF and TP
 * C1 = CTU(RISE(I3), I2, 5)     # count, reset, limit
 * Q2 = T1 AND NOT C1
 * </pre>
 * H1 to H4 are the keys of an operator panel. A comment like "# H1: START" gives a key or a counter its name there.
 * The operators have Turkish names too: VE, VEYA, DEGIL.
 */
public final class PlcProgram {
    /** Three of its own and three for each of two expansion modules. */
    public static final int INPUTS = 9;
    public static final int OUTPUTS = 9;
    public static final int OWN = 3;
    public static final int KEYS = 4;
    private static final char[] GROUPS = {'I', 'Q', 'H', 'M', 'T', 'C'};
    private static final int NAME_LENGTH = 10;
    private static final Pattern NAME = Pattern.compile("\\b([HC])([1-8])\\s*:\\s*([^,;]+)");
    public static final int MARKERS = 8;
    public static final int MAX_LENGTH = 2000;
    private static final int MAX_LINES = 60;
    private static final int MAX_DEPTH = 40;
    static final Pattern TOKEN = Pattern.compile("\\s*(\\d+(?:\\.\\d+)?|[A-Z_][A-Z_0-9]*|[()=,!&|^])");
    private static final Pattern VARIABLE = Pattern.compile("([IQMTCH])(\\d)");

    /** Values that live from one tick to the next. */
    public static final class State {
        public final boolean[] inputs = new boolean[INPUTS];
        public final boolean[] outputs = new boolean[OUTPUTS];
        /** Of an operator panel. Not saved, like the inputs. */
        public final boolean[] keys = new boolean[KEYS];
        final boolean[] markers = new boolean[MARKERS];
        final boolean[] timers = new boolean[MARKERS];
        final boolean[] counters = new boolean[MARKERS];
        final int[] ticks = new int[MARKERS];
        final int[] counts = new int[MARKERS];
        final boolean[] timerInputs = new boolean[MARKERS];
        final boolean[] counterInputs = new boolean[MARKERS];
        /** Memory of RISE and FALL, in the order of the program. */
        private boolean[] edges = new boolean[0];

        private boolean[] group(char name) {
            return switch (name) {
                case 'I' -> inputs;
                case 'Q' -> outputs;
                case 'H' -> keys;
                case 'M' -> markers;
                case 'T' -> timers;
                default -> counters;
            };
        }

        /** @param number counted from 1, like in the program */
        public boolean get(char name, int number) {
            return group(name)[number - 1];
        }

        /** [ticks] of a timer */
        public int ticks(int number) {
            return ticks[number - 1];
        }

        public int count(int number) {
            return counts[number - 1];
        }

        /** Everything that the window of the program shows. */
        List<Integer> live() {
            List<Integer> out = new ArrayList<>();
            for (char name : GROUPS)
                for (boolean value : group(name))
                    out.add(value ? 1 : 0);
            for (int i = 0; i < MARKERS; i++) {
                out.add(ticks[i]);
                out.add(counts[i]);
            }
            return out;
        }

        public void showLive(List<Integer> values) {
            var next = values.iterator();
            for (char name : GROUPS) {
                boolean[] group = group(name);
                for (int i = 0; i < group.length && next.hasNext(); i++)
                    group[i] = next.next() != 0;
            }
            for (int i = 0; i < MARKERS; i++) {
                ticks[i] = next.hasNext() ? next.next() : 0;
                counts[i] = next.hasNext() ? next.next() : 0;
            }
        }

        private boolean[][] flags() {
            return new boolean[][]{outputs, markers, timers, counters, timerInputs, counterInputs, edges};
        }

        /** All values in a row, to be saved. */
        public int[] pack() {
            List<Integer> out = new ArrayList<>();
            out.add(edges.length);
            for (boolean[] group : flags())
                for (boolean value : group)
                    out.add(value ? 1 : 0);
            for (int value : ticks)
                out.add(value);
            for (int value : counts)
                out.add(value);
            return out.stream().mapToInt(Integer::intValue).toArray();
        }

        public void unpack(int[] data) {
            if (data.length == 0 || data[0] < 0 || data[0] > MAX_LENGTH)
                return;
            boolean[] previous = edges;
            edges = new boolean[data[0]];
            int size = 1 + 2 * MARKERS;
            for (boolean[] group : flags())
                size += group.length;
            // Before there were expansion modules, only three outputs were saved.
            int savedOutputs = data.length == size - (OUTPUTS - OWN) ? OWN : OUTPUTS;
            if (data.length != size && savedOutputs == OUTPUTS) {
                edges = previous;
                return;
            }
            int i = 1;
            for (boolean[] group : flags())
                for (int n = 0; n < group.length; n++)
                    group[n] = (group != outputs || n < savedOutputs) && data[i++] != 0;
            for (int n = 0; n < MARKERS; n++)
                ticks[n] = data[i++];
            for (int n = 0; n < MARKERS; n++)
                counts[n] = data[i++];
        }
    }

    private interface Expression {
        boolean get(State state);
    }

    private interface Statement {
        void run(State state);
    }

    private final List<Statement> statements = new ArrayList<>();
    private int edgeCount;
    /** For an operator panel: the keys as bits, limits of the timers in ticks and of the counters, 0 for unused ones, and names. */
    int usedKeys;
    final int[] timerLimits = new int[MARKERS];
    final int[] counterLimits = new int[MARKERS];
    final String[] keyNames = new String[KEYS];
    final String[] counterNames = new String[MARKERS];

    // The parser of the current line.
    private final List<String> tokens = new ArrayList<>();
    private int position;
    private int line;
    private int depth;

    private PlcProgram() {
    }

    public static PlcProgram compile(String source) throws PlcException {
        PlcProgram program = new PlcProgram();
        if (source.length() > MAX_LENGTH)
            throw new PlcException(1, "too_long", Integer.toString(MAX_LENGTH));
        String[] lines = source.split("\n", -1);
        if (lines.length > MAX_LINES)
            throw new PlcException(MAX_LINES + 1, "too_long", Integer.toString(MAX_LINES));
        for (int i = 0; i < lines.length; i++) {
            program.line = i + 1;
            program.readNames(lines[i]);
            program.parseLine(normalize(lines[i]));
        }
        return program;
    }

    private void readNames(String text) {
        int comment = text.indexOf('#');
        if (comment < 0)
            return;
        Matcher matcher = NAME.matcher(text.substring(comment));
        while (matcher.find()) {
            String[] names = matcher.group(1).equals("H") ? keyNames : counterNames;
            int index = matcher.group(2).charAt(0) - '1';
            String name = matcher.group(3).strip();
            if (index < names.length && !name.isEmpty())
                names[index] = name.substring(0, Math.min(NAME_LENGTH, name.length()));
        }
    }

    /** Upper case without comments and Turkish letters. */
    static String normalize(String text) {
        int comment = text.indexOf('#');
        if (comment >= 0)
            text = text.substring(0, comment);
        return text.replace('ı', 'i').replace('İ', 'I').replace('ğ', 'g').replace('Ğ', 'G').toUpperCase(Locale.ROOT).strip();
    }

    public void run(State state) {
        if (state.edges.length != edgeCount)
            state.edges = new boolean[edgeCount];
        for (Statement statement : statements)
            statement.run(state);
    }

    private PlcException error(String key, String detail) {
        return new PlcException(line, key, detail);
    }

    private void parseLine(String text) throws PlcException {
        if (text.isEmpty())
            return;
        tokens.clear();
        position = 0;
        depth = 0;
        Matcher matcher = TOKEN.matcher(text);
        int end = 0;
        while (end < text.length()) {
            if (!matcher.find(end) || matcher.start() != end)
                throw error("character", text.substring(end).strip().substring(0, 1));
            tokens.add(matcher.group(1));
            end = matcher.end();
        }

        String target = next();
        Matcher variable = VARIABLE.matcher(target);
        if (!variable.matches())
            throw error("target", target);
        char name = variable.group(1).charAt(0);
        int index = index(name, target);
        if (name == 'I' || name == 'H')
            throw error("input", target);
        expect("=");
        switch (name) {
            case 'T' -> parseTimer(index);
            case 'C' -> parseCounter(index);
            default -> {
                Expression value = parseOr();
                statements.add(s -> s.group(name)[index] = value.get(s));
            }
        }
        if (position < tokens.size())
            throw error("unexpected", tokens.get(position));
    }

    private void parseTimer(int index) throws PlcException {
        String kind = next();
        if (!kind.equals("TON") && !kind.equals("TOF") && !kind.equals("TP"))
            throw error("timer", kind);
        expect("(");
        Expression input = parseOr();
        expect(",");
        int time = Math.max(1, (int) Math.round(number(3600) * 20));
        expect(")");
        timerLimits[index] = time;
        statements.add(s -> {
            boolean in = input.get(s);
            boolean rising = in && !s.timerInputs[index];
            boolean falling = !in && s.timerInputs[index];
            s.timerInputs[index] = in;
            switch (kind) {
                case "TON" -> {
                    s.ticks[index] = in ? Math.min(time, s.ticks[index] + 1) : 0;
                    s.timers[index] = in && s.ticks[index] >= time;
                }
                case "TOF" -> {
                    if (in || falling)
                        s.ticks[index] = in ? time : time - 1;
                    else
                        s.ticks[index] = Math.max(0, s.ticks[index] - 1);
                    s.timers[index] = s.ticks[index] > 0;
                }
                default -> {
                    if (rising && s.ticks[index] == 0)
                        s.ticks[index] = time;
                    else if (s.ticks[index] > 0)
                        s.ticks[index]--;
                    s.timers[index] = s.ticks[index] > 0;
                }
            }
        });
    }

    private void parseCounter(int index) throws PlcException {
        String kind = next();
        if (!kind.equals("CTU"))
            throw error("counter", kind);
        expect("(");
        Expression input = parseOr();
        expect(",");
        Expression reset = parseOr();
        expect(",");
        int limit = (int) Math.round(number(1_000_000));
        expect(")");
        counterLimits[index] = Math.max(1, limit);
        statements.add(s -> {
            boolean in = input.get(s);
            if (reset.get(s))
                s.counts[index] = 0;
            else if (in && !s.counterInputs[index] && s.counts[index] < limit)
                s.counts[index]++;
            s.counterInputs[index] = in;
            s.counters[index] = s.counts[index] >= limit;
        });
    }

    private double number(double max) throws PlcException {
        String token = next();
        if (!Character.isDigit(token.charAt(0)) || token.length() > 12)
            throw error("number", token);
        double value = Double.parseDouble(token);
        if (value > max)
            throw error("number", token);
        return value;
    }

    private Expression parseOr() throws PlcException {
        if (++depth > MAX_DEPTH)
            throw error("too_deep", "");
        Expression left = parseXor();
        while (accept("OR", "VEYA", "|")) {
            Expression a = left;
            Expression b = parseXor();
            left = s -> a.get(s) | b.get(s);
        }
        depth--;
        return left;
    }

    private Expression parseXor() throws PlcException {
        Expression left = parseAnd();
        while (accept("XOR", "^")) {
            Expression a = left;
            Expression b = parseAnd();
            left = s -> a.get(s) ^ b.get(s);
        }
        return left;
    }

    private Expression parseAnd() throws PlcException {
        Expression left = parseUnary();
        while (accept("AND", "VE", "&")) {
            Expression a = left;
            Expression b = parseUnary();
            // Not short-circuited: RISE and FALL have to see every tick.
            left = s -> a.get(s) & b.get(s);
        }
        return left;
    }

    private Expression parseUnary() throws PlcException {
        boolean invert = false;
        while (accept("NOT", "DEGIL", "!"))
            invert = !invert;
        Expression value = parsePrimary();
        return invert ? s -> !value.get(s) : value;
    }

    private Expression parsePrimary() throws PlcException {
        String token = next();
        switch (token) {
            case "(" -> {
                Expression value = parseOr();
                expect(")");
                return value;
            }
            case "0" -> {
                return s -> false;
            }
            case "1" -> {
                return s -> true;
            }
            case "RISE", "FALL" -> {
                expect("(");
                Expression value = parseOr();
                expect(")");
                int memory = edgeCount++;
                boolean rise = token.equals("RISE");
                return s -> {
                    boolean now = value.get(s);
                    boolean before = s.edges[memory];
                    s.edges[memory] = now;
                    return now != before && now == rise;
                };
            }
            default -> {
                Matcher variable = VARIABLE.matcher(token);
                if (!variable.matches())
                    throw error("unexpected", token);
                char name = variable.group(1).charAt(0);
                int index = index(name, token);
                if (name == 'H')
                    usedKeys |= 1 << index;
                return s -> s.group(name)[index];
            }
        }
    }

    /** How many there are of a kind of address. */
    public static int size(char name) {
        return name == 'I' ? INPUTS : name == 'Q' ? OUTPUTS : name == 'H' ? KEYS : MARKERS;
    }

    private int index(char name, String token) throws PlcException {
        int index = token.charAt(1) - '1';
        if (index < 0 || index >= size(name))
            throw error("range", token);
        return index;
    }

    private boolean accept(String... names) {
        if (position < tokens.size())
            for (String name : names)
                if (tokens.get(position).equals(name)) {
                    position++;
                    return true;
                }
        return false;
    }

    private void expect(String token) throws PlcException {
        if (!accept(token))
            throw error("expected", token);
    }

    private String next() throws PlcException {
        if (position >= tokens.size())
            throw error("incomplete", "");
        return tokens.get(position++);
    }
}