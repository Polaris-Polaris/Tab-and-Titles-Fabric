package tt;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;

/** One private vanilla event per tracking viewer, never registered as a global boss. */
final class BossProgress {
    private static final Map<String,Integer> PALETTE=Map.of("pink",0xFF70B5,"blue",0x466AFF,
        "red",0xEF4141,"green",0x64DC40,"yellow",0xFFDD40,"purple",0xA45AEA,"white",0xFFFFFF);
    static boolean valid(String color){return color!=null && (PALETTE.containsKey(color) || color.equals("rarity") || color.equals("dynamic"));}
    private final Map<UUID,TrackingBar.Sample> last=new HashMap<>();
    private final Map<UUID,ServerBossEvent> active=new HashMap<>();
    private final Map<UUID,Integer> expiry=new HashMap<>();
    private int nextExpiry;
    private final Map<String,BossBarColor> rarityColors=new HashMap<>();
    boolean empty(){return last.isEmpty() && active.isEmpty() && expiry.isEmpty();}
    ServerBossEvent get(UUID id){return active.get(id);}
    private void hide(UUID id){
        var event=active.remove(id);
        if(event!=null)event.removeAllPlayers();
        expiry.remove(id);
    }
    void remove(UUID id){last.remove(id);hide(id);}
    void clear(){
        active.values().forEach(ServerBossEvent::removeAllPlayers);
        last.clear();active.clear();expiry.clear();rarityColors.clear();
    }
    void expire(int tick){
        if(expiry.isEmpty() || tick-nextExpiry<0)return;
        int nextDelay=Integer.MAX_VALUE;
        for(var it=expiry.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            if(tick-entry.getValue()>=0){
                it.remove();
                active.remove(entry.getKey()).removeAllPlayers();
            }else nextDelay=Math.min(nextDelay,entry.getValue()-tick);
        }
        nextExpiry=tick+nextDelay;
    }
    private static int distance(int a,int b){
        int r=(a>>16&255)-(b>>16&255),g=(a>>8&255)-(b>>8&255),v=(a&255)-(b&255);
        return r*r+g*g+v*v;
    }
    private BossBarColor color(Config cfg,Config.Title title,float value){
        var opts=cfg.features.bossBar;
        String color=opts.colors.getOrDefault(title.id,opts.color);
        if(color.equals("dynamic"))color=value<0.35f?"red":value<0.8f?"yellow":"green";
        if(color.equals("rarity")){
            var cached=rarityColors.get(title.rarity);
            if(cached!=null)return cached;
            int rgb=Integer.decode(cfg.rarities.get(title.rarity).colors().getFirst());
            color=PALETTE.entrySet().stream().min(Comparator.comparingInt(e->distance(e.getValue(),rgb))).orElseThrow().getKey();
            var chosen=BossBarColor.valueOf(color.toUpperCase(Locale.ROOT));
            rarityColors.put(title.rarity,chosen);
            return chosen;
        }
        return BossBarColor.valueOf(color.toUpperCase(Locale.ROOT));
    }
    void update(Titles mod,ServerPlayer p){
        mod.bars.refresh(mod,p,false,true);
    }
    void render(Titles mod,ServerPlayer p,Progress progress,Config.Title t,TrackingBar.Sample sample){
        var id=p.getUUID();
        var opts=mod.config.features.bossBar;
        var event=active.get(id);
        if(event!=null && !event.getPlayers().contains(p)){remove(id);event=null;}
        if(sample.equals(last.put(id,sample)))return;
        float value=Math.clamp((float)sample.current()/sample.goal(),0f,1f);
        if(opts.mode.equals("near") && value*100<opts.threshold && !sample.waiting()){hide(id);return;}
        var label=Component.literal(sample.format(opts,Levels.name(progress,t)));
        var color=color(mod.config,t,value);
        if(event==null){
            var overlay=opts.segments==0?BossBarOverlay.PROGRESS:BossBarOverlay.valueOf("NOTCHED_"+opts.segments);
            event=new ServerBossEvent(UUID.randomUUID(),label,color,overlay);
            event.setProgress(value);
            event.addPlayer(p);
            active.put(id,event);
        }else{
            event.setName(label);event.setColor(color);event.setProgress(value);
        }
        if(opts.mode.equals("changes")){
            int due=mod.ticks+opts.duration;
            if(expiry.isEmpty() || due-nextExpiry<0)nextExpiry=due;
            expiry.put(id,due);
        }
        else expiry.remove(id);
    }
}
