package tt;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Only this boundary is referenced on a standalone Fabric server. */
final class Compatibility {
    private static boolean installed;
    private static boolean placeholders;
    private static boolean styled;
    private static boolean luck;
    private boolean warned;
    private final Map<UUID,Meta> metadata=new HashMap<>();
    private int metaTick=-1;
    // Async chat formatters must never touch vanilla stats, display caches or the world.
    private final Map<UUID,View> snapshots=new ConcurrentHashMap<>();
    record Meta(Component group,Component prefix,Component suffix){
        static final Meta EMPTY=new Meta(Component.empty(),Component.empty(),Component.empty());
    }
    record View(Component title,Component label,Component rarity,Component count){
        Component get(String key){
            return switch(key){
                case "title" -> title;
                case "label" -> label;
                case "rarity" -> rarity;
                case "count" -> count;
                default -> Component.empty();
            };
        }
    }
    static synchronized void register(){
        if(installed)return;
        installed=true;
        var loader=FabricLoader.getInstance();
        styled=loader.isModLoaded("styledchat");
        luck=loader.isModLoaded("luckperms");
        if(loader.isModLoaded("placeholder-api")){
            try{
                PlaceholderBridge.register();
                placeholders=true;
            }catch(RuntimeException|LinkageError error){
                Titles.LOG.warn("Optional Placeholder API unavailable, retaining built-in formatting",error);
            }
        }
        Titles.LOG.info("Optional integrations · Placeholder API {} · Styled Chat {} · LuckPerms {}",placeholders,styled,luck);
    }
    static boolean luckInstalled(){return luck;}
    boolean externalMessages(Config config){
        return config.styledChatOwnsMessages && styled && placeholders;
    }
    String status(Config config){
        return "Placeholder API="+placeholders+" · Styled Chat="+styled+
            " · formatter="+(externalMessages(config)?"Styled Chat":"TT")+" · LuckPerms="+luck;
    }
    Component meta(Titles mod,ServerPlayer player,String key){
        if(!luck || Titles.bot(player) || !mod.server.isSameThread())return Component.empty();
        if(metaTick!=mod.ticks){metadata.clear();metaTick=mod.ticks;}
        Meta data=metadata.computeIfAbsent(player.getUUID(),id->{
            try{return LuckBridge.read(id);}
            catch(RuntimeException|LinkageError e){
                if(!warned){warned=true;Titles.LOG.warn("LuckPerms metadata unavailable",e);}
                return Meta.EMPTY;
            }
        });
        return switch(key){
            case "lp_prefix" -> data.prefix();
            case "lp_suffix" -> data.suffix();
            default -> data.group();
        };
    }
    private View view(Titles mod,ServerPlayer player){
        var title=mod.worn(player);
        var display=mod.display;
        return new View(display.template("%chat_title%",player),
            title==null?Component.empty():display.label(player,title),
            display.template("%title_rarity%",player),
            display.template("%title_count%",player));
    }
    void refresh(Titles mod,ServerPlayer player){
        if(placeholders)snapshots.put(player.getUUID(),view(mod,player));
    }
    Component resolve(Titles mod,ServerPlayer player,String key){
        if(player==null || mod.server==null)return Component.empty();
        View value=mod.server.isSameThread()?view(mod,player):snapshots.get(player.getUUID());
        return value==null?Component.empty():value.get(key).copy();
    }
    void clear(){metadata.clear();snapshots.clear();}
    void remove(UUID id){metadata.remove(id);snapshots.remove(id);}
}
