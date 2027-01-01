package tt;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.stats.Stat;

public final class StatIndex {
    public interface Source { StatIndex ttIndex(); }
    public record Keys(String item, String total) {}
    private final Map<Stat<?>, Keys> keys = new HashMap<>();
    final Map<String, Long> values = new HashMap<>();

    private static <T> Keys keysFor(Stat<T> stat) {
        var type = stat.getType();
        String kind = BuiltInRegistries.STAT_TYPE.getKey(type).getPath();
        return new Keys(kind+"/"+type.getRegistry().getKey(stat.getValue()),kind+"/*");
    }

    public void exclude(Stat<?> stat,long delta,Map<String,Long> offsets) {
        Keys key=keys.computeIfAbsent(stat,StatIndex::keysFor);
        long old=offsets.getOrDefault(key.item(),0L);
        long change=delta<0 ? -old : delta;
        offsets.put(key.item(),old+change);
        offsets.merge(key.total(),change,Long::sum);
    }

    public Keys update(Stat<?> stat,int amount) {
        Keys key = keys.computeIfAbsent(stat,StatIndex::keysFor);
        Long previous = values.put(key.item(),(long)amount);
        values.merge(key.total(),amount-(previous==null ? 0L : previous),Long::sum);
        return key;
    }
}
