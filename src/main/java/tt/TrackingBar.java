package tt;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import tt.Config.*;

final class TrackingBar {
    // Parse each configured format once, including literal '%' following a placeholder.
    static final class Template {
        private static final java.util.regex.Pattern FIELD=java.util.regex.Pattern.compile(
            "%(title|current|goal|remaining|percent|stage|stages|bar|state)%");
        private final String[] parts;
        Template(String source){
            var match=FIELD.matcher(source);
            var tokens=new ArrayList<String>();
            int start=0;
            while(match.find()){
                tokens.add(source.substring(start,match.start()));
                tokens.add(match.group(1));start=match.end();
            }
            tokens.add(source.substring(start));
            parts=tokens.toArray(String[]::new);
        }
    }
    record Sample(String id,long current,long goal,int stage,int stages,boolean waiting,boolean zh) {
        String format(Features.Action options,String name){
            var source=options.formats.getOrDefault(id,options.format);
            var parts=options.compiled.computeIfAbsent(source,Template::new).parts;
            var result=new StringBuilder(source.length()+name.length());
            double fraction=Math.clamp((double)current/goal,0.0,1.0);
            for(int i=0;i<parts.length;i+=2){
                result.append(parts[i]);
                if(i+1==parts.length)break;
                switch(parts[i+1]){
                    case "title" -> result.append(name);
                    case "current" -> result.append(current);
                    case "goal" -> result.append(goal);
                    case "remaining" -> result.append(Math.max(0,goal-current));
                    case "percent" -> result.append((int)Math.floor(fraction*100+1e-9));
                    case "stage" -> result.append(stage);
                    case "stages" -> result.append(stages);
                    case "bar" -> {
                        int filled=(int)(options.width*fraction);
                        result.repeat(options.filled,filled).repeat(options.empty,options.width-filled);
                    }
                    case "state" -> {
                        if(stages>1)result.append(zh?"阶段 ":"Step ").append(stage).append('/').append(stages);
                        if(waiting){
                            if(stages>1)result.append(' ');
                            result.append(zh?options.waiting:options.waitingEn);
                        }
                    }
                }
            }
            return result.toString().strip();
        }
    }
    static Sample sample(Progress p,Title t,boolean zh){
        if(t.sequence){
            var run=p.profile.runs.get(t.id);
            if(run==null)run=new Store.Run();
            int index=Math.min(run.stage,t.conditions.size()-1);
            Condition c=t.conditions.get(index);
            boolean wait=c.type().equals("ADVANCEMENT");
            return new Sample(t.id,wait?0:Campaign.stageValue(p,t,c,run),c.goal(),index+1,t.conditions.size(),wait,zh);
        }
        long done=0,goal=switch(t.mode){
            case "COUNT" -> t.count;
            case "ANY" -> 1;
            default -> t.conditions.size()-(t.advancementLast?1:0);
        };
        boolean single=t.conditions.size()-(t.advancementLast?1:0)==1;
        for(Condition c:t.conditions){
            if(t.advancementLast && c.type().equals("ADVANCEMENT"))continue;
            long value=Campaign.value(p,t,c);
            if(single){done=value;goal=c.goal();break;}
            if(value>=c.goal())done++;
        }
        return new Sample(t.id,done,goal,1,1,t.advancementLast && done>=goal,zh);
    }

    private record Sent(Sample sample,ClientboundSetActionBarTextPacket packet){}
    private final Map<UUID,Sent> last=new HashMap<>();
    void remove(UUID id){last.remove(id);}
    void clear(){last.clear();}
    boolean empty(){return last.isEmpty();}
    boolean update(Titles mod,ServerPlayer player){return refresh(mod,player,true,false);}
    boolean refresh(Titles mod,ServerPlayer player,boolean actionDue,boolean bossDue){
        var cfg=mod.config.features;
        var id=player.getUUID();
        var u=mod.store.users.get(id);
        boolean tracking=u!=null && !u.tracked.isEmpty();
        boolean action=actionDue && tracking && !cfg.actionBar.exclude.contains(u.tracked)
            && DisplayRules.show(mod,player,DisplayRules.ACTION);
        boolean boss=bossDue && tracking && !cfg.bossBar.exclude.contains(u.tracked)
            && DisplayRules.show(mod,player,DisplayRules.BOSS);
        if(actionDue && !action && !last.isEmpty())remove(id);
        if(bossDue && !boss && !mod.bosses.empty())mod.bosses.remove(id);
        if(!action && !boss)return false;
        var progress=new Progress(mod,player);
        var t=mod.config.titles.get(u.tracked);
        if(!progress.trackable(t) || t.conditions.isEmpty()){
            remove(id);mod.bosses.remove(id);return false;
        }
        var now=sample(progress,t,mod.chinese(player));
        if(boss)mod.bosses.render(mod,player,progress,t,now);
        if(!action)return false;
        var sent=last.get(id);
        if(sent!=null && now.equals(sent.sample())){
            if(cfg.actionBar.mode.equals("changes"))return false;
            if(t.levels==null){player.connection.send(sent.packet());return true;}
        }
        var text=Component.literal(now.format(cfg.actionBar,Levels.name(progress,t))).withColor(Integer.decode(cfg.actionBar.color));
        var packet=new ClientboundSetActionBarTextPacket(text);
        last.put(id,new Sent(now,packet));
        player.connection.send(packet);
        return true;
    }
}
