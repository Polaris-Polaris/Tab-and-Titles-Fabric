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
    private boolean externalHeader;
    private static final Map<String,String> detected=new LinkedHashMap<>();
    private static final List<String> WATCH=List.of(
        "carpet","carpet-tis-addition","carpet-fga-addition","carpet-org-addition","gca_wrapper",
        "lithium","ferritecore","c2me","krypton","voicechat","servux","inventory-menu",
        "eclipsescustomname","essential_commands","styledchat","placeholder-api","luckperms",
        "tab","styledplayerlist","saotitle","fabricproxy_lite");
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
        for(String id:WATCH)loader.getModContainer(id).ifPresent(container->
            detected.put(id,container.getMetadata().getVersion().getFriendlyString()));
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
    static List<String> warnings(Config c,Set<String> ids,boolean papi,boolean external){
        var result=new ArrayList<String>();
        boolean chat=ids.contains("styledchat");
        if(c.messages && (c.chat || c.joins || c.leaves || c.deaths)){
            if(c.styledChatOwnsMessages && (!chat || !papi))
                result.add("未能交接聊天格式，TT 继续处理。请检查 Styled Chat 和 Placeholder API。");
            else if(chat && !c.styledChatOwnsMessages)
                result.add("Styled Chat 与 TT 可能重复排版。若由前者负责，请在配置好模板后设置 styledChatOwnsMessages: true。");
        }
        if(c.features.permissions.enabled && !ids.contains("luckperms"))
            result.add("权限节点已启用但缺少 LuckPerms，当前使用原版权限。");
        if(c.showTab){
            for(String id:List.of("tab","styledplayerlist","saotitle"))
                if(ids.contains(id))result.add(id+" 可能也在控制玩家列表。请只保留一方负责，TT 可设 showTab: false。");
            if(external && !c.mergeHud)
                result.add("检测到外部 TAB 页眉页脚，当前未合并。若显示交替覆盖，可设 mergeHud: true。");
        }
        return result;
    }
    void observeHeader(Config c){
        if(externalHeader)return;
        externalHeader=true;
        if(!c.mergeHud)Titles.LOG.warn("External TAB header/footer detected with mergeHud=false. Enable mergeHud to combine.");
    }
    void report(Config c){
        externalHeader=false;
        Titles.LOG.info("Compatibility / 兼容性 · {}",summary(c));
        for(String line:warnings(c,detected.keySet(),placeholders,false))Titles.LOG.warn("[TT] {}",line);
    }
    private String summary(Config config){
        String formatter=!config.messages?"off":externalMessages(config)?"Styled Chat":"TT";
        return "formatter="+formatter+" · permissions="+(config.features.permissions.enabled && luck?"LuckPerms":"vanilla")
            +" · TAB="+(config.showTab?(config.mergeHud?"merge":"own"):"off")
            +" · externalHeader="+externalHeader+" · detected="+detected;
    }
    String status(Config config){
        var warnings=warnings(config,detected.keySet(),placeholders,externalHeader);
        return "Placeholder API="+placeholders+" · Styled Chat="+styled+
            " · LuckPerms="+luck+" · "+summary(config)
            +(warnings.isEmpty()?"":"\n[TT] "+String.join("\n[TT] ",warnings));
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
