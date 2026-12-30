package com.switchgear.compat;

import net.neoforged.fml.loading.LoadingModList;

import java.nio.file.Files;

/** Which Electro Energetics is installed. This is needed before its classes may be loaded, so it only looks for a file. */
public final class CeeVersion {
    /** 1.2, which has a new simulation, instead of 1.1 */
    public static final boolean NEW = !Files.exists(LoadingModList.get().getModFileById("electroenergetics").getFile()
            .findResource("com", "george_vi", "electroenergetics", "simulation", "WrappedIndexedNode.class"));

    private CeeVersion() {
    }
}