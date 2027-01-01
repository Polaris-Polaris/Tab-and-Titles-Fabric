package tt;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;


final class Display {
    private static final Pattern TOKEN = Pattern.compile("%([a-z_]+)%|&#([0-9a-fA-F]{6})");
    private static final List<String> RAINBOW = List.of("#FF705F","#FFE46D","#58E09F","#6ACBFE","#BD77FF");
    private final Titles mod;
    private final Config cfg;
    private final Map<String,Component> animations = new HashMap<>();
    private final Map<Component,Component> prefixes = new IdentityHashMap<>();
    private final Map<List<String>,int[]> palettes = new IdentityHashMap<>();
    private final Map<String,Template> templates = new HashMap<>();
    private final int good, warn, bad, publicTitles;
    final boolean sharedHeader, sharedFooter;
    final String plainRow;
    final String tabRow,botRow,headFormat,chatName;
    private final Metric tpsMetric=new Metric(), msptMetric=new Metric();
    private int lastTick = -1;

    Display(Titles mod,Config config) {
        this.mod = mod;
        cfg = config;
        tabRow=cfg.row.replace("%title%","%tab_title%");
        plainRow=tabRow.replace("%tab_title%","").replace("%chat_title%","").replace("%head_title%","").replace("%title_rarity%","");
        botRow=cfg.botRow.replace("%title%","%tab_title%");
        headFormat=cfg.headFormat.replace("%title%","%head_title%");
        chatName=cfg.chatName.replace("%title%","%chat_title%");
        publicTitles=(int)cfg.titles.values().stream().filter(t->!t.secret()).count();
        good=Integer.decode(cfg.goodColor);
        warn=Integer.decode(cfg.warnColor);
        bad=Integer.decode(cfg.badColor);
        sharedHeader=compiled(cfg.header).shared();
        sharedFooter=compiled(cfg.footer).shared();
    }

    int frame(int interval) {
        if (!cfg.animate) return 0;
        if (interval==0) interval = cfg.animationInterval>0 ? cfg.animationInterval : cfg.interval;
        return Math.floorDiv(mod.ticks,interval);
    }

    Component label(ServerPlayer player,Config.Title title) {
        var level=title.levels==null?null:Levels.current(new Progress(mod,player),title);
        if (title.original!=null && (level==null || level.name.isEmpty() && level.colors.isEmpty() && level.effect.isEmpty()))
            return tt.legacy.Text.of(LegacyTitles.render(cfg,player,title));
        Store.First owner = mod.store.firsts.get(title.id);
        boolean first = owner!=null && owner.player().equals(player.getUUID());
        if (lastTick!=mod.ticks) {
            animations.clear();
            prefixes.clear();
            lastTick=mod.ticks;
        }
        String cacheKey=level==null && !first ? title.id : title.id+(first?":first":"")+(level==null?"":":"+level.at);
        Component cached=animations.get(cacheKey);
        if(cached!=null)return cached;
        Config.Rank rank = cfg.rarities.get(title.rarity);
        String effect = rank.effect()==null ? cfg.titleEffect : rank.effect();
        if (!title.effect.isEmpty()) effect=title.effect;
        int interval = title.animationInterval>0 ? title.animationInterval : Objects.requireNonNullElse(rank.interval(),0);
        String mark = Objects.requireNonNullElse(title.firstMark,cfg.firstMark);
        boolean glow = first && Objects.requireNonNullElse(title.firstGlow,cfg.firstGlow);
        var colors=title.colors.isEmpty()?rank.colors():title.colors;
        String name=title.name;
        if (level!=null) {
            if (title.original!=null) {
                effect="gradient";
                colors=legacyColors(LegacyTitles.render(cfg,player,title));
            }
            if (!level.name.isEmpty()) name=level.name;
            if (!level.colors.isEmpty()) colors=level.colors;
            if (!level.effect.isEmpty()) effect=level.effect;
        }
        Component rendered=animate((first?mark:"")+name,colors,effect,frame(interval),glow);
        animations.put(cacheKey,rendered);
        return rendered;
    }

    private static final String[] LEGACY={"#000000","#0000AA","#00AA00","#00AAAA","#AA0000","#AA00AA","#FFAA00","#AAAAAA",
        "#555555","#5555FF","#55FF55","#55FFFF","#FF5555","#FF55FF","#FFFF55","#FFFFFF"};
    private final Map<String,List<String>> legacyPalettes=new HashMap<>();
    private List<String> legacyColors(String value) {
        return legacyPalettes.computeIfAbsent(tt.legacy.Text.colorOf(value),code -> {
            int index=Character.digit(code.charAt(1),16);
            return List.of(LEGACY[index<0?15:index]);
        });
    }

