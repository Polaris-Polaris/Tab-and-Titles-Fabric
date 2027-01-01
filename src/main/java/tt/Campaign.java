package tt;

import java.time.*;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import tt.Config.*;
import tt.Store.*;

/** Counter baselines and ordered progress live in the same snapshot as ownership. */
final class Campaign {
    static boolean recurring(Title t){return !t.period.equals("none");}
    static void configure(Config cfg,Title t) {
        if(t.limit<0 || !Set.of("none","daily","weekly","monthly").contains(t.period))
            throw new IllegalArgumentException(t.id+" · invalid limit or period");
        for(String id:List.of(t.unlockSound,t.levelSound,t.equipSound))
            if(!id.isEmpty() && Identifier.tryParse(id)==null)
                throw new IllegalArgumentException(t.id+" · 无效音效 ID / Invalid sound ID · "+id);
        for(String format:new String[]{t.tabFormat,t.chatFormat,t.headFormat})
            if(format!=null && format.length()>4096)throw new IllegalArgumentException(t.id+" · format too long");
        for(String cmd:t.rewards) if(cmd.isBlank() || cmd.length()>1024 || cmd.contains("\n") || cmd.contains("\r") || cmd.startsWith("/"))
            throw new IllegalArgumentException(t.id+" · invalid reward command");
        if(t.sequence && (t.advancementLast || !t.mode.equals("ALL") || t.conditions.size()<2))
            throw new IllegalArgumentException(t.id+" · sequence requires at least two steps in ALL mode");
        if(t.sequence || recurring(t)){
            for(Condition c:t.conditions) {
                if(Set.of("COUNT","ANY","ALL","TITLE","COLLECTION","MANUAL").contains(c.type())
                        || !t.sequence && c.type().equals("ADVANCEMENT"))
                    throw new IllegalArgumentException(t.id+" · use flat counters or ordered advancement steps");
                if(t.sequence && c.type().equals("ADVANCEMENT"))
                    cfg.chainSteps.computeIfAbsent(Identifier.parse(c.id()),k->new LinkedHashSet<>()).add(t);
            }
            cfg.periodic.add(t);
            if(recurring(t)) cfg.cycles.add(t);
        }
        if(counter(t)!=null || t.original!=null && t.original.progress())cfg.ranked.add(t);
    }

    static String key(Condition c){return c.type()+":"+Objects.toString(c.id(),"*");}
    private static Condition counter(Title t) {
        for(Condition c:t.conditions)
            if(!Set.of("ADVANCEMENT","MANUAL","TITLE","ALL","ANY","COUNT").contains(c.type())) return c;
        return null;
    }
    static long score(Progress p,Title t) {
        if(t.levels!=null)return t.levels.value(p,t);
        if(t.original!=null && t.original.progress())return t.original.raw(p.player);
        Condition c=counter(t);
        return c==null?0:value(p,t,c);
    }
    static String cycle(Title t,LocalDate date) {
        return switch(t.period) {
            case "daily" -> "D"+date;
            case "weekly" -> "W"+date.minusDays(date.getDayOfWeek().getValue()-1);
            case "monthly" -> "M"+YearMonth.from(date);
            default -> "";
        };
    }
    static boolean current(Profile u,Title t,LocalDate date){
        Run run=u.runs.get(t.id);
        return !recurring(t) || run!=null && cycle(t,date).equals(run.cycle);
    }
    static boolean prepare(Progress p,LocalDate date) {
        boolean changed=false;
        Profile u=p.profile;
        for(Title t:p.mod.config.cycles){
            if(current(u,t,date)){
                // A grant made offline cannot sample live statistics until the player joins.
                Run existing=u.runs.get(t.id);
                for(Condition c:t.conditions)if(!c.type().equals("ADVANCEMENT")&&!existing.baseline.containsKey(key(c))){
                    existing.baseline.put(key(c),p.value(c));changed=true;
                }
                continue;
            }
            var run=new Run();
            run.cycle=cycle(t,date);
            for(Condition c:t.conditions) if(!c.type().equals("ADVANCEMENT"))run.baseline.put(key(c),p.value(c));
            u.runs.put(t.id,run);
            u.scores.remove(t.id);
            u.unlocked.remove(t.id);
            if(u.owned.remove(t.id))p.mod.store.audit("period",p.player.getUUID(),"reset",t.id);
            u.favorites.remove(t.id);
            if(t.id.equals(u.equipped)){u.equipped="";p.mod.sortDirty=true;}
            changed=true;
        }
        return changed;
    }
    static long value(Progress p,Title t,Condition c){
        long n=p.value(c);
        if(!recurring(t))return n;
        Run run=p.profile.runs.get(t.id);
        return run==null?0:Math.max(0,n-run.baseline.getOrDefault(key(c),n));
    }
    static boolean complete(Progress p,Title t,Identifier advancement){
        if(!t.sequence && !recurring(t))return p.complete(t.conditions,t.mode,t.count);
        if(!t.sequence){
            int needed=t.mode.equals("ANY")?1:t.mode.equals("COUNT")?t.count:t.conditions.size();
            for(var c:t.conditions) if(value(p,t,c)>=c.goal() && --needed==0)return true;
            return false;
        }
        Run run=p.profile.runs.computeIfAbsent(t.id,k->new Run());
        // A step consumes at most one occurrence of this advancement. Counters
        // after an earlier step measure only the increments since that step.
        while(run.stage<t.conditions.size()){
            var c=t.conditions.get(run.stage);
            if(c.type().equals("ADVANCEMENT")){
                if(advancement==null || !Identifier.parse(c.id()).equals(advancement))return false;
                advancement=null;
            } else if(stageValue(p,t,c,run)<c.goal()) return false;
            run.stage++;
            if(run.stage<t.conditions.size()){
                Condition next=t.conditions.get(run.stage);
                if(!next.type().equals("ADVANCEMENT"))run.baseline.put("step",p.value(next));
            }
            p.mod.store.save(p.player.getUUID());
        }
        return true;
    }
    static long stageValue(Progress p,Title t,Condition c,Run run){
        return run.stage==0?value(p,t,c):Math.max(0,p.value(c)-run.baseline.getOrDefault("step",0L));
    }

