package tt;

import java.util.List;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import static net.minecraft.commands.Commands.*;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;

final class CommandsTT {
    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("tt").executes(c -> open(c.getSource().getPlayerOrException()));
        DisplayRules.commands(root);
        root.then(literal("sponsor")
                .then(literal("off").executes(c->Sponsor.set(c.getSource(),false)))
                .then(literal("on").executes(c->Sponsor.set(c.getSource(),true))));
        var layout=literal("layout").requires(s->Access.player(s,"layout")).executes(c->layout(c.getSource(),null));
        for(String option:List.of("single","double","split","default"))
            layout.then(literal(option).executes(c->layout(c.getSource(),option)));
        root.then(layout);
        var top=literal("top").requires(s->Access.player(s,"top")).executes(c->Reports.report(c.getSource(),"collection",""));
        for(String type:List.of("collection","rarity"))top.then(literal(type).executes(c->Reports.report(c.getSource(),type,"")));
        top.then(literal("progress").then(argument("id",StringArgumentType.word()).executes(c->
            Reports.report(c.getSource(),"progress",getString(c,"id")))));
        root.then(top);
        var rank=literal("rank").requires(s->Access.player(s,"rank")).executes(c->RankMenu.open(c.getSource(),"",""));
        for(String board:List.of("collection","rarity","progress")){
            var sub=literal(board).executes(c->RankMenu.open(c.getSource(),board,""));
            if(board.equals("progress"))sub.then(argument("id",StringArgumentType.word())
                .executes(c->RankMenu.open(c.getSource(),board,getString(c,"id"))));
            rank.then(sub);
        }
        root.then(rank);
        var backup=literal("backup");
        for(String op:List.of("create","list","cancel","restore")){
            var sub=literal(op).requires(s->Access.admin(s,"backup."+op));
            if(op.equals("restore")){
                sub.then(argument("id",StringArgumentType.word()).then(literal("confirm")
                    .executes(c->archive(c.getSource(),op,getString(c,"id")))));
            }else{
                sub.executes(c->archive(c.getSource(),op,""));
                if(op.equals("list"))sub.then(argument("page",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                    .executes(c->archive(c.getSource(),op,Integer.toString(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c,"page")))));
            }
            backup.then(sub);
        }
        root.then(backup);
        root.then(literal("rate").requires(s->Access.player(s,"rate")).then(argument("id",StringArgumentType.word()).executes(c->
            Reports.report(c.getSource(),"rate",getString(c,"id")))));
        var offline=literal("offline");
        for(String action:List.of("give","revoke","inspect")){
            var user=argument("player",StringArgumentType.word());
            if(action.equals("inspect"))user.executes(c->Reports.offline(c.getSource(),action,getString(c,"player"),""));
            else user.then(argument("id",StringArgumentType.word()).executes(c->
                Reports.offline(c.getSource(),action,getString(c,"player"),getString(c,"id"))));
            offline.then(literal(action).requires(s->Access.admin(s,"offline."+action)).then(user));
        }
        root.then(offline);
        for (String alias:List.of("language","lang")) {
            var node=literal(alias).requires(s->Access.player(s,"language")).executes(c->language(c.getSource(),null));
            for(String mode:TitleLanguage.MODES)
                node.then(literal(mode).executes(c->language(c.getSource(),mode)));
            root.then(node);
        }
        root.then(literal("list").requires(s->Access.player(s,"menu")).executes(c -> open(c.getSource().getPlayerOrException())));
        root.then(literal("untrack").executes(c -> track(c.getSource().getPlayerOrException(),"")));
        for (String name:List.of("progress","track")) {
            var command=literal(name).requires(s->Access.player(s,name));
            if (name.equals("progress"))
                command.executes(c -> showProgress(c.getSource().getPlayerOrException(),null));
            command.then(argument("id",StringArgumentType.word()).suggests((ctx,b) -> {
                var mod=Titles.active;
                var p=ctx.getSource().getPlayer();
                if (mod!=null && p!=null && !Titles.bot(p)) {
                    var progress=new Progress(mod,p);
                    for (var t:mod.config.titles.values())
                        if (t.id.startsWith(b.getRemaining()) && (name.equals("track")?progress.trackable(t):progress.visible(t)))
                            b.suggest(t.id);
                }
                return b.buildFuture();
            }).executes(c -> {
                var p=c.getSource().getPlayerOrException();
                String id=getString(c,"id");
                return name.equals("track")?track(p,id):showProgress(p,id);
            }));
            root.then(command);
        }
        root.then(literal("page").requires(s->Access.player(s,"menu")).then(argument("number",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(c -> {
            var p=c.getSource().getPlayerOrException();
            if(Titles.active==null || Titles.bot(p))return 0;
            Menu.open(p,"",com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c,"number")-1);
            return 1;
        })));
        root.then(literal("help").executes(c -> reply(c.getSource(),"/tt · settings | layout | rank | top [collection|rarity|progress ID] | rate ID | language [zh_cn|en_us|auto|default] | list | page <n> | progress [id] | track <id> | untrack | search <text> | equip <id> | favorite <id> | unequip")));
        root.then(literal("unequip").requires(s->Access.player(s,"unequip")).executes(c -> change(c.getSource(),c.getSource().getPlayerOrException(),"unequip","")));
        for (String action : new String[]{"equip","favorite","resetfirst","give","revoke","setfirst"}) {
            var node = literal(action);
            var title = argument("id",StringArgumentType.word()).suggests((ctx,b) -> {
                if (Titles.active != null) {
                    var mod = Titles.active;
                    var player = ctx.getSource().getPlayer();
                    for (var t : mod.config.titles.values())
                        if ((!t.secret() && !t.masked() || player != null && LegacyTitles.available(player,mod.profile(player),t)
                            || Access.admin(ctx.getSource(),action)) && t.id.startsWith(b.getRemaining())) b.suggest(t.id);
                }
                return b.buildFuture();
            });
            if (action.equals("equip") || action.equals("favorite")) {
                node.requires(s->Access.player(s,action));
                node.then(title.executes(c -> change(c.getSource(),c.getSource().getPlayerOrException(),action,getString(c,"id"))));
            } else {
                node.requires(s->Access.admin(s,action));
                if (action.equals("resetfirst"))
                    node.then(title.executes(c -> {
                        if (Titles.active==null) return 0;
                        String id=getString(c,"id");
                        Titles.active.store.firsts.remove(id);
                        Titles.active.store.audit(c.getSource().getTextName(),new java.util.UUID(0,0),"resetfirst",id);
                        Titles.active.store.saveFirsts();
                        var target=Titles.active.config.titles.get(id);
                        return reply(c.getSource(),TitleFeedback.success(chinese(c.getSource()),"resetfirst",
                            target==null?id:target.name,"",false));
                    }));
                else node.then(argument("player",EntityArgument.player()).then(title.executes(c ->
                    change(c.getSource(),EntityArgument.getPlayer(c,"player"),action,getString(c,"id")))));
            }
            root.then(node);
        }
        for (String action : new String[]{"validate","reload","debug","preview","importfirsts"}) {
            root.then(literal(action).requires(s->Access.admin(s,action)).executes(c -> {
                var mod = Titles.active;
                if (mod == null) return fail(c.getSource(),"请检查日志 / Check server log");
                try {
                    if (action.equals("importfirsts")) return reply(c.getSource(),"首获导入 / Imported: "+History.importFirsts(mod));
                    if (action.equals("debug")) return reply(c.getSource(),"Profiles: "+mod.store.users.size()+" · Firsts: "+mod.store.firsts.size()+" · Titles: "+mod.config.titles.size()+" · "+mod.store.status()+" · "+mod.compat.status(mod.config));
                    if (action.equals("preview")) {
                        var viewer = c.getSource().getPlayerOrException();
                        c.getSource().sendSuccess(() -> mod.display.template(mod.config.header,viewer,Component.empty())
                            .copy().append("\n").append(mod.row(viewer)).append("\n")
                            .append(mod.display.template(mod.config.footer,viewer,Component.empty())),false);
                        return 1;
                    }
                    Config cfg = Config.load(action.equals("reload"));
                    if (action.equals("reload")) {
                        mod.reload(cfg);
                    }
                    return reply(c.getSource(),action+" OK · "+cfg.titles.size());
                } catch (Exception e) {
                    Titles.LOG.error("Config error",e);
                    return fail(c.getSource(),"Error: "+e.getMessage());
                }
            }));
        }
        for (String action : new String[]{"sync","inspect"}) root.then(literal(action).requires(s->Access.admin(s,action))
            .then(argument("player",EntityArgument.player()).executes(c -> {
                var p = EntityArgument.getPlayer(c,"player");
                if (Titles.active == null || Titles.bot(p)) return 0;
                var progress = new Progress(Titles.active,p);
                if (action.equals("sync")) progress.check(true);
                return reply(c.getSource(),p.getScoreboardName()+" "+progress.profile.owned+" "+progress.profile.events);
            })));
        root.then(literal("search").requires(s->Access.player(s,"menu")).then(argument("query",StringArgumentType.greedyString()).executes(c -> {
            var p=c.getSource().getPlayerOrException();
            if (Titles.active==null || Titles.bot(p)) return 0;
            Menu.open(p,getString(c,"query"));
            return 1;
        })));
        root.then(literal("event").requires(s->Access.admin(s,"event"))
            .then(argument("player",EntityArgument.player()).then(argument("key",StringArgumentType.word()).executes(c -> {
                var p=EntityArgument.getPlayer(c,"player");
                if (Titles.active==null || Titles.bot(p)) return 0;
                String key=getString(c,"key");
                Titles.active.event(p,"EVENT:"+key);
                return reply(c.getSource(),"✓ "+key);
            }))));
        dispatcher.register(root);
    }

    private static int archive(CommandSourceStack source,String op,String id){
        var mod=Titles.active;
        if(mod==null)return 0;
        var options=mod.config.features.backup;
        if(!options.enabled && !op.equals("cancel"))return fail(source,"备份已关闭 / Backup disabled");
        if(op.equals("create"))mod.store.saveAll(mod.dirty);
        mod.store.archive(op,id,options.keep).whenComplete((msg,error)->mod.server.execute(()->{
            if(error!=null){
                Titles.LOG.warn("Backup operation failed: "+op,error);
                fail(source,"备份操作失败 / Backup failed: "+error.getMessage());
            }else{
                if(!op.equals("list") && Titles.active==mod)
                    mod.store.audit(source.getTextName(),new java.util.UUID(0,0),"backup-"+op,id);
                reply(source,"TT · "+msg);
            }
        }));
        return 1;
    }

    static int track(ServerPlayer p,String id) {
        if(!id.isEmpty() && !Access.player(p.createCommandSourceStack(),"track"))return 0;
        var mod=Titles.active;
        if (mod==null || Titles.bot(p)) return 0;
        var progress=new Progress(mod,p);
        var t=mod.config.titles.get(id);
        boolean zh=mod.chinese(p);
        if (!id.isEmpty() && !progress.trackable(t)) {
            p.sendSystemMessage(Component.literal(zh?"无法追踪此称号":"Title unavailable for tracking"));
            return 0;
        }
        if (!progress.profile.tracked.equals(id)) {
            mod.bars.remove(p.getUUID());
            mod.bosses.remove(p.getUUID());
            progress.profile.tracked=id;
            mod.store.save(p.getUUID());
        }
        p.sendSystemMessage(Component.literal(id.isEmpty()?(zh?"已取消追踪":"Stopped tracking"):
            (zh?"正在追踪 · ":"Tracking · ")+t.name+"  /tt progress"));
        return 1;
    }

    static int showProgress(ServerPlayer p,String id) {
        var mod=Titles.active;
        if (mod==null || Titles.bot(p)) return 0;
        var progress=new Progress(mod,p);
        if (progress.cleanup()) mod.store.save(p.getUUID());
        if (id==null) {
            id=progress.profile.tracked;
            if (id.isEmpty()) return open(p);
        }
        var t=mod.config.titles.get(id);
        boolean zh=mod.chinese(p);
        if (!progress.visible(t)) {
            p.sendSystemMessage(Component.literal(zh?"找不到此称号":"Unknown title"));
            return 0;
        }
        var result=Component.literal(Levels.name(progress,t)+(progress.available(t)?
            (zh?" · 已解锁":" · Unlocked"):(zh?" · 未持有":" · Not owned"))).withColor(0x80DDC0);
        var details=new ProgressText(mod,progress).details(t);
        for (var line:details.subList(0,Math.min(24,details.size()))) result.append("\n").append(line);
        if (details.size()>24) result.append("\n… /tt search "+id);
        p.sendSystemMessage(result);
        return 1;
    }

    static int layout(CommandSourceStack source,String option) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var mod=Titles.active;
        var p=source.getPlayerOrException();
        if(mod==null || Titles.bot(p))return 0;
        if(option!=null){
            mod.profile(p).menu=option;
            mod.store.save(p.getUUID());
            if(p.containerMenu instanceof Menu)Menu.open(p);
        }
        boolean zh=mod.chinese(p);
        var result=Component.literal((zh?"称号菜单 · ":"Title menu · ")+Menu.mode(mod,p));
        for(String key:List.of("single","double","split","default")){
            String label=zh?switch(key){case "single"->"单箱";case "double"->"大箱";case "split"->"分类大箱";default->"跟随服务器";}:key;
            result.append(Component.literal(" ["+label+"]").withStyle(s->s.withColor(0x80DDC0).withClickEvent(
                new net.minecraft.network.chat.ClickEvent.RunCommand("/tt layout "+key))));
        }
        source.sendSuccess(()->result,false);
        return 1;
    }

    static int language(CommandSourceStack source,String mode) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var mod=Titles.active;
        var p=source.getPlayerOrException();
        if(mod==null || Titles.bot(p))return 0;
        var user=mod.profile(p);
        if(mode!=null && !mode.equals(user.language)){
            user.language=mode;
            mod.store.save(p.getUUID());
            if(p.containerMenu instanceof Menu menu)menu.reopen();
        }
        boolean zh=mod.chinese(p);
        String current=TitleLanguage.name(user.language,zh);
        if ("auto".equals(user.language) || "default".equals(user.language))
            current+=" · "+(zh?"简体中文":"English");
        var message=Component.literal((zh?"称号语言 · ":"Title language · ")+current);
        if(mode==null){
            message.append("\n");
            for(String choice:TitleLanguage.MODES){
                message.append(Component.literal("["+TitleLanguage.name(choice,zh)+"] ")
                    .withStyle(style->style.withColor(0x80DDC0).withClickEvent(
                        new net.minecraft.network.chat.ClickEvent.RunCommand("/tt language "+choice))));
            }
        }
        source.sendSuccess(()->message,false);
        return 1;
    }

    static int open(ServerPlayer player) {
        if (Titles.active == null || Titles.bot(player) || !Access.player(player.createCommandSourceStack(),"menu")) return 0;
        Menu.open(player);
        return 1;
    }

    private static boolean chinese(CommandSourceStack source) {
        var p=source.getPlayer();
        return p==null ? Titles.active==null || !"en_us".equals(Titles.active.config.language) : Titles.active.chinese(p);
    }

    static int change(CommandSourceStack source,ServerPlayer p,String action,String id) {
        if((action.equals("equip") || action.equals("favorite") || action.equals("unequip"))
                && !Access.player(source,action))return 0;
        var mod = Titles.active;
        if (mod == null || Titles.bot(p)) return 0;
        var progress = new Progress(mod,p);
        if (progress.cleanup()) mod.store.save(p.getUUID());
        var user = progress.profile;
        boolean zh=chinese(source);
        var title = mod.config.titles.get(id);
        if (!action.equals("unequip") && (title==null || (action.equals("equip") || action.equals("favorite")) && !progress.visible(title))) {
            source.sendFailure(Component.literal(zh?"未知称号":"Unknown title"));
            return 0;
        }
        switch (action) {
            case "unequip" -> user.equipped = "";
            case "give" -> {
                if (System.currentTimeMillis()>=title.expireAt) return fail(source,zh?"该称号已过期":"Expired");
                if(!Campaign.hasSpace(mod,p.getUUID(),title))return fail(source,zh?"该称号名额已满":"No places left");
                if (!user.owned.contains(id)) progress.unlock(title,true);
                progress.check(true);
            }
            case "revoke" -> Campaign.revoke(user,id);
            case "setfirst" -> mod.store.firsts.put(id,new Store.First(p.getUUID(),p.getScoreboardName(),System.currentTimeMillis(),"admin"));
            default -> {
                if (!progress.available(title)) return fail(source,zh?"尚未解锁该称号":"Locked");
                if (action.equals("equip")) {
                    if (!progress.wearable(title)) return fail(source,zh?"当前无法佩戴该称号":"Unavailable");
                    user.equipped=id;
                    Campaign.sound(p,title.equipSound);
                }
                else if (!user.favorites.add(id)) user.favorites.remove(id);
            }
        }
        mod.sortDirty = true;
        mod.store.save(p.getUUID());
        mod.store.audit(source.getTextName(),p.getUUID(),action,id);
        return reply(source,TitleFeedback.success(zh,action,title==null?"":Levels.name(progress,title),
            p.getScoreboardName(),user.favorites.contains(id)));
    }

    static int fail(CommandSourceStack source,String text) {
        source.sendFailure(Component.literal(text));
        return 0;
    }

    static int reply(CommandSourceStack source,String text) {
        source.sendSuccess(() -> Component.literal(text),false);
        return 1;
    }
}
