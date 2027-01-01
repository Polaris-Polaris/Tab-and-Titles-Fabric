package tt;

import java.util.*;
import net.minecraft.network.chat.Component;

// Both item lore and commands use the same visibility rules and condition values.
final class ProgressText {
    private final Titles mod;
    private final Progress progress;
    final boolean zh;

    ProgressText(Titles mod,Progress progress) {
        this.mod=mod;
        this.progress=progress;
        zh=mod.chinese(progress.player);
    }

    private String titleName(String id) {
        var title=mod.config.titles.get(id);
        return progress.visible(title)?Levels.name(progress,title):"???";
    }

    private String goalText(String id) {
        return switch (id) {
            case "minecraft:adventure/adventuring_time" -> zh?"探索主世界所需的全部生物群系":"Explore all required Overworld biomes";
            case "minecraft:nether/explore_nether" -> zh?"探索下界的全部生物群系":"Explore every Nether biome";
            case "minecraft:husbandry/complete_catalogue" -> zh?"驯服所有品种的猫":"Tame all cat variants";
            case "minecraft:husbandry/whole_pack" -> zh?"驯服所有变种的狼":"Tame all wolf variants";
            case "minecraft:husbandry/bred_all_animals" -> zh?"繁殖进度要求的所有动物":"Breed all required animals";
            case "minecraft:husbandry/balanced_diet" -> zh?"吃遍进度要求的所有食物":"Eat all required foods";
            case "minecraft:adventure/totem_of_undying" -> zh?"触发不死图腾，躲过一次致命伤害":"Survive a fatal hit with a Totem of Undying";
            case "minecraft:nether/all_effects" -> zh?"同时拥有进度要求的全部状态效果":"Have all required status effects at once";
            case "minecraft:nether/all_potions" -> zh?"同时拥有进度要求的全部药水效果":"Have all required potion effects at once";
            case "minecraft:husbandry/obtain_netherite_hoe" -> zh?"获得一把下界合金锄":"Obtain a netherite hoe";
            case "minecraft:adventure/kill_all_mobs" -> zh?"击杀进度要求的所有怪物":"Kill every required monster";
            case "minecraft:adventure/two_birds_one_arrow" -> zh?"用一支穿透箭射杀两只幻翼":"Kill two phantoms with one piercing arrow";
            case "minecraft:adventure/bullseye" -> zh?"在至少三十格外射中标靶中心":"Hit the center of a target from at least 30 blocks away";
            case "minecraft:adventure/sniper_duel" -> zh?"在至少五十格外射杀骷髅":"Kill a skeleton from at least 50 blocks away";
            default -> id;
        };
    }

