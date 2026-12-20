package nl.timon.autopilot;

import net.minecraft.core.BlockPos;
import java.util.List;

interface Walker {
    boolean busy();
    void begin(List<BlockPos> targets);
    boolean running();
    void stop();
}
