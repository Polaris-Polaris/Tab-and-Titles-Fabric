package tt;

import com.google.gson.Gson;
import tt.layout.ChestLayout;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import java.nio.file.*;
import java.util.*;

final class Config {
    final transient DisplayRules rules=new DisplayRules();
    Features features=new Features();
    int configVersion;
    boolean autoMigrate=false;
    static final Gson JSON = new Gson();
    String header = "%server%";
    String footer = "%announcement%";
    String server = "TAB & Titles";
    String row = "%title%%player%  ❤ %health%  %ping%ms";
    String prefixFormat = "[%label%] ", headFormat = "%title%", botRow = "%title%%player%";
    String chatName = "%title%%message%", joinFormat = "%title%%message%";
    String leaveFormat = "%title%%message%", deathFormat = "%title%%message%";
    boolean styledChatOwnsMessages;
    boolean chat = true, joins = true, leaves = true, deaths = true;
    boolean showBots = true, countBots, botNotices, lowImpact, mergeHud = true, showRate = true;
    String goodColor = "#80EF99", warnColor = "#FFDB77", badColor = "#FF7979";
    double tpsGood = 19, tpsBad = 15, msptGood = 35, msptBad = 50;
    double healthGood = 0.8, healthBad = 0.3;
    String titleEffect = "wave", language = "auto", menuName = "TAB & Titles";
    String unlockText = "", firstText = "", lockedIcon = "minecraft:flint";
    Map<String,Integer> menuButtons=ChestLayout.defaults();
    String menuGlass="none";
    transient ChestLayout layout,largeLayout;
    String menuMode="single", periodZone="Asia/Shanghai";
    Map<String,Integer> largeButtons=ChestLayout.largeDefaults(), singleSlots=Map.of(), doubleSlots=Map.of();
    List<String> menuOrder=List.of();
    transient Map<String,Integer> orderIndex=new HashMap<>();
    boolean rewardCommandsEnabled=false;
    transient java.time.ZoneId zone=java.time.ZoneId.of("Asia/Shanghai");
    transient List<Title> cycles=new ArrayList<>(), ranked=new ArrayList<>();
    transient Map<Identifier,Set<Title>> chainSteps=new HashMap<>();
    int animationInterval, summaryThreshold = 4;
    static final Set<String> EFFECTS = Set.of("wave","rainbow","type","gradient","shine","breathe","none");
    transient Map<Condition,String> statKeys = new IdentityHashMap<>();
    transient Map<String,Set<Title>> triggers = new HashMap<>();
    transient Set<Title> periodic = new LinkedHashSet<>();
    transient Set<Title> dependents = new LinkedHashSet<>();
    transient boolean sortByTime, statTriggers, hasExpiry;
    transient Map<Condition,Identifier> advancementIds=new IdentityHashMap<>();
    transient Map<Identifier,Set<Title>> advancements = new HashMap<>();
    transient Map<Identifier,Set<Title>> ordered = new HashMap<>();
    String bot = "[BOT] ";
    String firstMark = "★";
    String firstTitle = "";
    String headerEffect = "wave";
    List<String> frames = List.of();
    List<String> palette = List.of("#8EDDFC","#FFFFFF","#B3EFC4");
    boolean randomAnnouncement;
    int pingGood = 60, pingBad = 150;
    boolean first = true, firstGlow = true, firstAnnounce = true;
    boolean head = true, messages = true, showTab = true, animate = true;
    int interval = 10, rotation = 200;
    List<String> announcements = List.of();
    List<String> sorting = List.of("human", "priority", "rarity", "name");
    Map<String,Integer> priorities = Map.of();
    Map<String,Rank> rarities = Map.of();
    transient Map<String,Title> titles = new LinkedHashMap<>();

