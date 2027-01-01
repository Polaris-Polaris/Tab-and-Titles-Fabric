package tt;

import java.nio.file.*;
import java.util.*;

public final class ConfigChecks {
    static int checks;
    private static void check(boolean result) {
        if(!result) throw new AssertionError("Check "+(checks+1));
        checks++;
    }
    private static void invalid(Path dir,String yaml) throws Exception {
        Path file=dir.resolve("titles/invalid.yml");
        Files.writeString(file,yaml);
        try {Config.load(dir);throw new AssertionError(yaml);}
        catch(IllegalArgumentException expected){checks++;}
        finally {Files.delete(file);}
    }
    private static boolean allDisabled(Config cfg){
        var f=cfg.features;
        return !cfg.autoMigrate && f.actionBar.mode.equals("off") && !f.ranking.enabled
            && !f.backup.enabled && !f.permissions.enabled;
    }
    private static void featureChecks(Path root)throws Exception{
        var dir=Files.createDirectory(root.resolve("feature-tests"));
        Path config=dir.resolve("config.yml");
        String old="# 原注释\nserver: 测试服\ncustomField: preserve\n";
        var fresh=Config.load(dir,true);
        check(fresh.configVersion==1 && allDisabled(fresh) && Files.readString(config).contains("features:"));
        check(allDisabled(Config.load(dir,true)));
        Files.writeString(config,old);
        check(allDisabled(Config.load(dir,true)) && Files.readString(config).equals(old));
        try(var files=Files.list(dir)){check(files.noneMatch(f->f.toString().endsWith(".bak")));}
        old+="autoMigrate: true\n";
        Files.writeString(config,old);
        Config.load(dir,false);
        check(Files.readString(config).equals(old));
        Config.load(dir,true);
        String updated=Files.readString(config);
        check(updated.startsWith(old) && updated.contains("features:"));
        try(var files=Files.list(dir)){
            Path backup=files.filter(f->f.toString().endsWith(".bak")).findFirst().orElseThrow();
            check(Files.readString(backup).equals(old));
        }
        check(Config.load(dir,true).configVersion==1 && Files.readString(config).equals(updated));
        Files.writeString(config,"autoMigrate: false\n");
        check(!Config.load(dir,true).autoMigrate && !Files.readString(config).contains("features:"));
        Files.writeString(config,"features:\n  ranking: {size: 27}\n  actionBar: {mode: always}\n");
        check(Config.load(dir,true).features.ranking.size==27 && Config.load(dir).features.actionBar.mode.equals("always"));
        String enabled="configVersion: 1\nautoMigrate: true\nfeatures:\n  actionBar: {mode: changes}\n"+
            "  ranking: {enabled: true}\n  backup: {enabled: true}\n  permissions: {enabled: true}\n";
        Files.writeString(config,enabled);
        var active=Config.load(dir,true);
        check(active.autoMigrate && active.features.actionBar.mode.equals("changes") && active.features.ranking.enabled
            && active.features.backup.enabled && active.features.permissions.enabled && Files.readString(config).equals(enabled));
        for(String item:List.of("ranking: {size: 9}","ranking: {boards: []}","backup: {keep: 0}",
                "permissions: {prefix: '*'}","actionBar: {interval: 0}","actionBar: {width: 128}")){
            String bad="features:\n  "+item+"\n";
            Files.writeString(config,bad);
            try{Config.load(dir,true);throw new AssertionError(item);}
            catch(IllegalArgumentException e){check(Files.readString(config).equals(bad));}
        }
        Files.writeString(config,"features:\n  display: {head: optional_off, header: force_off}\n");
        var prefs=Config.load(dir);
        var profileSettings=new Store.Profile();
        profileSettings.displaySet=profileSettings.displayOn=127;
        check(!prefs.rules.visible(profileSettings,DisplayRules.HEADER) && prefs.rules.visible(profileSettings,DisplayRules.HEAD));
        check(!prefs.rules.visible(null,DisplayRules.HEAD));
        prefs.rules.set(prefs,"head","force_on");
        check(Config.load(dir).rules.visible(null,DisplayRules.HEAD));
        prefs.rules.set(prefs,"head","default");
        check(!Config.load(dir).rules.visible(null,DisplayRules.HEAD));
        for(String invalid:List.of("display: {invalid: force_on}","display: {head: maybe}",
                "bossBar: {segments: 3}","bossBar: {color: invalid}","bossBar: {threshold: 101}")){
            Files.writeString(config,"features:\n  "+invalid+"\n");
            try{Config.load(dir);throw new AssertionError(invalid);}catch(IllegalArgumentException expected){checks++;}
        }
        LuckChecks.run();
        check(Access.resolve(true,true,false,true) && !Access.resolve(false,true,true,true));
        check(Access.resolve(null,true,true,true) && !Access.resolve(null,true,true,false));
        check(!Access.resolve(null,true,false,true) && Access.resolve(null,false,false,false));
        check(!Access.resolve(false,false,true,true));
        var legacy=dir.resolve("test.db");
        UUID uuid=UUID.randomUUID();
        String first;
        try(var db=new Store(legacy)){
            var profile=new Store.Profile();
            profile.displayOn=2;profile.displaySet=7;
            profile.owned.add("miner");profile.equipped="miner";
            db.users.put(uuid,profile);
            db.firsts.put("miner",new Store.First(uuid,"Alice",10));
            db.save(uuid);
            first=db.archive("create","",2).get();
            for(int i=0;i<4;i++)db.archive("auto","",2).get();
            String list=db.archive("list","",2).get();
            check(list.contains(first) && list.lines().filter(n->n.contains("-auto-")).count()==2);
            try{db.archive("restore","../"+first,2).get();throw new AssertionError();}
            catch(java.util.concurrent.ExecutionException expected){checks++;}
            Path archives=dir.resolve("tabandtitles-backups");
            String broken="1234567890000-create-1234567890ab";
            Files.writeString(archives.resolve(broken+".json"),"{");
            try{db.archive("restore",broken,2).get();throw new AssertionError();}
            catch(java.util.concurrent.ExecutionException expected){checks++;}
            db.archive("restore",first,2).get();
            db.archive("cancel","",2).get();
            check(Files.notExists(dir.resolve("tabandtitles.restore.json")));
            db.archive("restore",first,2).get();
            profile.owned.clear();profile.equipped="";
            db.firsts.clear();
            db.save(uuid);
        }
        String rollback;
        try(var db=new Store(legacy)){
            check(db.users.get(uuid).owned.contains("miner") && db.firsts.containsKey("miner"));
            check(db.users.get(uuid).displayOn==2 && db.users.get(uuid).displaySet==7);
            check(Files.notExists(dir.resolve("tabandtitles.restore.json")));
            rollback=db.archive("list","",2).get().lines().filter(n->n.contains("-before-")).findFirst().orElseThrow();
            db.archive("restore",rollback,2).get();
        }
        try(var db=new Store(legacy)){check(db.users.get(uuid).owned.isEmpty() && db.firsts.isEmpty());}
    }
    private static void storageStress(Path root)throws Exception{
        var dir=Files.createDirectory(root.resolve("stress"));
        var legacy=dir.resolve("unused.db");
        List<UUID> people=new ArrayList<>();
        for(int i=0;i<8;i++)people.add(UUID.randomUUID());
        // Re-open between bursts to include data that was frozen on a prior boot.
        for(int round=0;round<5;round++){
            try(Store db=new Store(legacy)){
                for(int n=0;n<100;n++)for(UUID id:people){
                    var profile=db.users.computeIfAbsent(id,k->new Store.Profile());
                    profile.name="player"+people.indexOf(id);
                    profile.language="zh_cn";
                    profile.menu="split";
                    profile.events.merge("EVENT:stress",1L,Long::sum);
                    profile.favorites.add("one");
                    profile.equipped="one";
                    profile.owned.add("one");
                    profile.unlocked.putIfAbsent("one",1L);
                    db.firsts.putIfAbsent("one",new Store.First(id,profile.name,1));
                    db.save(id);
                }
            }
            try(Store db=new Store(legacy)){
                check(db.users.size()==8 && db.firsts.get("one").player().equals(people.getFirst()));
                for(UUID id:people){
                    var u=db.users.get(id);
                    check(u.events.get("EVENT:stress")==100L*(round+1) && u.owned.contains("one")
                        && u.equipped.equals("one") && u.favorites.contains("one") && u.menu.equals("split") && u.language.equals("zh_cn"));
                }
            }
        }
        Path primary=dir.resolve("tabandtitles.json"),backup=dir.resolve("tabandtitles.json.bak");
        check(Files.exists(backup));
        Files.writeString(primary,"{bad");
        Files.writeString(backup,"{badbackup");
        try(Store ignored=new Store(legacy)){throw new AssertionError("corrupt snapshots accepted");}
        catch(com.google.gson.JsonParseException|java.io.IOException expected){
            check(Files.readString(primary).equals("{bad")&&Files.readString(backup).equals("{badbackup"));
        }
    }
    private static void recoveryChecks(Path root)throws Exception{
        var dir=Files.createDirectory(root.resolve("recovery"));
        var legacy=dir.resolve("unused.db");
        var file=dir.resolve("tabandtitles.json");
        var backup=dir.resolve("tabandtitles.json.bak");
        var id=UUID.randomUUID();
        try(Store db=new Store(legacy)){
            var u=new Store.Profile();
            u.owned.add("miner");u.equipped="miner";
            db.users.put(id,u);db.save(id);
        }
        byte[] original=Files.readAllBytes(file);
        try(Store db=new Store(legacy)){
            // Simulate a partial primary file left on disk while this world is running.
            Files.writeString(file,"{");
            db.users.get(id).favorites.add("miner");
            db.save(id);
        }
        if(!Arrays.equals(original,Files.readAllBytes(backup)))
            throw new AssertionError("corrupt primary replaced the last good backup");
        check(!Arrays.equals(original,Files.readAllBytes(file)));
        Files.writeString(file,"{");
        try(Store db=new Store(legacy)){
            check(db.users.get(id).equipped.equals("miner") && db.users.get(id).favorites.isEmpty());
        }
        check(Arrays.equals(original,Files.readAllBytes(file)));
    }