    static boolean hasSpace(Titles mod,UUID id,Title t){
        if(t.limit==0)return true;
        LocalDate today=LocalDate.now(mod.config.zone);
        var user=mod.store.users.get(id);
        if(user!=null && current(user,t,today) && user.unlocked.containsKey(t.id))return true;
        int remaining=t.limit;
        for(Profile u:mod.store.users.values()) if(!u.simulated && current(u,t,today) &&
            u.unlocked.containsKey(t.id) && --remaining<=0)return false;
        return true;
    }
    static boolean held(Profile u,Title t,long now,LocalDate day){
        if(t.original!=null && t.original.progress())return !u.blocked.contains(t.id);
        if(!u.owned.contains(t.id) || now>=t.expireAt || !current(u,t,day))return false;
        Long since=u.unlocked.get(t.id);
        return t.durationSeconds<=0 || since==null || now-since<t.durationSeconds*1000L;
    }
    static void sound(ServerPlayer p,String id){
        if(id.isEmpty() || p.connection==null)return;
        var event=SoundEvent.createVariableRangeEvent(Identifier.parse(id));
        p.connection.send(new ClientboundSoundPacket(Holder.direct(event),SoundSource.PLAYERS,
            p.getX(),p.getY(),p.getZ(),0.7F,1F,p.getRandom().nextLong()));
    }
    static void reward(Titles mod,ServerPlayer p,Title t){
        sound(p,t.unlockSound);
        if(!mod.config.rewardCommandsEnabled || t.rewards.isEmpty())return;
        // Use the entity as @s. No free-form values supplied by players are interpolated.
        var source=mod.server.createCommandSourceStack().withEntity(p).withLevel(p.level())
            .withPosition(p.position()).withSuppressedOutput();
        for(String command:t.rewards){
            String cmd=command.replace("%player%",p.getUUID().toString());
            mod.store.audit("server",p.getUUID(),"reward-attempt",t.id);
            try{mod.server.getCommands().performPrefixedCommand(source,cmd);}
            catch(RuntimeException e){Titles.LOG.error("Reward failed for "+t.id,e);}
        }
    }
    static void grant(Profile u,Title t,long now) {
        u.unlocked.put(t.id,now);u.owned.add(t.id);
        if(t.id.equals(u.tracked))u.tracked="";
        u.blocked.remove(t.id);
        if(!t.parent.isEmpty()){
            if(!t.keepParent){u.owned.remove(t.parent);u.favorites.remove(t.parent);}
            if((!t.keepParent||!t.allowParent)&&u.equipped.equals(t.parent))u.equipped="";
        }
    }
    static void revoke(Profile u,String id) {
        u.owned.remove(id);u.blocked.add(id);u.favorites.remove(id);
        if(id.equals(u.tracked))u.tracked="";
        if(id.equals(u.equipped))u.equipped="";
    }
}