    static int mix(int from,int to,double amount) {
        int rgb=0;
        for (int shift=0;shift<=16;shift+=8) {
            int start=from>>shift & 255, end=to>>shift & 255;
            rgb |= ((int)(start+(end-start)*amount))<<shift;
        }
        return rgb;
    }

    Component animate(String name,List<String> colors,String effect,int frame,boolean glow) {
        if (effect.equals("frames") && !cfg.frames.isEmpty())
            return Component.literal(cfg.frames.get(Math.floorMod(frame,cfg.frames.size())));
        if (effect.equals("none")) return Component.literal(name);
        if (effect.equals("rainbow")) colors=RAINBOW;
        int length=name.codePointCount(0,name.length());
        if (effect.equals("type")) length=Math.min(length,Math.floorMod(frame,length+5));
        int[] palette=palettes.computeIfAbsent(colors,list -> list.stream().mapToInt(Integer::decode).toArray());
        if(palette.length==1 && !glow && !effect.equals("breathe") && !effect.equals("shine") && !effect.equals("type"))
            return Component.empty().append(Component.literal(name).withColor(palette[0]));
        MutableComponent result=Component.empty();
        double pulse=effect.equals("breathe") ? (1-Math.cos(frame*Math.PI/12))/2 : 0;
        int offset=0;
        for (int i=0;i<length;i++) {
            int point=name.codePointAt(offset);
            offset+=Character.charCount(point);
            double x=switch(effect) {
                case "wave","rainbow" -> (i+(double)frame)/6;
                default -> (double)i*(palette.length-1)/Math.max(1,length-1);
            };
            int slot=Math.floorMod((int)Math.floor(x),palette.length);
            int rgb=mix(palette[slot],palette[(slot+1)%palette.length],x-Math.floor(x));
            if (effect.equals("breathe")) rgb=mix(rgb,0xffffff,pulse*0.65);
            if (effect.equals("shine") || glow) {
                int distance=Math.abs(i-Math.floorMod(frame,length+6)+3);
                if (distance<3) rgb=mix(rgb,0xfff5cf,(3-distance)/3.0);
            }
            result.append(Component.literal(Character.toString(point)).withColor(rgb));
        }
        return result;
    }

    private Component channel(ServerPlayer p,String channel) {
        var title=mod.worn(p);
        String format=title==null?null:switch(channel){
            case "tab" -> title.tabFormat;
            case "chat" -> title.chatFormat;
            default -> title.headFormat;
        };
        if(format==null)return prefix(p,channel.equals("tab"),title);
        return format.isEmpty()?Component.empty():template(format,null,label(p,title));
    }
    Component prefix(ServerPlayer player) {return prefix(player,false,mod.worn(player));}
    private Component prefix(ServerPlayer player,boolean tab,Config.Title title) {
        if (Titles.bot(player)) {
            var bot=cfg.titles.get("bot");
            if(bot!=null && bot.original!=null)return cfg.legacy.prefix(cfg,player,bot,tab);
            return Component.literal(cfg.bot);
        }
        if (title==null) return Component.empty();
        if (title.original!=null) {
            if (title.levels==null) return cfg.legacy.prefix(cfg,player,title,tab);
            String color=tt.legacy.Text.colorOf(LegacyTitles.render(cfg,player,title));
            return tt.legacy.Text.of(tab?color+"[":cfg.legacy.prefix.replace("&f",color))
                .append(label(player,title)).append(tt.legacy.Text.of(tab?color+"] ":cfg.legacy.suffix.replace("&f",color)));
        }
        // A non-legacy prefix only depends on its rendered label and the current config.
        // Share it across TAB and nameplates until the label cache rolls over.
        Component rendered=label(player,title);
        Component cached=prefixes.get(rendered);
        if(cached!=null)return cached;
        Component result=template(cfg.prefixFormat,null,rendered);
        prefixes.put(rendered,result);
        return result;
    }

    private record Part(String key,Component literal,Integer color) {}
    private record Template(Part[] parts,boolean shared) {}

    private Template compiled(String text) {
        return templates.computeIfAbsent(text,Display::parse);
    }

    private static Template parse(String text) {
        var match=TOKEN.matcher(text);
        List<Part> parts=new ArrayList<>();
        int position=0;
        Integer color=null;
        boolean shared=true;
        while (match.find()) {
            if (match.start()>position) parts.add(literal(text.substring(position,match.start()),color));
            if (match.group(2)!=null) color=Integer.parseInt(match.group(2),16);
            else {
                String key=match.group(1);
                // Unknown placeholders are treated as personal so new fields default to isolation.
                switch (key) {
                    case "server","server_name","announcement","max","max_players","total_online",
                        "online","bots","fake_players","tps","mspt" -> {}
                    default -> shared=false;
                }
                parts.add(new Part(key,null,color));
            }
            position=match.end();
        }
        if (position<text.length()) parts.add(literal(text.substring(position),color));
        return new Template(parts.toArray(Part[]::new),shared);
    }