    private static void waitFor(java.util.function.BooleanSupplier condition,String message)throws Exception{
        long deadline=System.nanoTime()+15_000_000_000L;
        while(!condition.getAsBoolean()){
            if(System.nanoTime()>deadline)throw new AssertionError(message);
            Thread.sleep(40);
        }
        checks++;
    }

    private static void retryChecks(Path root)throws Exception{
        Path dir=Files.createDirectory(root.resolve("retry"));
        Path legacy=dir.resolve("test.db"),primary=dir.resolve("tabandtitles.json"),backup=dir.resolve("tabandtitles.json.bak");
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        try(Store db=new Store(legacy)){
            db.users.put(a,new Store.Profile());db.save(a);
        }
        var original=Files.readAllBytes(primary);
        try(Store db=new Store(legacy)){
            // A directory in place of a file forces an actual failed atomic replace.
            Files.move(primary,dir.resolve("prior.json"));
            Files.createDirectory(primary);
            Files.writeString(primary.resolve("block"),"locked");
            var first=db.users.get(a);
            first.events.put("EVENT:stress",1L);
            db.save(a);
            waitFor(()->db.status().contains("Retrying"),"write failure was not reported");
            check(Arrays.equals(original,Files.readAllBytes(backup)));
            var second=new Store.Profile();
            second.owned.add("rare");second.equipped="rare";
            db.users.put(b,second);db.save(b);
            first.events.put("EVENT:stress",2L);db.save(a);
            db.firsts.put("rare",new Store.First(b,"B",100L));db.saveFirsts();
            // Unsaved mutable values must not bleed into the detached snapshots.
            first.events.put("EVENT:stress",3L);
            Files.move(primary,dir.resolve("blocker"));
            waitFor(()->db.status().contains("Queue empty"),"retry did not finish");
            check(Files.isRegularFile(primary)&&Arrays.equals(original,Files.readAllBytes(backup)));
        }
        try(Store db=new Store(legacy)){
            check(db.users.get(a).events.get("EVENT:stress")==2L);
            check(db.users.get(b).equipped.equals("rare") && db.firsts.get("rare").player().equals(b));
        }
        try(var files=Files.list(dir)){check(files.noneMatch(f->f.getFileName().toString().endsWith(".tmp")));}
    }

