package tt.mixin;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.stats.*;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tt.StatIndex;
import tt.Titles;

@Mixin(StatsCounter.class)
abstract class StatAccess implements StatIndex.Source {
    @Shadow @Final protected Object2IntMap<Stat<?>> stats;
    @Unique private StatIndex ttIndex;

    @Override public StatIndex ttIndex() {
        if (ttIndex == null) {
            ttIndex = new StatIndex();
            synchronized (stats) {
                for (var entry : stats.object2IntEntrySet()) ttIndex.update(entry.getKey(),entry.getIntValue());
            }
        }
        return ttIndex;
    }

    @Inject(method="setValue",at=@At("HEAD"))
    private void trackShadow(Player player,Stat<?> stat,int amount,CallbackInfo ci) {
        if (Titles.active!=null && player instanceof net.minecraft.server.level.ServerPlayer p && Titles.bot(p))
            Titles.active.excludeBotStat(p,stat,(long)amount-stats.getInt(stat));
    }

    @Inject(method="setValue",at=@At("RETURN"))
    private void updateIndex(Player player, Stat<?> stat, int amount, CallbackInfo ci) {
        var mod=Titles.active;
        if (mod!=null && mod.tracksStats() && player instanceof net.minecraft.server.level.ServerPlayer p && !Titles.bot(p)) {
            var keys=ttIndex().update(stat,amount);
            mod.queue(p,keys.item());
            mod.queue(p,keys.total());
        } else if (ttIndex!=null) ttIndex.update(stat,amount);
    }
}

