package tt;

import java.nio.file.*;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import tt.legacy.StatsReader;
import tt.legacy.Text;

/** Optional read-only adapter for the server's SAOTitle 1.7.3 catalogue. */
final class LegacyTitles {
    private static final String[] RAINBOW={"&c","&6","&e","&a","&b","&d"};
    private static final Set<String> STATS=Set.of("MINE_BLOCK","HARVEST_BLOCK","PLACE_BLOCK","WOOD_MINE",
        "BOW_SHOT","MOB_KILLS","VILLAGER_KILLS","WALK_CM","PLAY_TICKS");
    record Tier(long at,String color) {}
    record When(String title,int tier) {}
    record Entry(String id,String type,String display,String unit,String stat,long divisor,
            boolean hidden,boolean rainbow,boolean ownerOnly,String permission,When rainbowWhen,
            List<Tier> tiers,List<String> achievements) {
        boolean progress(){ return "progress".equals(type); }
        int tier(long raw) {
            int index=-1;
            for(int i=0;i<tiers.size();i++)if(raw>=tiers.get(i).at())index=i;
            return index;
        }
        long raw(ServerPlayer player) {return StatsReader.value(player,stat);}
        String status(ServerPlayer player) {
            long value=raw(player);
            int i=tier(value);
            return value/Math.max(1,divisor)+unit+(i>=0?" · 第"+(i+1)+"档":"");
        }
    }
    String prefix="&f[ ",suffix=" &f]";
    List<Entry> titles;

    static void load(Path dir,Config cfg) throws Exception {
        Path file=dir.resolve("saotitle.json");
        if(Files.notExists(file))return;
        var data=Config.JSON.fromJson(Files.readString(file),LegacyTitles.class);
        if(data==null || data.titles==null || data.titles.isEmpty() || data.prefix==null || data.suffix==null)
            throw new IllegalArgumentException("Invalid saotitle.json");
        if(!cfg.rarities.containsKey("common"))throw new IllegalArgumentException("SAOTitle requires common");
        for(var e:data.titles) {
            if(!e.id.matches("[a-z0-9_-]+") || cfg.titles.containsKey(e.id) || Text.strip(e.display).isBlank())
                throw new IllegalArgumentException("Invalid or duplicate SAOTitle ID "+e.id);
            var t=new Config.Title();
            t.original=e;
            t.id=e.id;
            t.name=Text.strip(e.display);
            t.hidden=e.hidden;
            t.icon=menuIcon(e.id);
            t.rarity="common";
            t.first=false;
            t.broadcast=false;
            t.category=switch(e.type) {
                case "progress" -> "累计";
                case "achievement" -> "成就";
                case "fixed" -> "称号";
                default -> throw new IllegalArgumentException("Unknown SAOTitle type "+e.id);
            };
            if(e.progress() && (!STATS.contains(e.stat) || e.tiers==null || e.tiers.isEmpty()
                || e.tiers.stream().anyMatch(x->x.color==null || x.at<0)))
                throw new IllegalArgumentException("Invalid SAOTitle statistic "+e.id);
            if(e.type.equals("achievement")){
                if(e.achievements==null || e.achievements.isEmpty())throw new IllegalArgumentException("Missing achievements "+e.id);
                t.conditions=e.achievements.stream().map(LegacyTitles::advancementId)
                    .map(id->new Config.Condition("ADVANCEMENT",id,1,null,0)).toList();
                t.conditions.forEach(Config.Condition::validate);
            } else t.conditions=List.of(new Config.Condition("MANUAL",null,1,null,0));
            cfg.titles.put(t.id,t);
        }
        for(var e:data.titles)if(e.rainbowWhen!=null){
            var parent=cfg.titles.get(e.rainbowWhen.title);
            if(parent==null || parent.original==null || !parent.original.progress()
                || e.rainbowWhen.tier<0 || e.rainbowWhen.tier>=parent.original.tiers.size())
                throw new IllegalArgumentException("Invalid rainbowWhen "+e.id);
        }
        cfg.legacy=data;
    }

    private static String menuIcon(String id) {
        return "minecraft:"+switch(id) {
            case "founder" -> "beacon";
            case "admin" -> "command_block";
            case "newbie" -> "oak_sapling";
            case "clearer" -> "dragon_head";
            case "beta" -> "writable_book";
            case "bot" -> "observer";
            case "miner" -> "diamond_pickaxe";
            case "farmer" -> "wheat";
            case "warrior" -> "iron_sword";
            case "builder" -> "bricks";
            case "explorer" -> "compass";
            case "grinder" -> "clock";
            case "lumber" -> "iron_axe";
            case "archer" -> "bow";
            case "killer" -> "netherite_sword";
            case "superexplorer" -> "spyglass";
            case "superexplorer_plus" -> "elytra";
            case "petlover" -> "bone";
            case "midwife" -> "carrot_on_a_stick";
            case "notpicky" -> "golden_carrot";
            case "smite" -> "totem_of_undying";
            case "howdidwegethere" -> "dragon_breath";
            case "cocktail" -> "brewing_stand";
            case "superfarmer" -> "netherite_hoe";
            case "superfarmer_plus" -> "golden_apple";
            case "ghost" -> "phantom_membrane";
            case "beater" -> "nether_star";
            case "reda" -> "crossbow";
            case "arash" -> "spectral_arrow";
            default -> "name_tag";
        };
    }

    // Keep the original JSON and Entry untouched. Both event indexing and catch-up use this ID.
    private static String advancementId(String id) {
        return "minecraft:husbandry/netherite_hoe".equals(id)
            ? "minecraft:husbandry/obtain_netherite_hoe" : id;
    }

    // The old /titles set allowed progress titles and gamemasters independently of stored ownership.
    static boolean available(ServerPlayer player,Store.Profile profile,Config.Title t) {
        if(profile.owned.contains(t.id))return true;
        if(t.original==null || profile.blocked.contains(t.id))return false;
        if(player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))return true;
        return t.original.progress() && t.original.tier(t.original.raw(player))>=0;
    }

    static String render(Config cfg,ServerPlayer p,Config.Title t) {
        var e=t.original;
        if(e.progress()){
            int i=e.tier(e.raw(p));
            return (i<0?"&f":e.tiers.get(i).color)+t.name+"&r";
        }
        if(!e.rainbow)return e.display;
        if(e.rainbowWhen!=null) {
            var base=cfg.titles.get(e.rainbowWhen.title).original;
            if(base.tier(base.raw(p))<e.rainbowWhen.tier)return e.display;
        }
        StringBuilder result=new StringBuilder();
        int k=0;
        for(char c:t.name.toCharArray()){
            if(c!=' ')result.append(RAINBOW[k++%RAINBOW.length]);
            result.append(c);
        }
        return result.append("&r").toString();
    }
    Component prefix(Config cfg,ServerPlayer p,Config.Title t,boolean tab) {
        String name=render(cfg,p,t);
        String color=Text.colorOf(name);
        return Text.of(tab?color+"["+name+color+"] ":prefix.replace("&f",color)+name+suffix.replace("&f",color));
    }
}
