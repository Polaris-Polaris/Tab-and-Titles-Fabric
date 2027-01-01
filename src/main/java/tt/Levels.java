package tt;

import java.nio.file.*;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import tt.Config.Title;
import tt.Config.Condition;

/** One title, one ownership record. Levels are a view of its existing counter. */
final class Levels {
    String source="";
    boolean notify, progressBar;
    List<Tier> tiers=List.of();
    private transient Condition counter;
    static final class Tier {
        long at=-1;
        String name="", icon="", effect="";
        List<String> colors=List.of();
        Boolean glint;
    }
    private static final class Overrides { Map<String,Levels> titles=Map.of(); }

    static void bind(Path dir,Config cfg) throws Exception {
        Path path=dir.resolve("levels.yml");
        if (Files.exists(path)) {
            for (var entry:Config.read(path,Overrides.class).titles.entrySet()) {
                Title t=cfg.titles.get(entry.getKey());
                if (t==null || t.original==null || !t.original.progress() || entry.getValue()==null)
                    throw new IllegalArgumentException("levels.yml · 未找到旧累计称号 "+entry.getKey());
                t.levels=entry.getValue();
            }
        }
        for (var t:cfg.titles.values()) if (t.levels!=null) {
            try { t.levels.validate(t); }
            catch(RuntimeException e){throw new IllegalArgumentException(t.id+" · levels · "+e.getMessage(),e);}
            if (t.levels.notify || !t.levelSound.isEmpty()) cfg.levelNotices.add(t);
        }
    }

    private void validate(Title t) {
        if (tiers.isEmpty()) throw new IllegalArgumentException("至少添加一个等级");
        if (t.original==null) {
            counter=find(t.conditions);
            if (counter==null) throw new IllegalArgumentException("累计条件不存在 "+source);
        } else if (!source.isEmpty() || tiers.size()!=t.original.tiers().size())
            throw new IllegalArgumentException("旧称号沿用原档位");
        long last=-1;
        for (int i=0;i<tiers.size();i++) {
            Tier tier=tiers.get(i);
            if (tier.at<=last || t.original!=null && tier.at!=t.original.tiers().get(i).at())
                throw new IllegalArgumentException("等级门槛应非负且递增，旧称号需匹配原档位");
            last=tier.at;
            if (!tier.icon.isEmpty()) {
                var key=Identifier.parse(tier.icon);
                if (key.toString().equals("minecraft:air")) throw new IllegalArgumentException("无效图标");
            }
            if (tier.name.length()>128 || !tier.effect.isEmpty() && !Config.EFFECTS.contains(tier.effect))
                throw new IllegalArgumentException("无效等级名称或特效");
            for (String c:tier.colors) if (!c.matches("#[0-9a-fA-F]{6}"))
                throw new IllegalArgumentException("无效等级颜色 "+c);
        }
    }

    private Condition find(List<Condition> conditions) {
        for (var c:conditions) {
            if (Set.of("ALL","ANY","COUNT").contains(c.type())) {
                var nested=find(c.children());
                if (nested!=null) return nested;
            } else if (!Set.of("MANUAL","ADVANCEMENT","TITLE").contains(c.type())
                    && source.equals(c.type()+":"+Objects.toString(c.id(),"*"))) return c;
        }
        return null;
    }

    long value(Progress p,Title t) {
        return t.original==null ? Campaign.value(p,t,counter) : t.original.raw(p.player);
    }
    int index(long value) {
        int low=0,high=tiers.size();
        while(low<high) {
            int mid=(low+high)>>>1;
            if(tiers.get(mid).at<=value) low=mid+1; else high=mid;
        }
        return low-1;
    }
    int index(Progress p,Title t) {return index(value(p,t));}
    static Tier current(Progress p,Title t) {
        if (t.levels==null || !p.available(t)) return null;
        int i=t.levels.index(p,t);
        return i<0 ? null : t.levels.tiers.get(i);
    }
    static String name(Progress p,Title t) {
        Tier tier=current(p,t);
        return tier==null || tier.name.isEmpty() ? t.name : tier.name;
    }
    void describe(List<Component> lines,Progress p,Title t,boolean zh) {
        long raw=value(p,t);
        int i=index(raw);
        boolean max=i+1==tiers.size();
        String label=(zh?"等级 ":"Level ")+(i+1)+" / "+tiers.size();
        if (max) label+=zh?"  ·  已满级":"  ·  Max";
        lines.add(Component.literal(label).withColor(0xFFDA90));
        if (!progressBar) return;
        long from=i<0?0:tiers.get(i).at;
        long to=max?from:tiers.get(i+1).at;
        int percent=max?100:(int)Math.clamp(100.0*(raw-from)/(to-from),0,99);
        int n=percent/10;
        lines.add(Component.literal("■".repeat(n)+"□".repeat(10-n)+"  "+percent+"%").withColor(0x80DDC0));
        if (!max) {
            long divisor=t.original==null?1:Math.max(1,t.original.divisor());
            String unit=t.original==null?"":zh?t.original.unit():switch(t.original.stat()){
                case "WALK_CM" -> " km"; case "PLAY_TICKS" -> " h"; default -> "";
            };
            lines.add(Component.literal((zh?"距下一级还差 ":"Remaining ")+Math.ceilDiv(to-raw,divisor)+unit).withColor(0xC2CDDD));
        }
    }

    // Session baselines prevent login, reload or a first grant from replaying upgrades.
    static final class Notices {
        private final Map<UUID,Map<String,Integer>> seen=new HashMap<>();
        void clear(){seen.clear();}
        void remove(UUID id){seen.remove(id);}
        int update(Titles mod,Progress p) {
            if (mod.config.levelNotices.isEmpty()) return 0;
            var old=seen.computeIfAbsent(p.player.getUUID(),k->new HashMap<>());
            int count=0;
            for (var t:mod.config.levelNotices) {
                if (!p.available(t)) {old.remove(t.id);continue;}
                int level=t.levels.index(p,t);
                Integer previous=old.put(t.id,level);
                if (previous!=null && level>previous) {
                    Campaign.sound(p.player,t.levelSound);
                    if (!t.levels.notify || !DisplayRules.show(mod,p.player,DisplayRules.NOTICES))continue;
                    boolean zh=mod.chinese(p.player);
                    String name=name(p,t);
                    p.player.sendSystemMessage(Component.literal(zh?"称号升级 · 「"+name+"」已升至 "+(level+1)+" 级":
                        "Title upgraded · "+name+" · Level "+(level+1)).withColor(0x80DDC0));
                    count++;
                }
            }
            return count;
        }
    }
}