    record Rank(int weight, String name, List<String> colors, boolean broadcast, String effect, Boolean first, Integer interval) {}
    transient LegacyTitles legacy;
    final transient List<Title> levelNotices=new ArrayList<>();
    static class Title {
        Levels levels;
        transient LegacyTitles.Entry original;
        String name, rarity, id;
        List<String> colors=List.of();
        String category = "默认", icon = "minecraft:name_tag", description = "";
        String mode = "ALL", parent = "";
        String starts = "", ends = "", expires = "", visibility = "";
        String firstTitle = "", effect = "", firstMark;
        transient long startAt, endAt = Long.MAX_VALUE, expireAt = Long.MAX_VALUE;
        int weight, durationSeconds, animationInterval;
        boolean advancementLast, sequence;
        int limit;
        // Set only for single, absolute statistic tests. Campaigns keep their own baselines.
        transient String singleStat;
        transient int rateTick;
        transient long rateRevision;
        transient String rateCache;
        String period="none",unlockSound="",levelSound="",equipSound="";
        List<String> rewards=List.of();
        String tabFormat,chatFormat,headFormat;
        boolean autoEquip, allowParent = true;
        Boolean firstGlow, firstAnnounce;
        boolean secret() { return visibility.equals("hidden") || visibility.isEmpty() && hidden; }
        boolean masked() { return visibility.equals("mystery") || visibility.equals("name"); }
        int count = 1;
        boolean hidden, keepParent = true, first = true;
        Boolean broadcast;
        List<Condition> conditions = List.of();
    }
    record Condition(String type, String id, long target, List<Condition> children, int count) {
        long goal() { return Math.max(1, target); }
        void validate() {
            if (target<0 || count<0) throw new IllegalArgumentException("Negative target/count");
            if ("ADVANCEMENT".equals(type)) Identifier.parse(id);
            if (("TITLE".equals(type) || "ADVANCEMENT".equals(type)) && target>1)
                throw new IllegalArgumentException("Binary condition "+type+" requires target 1");
            if ("STAT".equals(type) && (id==null || !id.matches("[a-z_]+/(\\*|[a-z0-9_.-]+:[a-z0-9_./-]+)")))
                throw new IllegalArgumentException("Invalid STAT key: "+id);
            if ("BLOCKS_MINED".equals(type) && id != null && id.startsWith("#")) Identifier.parse(id.substring(1));
            if (Set.of("ALL","ANY","COUNT").contains(type)) {
                if (children == null || children.isEmpty() || count > children.size() || target>1 || type.equals("COUNT") && count<1)
                    throw new IllegalArgumentException("Invalid group");
                children.forEach(Condition::validate);
            } else if (!Set.of("BLOCKS_MINED","ITEMS_BROKEN","ADVANCEMENT","TITLE","STAT","PLACED","DEATH","DIMENSION","LOGIN","MANUAL","HARVEST","EVENT","COLLECTION").contains(type)) {
                throw new IllegalArgumentException("Unknown type " + type);
            } else if (!Set.of("BLOCKS_MINED","ITEMS_BROKEN","MANUAL","COLLECTION").contains(type) && (id == null || id.isBlank())) {
                throw new IllegalArgumentException("Missing id: " + type);
            }
        }
    }

    static <T> T read(Path path, Class<T> type) throws Exception {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try {
            Object raw = new Yaml(new SafeConstructor(options)).load(Files.readString(path));
            return Objects.requireNonNull(JSON.fromJson(JSON.toJson(tt.layout.YamlTree.checked(raw)),type),path.toString());
        } catch (Exception e) {
            throw new IllegalArgumentException(path+" "+e.getMessage(),e);
        }
    }

    static Config load() throws Exception {
        return load(true);
    }
    static Config load(boolean migrate) throws Exception {
        Path dir=FabricLoader.getInstance().getConfigDir().resolve("tabandtitles");
        if(!migrate && Files.notExists(dir.resolve("config.yml")))throw new java.io.IOException("Missing config.yml");
        return load(dir,migrate);
    }

