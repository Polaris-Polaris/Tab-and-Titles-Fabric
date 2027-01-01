package tt;

import java.time.LocalDate;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import tt.Config.Title;
import tt.Store.Profile;

final class Reports {
    static boolean snapshot(Titles mod,ServerPlayer p) {
        if(Titles.bot(p))return false;
        var progress=new Progress(mod,p);
        Profile u=progress.profile;
        boolean changed=!u.name.equals(p.getScoreboardName());
        u.name=p.getScoreboardName();
        for(Title t:mod.config.ranked){
            long n=Campaign.score(progress,t);
            if(!Objects.equals(u.scores.put(t.id,n),n))changed=true;
        }
        return changed;
    }
    static String rate(Titles mod,Title t,boolean zh){
        return (zh?"全服持有率 ":"Ownership ")+rateValue(mod,t);
    }
    static String rateValue(Titles mod,Title t){
        if(t.rateCache!=null && t.rateTick==mod.ticks && t.rateRevision==mod.store.profileRevision)return t.rateCache;
        int held=0,total=0;
        long now=System.currentTimeMillis();
        var today=Campaign.recurring(t)?LocalDate.now(mod.config.zone):null;
        for(Profile u:mod.store.users.values())if(!u.simulated){
            total++;
            if(Campaign.held(u,t,now,today))held++;
        }
        t.rateTick=mod.ticks;t.rateRevision=mod.store.profileRevision;
        // Round to one decimal place without a Formatter per title per refresh.
        long tenths=(1000L*held+total/2)/Math.max(1,total);
        t.rateCache=held+"/"+total+" · "+tenths/10+"."+tenths%10+"%";
        return t.rateCache;
    }
    static int report(CommandSourceStack source,String type,String id){
        var mod=Titles.active;
        if(mod==null)return 0;
        var p=source.getPlayer();
        boolean zh=p==null || mod.chinese(p);
        var t=mod.config.titles.get(id);
        if(!id.isEmpty() && (t==null || p!=null && !new Progress(mod,p).visible(t)))
            return CommandsTT.fail(source,zh?"找不到此称号":"Unknown title");
        if(type.equals("rate"))return mod.config.showRate?CommandsTT.reply(source,t.name+" · "+rate(mod,t,zh)):CommandsTT.fail(source,zh?"全服持有率已关闭":"Ownership rate disabled");
        if(t!=null && !mod.config.ranked.contains(t))
            return CommandsTT.fail(source,zh?"该称号没有可排名的累计值":"No cumulative counter");
        for(var online:mod.server.getPlayerList().getPlayers())if(snapshot(mod,online))mod.dirty.add(online.getUUID());
        var lines=ranking(mod,type,t);
        String heading=switch(type){
            case "progress" -> t.name+(zh?" · 累计排行":" · Progress");
            case "rarity" -> zh?"稀有度排行 · 持有称号权重总和":"Rarity · total weight";
            default -> zh?"称号收集排行":"Collection";
        };
        return CommandsTT.reply(source,heading+"\n"+String.join("\n",lines));
    }
    record Row(UUID id,String name,long score){}
    static List<Row> standings(Titles mod,String type,Title t){
        List<Row> rows=new ArrayList<>();
        var day=LocalDate.now(mod.config.zone);
        long now=System.currentTimeMillis();
        mod.store.users.forEach((id,u)->{
            if(u.simulated)return;
            long score=0;
            if(t!=null){
                if(!u.scores.containsKey(t.id) || !Campaign.current(u,t,day)
                    || (t.secret()||t.masked()) && !Campaign.held(u,t,now,day))return;
                score=u.scores.get(t.id);
            }else for(Title item:mod.config.titles.values()){
                if(Campaign.held(u,item,now,day))score+=type.equals("rarity")?mod.config.rarities.get(item.rarity).weight():1;
            }
            rows.add(new Row(id,u.name.isEmpty()?id.toString().substring(0,8):u.name,score));
        });
        rows.sort(Comparator.comparingLong(Row::score).reversed().thenComparing(Row::name).thenComparing(Row::id));
        return rows;
    }
    static List<String> ranking(Titles mod,String type,Title t){
        var rows=standings(mod,type,t);
        List<String> out=new ArrayList<>();
        for(int i=0;i<Math.min(10,rows.size());i++)out.add((i+1)+". "+rows.get(i).name+"  ·  "+rows.get(i).score);
        return out;
    }

    static int offline(CommandSourceStack source,String action,String who,String id){
        var mod=Titles.active;
        if(mod==null)return 0;
        var matches=mod.store.users.entrySet().stream().filter(e->!e.getValue().simulated &&
            (e.getKey().toString().equalsIgnoreCase(who) || !e.getValue().name.isEmpty() && e.getValue().name.equalsIgnoreCase(who))).toList();
        if(matches.size()!=1)return CommandsTT.fail(source,"未找到唯一档案，请用完整 UUID / Use the exact UUID");
        UUID uuid=matches.getFirst().getKey();
        var u=matches.getFirst().getValue();
        if(action.equals("inspect")){
            var day=LocalDate.now(mod.config.zone);
            var now=System.currentTimeMillis();
            var held=mod.config.titles.values().stream().filter(t->Campaign.held(u,t,now,day)).map(t->t.id).toList();
            return CommandsTT.reply(source,who+" · "+uuid+" · "+held+" · "+(held.contains(u.equipped)?u.equipped:""));
        }
        var online=mod.server.getPlayerList().getPlayer(uuid);
        if(online!=null)return CommandsTT.change(source,online,action,id);
        var t=mod.config.titles.get(id);
        if(t==null)return CommandsTT.fail(source,"未知称号 / Unknown title");
        if(action.equals("give")){
            long now=System.currentTimeMillis();
            var today=LocalDate.now(mod.config.zone);
            if(now>=t.expireAt || !Campaign.hasSpace(mod,uuid,t))return CommandsTT.fail(source,"称号已过期或已满额 / Expired or full");
            if(!Campaign.current(u,t,today)){
                var run=new Store.Run();
                run.cycle=Campaign.cycle(t,today);
                u.runs.put(id,run);
            }
            if(!Campaign.held(u,t,now,today)) Campaign.grant(u,t,now);
        }else Campaign.revoke(u,id);
        mod.store.save(uuid);
        mod.store.audit(source.getTextName(),uuid,"offline-"+action,id);
        return CommandsTT.reply(source,TitleFeedback.success(source.getPlayer()==null || mod.chinese(source.getPlayer()),action,t.name,who,false));
    }
}
