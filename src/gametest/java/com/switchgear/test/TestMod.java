package com.switchgear.test;

import net.neoforged.fml.common.Mod;

/** The tests are in three groups, so that three servers can run them at the same time. */
@Mod(TestMod.ID)
public class TestMod {
    public static final String ID = "switchgear_test";
    public static final String FIRST = "switchgear_first";
    public static final String SECOND = "switchgear_second";
    /** With eight samples per tick. */
    public static final String MICRO = "switchgear_micro";
}