    static Config load(Path dir) throws Exception {return load(dir,false);}
    static Config load(Path dir,boolean migrate) throws Exception {
        Files.createDirectories(dir.resolve("titles"));
        Files.createDirectories(dir.resolve("rarities"));
        Path path = dir.resolve("config.yml");
        if (Files.notExists(path)) {
            String defaults=template("/defaults.yml");
            if(migrate)defaults+="\n"+template("/features.yml");
            Files.writeString(path,defaults,StandardOpenOption.CREATE_NEW);
        }
        byte[] original=migrate?Files.readAllBytes(path):null;
        Config cfg = read(path,Config.class);
        cfg.validateSettings();
        cfg.rules.load(dir,cfg);
        if (cfg.interval < 2 || cfg.rotation < 1) throw new IllegalArgumentException("Invalid refresh interval");
        if (cfg.palette.isEmpty() || cfg.palette.stream().anyMatch(c -> !c.matches("#[0-9a-fA-F]{6}")))
            throw new IllegalArgumentException("Invalid palette");
        cfg.rarities=new LinkedHashMap<>(cfg.rarities);
        try (var files=Files.list(dir.resolve("rarities"))) {
            for (var file:files.filter(f -> f.toString().endsWith(".yml")).sorted().toList()) {
                String id=file.getFileName().toString().replaceFirst("[.]yml$","");
                if (!id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid rarity ID: "+file);
                cfg.rarities.put(id,read(file,Rank.class));
            }
        }
        for (Rank rank : cfg.rarities.values()) {
            if (rank.name==null || rank.effect!=null && !EFFECTS.contains(rank.effect) || rank.interval!=null && rank.interval<0 || rank.colors.isEmpty()) throw new IllegalArgumentException("Missing colors");
            for (String color : rank.colors) if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException(color);
        }
        try (var files = Files.list(dir.resolve("titles"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".yml")).sorted().toList()) {
                try {
                    Title t = read(file,Title.class);
                    t.id = file.getFileName().toString().replaceFirst("[.]yml$","");
                    if (!t.id.matches("[a-z0-9_-]+") || t.name == null || !cfg.rarities.containsKey(t.rarity)
                            || !Set.of("ALL","ANY","COUNT").contains(t.mode) || t.conditions.isEmpty()
                            || t.mode.equals("COUNT") && (t.count < 1 || t.count > t.conditions.size()))
                        throw new IllegalArgumentException("Invalid title");
                    if (t.name.isBlank() || t.name.length()>128 || t.description.length()>2048 || t.category.isBlank())
                        throw new IllegalArgumentException("Invalid name, description or category");
                    for (var color:t.colors)
                        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid title color: "+color);
                    Identifier.parse(t.icon);
                    if (!t.starts.isEmpty()) t.startAt = java.time.Instant.parse(t.starts).toEpochMilli();
                    if (!t.ends.isEmpty()) t.endAt = java.time.Instant.parse(t.ends).toEpochMilli();
                    if (!t.expires.isEmpty()) t.expireAt = java.time.Instant.parse(t.expires).toEpochMilli();
                    if (t.startAt >= Math.min(t.endAt,t.expireAt) || t.durationSeconds<0 || t.animationInterval<0
                        || !Set.of("","hidden","name","mystery","visible").contains(t.visibility)
                        || !t.effect.isEmpty() && !EFFECTS.contains(t.effect))
                        throw new IllegalArgumentException("Invalid time range, visibility or effect");
                    t.conditions.forEach(Condition::validate);
                    cfg.titles.put(t.id,t);
                } catch (Exception e) {
                    throw new IllegalArgumentException(file + " " + e.getMessage(),e);
                }
            }
        }
        LegacyTitles.load(dir,cfg);
        Levels.bind(dir,cfg);
        for (Title title : cfg.titles.values()) {
            Campaign.configure(cfg,title);
            if (title.advancementLast) {
                if (!"ALL".equals(title.mode) || title.conditions.size()<2
                    || title.conditions.stream().filter(c -> "ADVANCEMENT".equals(c.type())).count()!=1
                    || title.conditions.stream().anyMatch(c -> Set.of("ALL","ANY","COUNT","MANUAL","TITLE").contains(c.type())))
                    throw new IllegalArgumentException(title.id+" requires cumulative conditions and exactly one advancement");
                var condition=title.conditions.stream().filter(c -> "ADVANCEMENT".equals(c.type())).findFirst().orElseThrow();
                cfg.ordered.computeIfAbsent(Identifier.parse(condition.id()),k -> new LinkedHashSet<>()).add(title);
            } else cfg.index(title,title.conditions);
            if (!title.parent.isEmpty()) cfg.dependents.add(title);
            if (title.expireAt!=Long.MAX_VALUE || title.durationSeconds>0) cfg.hasExpiry=true;
            if (title.startAt>0 && !title.advancementLast) cfg.periodic.add(title);
            if (!title.firstTitle.isEmpty() && !cfg.titles.containsKey(title.firstTitle))
                throw new IllegalArgumentException("Unknown firstTitle in "+title.id);
            Set<String> seen = new HashSet<>();
            for (Title t = title; !t.parent.isEmpty(); t = cfg.titles.get(t.parent))
                if (!seen.add(t.id) || !cfg.titles.containsKey(t.parent)) throw new IllegalArgumentException("Invalid parent: "+t.id);
        }
        if (!cfg.firstTitle.isEmpty() && !cfg.titles.containsKey(cfg.firstTitle))
            throw new IllegalArgumentException("Unknown firstTitle: "+cfg.firstTitle);
        if(migrate && cfg.autoMigrate && cfg.configVersion==0)
            upgrade(path,original);
        return cfg;
    }

