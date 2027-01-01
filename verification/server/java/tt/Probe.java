package tt;
import java.util.*;
import java.nio.file.*;
import net.minecraft.server.*;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import com.mojang.authlib.GameProfile;
public class Probe implements net.fabricmc.api.DedicatedServerModInitializer {
    // New installations deliberately start with no ranks. Only the probe creates these fixtures.
    static Path fixture(String name) throws Exception {
        Path dir=Files.createTempDirectory(Path.of("."),name);
        Files.createDirectories(dir.resolve("rarities"));
        for(String rank:List.of("common","rare","legendary"))
            Files.writeString(dir.resolve("rarities/"+rank+".yml"),"name: "+rank+"\ncolors: ['#AADDFF']\n");
        return dir;
    }
    static void single(Menu menu,int slot,int button,net.minecraft.world.inventory.ContainerInput input,ServerPlayer p) {
        menu.clicked(slot,button,input,p);
        menu.pollInput(System.nanoTime()+500_000_000L);
    }
    static void expect(boolean ok,String detail) {
        if(!ok) throw new AssertionError(detail);
        System.out.println("TT PASS "+detail);
    }
    static void measure(Titles mod,String label,int n,boolean mine) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long[] times=new long[5],alloc=new long[5];
        int count=0;
        var players=mod.server.getPlayerList().getPlayers();
        for(int r=-2;r<5;r++) {
            long bytes=bean.getCurrentThreadAllocatedBytes(),start=System.nanoTime();
            for(int i=0;i<n;i++){
                if (mine && i%4==0) {
                    count++;
                    for(var p:players) p.getStats().setValue(p,Stats.BLOCK_MINED.get(label.endsWith("stone")?Blocks.STONE:Blocks.DIRT),count);
                }
                mod.tick();
            }
            long elapsed=System.nanoTime()-start;
            if (r>=0) {times[r]=elapsed/n;alloc[r]=(bean.getCurrentThreadAllocatedBytes()-bytes)/n;}
        }
        Arrays.sort(times);Arrays.sort(alloc);
        System.out.println("TT BENCH "+label+" ns/tick="+times[2]+" bytes/tick="+alloc[2]+" ns_range="+times[0]+"-"+times[4]);
    }
    private static volatile int checksum;
    private static void settingsBench(Titles mod,List<ServerPlayer> players){
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long[] times=new long[7],alloc=new long[7];
        int n=20000;
        for(int round=-4;round<times.length;round++){
            int total=0;
            long bytes=bean.getCurrentThreadAllocatedBytes(),start=System.nanoTime();
            for(int i=0;i<n;i++)total+=DisplayRules.state(mod,players.get(i%players.size())).bits();
            checksum=total;
            if(round>=0){
                times[round]=(System.nanoTime()-start)/n;
                alloc[round]=(bean.getCurrentThreadAllocatedBytes()-bytes)/n;
            }
        }
        Arrays.sort(times);Arrays.sort(alloc);
        System.out.println("TT BENCH settings ns/request="+times[3]+" bytes/request="+alloc[3]);
    }
    @SuppressWarnings("unchecked")
    private static void displayBench(Titles mod,List<ServerPlayer> players)throws Exception{
        var cfg=mod.config.features;
        String action=cfg.actionBar.mode,boss=cfg.bossBar.mode;
        var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        var directory=(Map<UUID,ServerPlayer>)field.get(mod.server.getPlayerList());
        for(var p:players){
            directory.put(p.getUUID(),p);
            mod.profile(p).tracked="bench300";
        }
        cfg.actionBar.mode="changes";
        cfg.bossBar.mode="changes";
        measure(mod,"tracked-stone",12000,true);
        expect(players.stream().allMatch(p->mod.bosses.get(p.getUUID())!=null),"All eight progress bars active");
        cfg.actionBar.mode="always";cfg.bossBar.mode="always";
        measure(mod,"tracked-idle",12000,false);
        cfg.actionBar.mode=action;cfg.bossBar.mode=boss;
        for(var p:players){
            mod.profile(p).tracked="";
            mod.bars.remove(p.getUUID());mod.bosses.remove(p.getUUID());
            mod.profile(p).displaySet=1<<DisplayRules.TAB;
        }
        var actions=EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME);
        long[] times=new long[7],alloc=new long[7];
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        int n=1000;
        for(int r=-3;r<7;r++){
            int count=0;
            long bytes=bean.getCurrentThreadAllocatedBytes(),start=System.nanoTime();
            for(int i=0;i<n;i++){
                var packet=new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(actions,players);
                for(var p:players)count+=mod.forViewer(p,packet).entries().getFirst().displayName().getString().length();
            }
            checksum=count;
            if(r>=0){times[r]=(System.nanoTime()-start)/n;alloc[r]=(bean.getCurrentThreadAllocatedBytes()-bytes)/n;}
        }
        Arrays.sort(times);Arrays.sort(alloc);
        System.out.println("TT BENCH hidden-tab ns/batch="+times[3]+" bytes/batch="+alloc[3]);
        for(var p:players){
            mod.profile(p).displaySet=0;
            directory.remove(p.getUUID());
        }
    }
    @SuppressWarnings("unchecked")
    static void bench(Titles mod) throws Exception {
        var server=mod.server;
        var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
        field.setAccessible(true);
        var players=(List<ServerPlayer>)field.get(server.getPlayerList());
        var cfg=mod.config=Config.load();
        mod.display=new Display(mod,cfg);
        measure(mod,"idle",200000,false);
        for(int i=0;i<8;i++) {
            var profile=new GameProfile(UUID.randomUUID(),"Bench"+i);
            var p=new ServerPlayer(server,server.overworld(),profile,ClientInformation.createDefault());
            p.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND){
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet,io.netty.channel.ChannelFutureListener listener,boolean flush) {}
            },p,CommonListenerCookie.createInitial(profile,false));
            players.add(p);
            var saved=mod.profile(p);
            saved.equipped="miner";saved.owned.add("miner");saved.unlocked.put("miner",System.currentTimeMillis());
        }
        measure(mod,"eight",4000,false);
        var index=Config.class.getDeclaredMethod("index",Config.Title.class,List.class);index.setAccessible(true);
        var advancements=server.getAdvancements().getAllAdvancements().stream().map(a->a.id().toString()).sorted().limit(200).toList();
        for(int i=0;i<400;i++) {
            var title=new Config.Title();title.id="bench"+i;title.name=title.id;title.rarity="rare";
            title.conditions=List.of(i<200 ? new Config.Condition("ADVANCEMENT",advancements.get(i),1,null,0)
                : new Config.Condition("BLOCKS_MINED","minecraft:stone",100000+i,null,0));
            cfg.titles.put(title.id,title);
            index.invoke(cfg,title,title.conditions);
        }
        mod.display=new Display(mod,cfg);
        measure(mod,"eight400",2000,true);
        measure(mod,"eight400stone",2000,true);
        for (var p:players) {
            Menu.open(p);
            mod.profile(p).tracked="bench300";
        }
        measure(mod,"eight400menu",2000,false);
        for (var p:players) { p.closeContainer();mod.profile(p).tracked=""; }
        // Optional sustained run. Reuse the same JVM and players to capture warm-up separately.
        int rounds=Integer.getInteger("tt.displayRounds",1);
        for(int round=0;round<rounds;round++)displayBench(mod,players);
        if(Boolean.getBoolean("tt.settingsBench"))settingsBench(mod,players);
        var test=players.getFirst();
        test.getStats().setValue(test,Stats.BLOCK_MINED.get(Blocks.DIRT),9999);
        var dirt=mod.candidates(test);
        expect(dirt.contains(cfg.titles.get("miner")) && !dirt.contains(cfg.titles.get("bench200")),"wildcard only on dirt");
        test.getStats().setValue(test,Stats.BLOCK_MINED.get(Blocks.STONE),42);
        expect(mod.candidates(test).contains(cfg.titles.get("bench200")),"specific stone stat");
        cfg.header="&#FF00FF%player%";cfg.footer="%player% %health%";
        mod.display=new Display(mod,cfg);
        mod.pending.add(test.getUUID());mod.tick();
        var headers=Titles.class.getDeclaredField("headers");headers.setAccessible(true);
        var sent=(Map<UUID,net.minecraft.network.protocol.game.ClientboundTabListPacket>)headers.get(mod);
        expect(players.stream().allMatch(p -> sent.get(p.getUUID()).header().getString().equals(p.getScoreboardName())
            && sent.get(p.getUUID()).footer().getString().startsWith(p.getScoreboardName()+" ")),"personal header and footer");
        DisplayRules.change(mod,test,DisplayRules.FOOTER,"off");
        mod.tick();
        expect(sent.get(test.getUUID()).footer().getString().isEmpty() &&
            !sent.get(players.get(1).getUUID()).footer().getString().isEmpty(),"Independent viewer footers");
        DisplayRules.change(mod,test,DisplayRules.FOOTER,"default");mod.tick();
        var external=net.minecraft.network.chat.Component.literal("Carpet");
        var combined=mod.combine(test,new net.minecraft.network.protocol.game.ClientboundTabListPacket(external,external));
        expect(combined.header().getString().equals("Bench0\nCarpet"),"hud merge");
        var progress=new Progress(mod,test);
        var yes=new Config.Condition("BLOCKS_MINED","minecraft:stone",42,null,0);
        var no=new Config.Condition("MANUAL",null,1,null,0);
        expect(progress.complete(List.of(yes,no),"ANY",0) && !progress.complete(List.of(yes,no),"ALL",0)
            && progress.complete(List.of(yes,no,yes),"COUNT",2) && !progress.complete(List.of(no,no,yes),"COUNT",2),"group checks");
        mod.config.features.bossBar.mode="always";
        mod.config.features.actionBar.mode="changes";
        for(var p:players)mod.profile(p).tracked="bench300";
        soak(mod,players);
        if(rounds==1){
            for(var p:players)mod.bars.refresh(mod,p,true,true);
            expect(!mod.bosses.empty() && !mod.bars.empty(),"Both tracking channels sampled before disconnect");
        }
        // Disconnect each player through the same cleanup path used by Fabric.
        for(var player:List.copyOf(players)){
            mod.pending.add(player.getUUID());
            mod.dirty.add(player.getUUID());
            mod.disconnect(player);
            players.remove(player);
        }
        expect(mod.previous.isEmpty() && mod.teams.isEmpty() && mod.order.isEmpty() && sent.isEmpty() &&
            mod.dimensions.isEmpty() && mod.external.isEmpty() && mod.pending.isEmpty() && mod.dirty.isEmpty(),
            "all eight session caches released");
        if(rounds==1)expect(mod.bars.empty() && mod.bosses.empty(),"No tracking cache after disconnect");
        var asyncView=java.util.concurrent.CompletableFuture.supplyAsync(()->mod.compat.resolve(mod,test,"count").getString());
        expect(asyncView.get(5,java.util.concurrent.TimeUnit.SECONDS).isEmpty(),"no stale async placeholder after disconnect");
        expect(mod.store.users.containsKey(test.getUUID()),"disconnect keeps persistent profile");
    }

    private static long liveHeap(){
        System.gc();
        var vm=Runtime.getRuntime();
        return (vm.totalMemory()-vm.freeMemory())/(1024*1024);
    }

    // Optional accelerated main-thread workload, never invoked by the distributed mod.
    private static void soak(Titles mod,List<ServerPlayer> players)throws Exception{
        int duration=Integer.getInteger("tt.soakTicks",0);
        if(duration<=0)return;
        long start=System.nanoTime();
        long baseline=liveHeap();
        var first=players.getFirst();
        var stat=Stats.BLOCK_MINED.get(Blocks.DIRT);
        var headers=Titles.class.getDeclaredField("headers");headers.setAccessible(true);
        var cache=Compatibility.class.getDeclaredField("snapshots");cache.setAccessible(true);
        var checks=Titles.class.getDeclaredField("checks");checks.setAccessible(true);
        for(int i=0;i<duration;i++){
            if(i%40==0)first.getStats().setValue(first,stat,10000+i/40);
            if(i%1200==0){
                mod.profile(first).menu=List.of("single","double","split").get((i/1200)%3);
                Menu.open(first);
            }else if(i%1200==140)first.closeContainer();
            mod.tick();
            if(i%1200==0){
                for(var map:List.of(mod.previous,mod.teams,mod.order,mod.dimensions,mod.external,
                        (Map<?,?>)headers.get(mod),(Map<?,?>)cache.get(mod.compat),(Map<?,?>)checks.get(mod))){
                    if(map.size()>players.size())throw new AssertionError("session map grew beyond connected players");
                }
            }
            if((i+1)%432000==0)System.out.println("TT SOAK ticks="+(i+1)+" usedMiB="+liveHeap());
        }
        if(first.containerMenu instanceof Menu)first.closeContainer();
        System.out.println("TT SOAK complete ticks="+duration+" players="+players.size()+" titles="+mod.config.titles.size()
            +" baselineMiB="+baseline+" finalMiB="+liveHeap()+" elapsedMs="+(System.nanoTime()-start)/1000000);
        expect(mod.previous.size()==players.size() && mod.order.size()==players.size(),"bounded session maps under sustained load");
    }

    static void verifyOrder(Titles mod,MinecraftServer server) throws Exception {
        var original=mod.config;
        var dir=fixture("combo");
        Files.createDirectories(dir.resolve("titles"));
        String template="name: 测试\nrarity: rare\nfirstGlow: false\ncolors: ['#FF0066']\nconditions:\n  - {type: BLOCKS_MINED, id: 'minecraft:stone', target: 100}\n  - {type: ADVANCEMENT, id: 'minecraft:story/mine_diamond'}\n";
        Files.writeString(dir.resolve("titles/both.yml"),template);
        Files.writeString(dir.resolve("titles/ordered.yml"),template+"advancementLast: true\n");
        Files.writeString(dir.resolve("titles/chain.yml"),"name: Chain\nrarity: common\nconditions: [{type: TITLE, id: both}]\n");
        Files.writeString(dir.resolve("titles/collector.yml"),"name: Collector\nrarity: common\nconditions: [{type: COLLECTION, target: 2}]\n");
        mod.config=Config.load(dir);
        mod.display=new Display(mod,mod.config);
        var a=server.getAdvancements().get(net.minecraft.resources.Identifier.parse("minecraft:story/mine_diamond"));
        for(boolean late:new boolean[]{false,true}) {
            var game=new GameProfile(UUID.randomUUID(),"Order"+late);
            var p=new ServerPlayer(server,server.overworld(),game,ClientInformation.createDefault());
            p.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),p,CommonListenerCookie.createInitial(game,false));
            var pr=new Progress(mod,p);
            p.getStats().setValue(p,Stats.BLOCK_MINED.get(Blocks.STONE),late?99:100);
            pr.check(false,mod.candidates(p));
            expect(pr.profile.owned.isEmpty(),"no early grant "+late);
            var source=p.createCommandSourceStack();
            var commands=server.getCommands();
            var ordered=mod.config.titles.get("ordered");
            commands.performPrefixedCommand(source,"tt track ordered");
            expect(pr.profile.tracked.equals("ordered"),"track command "+late);
            var state=TrackingBar.sample(pr,ordered,true);
            expect(state.goal()==100 && state.waiting()!=late && state.current()==(late?99:100),"ActionBar ordered threshold "+late);
            pr.profile.owned.add("removed");
            expect(mod.display.template("%title_count%/%title_total%",p,net.minecraft.network.chat.Component.empty()).getString().equals("0/4"),"count excludes removed "+late);
            pr.profile.owned.remove("removed");
            commands.performPrefixedCommand(source,"tt progress");
            expect(p.containerMenu==p.inventoryMenu && CommandsTT.showProgress(p,"both")==1,"text progress "+late);
            var lines=new ProgressText(mod,pr).details(ordered);
            expect(lines.stream().anyMatch(l->l.getString().contains(late?"99/100":"100/100")),"real stat progress "+late);
            commands.performPrefixedCommand(source,"tt list");
            var chest=(Menu)p.containerMenu;
            var pickup=net.minecraft.world.inventory.ContainerInput.PICKUP;
            expect(chest.getSlot(0).getItem().getHoverName().getString().contains("["),"tracked first "+late);
            single(chest,0,1,pickup,p);
            expect(pr.profile.tracked.isEmpty(),"cancel by click "+late);
            single(chest,3,1,pickup,p);
            expect(pr.profile.tracked.equals("ordered"),"track by click "+late);
            commands.performPrefixedCommand(source,"tt untrack");
            expect(pr.profile.tracked.isEmpty(),"untrack command "+late);
            for (String mode:List.of("hidden","name","mystery")) {
                ordered.visibility=mode;
                expect(CommandsTT.track(p,"ordered")==0 && CommandsTT.showProgress(p,"ordered")==0,"private "+mode+" "+late);
                expect(new ProgressText(mod,pr).details(ordered).getFirst().getString().equals("???"),"masked details "+mode+" "+late);
            }
            ordered.visibility="";
            CommandsTT.track(p,"ordered");
            Menu.open(p,"Chain");
            expect(p.containerMenu.getSlot(0).getItem().getHoverName().getString().equals("Chain"),"pin respects query "+late);
            p.closeContainer();
            for(var key:a.value().criteria().keySet()) p.getAdvancements().award(a,key);
            expect(pr.profile.owned.contains("ordered")!=late,"threshold at completion "+late);
            if(late) p.getStats().setValue(p,Stats.BLOCK_MINED.get(Blocks.STONE),100);
            pr.check(false,mod.candidates(p));
            expect(pr.profile.owned.containsAll(List.of("both","chain","collector")),"parallel and dependent chain "+late);
            pr.check(true);
            expect(pr.profile.owned.contains("ordered")!=late,"strict sync "+late);
            if(late) {
                for(var key:a.value().criteria().keySet()) p.getAdvancements().revoke(a,key);
                for(var key:a.value().criteria().keySet()) p.getAdvancements().award(a,key);
                expect(pr.profile.owned.contains("ordered"),"re-earn after threshold");
            }
            expect(pr.profile.tracked.isEmpty() && CommandsTT.track(p,"ordered")==0,"automatic untrack "+late);
            commands.performPrefixedCommand(source,"tt progress");
            expect(p.containerMenu instanceof Menu,"no target opens menu "+late);
            single(((Menu)p.containerMenu),3,1,pickup,p);
            expect(pr.profile.favorites.contains("ordered"),"favorite preserved "+late);
            var favorites=(Menu)p.containerMenu;
            for(int i=0;i<3;i++)single(favorites,19,0,pickup,p);
            expect(favorites.getSlot(1).getItem().isEmpty(),"favorites only "+late);
            single(favorites,0,1,pickup,p);
            expect(pr.profile.favorites.isEmpty() && favorites.getSlot(4).getItem().is(net.minecraft.world.item.Items.PAPER),"favorite removal updates menu "+late);
            p.closeContainer();
            var label=mod.label(p,mod.config.titles.get("ordered"));
            expect(label.getSiblings().getLast().getStyle().getColor().getValue()==0xFF0066,"individual color");
        }
        mod.config=original;mod.display=new Display(mod,original);
    }
    static ServerPlayer levelPlayer(MinecraftServer server,String name) {
        var game=new GameProfile(UUID.randomUUID(),name);
        var p=new ServerPlayer(server,server.overworld(),game,ClientInformation.createDefault());
        p.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),p,CommonListenerCookie.createInitial(game,false));
        return p;
    }

    @SuppressWarnings("unchecked")
    static void verifyStability(Titles mod,MinecraftServer server) throws Exception {
        Path dir=fixture("stability");
        Config.load(dir);
        Path file=dir.resolve("config.yml");
        Files.writeString(file,Files.readString(file).replace("rewardCommandsEnabled: false","rewardCommandsEnabled: true"));
        Files.writeString(dir.resolve("titles/rapid.yml"),"""
            name: Rapid
            rarity: common
            conditions: [{type: EVENT, id: rapid, target: 1}]
            rewards: ["experience add @s 1 levels"]
            """);
        var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
        field.setAccessible(true);
        var players=(List<ServerPlayer>)field.get(server.getPlayerList());
        Files.writeString(dir.resolve("titles/exit.yml"),"""
            name: Exit
            rarity: common
            conditions: [{type: EVENT, id: exit, target: 1}]
            rewards: ["experience add @s 2 levels"]
            """);
        var player=levelPlayer(server,"StressTT");
        var user=mod.profile(player);
        mod.reload(Config.load(dir));
        players.add(player);
        try{
            mod.event(player,"EVENT:rapid");
            mod.reload(Config.load(dir));
            expect(user.owned.contains("rapid")&&player.experienceLevel==1,"live reward survives immediate reload");
            for(int i=0;i<10;i++)mod.reload(Config.load(dir));
            expect(player.experienceLevel==1,"ten reloads do not duplicate rewards");
            user.equipped="rapid";
            Compatibility.register();
            expect(mod.display.template("%display_name%",player,null).getString().contains("StressTT"),"nickname fallback");
            var loader=net.fabricmc.loader.api.FabricLoader.getInstance();
            if(loader.isModLoaded("placeholder-api"))BridgeChecks.verify(mod,player);
            else expect(!mod.compat.externalMessages(mod.config),"no chat dependency required");
            if(!loader.isModLoaded("luckperms"))
                expect(mod.display.template("%lp_prefix%%lp_group%%lp_suffix%",player,null).getString().isEmpty(),"no LuckPerms required");
            user.equipped="";
            mod.event(player,"EVENT:exit");
            mod.settlePending();mod.settlePending();
            expect(user.owned.contains("exit")&&player.experienceLevel==3,"pending shutdown events settle once");
            var before=mod.config;
            Files.writeString(dir.resolve("titles/bad.yml"),"name: bad\nrarity: missing\n");
            try{mod.reload(Config.load(dir));throw new AssertionError("bad config activated");}
            catch(IllegalArgumentException expected){expect(mod.config==before,"reject malformed reload without replacing config");}
            var input=net.minecraft.world.inventory.ContainerInput.PICKUP;
            user.equipped="";
            for(int i=0;i<90;i++){
                String layout=List.of("single","double","split").get(i%3);
                CommandsTT.layout(player.createCommandSourceStack(),layout);
                if(!(player.containerMenu instanceof Menu))Menu.open(player);
                var menu=(Menu)player.containerMenu;
                int size=menu.slots.size()-36;
                if(size!=(i%3==0?27:54))throw new AssertionError("stale layout");
                for(int j=0;j<size;j++)menu.clicked(j,0,input,player);
                menu.pollInput(System.nanoTime()+900_000_000L);
                if(!user.equipped.isEmpty())throw new AssertionError("sort triggered equip");
                menu.clicked(0,0,input,player);
                if(i%2==0)player.closeContainer();else Menu.open(player);
                menu.pollInput(System.nanoTime()+900_000_000L);
                if(!user.equipped.isEmpty())throw new AssertionError("old window changed equipment");
            }
            expect(player.experienceLevel==3&&user.equipped.isEmpty(),"90 layout changes and 4050 sort clicks isolated");
            Menu.open(player);
            var menu=(Menu)player.containerMenu;
            menu.clicked(0,0,input,player);
            mod.store.save(player.getUUID());
            menu.pollInput(System.nanoTime()+900_000_000L);
            expect(user.equipped.isEmpty(),"stale click after ownership revision ignored");
            single(menu,0,0,input,player);
            expect(!user.equipped.isEmpty(),"manual click still works after burst");
            var empty=Config.load(Files.createTempDirectory(dir,"empty"));
            mod.reload(empty);
            expect(!(player.containerMenu instanceof Menu)&&user.equipped.isEmpty(),"reload closes stale menu and removes obsolete equipment");
            for(String layout:List.of("single","double","split")){
                CommandsTT.layout(player.createCommandSourceStack(),layout);
                Menu.open(player,"",Integer.MAX_VALUE);
                var blank=(Menu)player.containerMenu;
                blank.refresh();
                expect(blank.slots.size()==(layout.equals("single")?63:90),"empty library clamps page · "+layout);
                player.closeContainer();
            }
        }finally{players.remove(player);}
    }

    static void verifyCampaign(Titles mod,MinecraftServer server) throws Exception {
        var dir=fixture("campaign-test");
        Config.load(dir);
        Path config=dir.resolve("config.yml");
        Files.writeString(config,Files.readString(config).replace("doubleSlots: {}","doubleSlots: {race: 57}"));
        Files.writeString(dir.resolve("titles/race.yml"),"""
            name: Race
            rarity: common
            period: daily
            limit: 1
            unlockSound: minecraft:entity.player.levelup
            equipSound: minecraft:block.note_block.pling
            rewards: ["experience add @s 1 levels"]
            tabFormat: "<%label%>"
            chatFormat: ""
            headFormat: "+%label%"
            conditions: [{type: EVENT, id: race, target: 2}]
            """);
        Files.writeString(dir.resolve("titles/secret.yml"),"""
            name: Secret
            rarity: rare
            visibility: hidden
            conditions: [{type: MANUAL}]
            """);
        Files.writeString(dir.resolve("titles/chain.yml"),"""
            name: Chain
            rarity: common
            sequence: true
            conditions:
              - {type: EVENT, id: first, target: 1}
              - {type: ADVANCEMENT, id: 'minecraft:story/root'}
              - {type: EVENT, id: last, target: 2}
            """);
        var cfg=mod.config=Config.load(dir);
        mod.display=new Display(mod,cfg);
        var a=levelPlayer(server,"AliceTT");
        var b=levelPlayer(server,"BobTT");
        var p=new Progress(mod,a);
        var q=new Progress(mod,b);
        var t=cfg.titles.get("race");
        var chain=cfg.titles.get("chain");
        var adv=net.minecraft.resources.Identifier.parse("minecraft:story/root");
        p.profile.events.put("EVENT:race",100L);p.check(true);q.check(true);
        expect(!p.profile.owned.contains(t.id)&&Campaign.score(p,t)==0,"daily starts at baseline");
        mod.advancement(a,adv);
        expect(p.profile.runs.get("chain").stage==0,"early advancement ignored");
        p.profile.events.put("EVENT:first",1L);
        p.profile.events.put("EVENT:last",100L);
        p.check(false);
        expect(p.profile.runs.get("chain").stage==1,"chain step one");
        mod.advancement(a,adv);
        expect(p.profile.runs.get("chain").stage==2 && !p.profile.owned.contains(chain.id),"chain step two");
        p.profile.events.put("EVENT:last",102L);p.check(false);
        expect(p.profile.owned.contains(chain.id),"chain step three");
        p.profile.events.put("EVENT:race",102L);p.check(false);
        expect(p.profile.owned.contains(t.id)&&a.experienceLevel==0,"rewards default off");
        q.profile.events.put("EVENT:race",20L);q.check(false);
        expect(!q.profile.owned.contains(t.id),"quota enforced");
        Reports.snapshot(mod,a);Reports.snapshot(mod,b);
        expect(Reports.ranking(mod,"progress",t).getFirst().contains("BobTT"),"progress ranking");
        expect(Reports.ranking(mod,"rarity",null).stream().anyMatch(line->line.contains("AliceTT")),"rarity ranking");
        expect(Reports.rate(mod,t,true).contains("1/"),"ownership");
        var src=a.createCommandSourceStack();
        expect(CommandsTT.language(src,"zh_cn")==1&&mod.chinese(a),"personal Chinese");
        expect(CommandsTT.language(src,"en_us")==1&&!mod.chinese(a),"personal English");
        expect(CommandsTT.layout(src,"split")==1 && Menu.mode(mod,b).equals("single"),"independent layouts");
        expect(CommandsTT.change(src,a,"give","secret")==1,"grant hidden");
        Menu.open(a,"",1);
        var menu=(Menu)a.containerMenu;
        expect(menu.slots.size()==90 && !menu.getSlot(3).getItem().isEmpty(),"fixed large slot page two");
        var input=net.minecraft.world.inventory.ContainerInput.PICKUP;
        menu.clicked(3,0,input,a);menu.clicked(10,0,input,a);menu.pollInput(System.nanoTime()+900_000_000L);
        expect(p.profile.equipped.isEmpty(),"sort burst suppressed");
        single(menu,3,0,input,a);
        expect(p.profile.equipped.equals(t.id),"single click equips");
        expect(mod.row(a).getString().contains("<")&&mod.display.template("%chat_title%",a,null).getString().isEmpty()
            &&mod.display.template("%head_title%",a,null).getString().startsWith("+"),"channel formats");
        Menu.open(a,"",2);
        expect(!((Menu)a.containerMenu).getSlot(0).getItem().isEmpty(),"hidden section after public pages");
        var console=server.createCommandSourceStack();
        expect(Reports.offline(console,"give","BobTT","secret")==1&&q.profile.owned.contains("secret"),"offline give by name");
        expect(Reports.offline(console,"revoke",b.getUUID().toString(),"secret")==1&&q.profile.blocked.contains("secret"),"offline revoke by UUID");
        expect(Reports.offline(console,"give","BobTT",t.id)==0,"offline quota enforced");
        var today=java.time.LocalDate.now(cfg.zone);
        Campaign.prepare(p,today.minusDays(1));p.check(true);
        expect(!p.profile.owned.contains(t.id)&&p.profile.equipped.isEmpty()&&Campaign.score(p,t)==0,"day rollover");
        cfg.rewardCommandsEnabled=true;
        p.profile.events.put("EVENT:race",104L);p.check(false);
        expect(a.experienceLevel==1,"trusted server command");
        p.check(true);p.check(false);
        expect(a.experienceLevel==1,"no duplicate rewards");
        t.period="weekly";
        expect(Campaign.cycle(t,java.time.LocalDate.parse("2027-01-03")).equals("W2026-12-28"),"Monday rollover");
        t.period="monthly";
        expect(Campaign.cycle(t,java.time.LocalDate.parse("2027-01-01")).equals("M2027-01"),"month rollover");
        var file=dir.resolve("check.db");
        try(var store=new Store(file)){
            store.users.put(a.getUUID(),p.profile);store.save(a.getUUID());
            store.audit("test",a.getUUID(),"give","race");
        }
        try(var store=new Store(file)){
            var u=store.users.get(a.getUUID());
            expect(u.menu.equals("split")&&u.language.equals("en_us")&&u.runs.get("chain").stage==3,"persist preferences and chain");
        }
        expect(Files.readString(dir.resolve("tabandtitles-audit.jsonl")).contains("race"),"audit persisted");
    }

    static void verifyLevels(Titles mod,MinecraftServer server) throws Exception {
        var dir=fixture("level-test");
        Files.createDirectories(dir.resolve("titles"));
        Files.writeString(dir.resolve("titles/miner.yml"),"""
            name: 矿工
            rarity: common
            conditions:
              - type: ALL
                children: [{type: BLOCKS_MINED, target: 1}]
            levels:
              source: "BLOCKS_MINED:*"
              progressBar: true
              notify: true
              tiers:
                - {at: 0, icon: 'minecraft:wooden_pickaxe'}
                - {at: 5000, icon: 'minecraft:stone_pickaxe', name: 资深矿工, colors: ['#22DDCC'], effect: gradient, glint: true}
                - {at: 20000, icon: 'minecraft:iron_pickaxe', glint: false}
                - {at: 50000, icon: 'minecraft:diamond_pickaxe'}
                - {at: 250000, icon: 'minecraft:netherite_pickaxe'}
            """);
        var cfg=mod.config=Config.load(dir);
        mod.display=new Display(mod,cfg);
        var a=levelPlayer(server,"LevelOne");
        var b=levelPlayer(server,"LevelTwo");
        var p=new Progress(mod,a);
        var other=new Progress(mod,b);
        var t=cfg.titles.get("miner");
        var stat=Stats.BLOCK_MINED.get(Blocks.STONE);
        var notices=new Levels.Notices();
        a.getStats().setValue(a,stat,4999);
        p.profile.owned.add("miner");
        other.profile.owned.add("miner");
        p.profile.equipped="miner";
        other.profile.equipped="miner";
        expect(notices.update(mod,p)==0,"levels silent baseline");
        Menu.open(a);
        var menu=(Menu)a.containerMenu;
        expect(menu.getSlot(0).getItem().is(net.minecraft.world.item.Items.WOODEN_PICKAXE),"4999 wooden");
        a.getStats().setValue(a,stat,5000);
        menu.refresh();
        var item=menu.getSlot(0).getItem();
        expect(item.is(net.minecraft.world.item.Items.STONE_PICKAXE) && Boolean.TRUE.equals(item.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)),"5000 stone glint");
        expect(mod.row(a).getString().contains("资深矿工") && !mod.row(b).getString().contains("资深矿工"),"player tier cache isolation");
        expect(notices.update(mod,p)==1 && notices.update(mod,p)==0,"levels notify once");
        expect(new ProgressText(mod,p).details(t).stream().anyMatch(c->c.getString().contains("15000")),"level remaining");
        a.getStats().setValue(a,stat,20000);menu.refresh();
        expect(menu.getSlot(0).getItem().is(net.minecraft.world.item.Items.IRON_PICKAXE)
            && Boolean.FALSE.equals(menu.getSlot(0).getItem().get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)),"20000 iron glint override");
        a.getStats().setValue(a,stat,50000);menu.refresh();
        expect(menu.getSlot(0).getItem().is(net.minecraft.world.item.Items.DIAMOND_PICKAXE),"50000 diamond");
        a.getStats().setValue(a,stat,250000);menu.refresh();
        expect(menu.getSlot(0).getItem().is(net.minecraft.world.item.Items.NETHERITE_PICKAXE),"250000 netherite");
        expect(notices.update(mod,p)==1 && p.profile.owned.size()==1 && menu.getSlot(1).getItem().isEmpty(),"skip levels single title and notification");
        notices.clear();expect(notices.update(mod,p)==0,"no replay after reload");
        expect(new ProgressText(mod,p).details(t).stream().anyMatch(c->c.getString().contains("100%")),"max level");
        a.closeContainer();
        Path old=Path.of("legacy-verify");
        if (!Files.exists(old.resolve("levels.yml")))return;
        cfg=mod.config=Config.load(old);
        mod.display=new Display(mod,cfg);
        expect(cfg.levelNotices.size()==9,"all nine legacy progress titles");
        int count=0;
        for(var title:cfg.levelNotices)for(var step:title.levels.tiers){
            var id=net.minecraft.resources.Identifier.parse(step.icon);
            var registered=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);
            expect(registered!=null && registered!=net.minecraft.world.item.Items.AIR,"registered level item "+id);
            count++;
        }
        expect(count==41,"legacy 41 tier entries");
        a.getStats().setValue(a,stat,5000);
        tt.legacy.StatsReader.invalidate(a.getUUID());
        Menu.open(a,"矿工");
        expect(a.containerMenu.getSlot(0).getItem().is(net.minecraft.world.item.Items.STONE_PICKAXE),"legacy 5000 stone pickaxe");
        expect(mod.row(a).getString().contains("[矿工]"),"legacy title and brackets unchanged");
        a.closeContainer();
        a.getStats().setValue(a,stat,5001);
        mod.disconnect(a);
        expect(p.profile.scores.get("miner")==5001L,"logout includes changes within legacy cache TTL");
    }

    private static String lore(Menu menu,int slot){
        return menu.getSlot(slot).getItem().get(net.minecraft.core.component.DataComponents.LORE)
            .lines().stream().map(net.minecraft.network.chat.Component::getString)
            .collect(java.util.stream.Collectors.joining("\n"));
    }

    static void verifyFastPaths(Titles mod,MinecraftServer server)throws Exception{
        var dir=fixture("refresh");
        Files.createDirectories(dir.resolve("titles"));
        for(int goal:new int[]{10,20}){
            Files.writeString(dir.resolve("titles/mine"+goal+".yml"),
                "name: Test"+goal+"\nrarity: rare\nicon: minecraft:diamond\n"+
                "conditions: [{type: BLOCKS_MINED, id: 'minecraft:stone', target: "+goal+"}]\n");
        }
        Config config=mod.config=Config.load(dir);
        mod.display=new Display(mod,config);
        var game=new GameProfile(UUID.randomUUID(),"CacheTest");
        var player=new ServerPlayer(server,server.overworld(),game,ClientInformation.createDefault());
        player.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(game,false));
        Progress progress=new Progress(mod,player);
        progress.profile.language="en_us";
        var stone=Stats.BLOCK_MINED.get(Blocks.STONE);
        player.getStats().setValue(player,stone,4);
        var group=config.triggers.get("mined/minecraft:stone");
        var batch=new Titles.PendingChecks(group);
        expect(batch.sweep(mod,player).isEmpty(),"below minimum skips a complete stat group");
        var independent=new Config.Title();
        batch.add(Set.of(independent));
        expect(batch.sweep(mod,player).equals(Set.of(independent)),"other matching group still evaluated");
        var mixed=new Config.TriggerGroup("mined/minecraft:stone");
        mixed.addAll(group);mixed.add(independent);
        expect(!mixed.belowMinimum(mod,player),"mixed conditions disable minimum shortcut");
        player.getStats().setValue(player,stone,10);
        expect(batch.sweep(mod,player).size()==3,"threshold reached later in tick");
        player.getStats().setValue(player,stone,4);
        progress.profile.tracked="mine10";
        var boss=config.features.bossBar;
        var id=player.getUUID();
        mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)==null && DisplayRules.state(mod,player).unavailable(DisplayRules.BOSS),"BossBar opt in");
        boss.mode="changes";boss.duration=40;boss.segments=10;
        boss.colors=Map.of("mine10","pink");
        mod.bosses.update(mod,player);
        var bar=mod.bosses.get(id);
        expect(bar!=null && bar.getProgress()==0.4f && bar.getPlayers().size()==1 && bar.getPlayers().contains(player),
            "BossBar private 4 of 10");
        expect(bar.getOverlay().name().equals("NOTCHED_10") && bar.getColor().name().equals("PINK")
            && bar.getName().getString().contains("40%"),"BossBar style overrides");
        mod.bosses.expire(mod.ticks+39);
        expect(mod.bosses.get(id)==bar,"BossBar duration");
        mod.bosses.expire(mod.ticks+40);
        mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)==null && bar.getPlayers().isEmpty(),"BossBar timeout without duplicate");
        boss.mode="near";boss.threshold=80;
        mod.bosses.remove(id);mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)==null,"BossBar near threshold");
        player.getStats().setValue(player,stone,8);
        mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)!=null && mod.bosses.get(id).getProgress()==0.8f,"BossBar near visible");
        player.getStats().setValue(player,stone,4);
        boss.mode="always";
        int hide=tt.wire.DisplayWire.change(DisplayRules.BOSS,false);
        expect(DisplayRules.request(mod,player,hide) && mod.bosses.get(id)==null,"Client hide clears BossBar");
        config.rules.set(config,"bossbar","force_on");
        expect(!DisplayRules.request(mod,player,hide) && DisplayRules.state(mod,player).locked(DisplayRules.BOSS)
            && DisplayRules.show(mod,player,DisplayRules.BOSS),"Forced display outranks client");
        mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)!=null,"Forced bar still rendered");
        config.rules.set(config,"bossbar","default");
        mod.bosses.update(mod,player);
        expect(mod.bosses.get(id)==null && !DisplayRules.show(mod,player,DisplayRules.BOSS),"Unlock restores personal preference");
        expect(!DisplayRules.request(mod,player,Integer.MAX_VALUE) && !DisplayRules.request(mod,player,-1),"Invalid client settings ignored");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt settings notices off");
        expect(!DisplayRules.show(mod,player,DisplayRules.NOTICES),"Command settings for vanilla players");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt policy notices force_on");
        expect(!DisplayRules.show(mod,player,DisplayRules.NOTICES),"Non-admin cannot force display");
        expect(DisplayRules.request(mod,player,tt.wire.DisplayWire.RESET) && DisplayRules.show(mod,player,DisplayRules.NOTICES),"Client reset");
        expect(DisplayRules.change(mod,player,DisplayRules.BOSS,"off")
            && DisplayRules.change(mod,player,DisplayRules.NOTICES,"off"),"Save two independent display choices");
        config.rules.set(config,"bossbar","force_on");
        expect(DisplayRules.change(mod,player,-1,"default"),"Reset editable settings under partial lock");
        var lockedState=DisplayRules.state(mod,player);
        for(boolean zh:List.of(true,false)){
            var msg=Sponsor.message(zh);
            expect(msg.getString().contains("/tt sponsor off")
                && msg.getSiblings().stream().anyMatch(c->c.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.OpenUrl url
                    && url.uri().toString().equals("https://ifdian.net/a/polaris_"))
                && msg.getSiblings().stream().anyMatch(c->c.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.RunCommand cmd
                    && cmd.command().equals("/tt sponsor off")),"Sponsor link and opt-out button "+zh);
        }
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt sponsor off");
        expect(mod.profile(player).sponsorHidden,"Sponsor opt-out by player");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt settings reset");
        expect(mod.profile(player).sponsorHidden,"Display reset preserves sponsor opt-out");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt sponsor on");
        expect(!mod.profile(player).sponsorHidden,"Sponsor opt-in by player");
        expect(lockedState.custom(DisplayRules.BOSS) && lockedState.locked(DisplayRules.BOSS)
            && lockedState.visible(DisplayRules.BOSS) && !lockedState.custom(DisplayRules.NOTICES),
            "Reset preserves locked preferences and clears unlocked ones");
        config.rules.set(config,"bossbar","default");
        expect(!DisplayRules.state(mod,player).visible(DisplayRules.BOSS)
            && DisplayRules.change(mod,player,-1,"default"),"Unlock after partial reset restores preference");
        boss.mode="off";
        var options=config.features.actionBar;
        expect(!mod.bars.update(mod,player),"ActionBar is opt-in");
        options.mode="changes";
        var value=TrackingBar.sample(progress,config.titles.get("mine10"),false);
        expect(value.format(options,"Mine").contains("4/10  40%"),"ActionBar percentage");
        options.formats=Map.of("mine10","%title% %remaining% %percent%% %stage%/%stages% %state%");
        expect(value.format(options,"Mine").equals("Mine 6 40% 1/1"),"Compiled placeholders and percent");
        options.formats=Map.of();
        expect(mod.bars.update(mod,player) && !mod.bars.update(mod,player),"ActionBar suppresses duplicate reports");
        options.mode="always";
        expect(mod.bars.update(mod,player),"ActionBar persistent mode");
        options.mode="changes";
        options.exclude=List.of("mine10");
        expect(!mod.bars.update(mod,player),"ActionBar exclusions");
        options.exclude=List.of();
        progress.profile.tracked="";
        var sender=player.createCommandSourceStack();
        expect(RankMenu.open(sender,"collection","")==0,"Rank menu is opt-in");
        config.features.ranking.enabled=true;
        server.getCommands().performPrefixedCommand(sender,"tt rank");
        expect(player.containerMenu instanceof RankMenu,"Rank command");
        var board=(RankMenu)player.containerMenu;
        expect(board.getSlot(49).getItem().getHoverName().getString().equals("Close"),"Double rank chest");
        var pickup=net.minecraft.world.inventory.ContainerInput.PICKUP;
        board.clicked(0,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,player);
        expect(board.getCarried().isEmpty() && board.quickMoveStack(player,0).isEmpty(),"Rank chest locked");
        board.clicked(48,0,pickup,player);
        expect(player.containerMenu!=board && player.containerMenu.getSlot(0).getItem().getHoverName().getString().startsWith("Test"),"Rank progress picker");
        player.containerMenu.clicked(0,0,pickup,player);
        expect(player.containerMenu instanceof RankMenu && player.containerMenu.getSlot(51).getItem().getHoverName().getString().equals("My position"),"Rank position");
        player.containerMenu.clicked(49,0,pickup,player);
        expect(player.containerMenu==player.inventoryMenu,"Rank close");
        config.features.ranking.size=27;
        expect(RankMenu.open(sender,"rarity","")==1 && player.containerMenu.getSlot(22).getItem().getHoverName().getString().equals("Close"),"Single rank chest");
        player.closeContainer();
        config.features.ranking.size=54;
        config.features.ranking.enabled=false;
        expect(RankMenu.open(sender,"collection","")==0,"Disable visual ranks");
        config.features.ranking.enabled=true;
        Menu.open(player);
        Menu menu=(Menu)player.containerMenu;
        int slot=menu.getSlot(0).getItem().getHoverName().getString().contains("10")?0:1;
        var icon=menu.getSlot(slot).getItem();
        expect(lore(menu,slot).contains("4/10"),"initial locked counter");
        mod.ticks+=20;menu.refresh();
        expect(icon==menu.getSlot(slot).getItem(),"stable locked slot reused");
        player.getStats().setValue(player,stone,7);
        menu.refresh();
        expect(lore(menu,slot).contains("7/10") && !lore(menu,slot).contains("4/10"),"slot updates on stat change");
        mod.store.firsts.put("mine10",new Store.First(UUID.randomUUID(),"TestWinner",1));
        menu.refresh();
        expect(lore(menu,slot).contains("TestWinner"),"first winner invalidates slot");
        config.showRate=false;menu.refresh();
        expect(!lore(menu,slot).contains("Ownership") && !lore(menu,slot).contains("持有率"),"rate toggle invalidates slot");
        config.showRate=true;menu.refresh();
        expect(lore(menu,slot).contains("Ownership") || lore(menu,slot).contains("持有率"),"rate restored");
        player.getStats().setValue(player,stone,12);
        progress.check(false,mod.candidates(player));menu.refresh();
        expect(progress.profile.owned.contains("mine10") && !progress.profile.owned.contains("mine20"),
            "shared stat uses each threshold independently");
        expect(menu.getSlot(slot).getItem().is(net.minecraft.world.item.Items.DIAMOND),"unlock replaces stale icon");
        player.getStats().setValue(player,stone,21);
        progress.check(false,mod.candidates(player));menu.refresh();
        expect(progress.profile.owned.contains("mine20"),"next sweep reads next stat value");
        player.closeContainer();
        mod.disconnect(player);
    }

    public void onInitializeServer(){
        try {
            for(String n:List.of("server.players.PlayerList","server.network.ServerGamePacketListenerImpl","server.level.ServerPlayer","network.protocol.game.ClientboundPlayerInfoUpdatePacket$Entry","stats.StatsCounter","world.item.BlockItem"))
                Class.forName("net.minecraft."+n,false,getClass().getClassLoader());
            var tempLegacy=Files.createTempDirectory(Path.of("."),"legacy");
            Files.writeString(tempLegacy.resolve("tabandtitles.json"),"""
                {"version":1,"users":{"00000000-0000-0000-0000-000000000001":{"equipped":"","owned":[],"favorites":[],"blocked":[],"events":{},"unlocked":{}}},"firsts":{"miner":{"player":"00000000-0000-0000-0000-000000000001","name":"Test","time":1}}}
                """);
            var cfg=Config.load();
            expect(cfg.titles.size()>=3,"config");
            try(Store old=new Store(tempLegacy.resolve("tabandtitles.db"))){
                expect(!old.users.isEmpty() && old.firsts.containsKey("miner"),"old data");
                expect(old.users.values().stream().allMatch(p -> p.botStats!=null),"old defaults");
            }
            Bootstrap.bootStrap();
            var access=LevelStorageSource.createDefault(Path.of("sandbox")).createAccess("world");
            var server=GameTestServer.create(Thread.currentThread(),access,ServerPacksSource.createPackRepository(access),Optional.empty(),false,1);
            var init=GameTestServer.class.getDeclaredMethod("initServer");
            init.setAccessible(true);
            init.invoke(server);
            Titles mod=new Titles();
            mod.server=server;
            mod.config=cfg;
            mod.display=new Display(mod,cfg);
            try(Store db=new Store(Files.createTempDirectory(Path.of("."),"test").resolve("test.db"))){
                mod.store=db;
                Titles.active=mod;
                bench(mod);
                mod.config=cfg;
                mod.display=new Display(mod,cfg);
                verifyOrder(mod,server);
                var game=new GameProfile(UUID.randomUUID(),"ProbeTest");
                var player=new ServerPlayer(server,server.overworld(),game,ClientInformation.createDefault());
                player.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(game,false));
                Progress progress=new Progress(mod,player);
                player.getStats().setValue(player,Stats.BLOCK_MINED.get(Blocks.STONE),100);
                progress.check(false,mod.candidates(player));
                expect(progress.profile.owned.contains("miner"),"mining unlock");
                expect(db.firsts.get("miner").player().equals(game.id()),"first");
                CommandsTT.change(player.createCommandSourceStack(),player,"equip","miner");
                expect(mod.row(player).getString().contains("掘地者"),"row");
                Menu.open(player);
                expect(player.containerMenu instanceof Menu,"menu");
                var menu=(Menu)player.containerMenu;
                int index=0;
                while (index<18 && !menu.getSlot(index).getItem().getHoverName().getString().contains("掘地者")) index++;
                expect(index<18,"icon");
                single(menu,index,1,net.minecraft.world.inventory.ContainerInput.PICKUP,player);
                expect(progress.profile.favorites.contains("miner"),"favorite");
                single(menu,23,0,net.minecraft.world.inventory.ContainerInput.PICKUP,player);
                expect(progress.profile.equipped.isEmpty(),"unequip");
                single(menu,index,0,net.minecraft.world.inventory.ContainerInput.PICKUP,player);
                expect(progress.profile.equipped.equals("miner"),"equip");
                player.getStats().setValue(player,Stats.ITEM_BROKEN.get(net.minecraft.world.item.Items.WOODEN_PICKAXE),10);
                progress.check(false,mod.candidates(player));
                expect(progress.profile.owned.contains("broken"),"item broken");
                var a=server.getAdvancements().get(net.minecraft.resources.Identifier.parse("minecraft:story/mine_diamond"));
                for(var key:a.value().criteria().keySet()) player.getAdvancements().award(a,key);
                progress.check(false,mod.candidates(player));
                expect(progress.profile.owned.contains("diamond"),"advancement");
                cfg.titles.get("miner").durationSeconds=1;
                progress.profile.unlocked.put("miner",1L);
                progress.check(false,mod.candidates(player));
                expect(!progress.profile.owned.contains("miner") && progress.profile.equipped.isEmpty(),"expired");
                progress.profile.owned.add("miner");
                progress.profile.favorites.add("miner");
                CommandsTT.change(player.createCommandSourceStack(),player,"give","miner");
                expect(progress.profile.owned.contains("miner") && progress.profile.unlocked.get("miner")>1 &&
                    !progress.profile.favorites.contains("miner"),"regrant before expiry sweep");
                var dialogs=server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DIALOG);
                expect(dialogs.get(net.minecraft.resources.Identifier.parse("tabandtitles:titles")).orElseThrow().is(net.minecraft.tags.DialogTags.QUICK_ACTIONS),"quick action");
                var packet=new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,player);
                expect(packet.entries().getFirst().listed(),"listed");
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("carpet")) {
                var ctor=Class.forName("carpet.patches.EntityPlayerMPFake").getDeclaredConstructor(MinecraftServer.class,ServerLevel.class,GameProfile.class,ClientInformation.class,boolean.class);
                ctor.setAccessible(true);
                var fake=(ServerPlayer)ctor.newInstance(server,server.overworld(),new GameProfile(UUID.randomUUID(),"TTBot"),ClientInformation.createDefault(),false);
                fake.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),fake,CommonListenerCookie.createInitial(fake.getGameProfile(),false));
                expect(Titles.bot(fake) && mod.row(fake).getString().equals("[BOT] TTBot"),"bot label");
                var botName=net.minecraft.network.chat.Component.literal("22");
                expect(mod.botLine(fake,botName).getString().equals("[BOT] 22")&&mod.botLine(player,botName)==botName,"only bots get a head label");
                expect(mod.botLine(fake,mod.botLine(fake,botName)).getString().equals("[BOT] 22"),"single BOT label");
                progress.profile.equipped="miner";
                var names=new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
                    java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME),List.of(fake,player));
                expect(names.entries().getFirst().displayName().getString().equals("[BOT] TTBot"),"bot TAB packet");
                expect(names.entries().getLast().displayName().getString().equals(mod.row(player).getString())
                    && mod.row(player).getString().contains(cfg.titles.get("miner").name),"player title TAB packet");
                DisplayRules.change(mod,player,DisplayRules.TAB,"off");
                var plain=mod.forViewer(player,names);
                expect(plain!=names && !plain.entries().getLast().displayName().getString().contains(cfg.titles.get("miner").name)
                    && names.entries().getLast().displayName().getString().contains(cfg.titles.get("miner").name),
                    "Per-viewer TAB leaves original packet untouched");
                expect(plain.entries().getFirst().displayName().getString().equals("[BOT] TTBot"),"BOT prefix remains visible");
                DisplayRules.change(mod,player,DisplayRules.TAB,"default");
                progress.profile.equipped="";
                if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("eclipsescustomname")){
                    var renderer=ServerPlayer.class.getDeclaredMethod("customName$computePlayerNameForDisplay");
                    renderer.setAccessible(true);
                    String shown=((net.minecraft.network.chat.Component)renderer.invoke(fake)).getString();
                    expect(shown.contains("[BOT] TTBot"),"CustomName head renderer · "+shown);
                }
                fake.getStats().setValue(fake,Stats.BLOCK_MINED.get(Blocks.STONE),500);
                expect(mod.stat(fake,"mined/*")==0,"exclude bot stats");
                cfg.showBots=false;
                var botPacket=new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,fake);
                expect(!botPacket.entries().getFirst().listed(),"bot hidden");
                expect(!mod.announce(fake),"bot silent");
                }
                player.getAdvancements().save();
                db.firsts.remove("diamond");
                expect(History.importFirsts(mod)==1,"history");
                mod.reload(cfg);
                expect(mod.display.template(cfg.header,player,net.minecraft.network.chat.Component.empty()).getString().contains("TPS"),"header");
                expect(server.getCommands().getDispatcher().getRoot().getChild("tt")!=null,"command registered");
                var temp=new Config.Title();
                temp.name="Spring";temp.id="spring";temp.rarity="rare";temp.autoEquip=true;
                temp.conditions=List.of(new Config.Condition("EVENT","spring",1,null,0));
                cfg.titles.put("spring",temp);
                cfg.triggers.put("EVENT:spring",Set.of(temp));
                mod.event(player,"EVENT:spring");
                progress.check(false,mod.candidates(player));
                expect(progress.profile.equipped.equals("spring"),"custom event and auto equip");
                var msg=net.minecraft.network.chat.Component.literal("message");
                cfg.deaths=false;
                expect(mod.message(player,"death",msg).getString().equals("message") && mod.message(player,"chat",msg).getString().contains("Spring"),"message switches");
                Menu.open(player,"Spring");
                expect(((Menu)player.containerMenu).getSlot(0).getItem().getHoverName().getString().contains("Spring"),"search");
                for(int rows:new int[]{3,6}){
                    var folder=fixture("chest");
                    var defaults=Config.load(folder);
                    expect(defaults.menuName.equals("TAB & Titles"),"default menu name");
                    var file=folder.resolve("config.yml");
                    if(rows==6) Files.writeString(file,"\nmenuRows: 6\nmenuSlots: {previous: 1, next: 53}\nmenuIcons: {next: 'minecraft:stone'}\n",StandardOpenOption.APPEND);
                    var sizes=Config.load(folder);
                    for(int i=0;i<18+1;i++){
                        var test=new Config.Title();
                        test.name="Item"+i;test.id="item"+i;test.rarity="common";sizes.titles.put(test.id,test);
                    }
                    player.closeContainer();
                    mod.config=sizes;mod.display=new Display(mod,sizes);
                    Menu.open(player);
                    var chest=(Menu)player.containerMenu;
                    expect(chest.getRowCount()==3 && chest.slots.size()==63,"fixed single chest with config "+rows);
                    String[] items={"arrow","hopper","book","diamond","map","barrier","compass","oak_door","arrow"};
                    for(int i=0;i<9;i++){
                        var slot=chest.getSlot(18+i);
                        expect(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals("minecraft:"+items[i]),"vanilla control "+items[i]+" at "+(18+i));
                    }
                    var input=net.minecraft.world.inventory.ContainerInput.PICKUP;
                    single(chest,26,0,input,player);
                    expect(chest.getSlot(0).getItem().getHoverName().getString().equals("Item"+18)
                        && chest.getSlot(1).getItem().isEmpty(),"last page "+rows);
                    single(chest,18,0,input,player);
                    expect(chest.getSlot(0).getItem().getHoverName().getString().equals("Item0"),"previous page "+rows);
                    single(chest,19,0,input,player);
                    expect(chest.getSlot(4).getItem().is(net.minecraft.world.item.Items.PAPER),"filter owned");
                    single(chest,25,0,input,player);
                    expect(player.containerMenu==player.inventoryMenu,"close via oak door");
                    Menu.open(player,"unmatched");
                    expect(((Menu)player.containerMenu).getSlot(4).getItem().is(net.minecraft.world.item.Items.PAPER),"empty "+rows);
                }
                var customDir=fixture("glass");
                Config.load(customDir);
                var yaml=customDir.resolve("config.yml");
                String base=Files.readString(yaml);
                Files.writeString(yaml,base.replaceFirst("menuButtons: .*","menuButtons: {previous: 2, next: 4}").replace("menuGlass: none","menuGlass: light_blue"));
                var custom=Config.load(customDir);
                for(int i=0;i<26;i++){
                    var t=new Config.Title();t.name="Glass"+i;t.id="glass"+i;t.rarity="common";custom.titles.put(t.id,t);
                }
                player.closeContainer();
                mod.config=custom;mod.display=new Display(mod,custom);
                Menu.open(player);
                var layoutMenu=(Menu)player.containerMenu;
                var click=net.minecraft.world.inventory.ContainerInput.PICKUP;
                var glass=net.minecraft.world.item.Items.STAINED_GLASS_PANE.lightBlue();
                expect(custom.layout.capacity()==25 && layoutMenu.getSlot(26).getItem().getHoverName().getString().equals("Glass24"),"25 title slots");
                single(layoutMenu,4,0,click,player);
                expect(layoutMenu.getSlot(0).getItem().getHoverName().getString().equals("Glass25"),"moved next");
                expect(layoutMenu.getSlot(1).getItem().is(glass) && layoutMenu.getSlot(26).getItem().is(glass),"fill last page");
                expect(layoutMenu.getSlot(1).getItem().get(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY).hideTooltip(),"no filler tooltip");
                single(layoutMenu,1,0,click,player);
                expect(layoutMenu.getCarried().isEmpty() && layoutMenu.getSlot(1).getItem().is(glass),"filler cannot be picked up");
                single(layoutMenu,1,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,player);
                expect(layoutMenu.getCarried().isEmpty() && layoutMenu.getSlot(1).getItem().is(glass),"filler cannot be quick moved");
                single(layoutMenu,2,0,click,player);
                expect(layoutMenu.getSlot(1).getItem().getHoverName().getString().equals("Glass1"),"titles replace filler");
                Menu.open(player,"unmatched");
                layoutMenu=(Menu)player.containerMenu;
                expect(layoutMenu.getSlot(4).getItem().is(net.minecraft.world.item.Items.ARROW),"empty list preserves button");
                expect(layoutMenu.getSlot(custom.layout.messageSlot()).getItem().is(net.minecraft.world.item.Items.PAPER),"empty list preserves notice");
                Files.writeString(yaml,base.replaceFirst("menuButtons: .*","menuButtons: {}").replace("menuGlass: none","menuGlass: clear"));
                var hidden=Config.load(customDir);
                hidden.titles.putAll(custom.titles);
                hidden.titles.put("overflow1",custom.titles.get("glass1"));
                hidden.titles.put("overflow2",custom.titles.get("glass2"));
                player.closeContainer();mod.config=hidden;mod.display=new Display(mod,hidden);
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tt page 2");
                var last=(Menu)player.containerMenu;
                expect(hidden.layout.capacity()==27 && last.getSlot(0).getItem().getHoverName().getString().equals("Glass2"),"page without controls");
                expect(last.getSlot(1).getItem().is(net.minecraft.world.item.Items.GLASS_PANE),"clear glass");
                expect(server.getCommands().getDispatcher().getRoot().getChild("tt").getChild("page")!=null,"page command registered");
                for(String color:tt.layout.ChestLayout.GLASS){
                    hidden.layout=new tt.layout.ChestLayout(Map.of(),color);
                    Menu.open(player,"unmatched");
                    var stack=player.containerMenu.getSlot(0).getItem();
                    String expected="clear".equals(color)?"glass_pane":color+"_stained_glass_pane";
                    expect(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("minecraft:"+expected),"pane "+color);
                }
                player.closeContainer();
                CommandsTT.track(player,"glass1");
                Menu.open(player);
                var refreshed=(Menu)player.containerMenu;
                expect(refreshed.getSlot(0).getItem().getHoverName().getString().contains("Glass1"),"pinned with all controls hidden");
                CommandsTT.change(player.createCommandSourceStack(),player,"give","glass1");
                refreshed.refresh();
                expect(refreshed.getSlot(0).getItem().getHoverName().getString().equals("Glass0"),"grant invalidates pinned list");
                CommandsTT.change(player.createCommandSourceStack(),player,"revoke","glass1");
                expect(CommandsTT.track(player,"glass1")==0,"cannot track blocked");
                player.closeContainer();
                var source=player.createCommandSourceStack();
                expect(CommandsTT.change(source,player,"equip","glass1")==0,"locked equip reports failure");
                var lateBonus=new Config.Title();
                lateBonus.id="latebonus";lateBonus.name="Late";lateBonus.rarity="common";
                lateBonus.expireAt=1;
                hidden.titles.put(lateBonus.id,lateBonus);
                var parent=new Config.Title();
                parent.id="winner";parent.name="Winner";parent.rarity="common";parent.firstTitle=lateBonus.id;
                hidden.titles.put(parent.id,parent);
                progress.unlock(parent,false);
                expect(db.firsts.containsKey("winner") && !progress.profile.unlocked.containsKey("latebonus"),"expired first bonus skipped");
                var fresh=new Config.Title();
                fresh.name="Fresh";fresh.rarity="common";fresh.id="fresh";
                fresh.conditions=List.of(new Config.Condition("EVENT","test",2,null,0));
                hidden.titles.put(fresh.id,fresh);
                expect(CommandsTT.track(player,"fresh")==1,"start public tracking");
                fresh.visibility="hidden";
                progress.check(true);
                expect(progress.profile.tracked.isEmpty() && CommandsTT.showProgress(player,"fresh")==0,"visibility change clears tracking");
                fresh.visibility="";
                CommandsTT.track(player,"fresh");
                fresh.endAt=1;
                progress.check(false,List.of());
                expect(progress.profile.tracked.isEmpty() && !progress.trackable(fresh),"closed event clears tracking");
                fresh.endAt=Long.MAX_VALUE;
                CommandsTT.track(player,"fresh");
                hidden.titles.remove("fresh");
                progress.check(true);
                expect(progress.profile.tracked.isEmpty(),"removed title clears tracking");
                verifyLevels(mod,server);
                verifyCampaign(mod,server);
                verifyStability(mod,server);
                verifyFastPaths(mod,server);
                System.out.println("TT ALL PASS");
            } finally {Titles.active=null;server.close();}
        } catch(Throwable e) {e.printStackTrace();System.exit(1);}
        System.exit(0);
    }
}
