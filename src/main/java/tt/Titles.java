package tt;

import java.util.*;
import org.slf4j.*;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.scores.*;
import static net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.*;

public final class Titles implements DedicatedServerModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("TAB & Titles");
    public static volatile Titles active;
    Display display;
    final Compatibility compat=new Compatibility();
    int botCount;
    double tps=20,mspt;
    private long sampledAt;
    private int sampledTicks;
    // Index buckets are immutable between reloads. Keep their identity and union only once per batch.
    private final Map<UUID,PendingChecks> checks = new HashMap<>();
    static final class PendingChecks {
        private final Set<Config.Title> first;
        private Set<Config.Title> second;
        private Set<Set<Config.Title>> seen;
        private Set<Config.Title> merged;

        PendingChecks(Set<Config.Title> first) { this.first=first; }
        void add(Set<Config.Title> group) {
            if (group==first || group==second || group.isEmpty()) return;
            if (second==null) { second=group; return; }
            if (merged==null) {
                seen=Collections.newSetFromMap(new IdentityHashMap<>());
                merged=new LinkedHashSet<>(first);
                merged.addAll(second);
            }
            if (seen.add(group)) merged.addAll(group);
        }
        // Sample at sweep time, after all of this tick's stat changes. The full
        // index remains available to explicit checks and shutdown/reload drains.
        Set<Config.Title> sweep(Titles mod,ServerPlayer player) {
            var periodic=mod.config.periodic;
            if(merged!=null)return drain(periodic);
            boolean skipFirst=first instanceof Config.TriggerGroup a && a.belowMinimum(mod,player);
            boolean skipSecond=second instanceof Config.TriggerGroup b && b.belowMinimum(mod,player);
            if(!skipFirst && !skipSecond)return drain(periodic);
            var keep=skipFirst ? (skipSecond?null:second) : first;
            if(keep==null)return periodic;
            return periodic.isEmpty()?keep:com.google.common.collect.Sets.union(keep,periodic);
        }
        Set<Config.Title> drain(Set<Config.Title> periodic) {
            add(periodic);
            if (merged!=null) return merged;
            // Most mining events hit a specific block and the wildcard. Iterate both
            // indexes without copying potentially hundreds of entries per player.
            return second==null ? first : com.google.common.collect.Sets.union(first,second);
        }
    }

    public boolean listed(ServerPlayer player) { return !config.showTab || config.showBots || !bot(player); }

    public Component message(ServerPlayer p,String channel,Component original) {
        if (!config.messages || compat.externalMessages(config)) return original;
        String format = switch(channel) {
            case "join" -> config.joins ? config.joinFormat : "%message%";
            case "leave" -> config.leaves ? config.leaveFormat : "%message%";
            case "death" -> config.deaths ? config.deathFormat : "%message%";
            default -> config.chat ? display.chatName : "%message%";
        };
        return display.template(format,p,original);
    }

    public boolean announce(ServerPlayer player) { return !bot(player) || config.botNotices; }
    boolean chinese(ServerPlayer p) {
        var user=store.users.get(p.getUUID());
        return TitleLanguage.chinese(user==null?null:user.language,config.language,p.clientInformation().language());
    }

    final BossProgress bosses=new BossProgress();
    final TrackingBar bars=new TrackingBar();
    private final Levels.Notices levelNotices=new Levels.Notices();

    private boolean switching;
    // Resolve queued events under the definitions active when they happened.
    // A later historical sync intentionally never pays out commands.
    void settlePending() {
        for(var player:List.copyOf(server.getPlayerList().getPlayers())){
            if(bot(player)||!checks.containsKey(player.getUUID()))continue;
            new Progress(this,player).check(false,candidates(player));
        }
    }

    void reload(Config next) {
        if(switching)throw new IllegalStateException("Reload already in progress");
        var prepared=new Display(this,next);
        switching=true;
        try{
            settlePending();
            applyReload(next,prepared);
        }finally{switching=false;}
    }

    private void applyReload(Config next, Display prepared){
        levelNotices.clear();bars.clear();bosses.clear();originalRows=hiddenRows=null;rankSample=null;
        tt.legacy.StatsReader.invalidate(null);
        boolean wasEnabled=config.showTab;
        config=next;
        display=prepared;
        compat.clear();
        compat.report(next);
        sortDirty=true;
        checks.clear();
        previous.clear();
        headers.clear();
        var list=server.getPlayerList();
        for (var p : list.getPlayers()) {
            if (p.containerMenu instanceof Menu || p.containerMenu instanceof RankMenu) p.closeContainer();
            if (!bot(p)) {
                var progress=new Progress(this,p);
                progress.check(true);
                levelNotices.update(this,progress);
                DisplayRules.push(this,p);
            }
            pending.add(p.getUUID());
            if (wasEnabled && !next.showTab)
                p.connection.send(external.getOrDefault(p.getUUID(),new ClientboundTabListPacket(Component.empty(),Component.empty())));
        }
        list.broadcastAll(new ClientboundPlayerInfoUpdatePacket(EnumSet.of(UPDATE_LISTED,UPDATE_DISPLAY_NAME,UPDATE_LIST_ORDER),list.getPlayers()));
    }
    public boolean tabEnabled() { return config.showTab; }
    MinecraftServer server;
    Store store;
    Config config;
    boolean sortDirty = true;
    int ticks;
    Integer rankSample;
    int announcementIndex;
    public final Map<UUID,Integer> order = new HashMap<>();
    final Map<UUID,Component> teams = new HashMap<>();
    final Map<UUID,Component> previous = new HashMap<>();
    final Set<UUID> dirty = new HashSet<>();
    final Map<UUID,String> dimensions = new HashMap<>();
    private final Set<UUID> joining=new HashSet<>();
    final Set<UUID> pending = new HashSet<>();
    final Map<UUID,ClientboundTabListPacket> external = new HashMap<>();
    private final Map<UUID,ClientboundTabListPacket> headers=new HashMap<>();

    public ClientboundTabListPacket combine(ServerPlayer p,ClientboundTabListPacket incoming) {
        if (!server.isSameThread()) return incoming;
        var ownHud=headers.get(p.getUUID());
        if (incoming != ownHud) {
            compat.observeHeader(config);
            external.put(p.getUUID(),incoming);
        }
        if (!config.mergeHud) return incoming;
        var other = external.get(p.getUUID());
        if (ownHud == null || other == null) return incoming;
        return new ClientboundTabListPacket(join(ownHud.header(),other.header()),join(ownHud.footer(),other.footer()));
    }

    private Component join(Component a,Component b) {
        if (a.getString().isEmpty()) return b;
        return b.getString().isEmpty() ? a : a.copy().append("\n").append(b);
    }

    public void onInitializeServer() {
        Compatibility.register();
        DisplayRules.registerNetwork();
        CommandRegistrationCallback.EVENT.register((dispatcher,context,selection) -> CommandsTT.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            try {
                server = s;
                config = Config.load();
                display = new Display(this,config);
                store = new Store(s.getWorldPath(LevelResource.ROOT).resolve("tabandtitles.db"));
                compat.report(config);
                active = this;
                LOG.info("Loaded {} titles",config.titles.size());
            } catch (Exception e) { LOG.error("TAB & Titles disabled",e); }
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((s,resources,success) -> {
            if (active!=this || !success) return;
            // Reloading advancement definitions or block tags can change progress without a player event.
            var all=new LinkedHashSet<>(config.titles.values());
            for (var p:s.getPlayerList().getPlayers()) enqueue(p,all);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            if (active == null) return;
            switching=true;
            try {
                try {settlePending();}catch(Exception e){LOG.error("Final progress check failed",e);}
                for(var p:List.copyOf(s.getPlayerList().getPlayers()))if(!bot(p)){
                    dirty.add(p.getUUID());
                    try{tt.legacy.StatsReader.invalidate(p.getUUID());Reports.snapshot(this,p);}catch(Exception e){LOG.error("Final counter sample failed",e);}
                }
                store.saveAll(dirty);
            } finally {
                active=null;
                clearSession();
                try {store.close();}catch(Exception e){LOG.error("Closing title storage",e);}
                switching=false;
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,s) -> {
            if (active == null) return;
            var p = handler.getPlayer();
            sortDirty = true;
            pending.add(p.getUUID());
            joining.add(p.getUUID());
            if (!bot(p)) {
                var data=profile(p);
                data.simulated=false;
                data.requestedDisplay=false;
                data.name=p.getScoreboardName();
                store.save(p.getUUID());
                boolean renamed=false;
                for (var entry:store.firsts.entrySet()) {
                    var record=entry.getValue();
                    if (record.player().equals(p.getUUID()) && record.name().equals(p.getUUID().toString())) {
                        entry.setValue(new Store.First(record.player(),p.getScoreboardName(),record.time(),record.method()));
                        renamed=true;
                    }
                }
                if (renamed) store.saveFirsts();
                new Progress(this,p).check(true);
                levelNotices.update(this,new Progress(this,p));
                event(p,"LOGIN:*");
                if(!data.sponsorHidden)p.sendSystemMessage(Sponsor.message(chinese(p)));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,s) -> {
            if (active == null) return;
            disconnect(handler.getPlayer());
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level,player,pos,state,entity) -> {
            if (active!=null && player instanceof ServerPlayer p &&
                    state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop && crop.isMaxAge(state)) {
                event(p,"HARVEST:*");
                event(p,"HARVEST:"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(crop));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (active != null) tick();
        });
    }

    void disconnect(ServerPlayer player) {
        UUID id=player.getUUID();
        boolean human=!bot(player);
        try {
            if(human){
                // Recalculate legacy scores even when the last block broke inside the cache TTL.
                tt.legacy.StatsReader.invalidate(id);
                if(!config.titles.isEmpty())new Progress(this,player).check(false,candidates(player));
                Reports.snapshot(this,player);
            }
        } finally {
            boolean save=dirty.remove(id)||human;
            checks.remove(id);
            levelNotices.remove(id);
            bars.remove(id);
            bosses.remove(id);
            compat.remove(id);
            pending.remove(id);
            joining.remove(id);
            external.remove(id);
            headers.remove(id);
            originalRows=hiddenRows=null;
            dimensions.remove(id);
            tt.legacy.StatsReader.invalidate(id);
            previous.remove(id);
            order.remove(id);
            sortDirty=true;
            try {
                if(save && store.users.containsKey(id))store.save(id);
            } finally {removeTeam(player);}
        }
    }

    void clearSession(){
        checks.clear();levelNotices.clear();bars.clear();bosses.clear();originalRows=hiddenRows=null;rankSample=null;compat.clear();tt.legacy.StatsReader.invalidate(null);
        joining.clear();pending.clear();dirty.clear();order.clear();teams.clear();previous.clear();
        dimensions.clear();external.clear();headers.clear();
        sortDirty=true;writingRows=false;sampledAt=0;botCount=0;announcementIndex=0;
    }

    private static final ClassValue<Boolean> BOT_TYPE=new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> playerClass) {
            for (Class<?> type=playerClass; type!=null; type=type.getSuperclass())
                if (type.getName().equals("carpet.patches.EntityPlayerMPFake")) return true;
            return false;
        }
    };

    public void excludeBotStat(ServerPlayer p,net.minecraft.stats.Stat<?> stat,long delta) {
        if (delta==0 || !bot(p)) return;
        var stats=((StatIndex.Source)p.getStats()).ttIndex();
        var data=profile(p);
        if(data.name.isEmpty() && data.unlocked.isEmpty())data.simulated=true;
        stats.exclude(stat,delta,data.botStats);
        dirty.add(p.getUUID());
    }

    long stat(ServerPlayer p,String key) {
        var user=store.users.get(p.getUUID());
        long recorded=((StatIndex.Source)p.getStats()).ttIndex().values.getOrDefault(key,0L);
        return Math.max(0,recorded-(user==null ? 0 : user.botStats.getOrDefault(key,0L)));
    }

    public static boolean bot(ServerPlayer p) {
        return BOT_TYPE.get(p.getClass());
    }

    Store.Profile profile(ServerPlayer p) {
        return store.users.computeIfAbsent(p.getUUID(),id -> new Store.Profile());
    }

    public void event(ServerPlayer p,String key) {
        if (bot(p)) return;
        profile(p).events.merge(key,1L,Long::sum);
        dirty.add(p.getUUID());
        queue(p,key);
    }

    public boolean tracksStats() { return config.statTriggers; }

    public void advancement(ServerPlayer p,net.minecraft.resources.Identifier id) {
        if (bot(p)) return;
        enqueue(p,config.advancements.get(id));
        var chain=config.chainSteps.get(id);
        if(chain!=null && p.connection!=null)new Progress(this,p).chain(chain,id);
        var ordered=config.ordered.get(id);
        if (ordered!=null && p.connection!=null) new Progress(this,p).onCompletion(ordered);
    }

    public void queue(ServerPlayer p,String key) {
        enqueue(p,config.triggers.get(key));
    }

    private void enqueue(ServerPlayer p,Set<Config.Title> matches) {
        if (matches==null || matches.isEmpty() || bot(p)) return;
        var batch=checks.get(p.getUUID());
        if (batch==null) checks.put(p.getUUID(),new PendingChecks(matches));
        else batch.add(matches);
    }

    Set<Config.Title> candidates(ServerPlayer p) {
        var queued=checks.remove(p.getUUID());
        return queued==null ? config.periodic : queued.drain(config.periodic);
    }

    Config.Title worn(ServerPlayer p) {
        var user = store.users.get(p.getUUID());
        return user == null || bot(p) ? null : config.titles.get(user.equipped);
    }

    Component label(ServerPlayer p,Config.Title t) { return display.label(p,t); }
    private boolean writingRows;
    public Component botLine(ServerPlayer p,Component name) {
        if(!config.head || name==null || !bot(p))return name;
        var prefix=display.template("%tab_title%",p,Component.empty());
        if(prefix.getString().isBlank() || name.getString().startsWith(prefix.getString().stripTrailing()))return name;
        return Component.empty().append(prefix).append(name);
    }

    public Component row(ServerPlayer p) {
        if (writingRows) {
            Component prepared=previous.get(p.getUUID());
            if (prepared!=null) return prepared;
        }
        return display.template(bot(p)?display.botRow:display.tabRow,p);
    }

    // One hidden variant per source packet. Drop both references on the next tick
    // so a previous player list can never retain a connection or a stale nickname.
    private ClientboundPlayerInfoUpdatePacket originalRows,hiddenRows;

    // Never mutate the shared broadcast. The filtered copy retains signed chat metadata,
    // latency, game mode, list order, skins and all unrelated fields.
    public ClientboundPlayerInfoUpdatePacket forViewer(ServerPlayer viewer,ClientboundPlayerInfoUpdatePacket packet){
        if(!server.isSameThread() || !packet.actions().contains(UPDATE_DISPLAY_NAME)
                || DisplayRules.show(this,viewer,DisplayRules.TAB))return packet;
        if(packet==originalRows)return hiddenRows;
        boolean cacheable=true;
        var entries=new ArrayList<ClientboundPlayerInfoUpdatePacket.Entry>(packet.entries().size());
        for(var e:packet.entries()){
            var player=server.getPlayerList().getPlayer(e.profileId());
            if(player==null){
                cacheable=false;
                if(e.profileId().equals(viewer.getUUID()))player=viewer;
            }
            if(player==null || bot(player)){entries.add(e);continue;}
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(e.profileId(),e.profile(),e.listed(),e.latency(),
                e.gameMode(),display.template(display.plainRow,player),e.showHat(),e.listOrder(),e.chatSession()));
        }
        var copy=new ClientboundPlayerInfoUpdatePacket(packet.actions(),List.of());
        ((tt.mixin.TabEntries)(Object)copy).ttEntries(List.copyOf(entries));
        if(cacheable){originalRows=packet;hiddenRows=copy;}
        return copy;
    }

    int weight(ServerPlayer p) {
        var title = worn(p);
        return title == null ? 0 : config.rarities.get(title.rarity).weight();
    }

    Comparator<ServerPlayer> sorting() {
        Comparator<ServerPlayer> result = (a,b) -> 0;
        for (String key : config.sorting) {
            String field = key.replaceFirst("^[+-]","");
            Comparator<ServerPlayer> next = switch (field) {
                case "human" -> Comparator.comparing(Titles::bot);
                case "priority" -> Comparator.<ServerPlayer>comparingInt(p -> config.priorities.getOrDefault(p.getScoreboardName(),0)).reversed();
                case "playtime" -> Comparator.<ServerPlayer>comparingLong(p -> stat(p,"custom/minecraft:play_time")).reversed();
                case "weight" -> Comparator.<ServerPlayer>comparingInt(p -> worn(p)==null ? 0 : worn(p).weight).reversed();
                case "rarity" -> Comparator.comparingInt(this::weight).reversed();
                default -> Comparator.comparing(ServerPlayer::getScoreboardName,String.CASE_INSENSITIVE_ORDER);
            };
            boolean descending = !field.equals("name") && !field.equals("human");
            if (key.startsWith("+") && descending || key.startsWith("-") && !descending) next=next.reversed();
            result = result.thenComparing(next);
        }
        return result;
    }

    private PlayerTeam team(ServerPlayer p) {
        String key = "tt"+p.getUUID().toString().replace("-","").substring(0,14);
        var team = new PlayerTeam(new Scoreboard(),key);
        team.getPlayers().add(p.getScoreboardName());
        team.setPlayerPrefix(teams.getOrDefault(p.getUUID(),Component.empty()));
        return team;
    }

    private void sendPrefix(ServerPlayer target,boolean create,boolean pendingOnly){
        // Joiners need a team definition. Existing viewers only need a prefix update.
        ClientboundSetPlayerTeamPacket[] variants=new ClientboundSetPlayerTeamPacket[4];
        boolean bot=bot(target);
        for(var viewer:server.getPlayerList().getPlayers()){
            if(pendingOnly && !pending.contains(viewer.getUUID()))continue;
            boolean add=create || joining.contains(viewer.getUUID());
            boolean visible=bot || DisplayRules.show(this,viewer,DisplayRules.HEAD);
            int index=(add?2:0)+(visible?1:0);
            if(variants[index]==null){
                var team=team(target);
                if(!visible)team.setPlayerPrefix(Component.empty());
                variants[index]=ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team,add);
            }
            viewer.connection.send(variants[index]);
        }
    }

    void removeTeam(ServerPlayer p) {
        if (teams.remove(p.getUUID()) != null)
            server.getPlayerList().broadcastAll(ClientboundSetPlayerTeamPacket.createRemovePacket(team(p)));
    }

    void tick() {
        originalRows=hiddenRows=null;
        ticks++;
        if (ticks%config.rotation==0 && !config.announcements.isEmpty()) {
            int size = config.announcements.size();
            announcementIndex = config.randomAnnouncement ? java.util.concurrent.ThreadLocalRandom.current().nextInt(size) : (announcementIndex+1)%size;
        }
        var list = server.getPlayerList();
        if (ticks%100==0) {
            store.saveAll(dirty);
            dirty.clear();
        }
        var backup=config.features.backup;
        if(backup.enabled && backup.minutes>0 && ticks%(backup.minutes*1200)==0 && !store.users.isEmpty()){
            store.archive("auto","",backup.keep).exceptionally(error->{
                LOG.warn("Scheduled title backup failed",error);
                return null;
            });
        }
        if (list.getPlayers().isEmpty()) {
            sampledAt=0;
            return;
        }
        if (sampledAt==0 || ticks%20==0) {
            long now=System.nanoTime();
            if (sampledAt!=0) tps=Math.min(server.tickRateManager().tickrate(),(ticks-sampledTicks)*1e9/Math.max(1,now-sampledAt));
            sampledAt=now;
            sampledTicks=ticks;
            mspt=server.getAverageTickTimeNanos()/1e6;
        }
        if (config.sortByTime && ticks%100==0) sortDirty=true;
        // Unlock commands can disconnect players synchronously during a progress sweep.
        var sweep=ticks%20==0 ? List.copyOf(list.getPlayers()) : list.getPlayers();
        bosses.expire(ticks);
        var boss=config.features.bossBar;
        boolean sampleBoss=!boss.mode.equals("off") && ticks%boss.interval==0;
        var action=config.features.actionBar;
        boolean sampleBar=!action.mode.equals("off") && ticks%action.interval==0;
        for (var p : sweep) {
            if(p.hasDisconnected())continue;
            if (p.containerMenu instanceof Menu menu && menu.hasInput()) menu.pollInput(System.nanoTime());
            if ((sampleBar || sampleBoss) && !bot(p))bars.refresh(this,p,sampleBar,sampleBoss);
            if (ticks%20!=0 || bot(p)) continue;
            String world = p.level().dimension().identifier().toString();
            if (!world.equals(dimensions.put(p.getUUID(),world))) event(p,"DIMENSION:"+world);
            if (!config.titles.isEmpty()) {
                var queued=checks.remove(p.getUUID());
                var due=queued==null?config.periodic:queued.sweep(this,p);
                var user=store.users.get(p.getUUID());
                if (queued!=null || !due.isEmpty() || config.hasExpiry) new Progress(this,p).check(false,due);
                else if (user!=null && !user.tracked.isEmpty()) {
                    var target=config.titles.get(user.tracked);
                    if (target==null || System.currentTimeMillis()>=target.endAt) {
                        user.tracked="";
                        bosses.remove(p.getUUID());
                        store.save(p.getUUID());
                    }
                }
                if (!config.levelNotices.isEmpty()) levelNotices.update(this,new Progress(this,p));
                if(ticks%1200==0 && Reports.snapshot(this,p))dirty.add(p.getUUID());
                if (p.containerMenu instanceof Menu menu) menu.refresh();
            }
        }
        if (ticks%config.interval!=0 && pending.isEmpty()) return;
        var players = list.getPlayers();
        boolean reordered = sortDirty;
        if (sortDirty) {
            botCount=(int)players.stream().filter(Titles::bot).count();
            int rank = players.size();
            for (var player : players.stream().sorted(sorting()).toList()) order.put(player.getUUID(),rank--);
            sortDirty = false;
        }
        var changed = new ArrayList<ServerPlayer>();
        for (var p : players) {
            UUID id = p.getUUID();
            compat.refresh(this,p);
            if (config.showTab) {
                Component value = row(p);
                Component oldRow = previous.put(id,value);
                if (reordered || !value.equals(oldRow) || !pending.isEmpty()) changed.add(p);
            }
            if (!config.head || p.getTeam()!=null) {
                removeTeam(p);
                continue;
            }
            Component prefix=display.template(display.headFormat,p);
            if (prefix.equals(teams.get(id)) && pending.isEmpty())continue;
            if (prefix.getString().isEmpty()) {
                removeTeam(p);
                continue;
            }
            Component old = teams.put(id,prefix);
            if (!prefix.equals(old)) {
                sendPrefix(p,old==null,false);
            } else if (!pending.isEmpty())sendPrefix(p,false,true);
        }
        if (config.showTab && !changed.isEmpty()) {
            // The packet constructor calls getTabListDisplayName for each changed row.
            ClientboundPlayerInfoUpdatePacket packet;
            writingRows=true;
            try {
                packet=new ClientboundPlayerInfoUpdatePacket(EnumSet.of(UPDATE_DISPLAY_NAME,UPDATE_LIST_ORDER),changed);
            } finally { writingRows=false; }
            list.broadcastAll(packet);
        }
        if (config.showTab) {
            Component header=null,footer=null;
            ClientboundTabListPacket shared=null;
            for (var viewer : players) {
                if (bot(viewer)) continue;
                var next=shared;
                if(next==null){
                    if (header==null || !display.sharedHeader) header=display.template(config.header,viewer);
                    if (footer==null || !display.sharedFooter) footer=display.template(config.footer,viewer);
                    next=new ClientboundTabListPacket(header,footer);
                    if(display.sharedHeader && display.sharedFooter)shared=next;
                }
                boolean top=DisplayRules.show(this,viewer,DisplayRules.HEADER);
                boolean bottom=DisplayRules.show(this,viewer,DisplayRules.FOOTER);
                if(!top || !bottom)next=new ClientboundTabListPacket(top?next.header():Component.empty(),
                    bottom?next.footer():Component.empty());
                if (!next.equals(headers.put(viewer.getUUID(),next)) || pending.contains(viewer.getUUID())) {
                    viewer.connection.send(next);
                }
            }
        }
        joining.clear();pending.clear();
    }
}

