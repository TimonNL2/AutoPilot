package nl.timon.autopilot;

import baritone.api.*;
import baritone.api.pathing.goals.*;
import java.util.*;
import net.minecraft.core.BlockPos;

/** Optional integration, linked only when the matching Baritone mod is loaded. */
final class BaritoneWalker implements Walker {
    private IBaritone bar() { return BaritoneAPI.getProvider().getPrimaryBaritone(); }
    private final List<Runnable> restore = new ArrayList<>();
    private Goal goal;
    private <T> void temporarily(Settings.Setting<T> setting,T v) {
        T saved=setting.value;
        restore.add(()->setting.value=saved);
        setting.value=v;
    }
    @Override public boolean busy() {
        IBaritone b=bar();
        return b.getPathingBehavior().hasPath() || b.getPathingBehavior().getInProgress().isPresent()
            || b.getBuilderProcess().isActive() || b.getMineProcess().isActive() || b.getCustomGoalProcess().isActive()
            || b.getFarmProcess().isActive() || b.getFollowProcess().isActive() || b.getExploreProcess().isActive()
            || b.getGetToBlockProcess().isActive() || b.getElytraProcess().isActive();
    }
    @Override public void begin(List<BlockPos> targets) {
        if (busy() || goal!=null) throw new IllegalStateException("Baritone is al bezig. Stop de andere taak eerst.");
        Settings s=BaritoneAPI.getSettings();
        temporarily(s.allowBreak,false);
        temporarily(s.allowBreakAnyway,List.of());
        temporarily(s.allowPlace,false);
        temporarily(s.allowParkour,false);
        temporarily(s.allowWaterBucketFall,false);
        temporarily(s.allowInventory,false);
        temporarily(s.allowParkourPlace,false);
        temporarily(s.maxFallHeightNoWater,2);
        temporarily(s.disconnectOnArrival,false);
        goal=targets.size()==1 ? new GoalBlock(targets.getFirst())
            : new GoalComposite(targets.stream().map(GoalBlock::new).toArray(Goal[]::new));
        bar().getCustomGoalProcess().setGoalAndPath(goal);
    }
    @Override public boolean running() {
        return goal!=null && bar().getCustomGoalProcess().isActive() && bar().getCustomGoalProcess().getGoal()==goal;
    }
    @Override public void stop() {
        try {
            if(goal!=null) {
                IBaritone b=bar();
                b.getPathingBehavior().cancelEverything();
                b.getInputOverrideHandler().clearAllKeys();
            }
        } finally {
            goal=null;
            restore.forEach(Runnable::run);
            restore.clear();
        }
    }
}