    private static void abruptExit(Path root)throws Exception{
        Path dir=Files.createTempDirectory(root,"crash-child-");
        var cp=new StringJoiner(java.io.File.pathSeparator);
        for(Class<?> c:List.of(ConfigChecks.class,Store.class,com.google.gson.Gson.class))
            cp.add(Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        String exe=java.io.File.separatorChar=='\\'?"java.exe":"java";
        var child=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",exe).toString(),
                "-cp",cp.toString(),CrashWriter.class.getName(),dir.toString()).inheritIO().start();
        try {
            check(child.waitFor(30,java.util.concurrent.TimeUnit.SECONDS) && child.exitValue()==71);
        } finally { if(child.isAlive())child.destroyForcibly(); }
        try(Store db=new Store(dir.resolve("test.db"))){
            check(db.users.size()==8);
            long generation=db.users.values().iterator().next().events.get("EVENT:generation");
            check(generation==2 || generation==3);
            check(db.users.values().stream().allMatch(u->u.events.get("EVENT:generation")==generation));
            check(db.firsts.get("miner").time()==generation);
        }
    }

    /** Only the disposable child JVM reaches halt. No shutdown hooks or Store.close. */
    public static final class CrashWriter {
        public static void main(String[] args)throws Exception {
            Path dir=Path.of(args[0]);
            if(!dir.getFileName().toString().startsWith("crash-child-") || Files.exists(dir.resolve("tabandtitles.json")))
                throw new IllegalStateException("Expected new crash fixture");
            Store db=new Store(dir.resolve("test.db"));
            for(int i=0;i<8;i++)db.users.put(UUID.randomUUID(),new Store.Profile());
            for(long generation=1;generation<=3;generation++){
                for(var u:db.users.values())u.events.put("EVENT:generation",generation);
                db.firsts.put("miner",new Store.First(db.users.keySet().iterator().next(),"Test",generation));
                db.saveAll(db.users.keySet());
                if(generation<3)waitFor(()->db.status().contains("Queue empty"),"child flush");
            }
            Runtime.getRuntime().halt(71);
        }
    }