    private void originalInfo(List<Component> lines,Config.Title t) {
        var e=t.original;
        if(e.progress()){
            String task=switch(e.stat()){
                case "MINE_BLOCK" -> zh?"累计挖掘方块":"Blocks mined";
                case "HARVEST_BLOCK" -> zh?"累计采收作物和植物":"Crops and plants harvested";
                case "PLACE_BLOCK" -> zh?"累计使用方块物品":"Block items used";
                case "MOB_KILLS" -> zh?"累计击杀生物":"Mobs killed";
                case "WALK_CM" -> zh?"累计步行距离":"Distance walked";
                case "PLAY_TICKS" -> zh?"累计游戏时长":"Time played";
                case "WOOD_MINE" -> zh?"累计砍伐原木":"Logs mined";
                case "BOW_SHOT" -> zh?"累计使用弓和弩":"Bow and crossbow shots";
                case "VILLAGER_KILLS" -> zh?"累计击杀村民":"Villagers killed";
                default -> zh?"累计进度":"Progress";
            };
            long raw=e.raw(progress.player);
            int index=e.tier(raw);
            String unit=zh?("km".equals(e.unit())?"公里":e.unit()):switch(e.stat()){case "WALK_CM" -> "km"; case "PLAY_TICKS" -> "h";default -> "";};
            long divisor=Math.max(1,e.divisor());
            lines.add(Component.literal(task).withColor(0xA9D9FF));
            lines.add(Component.literal((zh?"当前 ":"Current ")+raw/divisor+" "+unit+(index<0 || t.levels!=null?"":zh?"  ·  第 "+(index+1)+" 档":"  ·  Tier "+(index+1))));
            if(t.levels!=null && progress.available(t)) return;
            if(index+1<e.tiers().size()){
                long goal=e.tiers().get(index+1).at();
                lines.add(Component.literal((zh?"下一档需要 ":"Next tier at ")+goal/divisor+" "+unit).withColor(0xFFDA90));
            }else lines.add(Component.literal(zh?"已达到最高档":"Highest tier reached").withColor(0x80DDC0));
        } else if(e.type().equals("fixed")){
            lines.add(Component.literal(switch(t.id){
                case "founder" -> zh?"服务器创建者的专属称号":"Reserved for the server founder";
                case "admin" -> zh?"服务器管理员的身份标识":"Server administrator";
                case "newbie" -> zh?"纪念初次踏入这个世界":"A keepsake for new arrivals";
                case "clearer" -> zh?"授予参与攻略的队员":"For members of the raid team";
                case "beta" -> zh?"纪念参与服务器内测的玩家":"For players who joined the beta";
                case "bot" -> zh?"用于标识服务器中的假人":"Identifies a simulated player";
                default -> zh?"由管理员发放的称号":"Granted by an administrator";
            }).withColor(0xA9D9FF));
        } else {
            lines.add(Component.literal(zh?(e.achievements().size()>1?"完成以下全部进度":"完成以下进度"):(e.achievements().size()>1?"Complete all advancements below":"Complete this advancement")).withColor(0xA9D9FF));
            if(e.rainbow() && e.rainbowWhen()!=null){
                var base=mod.config.titles.get(e.rainbowWhen().title());
                lines.add(Component.literal(zh?"「"+base.name+"」达到第 "+(e.rainbowWhen().tier()+1)+" 档后显示彩虹色":"Rainbow at tier "+(e.rainbowWhen().tier()+1)+" of "+base.name).withColor(0xFFDA90));
            }
        }
    }

    List<Component> details(Config.Title t) {
        var user=progress.profile;
        var lines=new ArrayList<Component>();
        if (!progress.visible(t)) {
            lines.add(Component.literal("???"));
            return lines;
        }
        boolean owned=progress.available(t);
        if (mod.config.showRate) lines.add(Component.literal(Reports.rate(mod,t,zh)).withColor(0x9AB3CE));
        if(t.limit>0)lines.add(Component.literal((zh?"名额上限 ":"Limit ")+t.limit));
        if(Campaign.recurring(t))lines.add(Component.literal(zh?switch(t.period){
            case "daily" -> "每日重置";
            case "weekly" -> "每周一重置";
            default -> "每月初重置";
        }:"Period · "+t.period));
        Store.Run run=null;
        if(t.sequence){
            run=user.runs.get(t.id);
            if(run==null)run=new Store.Run();
            int stage=run.stage;
            lines.add(Component.literal((zh?"顺序任务 · ":"Sequence · ")+Math.min(stage,t.conditions.size())+"/"+t.conditions.size()));
        }
        if (owned && t.levels!=null) t.levels.describe(lines,progress,t,zh);
        if(t.original!=null){
            originalInfo(lines,t);
            if(!t.original.type().equals("achievement"))return lines;
        }else lines.add(Component.literal(mod.config.rarities.get(t.rarity).name()+" · "+t.category+" · "+t.id));
        if (!t.description.isBlank()) lines.add(Component.literal(t.description));
        if (!t.parent.isEmpty())
            lines.add(Component.literal((user.unlocked.containsKey(t.parent)?"✓ ":"· ")+(zh?"前置 · ":"Requires · ")+titleName(t.parent)));
        if (t.advancementLast) lines.add(Component.literal(zh?"先完成累计，再新取得进度":"Reach targets before earning the advancement"));
        else if (!t.sequence && t.conditions.size()>1 && t.original==null) lines.add(Component.literal(zh ? switch(t.mode) {
            case "ANY" -> "满足任意一项";
            case "COUNT" -> "满足其中 "+t.count+" 项";
            default -> "满足全部条件";
        } : t.mode+(t.mode.equals("COUNT")?" "+t.count:"")));
        for (int i=0;i<t.conditions.size();i++) {
            var c=t.conditions.get(i);
            if (lines.size()>=220) break;
            if(t.sequence){
                String step=i<run.stage?"✓ ":i==run.stage?"▶ ":"· ";
                String label=c.type().equals("ADVANCEMENT")?goalText(c.id()):label(c)+" "+Objects.toString(c.id(),"");
                String amount=i==run.stage && !c.type().equals("ADVANCEMENT")?"  "+Campaign.stageValue(progress,t,c,run)+"/"+c.goal():"";
                lines.add(Component.literal(step+(i+1)+" · "+label+amount));
            }else if(Campaign.recurring(t)){
                lines.add(Component.literal(label(c)+" "+Objects.toString(c.id(),"")+"  "+Campaign.value(progress,t,c)+"/"+c.goal()));
            }else if (t.advancementLast && !owned && c.type().equals("ADVANCEMENT"))
                lines.add(Component.literal((zh?"等待新取得 · ":"Await new completion · ")+goalText(c.id())));
            else condition(lines,c,0);
        }
        long now=System.currentTimeMillis();
        long until=owned?progress.deadline(t):Math.min(t.endAt,t.expireAt);
        if (!owned && (user.blocked.contains(t.id) || user.unlocked.containsKey(t.id)))
            lines.add(Component.literal(zh?"已失效，无法自动再次领取":"No longer held · cannot earn again automatically"));
        else if (until<=now) lines.add(Component.literal(zh?"已结束":"Ended"));
        else if (!owned && now<t.startAt)
            lines.add(Component.literal((zh?"开始时间 · ":"Opens · ")+java.time.Instant.ofEpochMilli(t.startAt)));
        else if (until!=Long.MAX_VALUE)
            lines.add(Component.literal((zh?"剩余 ":"Remaining ")+((until-now+999)/1000)+"s"));
        return lines;
    }

