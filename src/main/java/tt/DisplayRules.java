package tt;

import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import tt.wire.DisplayWire;
import tt.wire.DisplayWire.State;
import static tt.wire.DisplayWire.KEYS;
import static net.minecraft.commands.Commands.literal;

final class DisplayRules {
    static final int HEADER=0,FOOTER=1,TAB=2,HEAD=3,ACTION=4,BOSS=5,NOTICES=6;
    private static final List<String> NAMES=List.of("TAB 页眉","TAB 页脚","TAB 称号","头顶称号","快捷栏进度","顶部进度","解锁提示");
    private static final List<String> OPTIONS=List.of("optional_on","optional_off","force_on","force_off");
    private static final int ALL=(1<<KEYS.size())-1;
    private static final List<String> PERMISSIONS=KEYS.stream().map(key->"settings."+key).toList();
    private static final class Overrides {Map<String,String> rules=new LinkedHashMap<>();}
    private Overrides overrides=new Overrides();
    private Path path;
    private final String[] modes=new String[KEYS.size()];
    DisplayRules(){Arrays.fill(modes,"optional_on");}

    static void validate(Map<String,String> rules){
        for(var entry:rules.entrySet())
            if(!KEYS.contains(entry.getKey()) || !OPTIONS.contains(entry.getValue()))
                throw new IllegalArgumentException("Invalid display policy: "+entry);
    }
    void load(Path dir,Config cfg)throws Exception{
        path=dir.resolve("display-policy.json");
        if(Files.exists(path)){
            overrides=Config.read(path,Overrides.class);
            validate(overrides.rules);
        }
        apply(cfg);
    }
    private void apply(Config cfg){
        for(int i=0;i<KEYS.size();i++){
            String key=KEYS.get(i);
            modes[i]=overrides.rules.getOrDefault(key,cfg.features.display.getOrDefault(key,"optional_on"));
        }
    }
    void set(Config cfg,String key,String value)throws Exception{
        if(!KEYS.contains(key))throw new IllegalArgumentException(key);
        Overrides next=new Overrides();
        next.rules.putAll(overrides.rules);
        if(value.equals("default"))next.rules.remove(key);
        else next.rules.put(key,value);
        validate(next.rules);
        Store.atomicWrite(path,Config.JSON.toJson(next).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        overrides=next;
        apply(cfg);
    }
    static boolean enabled(Config cfg,int i){
        return switch(i){
            case HEADER,FOOTER,TAB -> cfg.showTab;
            case HEAD -> cfg.head;
            case ACTION -> !cfg.features.actionBar.mode.equals("off");
            case BOSS -> !cfg.features.bossBar.mode.equals("off");
            default -> true;
        };
    }
    static boolean show(Titles mod,ServerPlayer p,int i){
        if(!enabled(mod.config,i))return false;
        return mod.config.rules.visible(mod.store.users.get(p.getUUID()),i);
    }
    boolean visible(Store.Profile u,int i){
        String mode=modes[i];
        if(mode.equals("force_on"))return true;
        if(mode.equals("force_off"))return false;
        int bit=1<<i;
        if(u!=null && (u.displaySet&bit)!=0)return (u.displayOn&bit)!=0;
        return mode.equals("optional_on");
    }
    // Scope the permission snapshot to one operation so group changes take effect immediately.
    private static int editableMask(Config cfg,ServerPlayer p,int mask){
        for(int i=0;i<KEYS.size();i++){
            int bit=1<<i;
            if((mask&bit)!=0 && (!enabled(cfg,i) || cfg.rules.modes[i].startsWith("force_")))mask&=~bit;
        }
        if(mask==0 || !cfg.features.permissions.enabled || !Compatibility.luckInstalled())return mask;
        var source=p.createCommandSourceStack();
        if(!Access.player(source,"settings"))return 0;
        for(int i=0;i<KEYS.size();i++){
            int bit=1<<i;
            if((mask&bit)!=0 && !Access.player(source,PERMISSIONS.get(i)))mask&=~bit;
        }
        return mask;
    }
    static State state(Titles mod,ServerPlayer p){
        var u=mod.profile(p);
        int bits=(ALL ^ editableMask(mod.config,p,ALL))<<8;
        for(int i=0;i<KEYS.size();i++){
            if(!enabled(mod.config,i))bits|=65536<<i;
            else if(mod.config.rules.visible(u,i))bits|=1<<i;
            if((u.displaySet&(1<<i))!=0)bits|=16777216<<i;
        }
        return new State(bits);
    }
    static boolean change(Titles mod,ServerPlayer p,int index,String choice){
        if(Titles.bot(p) || index< -1 || index>=KEYS.size() || !Set.of("on","off","default").contains(choice)
                || index==-1 && !choice.equals("default"))return false;
        var u=mod.profile(p);
        int mask=editableMask(mod.config,p,index==-1?ALL:1<<index);
        if(mask==0)return false;
        int oldSet=u.displaySet,oldOn=u.displayOn;
        u.displaySet=choice.equals("default")?oldSet&~mask:oldSet|mask;
        u.displayOn=choice.equals("on")?oldOn|mask:oldOn&~mask;
        if(oldSet!=u.displaySet || oldOn!=u.displayOn){
            mod.store.save(p.getUUID());
            refresh(mod,p,mask);
        }
        return true;
    }
    private static void refresh(Titles mod,ServerPlayer p,int mask){
        if((mask&(1<<ACTION))!=0)mod.bars.remove(p.getUUID());
        if((mask&(1<<BOSS))!=0)mod.bosses.remove(p.getUUID());
        if((mask&15)!=0)mod.pending.add(p.getUUID());
    }
    static void push(Titles mod,ServerPlayer p){
        push(mod,p,null);
    }
    private static void push(Titles mod,ServerPlayer p,State snapshot){
        if(!Titles.bot(p) && mod.profile(p).requestedDisplay && ServerPlayNetworking.canSend(p,State.TYPE))
            ServerPlayNetworking.send(p,snapshot!=null?snapshot:state(mod,p));
    }
    static boolean request(Titles mod,ServerPlayer p,int code){
        if(code==DisplayWire.RESET)return change(mod,p,-1,"default");
        if(code<2 || code>=2+KEYS.size()*2)return false;
        return change(mod,p,(code-2)/2,(code&1)==1?"on":"off");
    }
    static void registerNetwork(){
        DisplayWire.register();
        ServerPlayNetworking.registerGlobalReceiver(DisplayWire.Request.TYPE,(request,ctx)->{
            var p=ctx.player();
            var mod=Titles.active;
            int code=request.code();
            if(mod==null || Titles.bot(p) || p.hasDisconnected() || code<0 || code>=2+KEYS.size()*2
                    || !ServerPlayNetworking.canSend(p,State.TYPE))return;
            var u=mod.profile(p);
            if(!u.requestedDisplay || mod.ticks-u.lastDisplayRequest>=20){
                u.displayRequests=0;
                u.lastDisplayRequest=mod.ticks;
            }
            if(u.displayRequests>=12)return;
            u.displayRequests++;
            u.requestedDisplay=true;
            request(mod,p,code);
            ServerPlayNetworking.send(p,state(mod,p));
        });
    }
    static void commands(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root){
        var settings=literal("settings").executes(c->settings(c.getSource(),-1,""));
        settings.then(literal("reset").executes(c->settings(c.getSource(),-1,"default")));
        var policy=literal("policy").requires(s->Access.admin(s,"policy")).executes(c->policy(c.getSource(),"",""));
        for(String key:KEYS){
            var sub=literal(key);
            for(String choice:List.of("on","off","default"))
                sub.then(literal(choice).executes(c->settings(c.getSource(),KEYS.indexOf(key),choice)));
            settings.then(sub);
            var rule=literal(key);
            for(String option:List.of("optional_on","optional_off","force_on","force_off","default"))
                rule.then(literal(option).executes(c->policy(c.getSource(),key,option)));
            policy.then(rule);
        }
        root.then(settings);root.then(policy);
    }
    private static int settings(CommandSourceStack source,int index,String choice){
        var mod=Titles.active;
        var p=source.getPlayer();
        if(mod==null || p==null || Titles.bot(p))return 0;
        boolean zh=mod.chinese(p);
        if(!choice.isEmpty() && !change(mod,p,index,choice))
            return CommandsTT.fail(source,zh?"该显示项已锁定或未启用":"Locked or disabled");
        var state=state(mod,p);
        var text=Component.literal(zh?"显示设置 · /tt settings reset":"Display · /tt settings reset");
        for(int i=0;i<KEYS.size();i++){
            String key=KEYS.get(i);
            boolean on=state.visible(i);
            String status=state.unavailable(i)?(zh?"未启用":"disabled"):(on?(zh?"显示":"on"):(zh?"隐藏":"off"));
            if(state.locked(i) && !state.unavailable(i))status+=zh?" · 已锁定":" · locked";
            var line=Component.literal("\n"+(zh?NAMES.get(i):key)+"  ["+status+"]")
                .withColor(state.locked(i)?0xAAAAAA:on?0x80EF99:0xFFBC90);
            if(!state.locked(i))line.withStyle(s->s.withClickEvent(new ClickEvent.RunCommand("/tt settings "+key+(on?" off":" on"))));
            text.append(line);
        }
        p.sendSystemMessage(text);
        if(!choice.isEmpty())push(mod,p,state);
        return 1;
    }
    private static int policy(CommandSourceStack source,String key,String value){
        var mod=Titles.active;
        if(mod==null)return 0;
        var rules=mod.config.rules;
        if(!key.isEmpty()){
            try{rules.set(mod.config,key,value);}
            catch(Exception e){Titles.LOG.error("Cannot save display rules",e);return CommandsTT.fail(source,"保存失败 / Save failed");}
            mod.store.audit(source.getTextName(),new UUID(0,0),"display-policy",key+"="+value);
            for(var p:mod.server.getPlayerList().getPlayers())if(!Titles.bot(p)){
                refresh(mod,p,1<<KEYS.indexOf(key));push(mod,p);
            }
        }
        var out=new StringJoiner("\n");
        for(int i=0;i<KEYS.size();i++)out.add(KEYS.get(i)+" · "+rules.modes[i]+
            (enabled(mod.config,i)?"":" (未启用 / disabled)"));
        return CommandsTT.reply(source,out.toString());
    }
}