    public static void main(String[] args) throws Exception {
        var diagnostic=new Config();
        var common=Set.of("carpet","lithium","ferritecore","c2me","voicechat","luckperms");
        check(Compatibility.warnings(diagnostic,common,false,false).isEmpty());
        check(Compatibility.warnings(diagnostic,Set.of("styledchat"),true,false).size()==1);
        diagnostic.styledChatOwnsMessages=true;
        check(Compatibility.warnings(diagnostic,Set.of("styledchat"),true,false).isEmpty());
        check(Compatibility.warnings(diagnostic,Set.of("styledchat"),false,false).size()==1);
        diagnostic.messages=false;
        diagnostic.features.permissions.enabled=true;
        check(Compatibility.warnings(diagnostic,Set.of(),false,false).getFirst().contains("LuckPerms"));
        check(Compatibility.warnings(diagnostic,common,false,true).isEmpty());
        diagnostic.mergeHud=false;
        check(Compatibility.warnings(diagnostic,common,false,true).size()==1);
        check(Compatibility.warnings(diagnostic,Set.of("tab","luckperms"),false,true).size()==2);
        diagnostic.showTab=false;
        check(Compatibility.warnings(diagnostic,Set.of("tab","luckperms"),false,true).isEmpty());
        var dir=Files.createTempDirectory(Path.of("build"),"tt-test-").toAbsolutePath();
        Config.load(dir);
        Files.writeString(dir.resolve("config.yml"),"""
            server: 测试服
            menuButtons: {previous: 26, category: 20, rarity: 21, page: 22, unequip: 23, search: 24, next: 0, filter: 8}
            menuGlass: magenta
            """);
        for(String id:List.of("rare","legendary"))
            Files.copy(Path.of("examples/rarities/"+id+".yml"),dir.resolve("rarities/"+id+".yml"));
        Files.writeString(dir.resolve("rarities/common.yml"),"name: 普通\ncolors: ['#C3D4DB']\n");
        Files.writeString(dir.resolve("rarities/myth.yml"),"name: 神话\nweight: 60\ncolors: ['#1288FF']\n");
        Files.copy(Path.of("verification/deep.yml"),dir.resolve("titles/deep.yml"));
        Files.copy(Path.of("examples/redstone.yml"),dir.resolve("titles/redstone.yml"));
        var starter=Files.createTempDirectory(dir,"quickstart");
        Config.load(starter,true);
        Files.copy(Path.of("examples/rarities/rare.yml"),starter.resolve("rarities/rare.yml"));
        Files.copy(Path.of("examples/miner.yml"),starter.resolve("titles/miner.yml"));
        check(Config.load(starter).titles.keySet().equals(Set.of("miner")));
        var blank=Files.createTempDirectory(dir,"fresh-ranks");
        check(Config.load(blank).rarities.isEmpty());
        check(Files.readString(blank.resolve("config.yml")).contains("rarities: {}"));
        Files.writeString(blank.resolve("rarities/custom.yml"),"name: Test\nweight: 3\ncolors: ['#12AB34']\n");
        Files.writeString(blank.resolve("titles/custom_title.yml"),"name: Hello\nrarity: custom\nconditions: [{type: MANUAL}]\n");
        var freshConfig=Config.load(blank);
        check(freshConfig.rarities.keySet().equals(Set.of("custom")));
        check(freshConfig.titles.get("custom_title").rarity.equals("custom"));
        Config config=Config.load(dir);
        check(config.server.equals("测试服"));
        check(config.layout.capacity()==19 && config.layout.slot(1)==8 && config.layout.action(0)==8);
        check(config.layout.slot(7)==-1 && config.layout.pane().equals("minecraft:magenta_stained_glass_pane"));
        var legacy=Files.createTempDirectory(dir,"legacy");
        Files.writeString(legacy.resolve("config.yml"),"menuName: Test\nmenuRows: 6\nmenuSlots: {previous: 1}\nmenuIcons: {next: 'minecraft:stone'}\n");
        check(Config.load(legacy).menuName.equals("Test"));
        var defaultLayout=Config.load(legacy).layout;
        check(defaultLayout.capacity()==18 && defaultLayout.pane()==null && defaultLayout.slot(0)==18);
        for(String bad:List.of("menuButtons: {filter: 27}","menuButtons: {prev: 0}","menuButtons: {previous: 1, next: 1}","menuButtons: {page: -1}","menuGlass: redstone")){
            Files.writeString(legacy.resolve("config.yml"),bad);
            try{Config.load(legacy);throw new AssertionError(bad);}catch(IllegalArgumentException expected){checks++;}
        }
        var t=config.titles.get("deep");
        check(t.levels!=null && t.levels.index(4999)==0 && t.levels.index(5000)==1);
        check(t.levels.tiers.get(1).name.equals("资深矿工") && t.levels.tiers.get(1).effect.equals("shine"));
        check(config.titles.get("redstone").levels==null);

        check(t.advancementLast && t.name.equals("岩层之下"));
        check(t.colors.equals(List.of("#FF9281","#FFCE78")));
        check(config.rarities.get("myth").weight()==60);
        check(config.ordered.size()==1 && config.advancements.isEmpty());
        check(config.triggers.get("PLACED:minecraft:comparator").contains(config.titles.get("redstone")));
        var batch=new Titles.PendingChecks(Set.of(t));
        var group=Set.of(config.titles.get("redstone"));
        for(int i=0;i<1000;i++)batch.add(group);
        check(batch.drain(Set.of()).size()==2 && group.size()==1);
        var third=new Titles.PendingChecks(Set.of(t));
        third.add(group);
        third.add(Set.of(t,config.titles.get("redstone")));
        check(third.drain(group).size()==2 && group.size()==1);
        var paired=new Titles.PendingChecks(Set.of(t));
        paired.add(Set.of(t,config.titles.get("redstone")));
        check(paired.drain(Set.of()).size()==2);
        String base="name: Test\nrarity: common\nconditions: [{type: BLOCKS_MINED, target: 5}]\n";
        for(String bad:List.of("colors: ['#123']","advancementLast: true","name: duplicate","parent: invalid",
                "rarity: missing","mode: COUNT\ncount: 2","effect: invalid")) invalid(dir,base+bad+"\n");
        for (String bad:List.of("[]","[{at: -1}]","[{at: 1}, {at: 1}]","[{at: 1}, {at: 0}]","[{at: 0, icon: 'minecraft:air'}]",
                "[{at: 0, effect: unknown}]","[{at: 0, colors: [bad]}]"))
            invalid(dir,base+"levels: {source: 'BLOCKS_MINED:*', tiers: "+bad+"}\n");
        invalid(dir,base+"levels: {source: 'ADVANCEMENT:*', tiers: [{at: 0}]}\n");
        for(String name:List.of("miner","diamond","event","broken","harvest"))
            Files.copy(Path.of("examples",name+".yml"),dir.resolve("titles/"+name+".yml"));
        config=Config.load(dir);
        check(config.titles.size()==7 && config.advancements.size()==1);
        var uuid=UUID.randomUUID();
        var dbPath=dir.resolve("storage/test.db");
        Files.createDirectories(dbPath.getParent());
        try(Store db=new Store(dbPath)){
            var user=new Store.Profile();
            check(!user.sponsorHidden);
            user.sponsorHidden=true;
            user.owned.add("deep");user.equipped="deep";user.tracked="miner";db.users.put(uuid,user);
            db.firsts.put("deep",new Store.First(uuid,"Test",1L));
            db.save(uuid);
            check(db.users.get(uuid).menuRevision==1);
        }
        try(Store db=new Store(dbPath)) {
            check(db.users.get(uuid).owned.contains("deep") && db.firsts.get("deep").player().equals(uuid));
            check(db.users.get(uuid).tracked.equals("miner"));
            check(db.users.get(uuid).sponsorHidden);
            db.users.get(uuid).favorites.add("deep");
            db.save(uuid);
        }
        Files.writeString(dbPath.resolveSibling("tabandtitles.json"),"{");
        try(Store db=new Store(dbPath)) {
            check(db.users.get(uuid).equipped.equals("deep") && db.firsts.containsKey("deep"));
        }
        try(Store db=new Store(dbPath)) { check(db.users.get(uuid).owned.contains("deep")); }
        var json=dbPath.resolveSibling("tabandtitles.json");
        String good=Files.readString(json);
        Files.writeString(json,good.replace("\"events\":{}","\"events\":{\"LOGIN:*\":null}"));
        try(Store db=new Store(dbPath)) {
            check(db.users.get(uuid).events.isEmpty() && db.users.get(uuid).tracked.equals("miner"));
        }
        Files.writeString(json,good.replace("\"tracked\":\"miner\",",""));
        try(Store db=new Store(dbPath)) {check(db.users.get(uuid).tracked.isEmpty());}
        for(String bad:List.of("limit: -1","period: yearly","sequence: true","unlockSound: 'bad id'",
            "rewards: ['/give @s stone']","rewards: ['']","conditions_extra: &loop [*loop]"))
            invalid(dir,base+bad+"\n");
        recoveryChecks(dir);
        retryChecks(dir);
        abruptExit(dir);
        storageStress(dir);
        featureChecks(dir);
        System.out.println("Mod config checks passed: "+checks);
    }
}
