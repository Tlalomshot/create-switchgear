package com.switchgear.wiretag;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The same number at both ends of a wire. */
public record WireTag(InWorldNodeConnection wire, String text, boolean yellow) {
    public static final int LONGEST = 4;
    public static final Codec<WireTag> CODEC = RecordCodecBuilder.create(i -> i.group(
            InWorldNodeConnection.CODEC.fieldOf("wire").forGetter(WireTag::wire),
            Codec.STRING.fieldOf("text").forGetter(WireTag::text),
            Codec.BOOL.fieldOf("yellow").forGetter(WireTag::yellow)).apply(i, WireTag::new));
    public static final StreamCodec<ByteBuf, WireTag> STREAM_CODEC = StreamCodec.composite(
            InWorldNodeConnection.STREAM_CODEC, WireTag::wire, ByteBufCodecs.stringUtf8(16), WireTag::text, ByteBufCodecs.BOOL, WireTag::yellow, WireTag::new);

    /** @return what may be written on a tag, at most four characters, or "1" if nothing is left */
    public static String clean(String text) {
        String clean = text.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9+\\-./]", "");
        clean = clean.substring(0, Math.min(LONGEST, clean.length()));
        return clean.isEmpty() ? "1" : clean;
    }

    /** The number at its end grows by one, and what is before it stays. */
    public static String next(String text) {
        int digits = text.length();
        while (digits > 0 && Character.isDigit(text.charAt(digits - 1)))
            digits--;
        if (digits == text.length())
            return text;
        String number = Integer.toString(Integer.parseInt(text.substring(digits)) + 1);
        // 09 is followed by 10, and 01 by 02.
        String next = text.substring(0, digits) + "0".repeat(Math.max(0, text.length() - digits - number.length())) + number;
        return next.length() > LONGEST ? text.substring(0, digits) + "1" : next;
    }
}