    private String label(Config.Condition c) {
        return zh ? switch(c.type()) {
            case "BLOCKS_MINED" -> "挖掘";
            case "ITEMS_BROKEN" -> "用坏物品";
            case "HARVEST" -> "收获";
            case "ADVANCEMENT" -> "进度";
            case "PLACED" -> "放置";
            case "MANUAL" -> "管理员发放";
            case "TITLE" -> "前置称号";
            case "COLLECTION" -> "收集称号";
            case "EVENT" -> "事件";
            case "DIMENSION" -> "维度";
            case "LOGIN" -> "登录";
            case "STAT" -> "统计";
            case "DEATH" -> "死亡";
            case "ALL" -> "全部满足";
            case "ANY" -> "任选一项";
            case "COUNT" -> "满足 "+c.count()+" 项";
            default -> c.type();
        } : c.type();
    }

    private void condition(List<Component> lines,Config.Condition c,int depth) {
        if (lines.size()>=220) return;
        if (c.type().equals("MANUAL")) {
            lines.add(Component.literal("  ".repeat(depth)+(zh?"由管理员发放":"Granted by an administrator")));
            return;
        }
        long current=progress.value(c);
        int filled=(int)Math.clamp(10.0*current/c.goal(),0,10);
        String prefix="  ".repeat(depth);
        String label=label(c);
        String object=Objects.toString(c.id(),"");
        if (c.type().equals("ADVANCEMENT")) {
            lines.add(Component.literal(prefix+(current>=1?"✓ ":"· ")+goalText(object)).withColor(current>=1?0x80DDC0:0xC2CDDD));
            return;
        }
        if (c.type().equals("TITLE")) object=titleName(object);
        if (object.equals("*")) object="";
        lines.add(Component.literal(prefix+(current>=c.goal()?"✓ ":"· ")+label+(object.isEmpty()?"":" "+object)+"  "+current+"/"+c.goal())
            .withColor(current>=c.goal()?0x80DDC0:0xC2CDDD));
        if (c.children()!=null) {
            for (var child:c.children()) condition(lines,child,depth+1);
        } else if (c.goal()>1) {
            lines.add(Component.literal(prefix+"■".repeat(filled)+"□".repeat(10-filled)+" "+Math.min(100,(int)(100.0*current/c.goal()))+"%").withColor(0x80DDC0));
        }
    }
}