    private static String template(String name) throws java.io.IOException {
        try(var in=Config.class.getResourceAsStream(name)){
            return new String(Objects.requireNonNull(in).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    // Only append absent top-level keys. Never reserialize the owner's YAML.
    private static void upgrade(Path path,byte[] original) throws Exception {
        Map<?,?> existing=read(path,Map.class);
        String defaults=template("/features.yml");
        String source=new String(original,java.nio.charset.StandardCharsets.UTF_8);
        StringBuilder extra=new StringBuilder("\n");
        boolean skip=false;
        for(String line:defaults.lines().toList()){
            if(line.matches("^[a-zA-Z]+:.*"))skip=existing.containsKey(line.substring(0,line.indexOf(':')));
            if(!skip)extra.append(line).append('\n');
        }
        // A flow-style mapping or explicit document end cannot safely be extended.
        Path temp=Files.createTempFile(path.getParent(),"tt-migrate-",".tmp");
        try{
            Files.writeString(temp,source+extra);
            try{
                Map<?,?> merged=read(temp,Map.class);
                if(!merged.entrySet().containsAll(existing.entrySet()) || read(temp,Config.class).configVersion!=1)
                    throw new IllegalArgumentException("Non-additive config change");
                read(temp,Config.class).validateSettings();
            }catch(IllegalArgumentException ex){
                Titles.LOG.warn("Keeping custom YAML unchanged, using in-memory defaults for {}",path);
                return;
            }
            if(!Arrays.equals(original,Files.readAllBytes(path)))throw new java.io.IOException("config.yml changed during migration");
            Files.write(path.resolveSibling("config.yml.pre-v1-"+UUID.randomUUID()+".bak"),original,StandardOpenOption.CREATE_NEW);
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }

    private void validateSettings() {
        if(configVersion<0 || configVersion>1)throw new IllegalArgumentException("Unsupported configVersion "+configVersion);
        features.validate();
        if (lowImpact) interval = Math.max(20,interval);
        if (animationInterval<0 || summaryThreshold<1 || !Set.of("auto","en_us","zh_cn").contains(language)
                || !(EFFECTS.contains(headerEffect) || headerEffect.equals("frames")) || !EFFECTS.contains(titleEffect))
            throw new IllegalArgumentException("Invalid language, animation or threshold");
        for (String value : List.of(goodColor,warnColor,badColor))
            if (!value.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid color "+value);
        if (healthBad>healthGood || tpsBad>tpsGood || msptBad<msptGood || pingBad<pingGood)
            throw new IllegalArgumentException("Invalid status thresholds");
        if (frames.stream().anyMatch(Objects::isNull) || announcements.stream().anyMatch(Objects::isNull) || priorities.values().stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("Empty frame, announcement or priority");
        for (String key : sorting) {
            String field = key.replaceFirst("^[+-]","");
            if (!Set.of("human","priority","rarity","weight","playtime","name").contains(field))
                throw new IllegalArgumentException("Unknown sorting key "+key);
            if (field.equals("playtime")) sortByTime=true;
        }
        layout=new ChestLayout(menuButtons,menuGlass);
        largeLayout=new ChestLayout(largeButtons,menuGlass,54);
        layout.validate(singleSlots);
        largeLayout.validate(doubleSlots);
        if(!Set.of("single","double","split").contains(menuMode))throw new IllegalArgumentException("menuMode");
        zone=java.time.ZoneId.of(periodZone);
        for(String id:menuOrder)orderIndex.putIfAbsent(id,orderIndex.size());
        Identifier.parse(lockedIcon);
        for (String text : List.of(header,footer,row,botRow,bot,server,menuName,chatName,joinFormat,
                leaveFormat,deathFormat,prefixFormat,headFormat,unlockText,firstText,firstMark))
            if (text.length()>4096) throw new IllegalArgumentException("Template too long");
    }

    // Only homogeneous groups have a lower bound. A nested, wildcard-tag or campaign
    // rule disables the shortcut for the entire group, regardless of insertion order.
    static final class TriggerGroup extends LinkedHashSet<Title> {
        private final String key;
        private long minimum=Long.MAX_VALUE;
        TriggerGroup(String key){this.key=key;}
        @Override public boolean add(Title t){
            minimum=key.equals(t.singleStat) ? Math.min(minimum,t.conditions.getFirst().goal()) : 0;
            return super.add(t);
        }
        boolean belowMinimum(Titles mod,net.minecraft.server.level.ServerPlayer player){
            return size()>1 && minimum>0 && mod.stat(player,key)<minimum;
        }
    }

    private void index(Title title,List<Condition> conditions) {
        for (Condition condition : conditions) {
            String key = condition.type();
            switch (key) {
                case "ALL","ANY","COUNT" -> { index(title,condition.children()); continue; }
                case "TITLE" -> {
                    if (!titles.containsKey(condition.id())) throw new IllegalArgumentException("Missing title "+condition.id());
                    dependents.add(title);
                    continue;
                }
                case "COLLECTION" -> { dependents.add(title); continue; }
                case "MANUAL" -> { continue; }
                case "PLACED","DEATH","DIMENSION","LOGIN","HARVEST","EVENT" -> key+=":"+condition.id();
                case "BLOCKS_MINED","ITEMS_BROKEN","STAT" -> {
                    statTriggers=true;
                    String id=Objects.requireNonNullElse(condition.id(),"*");
                    key=switch (key) {
                        case "BLOCKS_MINED" -> "mined/"+(id.startsWith("#") ? "*" : id);
                        case "ITEMS_BROKEN" -> "broken/"+id;
                        default -> id;
                    };
                    if (!id.startsWith("#")) {
                        statKeys.put(condition,key);
                        if (conditions==title.conditions && conditions.size()==1 && !title.sequence && !Campaign.recurring(title))
                            title.singleStat=key;
                    }
                }
                case "ADVANCEMENT" -> {
                    Identifier id=Identifier.parse(condition.id());
                    advancementIds.put(condition,id);
                    advancements.computeIfAbsent(id,k -> new LinkedHashSet<>()).add(title);
                    continue;
                }
            }
            triggers.computeIfAbsent(key,TriggerGroup::new).add(title);
        }
    }
}