    private static Part literal(String text,Integer color) {
        var value=Component.literal(text);
        return new Part(null,color==null ? value : value.withColor(color),null);
    }

    Component template(String text,ServerPlayer p){
        return template(text,p,null);
    }

    Component template(String text,ServerPlayer p,Component message) {
        MutableComponent result=Component.empty();
        for (var part:compiled(text).parts()) {
            if (part.literal()!=null) result.append(part.literal());
            else {
                Component value=variable(part.key(),p,message);
                result.append(part.color()==null ? value : Component.empty().withColor(part.color()).append(value));
            }
        }
        return result;
    }

    private Component variable(String key,ServerPlayer p,Component message) {
        var list=mod.server.getPlayerList();
        return switch(key) {
            case "label","message" -> message==null?Component.empty():message;
            case "announcement" -> Component.literal(cfg.announcements.isEmpty() ? "" :
                cfg.announcements.get(Math.floorMod(mod.announcementIndex,cfg.announcements.size())));
            case "server","server_name" -> animate(cfg.server,cfg.palette,cfg.headerEffect,frame(0),false);
            case "max","max_players" -> number(list.getMaxPlayers());
            case "total_online" -> number(list.getPlayers().size());
            case "online" -> number(list.getPlayers().size()-(cfg.countBots?0:mod.botCount));
            case "bots","fake_players" -> number(mod.botCount);
            case "mspt" -> msptMetric.render(mod.mspt,-mod.mspt,-cfg.msptGood,-cfg.msptBad);
            case "tps" -> tpsMetric.render(mod.tps,mod.tps,cfg.tpsGood,cfg.tpsBad);
            default -> p==null ? Component.literal("%"+key+"%") : playerValue(key,p);
        };
    }

    private Component playerValue(String key,ServerPlayer p) {
        return switch(key) {
            case "player" -> Component.literal(p.getScoreboardName());
            case "display_name" -> p.getDisplayName();
            case "lp_group","lp_prefix","lp_suffix" -> mod.compat.meta(mod,p,key);
            case "title" -> prefix(p);
            case "tab_title" -> channel(p,"tab");
            case "chat_title" -> channel(p,"chat");
            case "head_title" -> channel(p,"head");
            case "title_rarity" -> {
                var t=mod.worn(p);
                yield Component.literal(t==null ? "" : cfg.rarities.get(t.rarity).name());
            }
            case "ping" -> {
                int ping=p.connection==null ? 0 : p.connection.latency();
                yield number(ping).withColor(color(-ping,-cfg.pingGood,-cfg.pingBad));
            }
            case "health" -> number((long)Math.ceil(p.getHealth())).withColor(
                color(p.getHealth()/p.getMaxHealth(),cfg.healthGood,cfg.healthBad));
            case "max_health" -> number((long)Math.ceil(p.getMaxHealth()));
            case "playtime" -> number(mod.stat(p,"custom/minecraft:play_time")/72000);
            case "deaths" -> number(mod.stat(p,"custom/minecraft:deaths"));
            case "blocks_mined","items_broken" -> number(mod.stat(p,key.equals("blocks_mined")?"mined/*":"broken/*"));
            case "title_count","title_total","title_progress" -> {
                var profile=mod.store.users.get(p.getUUID());
                int owned=0,total=publicTitles;
                if (profile!=null) for (String id:profile.owned) {
                    var t=cfg.titles.get(id);
                    if (t==null) continue;
                    owned++;
                    if (t.secret()) total++;
                }
                yield key.equals("title_progress") ? Component.literal((total==0?0:owned*100/total)+"%")
                    : number(key.equals("title_count")?owned:total);
            }
            default -> Component.literal("%"+key+"%");
        };
    }

    private MutableComponent number(long value) { return Component.literal(Long.toString(value)); }
    private int color(double score,double good,double bad) {
        return score>=good ? this.good : score>=bad ? warn : this.bad;
    }
    // Values change at the sample interval, not per viewer. Keep the exact formatter and thresholds.
    private final class Metric {
        private double previous;
        private Component cached;
        Component render(double value,double score,double good,double bad){
            if(cached==null || Double.compare(previous,value)!=0){
                previous=value;
                cached=Component.literal(String.format(Locale.ROOT,"%.1f",value)).withColor(color(score,good,bad));
            }
            return cached;
        }
    }
}
