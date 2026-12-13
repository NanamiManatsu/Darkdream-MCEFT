package io.github.nanamimanatsu.mceft;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;

@Mod(Mceft.ID)
public final class Mceft {
    public static final String ID = "mceft";

    public Mceft() {
        LogUtils.getLogger().info("MCEFT initialized");
    }
}
