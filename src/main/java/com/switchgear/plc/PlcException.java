package com.switchgear.plc;

import net.minecraft.network.chat.Component;

/** A mistake in a program, with the line it is on. */
public class PlcException extends Exception {
    public final int line;
    public final String key;
    public final String detail;

    public PlcException(int line, String key, String detail) {
        super("line " + line + ": " + key + " " + detail);
        this.line = line;
        this.key = key;
        this.detail = detail;
    }

    public Component describe() {
        return Component.translatable("switchgear.plc.error", line, Component.translatable("switchgear.plc.error." + key, detail));
    }
}