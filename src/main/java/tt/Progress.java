package tt;


import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import net.minecraft.network.chat.Component;
import tt.Config.*;
import tt.Store.*;

final class Progress {
    final Titles mod;
    final ServerPlayer player;
    final Profile profile;

    Progress(Titles mod, ServerPlayer player) {
        this.mod = mod;
        this.player = player;
        this.profile = mod.profile(player);
    }

    boolean complete(List<Condition> conditions,String mode,int count) {
        int needed=switch (mode) {
            case "ANY" -> 1;
            case "COUNT" -> Math.max(1,count);
            default -> conditions.size();
        };
        int remaining=conditions.size();
        for (var condition:conditions) {
            if (value(condition)>=condition.goal() && --needed==0) return true;
            if (--remaining<needed) return false;
        }
        return needed==0;
    }

    long value(Condition c) {
        // Reuse the trigger key for indexed statistics; ordered rules are evaluated directly.
        String statKey=mod.config.statKeys.get(c);
        if (statKey!=null) return mod.stat(player,statKey);
        String key = c.id()==null ? "*" : c.id();
        if (c.type().equals("BLOCKS_MINED") && key.startsWith("#")) {
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,Identifier.parse(key.substring(1)));
            long total = 0;
            for (var block : BuiltInRegistries.BLOCK.getTagOrEmpty(tag))
                total += mod.stat(player,"mined/"+BuiltInRegistries.BLOCK.getKey(block.value()));
            return total;
        }
        return switch (c.type()) {
            case "ALL","ANY","COUNT" -> complete(c.children(),c.type(),c.count()) ? 1 : 0;
            case "BLOCKS_MINED" -> mod.stat(player,"mined/"+key);
            case "ITEMS_BROKEN" -> mod.stat(player,"broken/"+key);
            case "STAT" -> mod.stat(player,key);
            case "COLLECTION" -> profile.owned.stream().filter(mod.config.titles::containsKey).count();
            case "MANUAL" -> 0;
            case "TITLE" -> profile.unlocked.containsKey(key) ? 1 : 0;
            case "ADVANCEMENT" -> {
                Identifier id=mod.config.advancementIds.get(c);
                if(id==null)id=Identifier.tryParse(key);
                var entry = id == null ? null : mod.server.getAdvancements().get(id);
                yield entry != null && player.getAdvancements().getOrStartProgress(entry).isDone() ? 1 : 0;
            }
            default -> profile.events.getOrDefault(c.type()+":"+key,0L);
        };
    }

    void check(boolean history) {
        check(history,mod.config.titles.values());
    }

    long deadline(Title title) {
        Long since=profile.unlocked.get(title.id);
        if (title.durationSeconds==0 || since==null) return title.expireAt;
        return Math.min(title.expireAt,since+title.durationSeconds*1000L);
    }

    boolean available(Title t) { return LegacyTitles.available(player,profile,t); }

    boolean visible(Title t) {
        return t!=null && (available(t) || !t.secret() && !t.masked());
    }

    boolean trackable(Title t) {
        return visible(t) && !available(t) && !profile.unlocked.containsKey(t.id)
            && !profile.blocked.contains(t.id) && System.currentTimeMillis()<Math.min(t.endAt,t.expireAt)
            && !(t.conditions.size()==1 && t.conditions.getFirst().type().equals("MANUAL"));
    }

    boolean wearable(Title title) {
        if (!available(title) || deadline(title)<=System.currentTimeMillis()) return false;
        for (String id:profile.owned) {
            var child=mod.config.titles.get(id);
            if (child!=null && !child.allowParent && child.parent.equals(title.id) && deadline(child)>System.currentTimeMillis()) return false;
        }
        return true;
    }

    void check(boolean history,Collection<Title> candidates) {
        evaluate(history,candidates,Set.of());
    }

    // Check before advancement rewards run. A later statistic in the same tick must not qualify.
    void onCompletion(Set<Title> ordered) {
        evaluate(false,ordered,ordered);
    }

    boolean cleanup() {
        long now=System.currentTimeMillis();
        boolean rolled=!mod.config.cycles.isEmpty() && Campaign.prepare(this,java.time.LocalDate.now(mod.config.zone));
        boolean expired=profile.owned.removeIf(id -> {
            var t=mod.config.titles.get(id);
            return t!=null && deadline(t)<=now;
        });
        if (expired) profile.favorites.retainAll(profile.owned);
        var equipped=mod.config.titles.get(profile.equipped);
        if (!profile.equipped.isEmpty() && (equipped==null || !wearable(equipped))) {
            profile.equipped="";
            mod.sortDirty=true;
            expired=true;
        }
        if (!profile.tracked.isEmpty() && !trackable(mod.config.titles.get(profile.tracked))) {
            profile.tracked="";
            mod.bosses.remove(player.getUUID());
            expired=true;
        }
        return expired || rolled;
    }

    void chain(Set<Title> titles,Identifier event) { evaluate(false,titles,Set.of(),event); }

    private void evaluate(boolean history,Collection<Title> candidates,Set<Title> completing) {
        evaluate(history,candidates,completing,null);
    }
    private void evaluate(boolean history,Collection<Title> candidates,Set<Title> completing,Identifier event) {
        boolean expired=cleanup();
        long now=System.currentTimeMillis();
        List<Title> earned=null;
        boolean changed;
        do {
            changed=false;
            // Reuse a statistic only for adjacent tests within this evaluation pass.
            // Unlock rewards can change stats, so never carry it across unlocks or ticks.
            String lastStat=null;
            long amount=0;
            for (Title t : candidates) {
                if (t.advancementLast && !completing.contains(t)) continue;
                if (profile.unlocked.containsKey(t.id) || profile.blocked.contains(t.id)) continue;
                if (now<t.startAt || now>=t.endAt || now>=t.expireAt) continue;
                if (!t.parent.isEmpty() && !profile.unlocked.containsKey(t.parent)) continue;
                if(t.singleStat!=null) {
                    if(!t.singleStat.equals(lastStat)){
                        lastStat=t.singleStat;
                        amount=mod.stat(player,lastStat);
                    }
                    if(amount<t.conditions.getFirst().goal())continue;
                } else if(!Campaign.complete(this,t,event))continue;
                if(!Campaign.hasSpace(mod,player.getUUID(),t))continue;
                lastStat=null;
                unlock(t,history);
                if (earned==null) earned=new ArrayList<>();
                if(t.original==null)earned.add(t);
                changed=true;
            }
            if (changed) candidates=mod.config.dependents;
        } while (changed && !candidates.isEmpty());
        if (expired || earned!=null) mod.store.save(player.getUUID());
        if (earned==null || earned.isEmpty()) return;
        boolean batch=earned.size()>=mod.config.summaryThreshold;
        if (!history) for(var t:earned) Campaign.reward(mod,player,t);
        if ((history || batch) && DisplayRules.show(mod,player,DisplayRules.NOTICES)) {
            String text=mod.chinese(player) ? "称号已同步 · 共 "+earned.size()+" 个 " : "Titles synced · "+earned.size()+" ";
            player.sendSystemMessage(Component.literal(text).append(button("/tt","/tt")));
        }
        if (!history) for (var t:earned) if(t.original==null) notify(t,batch);
    }

    private Set<String> firstWins;

    void unlock(Title t,boolean history) {
        long now=System.currentTimeMillis();
        if (!Campaign.hasSpace(mod,player.getUUID(),t))return;
        if(t.id.equals(profile.tracked))mod.bosses.remove(player.getUUID());
        Campaign.grant(profile,t,now);
        mod.store.audit(history?"sync":"server",player.getUUID(),"unlock",t.id);
        if (t.autoEquip && wearable(t)) {
            profile.equipped=t.id;
            mod.store.audit("auto",player.getUUID(),"equip",t.id);
            mod.sortDirty=true;
        }
        if (history) return;
        Config cfg=mod.config;
        boolean eligible=cfg.first && t.first && !Boolean.FALSE.equals(cfg.rarities.get(t.rarity).first());
        if (!eligible || mod.store.firsts.putIfAbsent(t.id,new First(player.getUUID(),player.getScoreboardName(),now))!=null) return;
        if(firstWins==null)firstWins=new HashSet<>();
        firstWins.add(t.id);
        String reward=t.firstTitle.isEmpty()?cfg.firstTitle:t.firstTitle;
        var bonus=cfg.titles.get(reward);
        if (bonus!=null && now>=bonus.startAt && now<bonus.endAt && now<bonus.expireAt
                && !profile.unlocked.containsKey(reward) && !profile.blocked.contains(reward))
            unlock(bonus,true);
    }

    private Component button(String text,String command) {
        return Component.literal("["+text+"]").withStyle(style -> style.withColor(0x7CEBC9)
            .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(command)));
    }

    private void notify(Title t,boolean batch) {
        Config cfg=mod.config;
        boolean first=firstWins!=null && firstWins.contains(t.id);
        boolean broadcast=first && Objects.requireNonNullElse(t.firstAnnounce,cfg.firstAnnounce)
            || !batch && Objects.requireNonNullElse(t.broadcast,cfg.rarities.get(t.rarity).broadcast());
        if (batch && !broadcast) return;
        for (ServerPlayer viewer : mod.server.getPlayerList().getPlayers()) {
            if (Titles.bot(viewer) || !broadcast && !viewer.getUUID().equals(player.getUUID())) continue;
            if(!DisplayRules.show(mod,viewer,DisplayRules.NOTICES))continue;
            boolean zh=mod.chinese(viewer);
            String format=first?cfg.firstText:cfg.unlockText;
            if (format.isEmpty()) {
                String action=first ? (zh?" 全服首获 ":" first unlocked ") : (zh?" 解锁 ":" unlocked ");
                format="%player%"+action+"%label%";
            }
            var message=mod.display.template(format,player,mod.label(player,t)).copy();
            if (viewer.getUUID().equals(player.getUUID())) {
                message.append(" ").append(button(zh?"佩戴":"Equip","/tt equip "+t.id))
                    .append(" ").append(button(zh?"查看":"View","/tt"));
            }
            viewer.sendSystemMessage(message);
        }
    }
}

