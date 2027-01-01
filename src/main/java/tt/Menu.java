package tt;

import tt.layout.ChestLayout;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

final class Menu extends ChestMenu {
    private final tt.layout.ChestLayout layout;
    private final ItemStack filler;
    private enum Action {
        PREVIOUS(Items.ARROW), FILTER(Items.HOPPER), CATEGORY(Items.BOOK),
        RARITY(Items.DIAMOND), PAGE(Items.MAP), UNEQUIP(Items.BARRIER),
        SEARCH(Items.COMPASS), CLOSE(Items.OAK_DOOR), NEXT(Items.ARROW);
        final Item item;
        Action(Item item){ this.item=item; }
    }
    private static final Action[] BAR=Action.values();
    private final ServerPlayer owner;
    private final SimpleContainer icons;
    private final Config.Title[] entries;
    // Local to this open window. Complex, timed and owned titles always take the full path.
    private record LockedSlot(Config.Title title,long value,String rate,Store.First first,
                              long revision,boolean tracked,boolean chinese) {}
    private final LockedSlot[] locked;

    private static boolean simpleLocked(Config.Title t){
        if(t.original!=null || t.levels!=null || !t.parent.isEmpty() || t.masked() || t.sequence ||
            t.startAt!=0 || t.endAt!=Long.MAX_VALUE || t.expireAt!=Long.MAX_VALUE ||
            Campaign.recurring(t) || t.conditions.size()!=1)return false;
        var condition=t.conditions.getFirst();
        return condition.children()==null && (t.singleStat!=null || condition.type().equals("ADVANCEMENT"));
    }
    private final boolean divided;
    private final Map<String,Integer> pins;
    static String mode(Titles mod,ServerPlayer p) {
        String mode=mod.profile(p).menu;
        return "default".equals(mode)?mod.config.menuMode:mode;
    }
    private final String[] buttonNames=new String[BAR.length];
    private List<Config.Title> visible, hidden=List.of();
    private String heading;
    private boolean split() { return divided && query.isEmpty(); }
    private long revision=-1;
    private final List<String> categories=new ArrayList<>(), rarities=new ArrayList<>();
    private final Titles mod=Titles.active;
    private final String[] filters;
    private final boolean zh;
    private String query;
    private int page,filter,category,rarity;
    private boolean sortByRank;

    static void open(ServerPlayer p) { open(p,""); }

    static void open(ServerPlayer p,String query) { open(p,query,0); }

    static void open(ServerPlayer p,String query,int page) {
        open(p,query,page,null);
    }

    private static void open(ServerPlayer p,String query,int page,Menu previous) {
        if(!Access.player(p.createCommandSourceStack(),"menu"))return;
        p.openMenu(new MenuProvider() {
            private Menu menu;
            public Menu createMenu(int id,net.minecraft.world.entity.player.Inventory inventory,Player player) {
                var mod=Titles.active;
                String mode=mode(mod,p);
                var layout=mode.equals("single")?mod.config.layout:mod.config.largeLayout;
                menu=new Menu(id,p,new SimpleContainer(layout.size()),query,page,previous,layout,mode.equals("split"));
                return menu;
            }
            public Component getDisplayName() {
                return Component.literal(menu==null ? Titles.active.config.menuName : menu.heading);
            }
        });
    }

    private Menu(int id,ServerPlayer p,SimpleContainer container,String query,int page,Menu previous,ChestLayout layout,boolean divided) {
        super(layout.size()==27?MenuType.GENERIC_9x3:MenuType.GENERIC_9x6,id,p.getInventory(),container,layout.size()/9);
        this.layout=layout;
        this.divided=divided;
        entries=new Config.Title[layout.size()];
        locked=new LockedSlot[entries.length];
        pins=layout.size()==27?mod.config.singleSlots:mod.config.doubleSlots;
        icons=container;
        this.page=page;

        if(layout.pane()==null) filler=ItemStack.EMPTY;
        else {
            filler=new ItemStack(icon(layout.pane(),Items.GLASS_PANE));
            filler.set(DataComponents.TOOLTIP_DISPLAY,new net.minecraft.world.item.component.TooltipDisplay(true,new LinkedHashSet<>()));
        }
        owner=p;
        zh=mod.chinese(p);
        this.query=query.strip().toLowerCase(Locale.ROOT);
        filters=zh ? new String[]{"全部","已解锁","未解锁","收藏"} : new String[]{"All","Owned","Locked","Favorites"};
        rarities.add("*");
        rarities.addAll(mod.config.rarities.keySet());
        if (previous!=null) {
            filter=previous.filter;
            category=previous.category;
            categories.addAll(previous.categories);
            rarity=previous.rarity;
            sortByRank=previous.sortByRank;
        }
        draw();
    }

    private Item icon(String id,Item fallback) {
        if (id==null) return fallback;
        Item item=BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        return item==null || item==Items.AIR ? fallback : item;
    }

    private void button(Action action,String text) {
        int slot=layout.slot(action.ordinal());
        if(slot<0 || text.equals(buttonNames[action.ordinal()]))return;
        buttonNames[action.ordinal()]=text;
        var stack=new ItemStack(action.item);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(text));
        icons.setItem(slot,stack);
    }

    private boolean matches(Config.Title t,Store.Profile user) {
        boolean owned=LegacyTitles.available(owner,user,t);
        if (!owned && t.secret()) return false;
        if (category!=0 && !categories.get(category).equals(t.category)) return false;
        if (rarity!=0 && !rarities.get(rarity).equals(t.rarity)) return false;
        if (!query.isEmpty()) {
            if (!owned && t.visibility.equals("mystery")) return false;
            String searchable=!owned && t.masked()?t.name:t.name+" "+t.id+" "+t.category;
            if (owned && t.levels!=null) searchable+=" "+Levels.name(new Progress(mod,owner),t);
            if (!searchable.toLowerCase(Locale.ROOT).contains(query)) return false;
        }
        return switch (filter) {
            case 1 -> owned;
            case 2 -> !owned;
            case 3 -> user.favorites.contains(t.id);
            default -> true;
        };
    }

    private ItemStack titleIcon(int slot,Config.Title t,Progress progress,ProgressText text) {
        var user=progress.profile;
        boolean owned=LegacyTitles.available(owner,user,t);
        boolean masked=!owned && t.masked();
        boolean tracked=user.tracked.equals(t.id) && progress.trackable(t);
        Component label=masked && t.visibility.equals("mystery") ? Component.literal("???") : mod.label(owner,t);
        if (tracked) label=Component.literal(zh?"[追踪] ":"[Tracking] ").withColor(0x80DDC0).append(label);
        if(!owned && simpleLocked(t) && !user.blocked.contains(t.id) && !user.unlocked.containsKey(t.id)){
            long value=progress.value(t.conditions.getFirst());
            String rate=mod.config.showRate?Reports.rateValue(mod,t):null;
            Store.First first=mod.store.firsts.get(t.id);
            LockedSlot old=locked[slot];
            if(old!=null && old.title==t && old.value==value && old.first==first &&
                old.revision==user.menuRevision && old.tracked==tracked && old.chinese==text.zh && Objects.equals(old.rate,rate)){
                // Keep names animated even when the progress lore is unchanged.
                var existing=icons.getItem(slot);
                if(!label.equals(existing.get(DataComponents.CUSTOM_NAME)))existing.set(DataComponents.CUSTOM_NAME,label);
                return existing;
            }
            locked[slot]=new LockedSlot(t,value,rate,first,user.menuRevision,tracked,text.zh);
        }else locked[slot]=null;
        var tier=owned ? Levels.current(progress,t) : null;
        Item item=owned ? icon(t.icon,Items.NAME_TAG) : icon(mod.config.lockedIcon,Items.FLINT);
        if (tier!=null && !tier.icon.isEmpty()) item=icon(tier.icon,item);
        var stack=new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,label);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,tier!=null && tier.glint!=null ? tier.glint : user.equipped.equals(t.id));
        var lines=text.details(t);
        if (!masked) {
            var first=mod.store.firsts.get(t.id);
            if (first!=null) lines.add(Component.literal((zh?"首获 · ":"First · ")+first.name()+" · "+java.time.Instant.ofEpochMilli(first.time())));
            if (owned && user.unlocked.getOrDefault(t.id,0L)>0)
                lines.add(Component.literal((zh?"获得 · ":"Unlocked · ")+java.time.Instant.ofEpochMilli(user.unlocked.get(t.id))));
            if (owned) {
                String equip=progress.wearable(t) ? (zh?"左键佩戴":"Equip") : (zh?"不可佩戴":"Unavailable");
                lines.add(Component.literal(equip+(zh?" · 右键收藏 ":" · Favorite ")+(user.favorites.contains(t.id)?"★":"")));
            } else if (progress.trackable(t)) {
                String hint=tracked?(zh?"右键取消追踪":"Right-click to stop tracking"):(zh?"右键追踪":"Right-click to track");
                lines.add(Component.literal(hint).withColor(0x80DDC0));
            }
        }
        stack.set(DataComponents.LORE,new ItemLore(lines));
        return stack;
    }

    private void select(Progress progress) {
        if (revision!=progress.profile.menuRevision) {
            revision=progress.profile.menuRevision;
            String selected=category==0?null:categories.get(category);
            categories.clear();
            categories.add("*");
            mod.config.titles.values().stream().filter(t -> !t.secret() || progress.available(t))
                .map(t -> t.category).distinct().forEach(categories::add);
            category=selected==null?0:Math.max(0,categories.indexOf(selected));
        } else if (visible!=null) return;
        var pin=mod.config.titles.get(progress.profile.tracked);
        if (!progress.trackable(pin) || !matches(pin,progress.profile)) pin=null;
        var pinned=pin;
        var titles=mod.config.titles.values().stream().filter(t -> t!=pinned && matches(t,progress.profile));
        if (!mod.config.orderIndex.isEmpty()) titles=titles.sorted(Comparator.comparingInt(t->mod.config.orderIndex.getOrDefault(t.id,Integer.MAX_VALUE)));
        if (sortByRank) titles=titles.sorted(Comparator.<Config.Title>comparingInt(t -> mod.config.rarities.get(t.rarity).weight()).reversed());
        if (pinned!=null) titles=java.util.stream.Stream.concat(java.util.stream.Stream.of(pinned),titles);
        if (split()) {
            // Use the original visibility flag even for a cumulative hidden title.
            var groups=titles.collect(java.util.stream.Collectors.partitioningBy(Config.Title::secret));
            visible=groups.get(false);
            hidden=groups.get(true);
            if (!sortByRank && mod.config.orderIndex.isEmpty()) visible.sort(Comparator.comparingInt(t ->
                t==pinned ? -1 : t.original!=null && t.original.progress() ? 0 : 1));
        } else {
            visible=titles.toList();
            hidden=List.of();
        }
        if (!pins.isEmpty() && query.isEmpty() && filter==0 && category==0 && rarity==0 && !sortByRank) {
            visible=arrange(visible);
            hidden=arrange(hidden);
        }
    }

    private List<Config.Title> arrange(List<Config.Title> titles) {
        if (titles.isEmpty()) return titles;
        int size=titles.size(), capacity=layout.capacity();
        Map<Config.Title,Integer> fixed=new HashMap<>();
        for(var t:titles) {
            Integer absolute=pins.get(t.id);
            if(absolute==null)continue;
            int index=0;
            while(layout.titleSlot(index)!=absolute%layout.size())index++;
            index+=absolute/layout.size()*capacity;
            fixed.put(t,index);
            size=Math.max(size,index+1);
        }
        if(fixed.isEmpty())return titles;
        var slots=new Config.Title[size];
        fixed.forEach((t,i)->slots[i]=t);
        int i=0;
        for(var t:titles)if(!fixed.containsKey(t)){
            while(slots[i]!=null)i++;
            slots[i++]=t;
        }
        return Arrays.asList(slots);
    }

    private void draw() {
        var progress=new Progress(mod,owner);
        select(progress);
        var text=new ProgressText(mod,progress);
        int capacity=layout.capacity();
        int publicPages=Math.max(1,Math.ceilDiv(visible.size(),capacity));
        int last=publicPages+(split()?Math.max(1,Math.ceilDiv(hidden.size(),capacity)):0)-1;
        page=Math.clamp(page,0,last);
        boolean secrets=page>=publicPages;
        List<Config.Title> current=secrets ? hidden : visible;
        int offset=(secrets?page-publicPages:page)*capacity;
        heading=!zh && mod.config.menuName.equals("我的称号") ? "My Titles" : mod.config.menuName;
        if (split()) {
            String section=zh ? (secrets?"隐藏称号":mod.config.legacy!=null?"累计称号":"公开称号") : (secrets?"Hidden":"Public");
            heading+=" · "+section+"  "+(page+1)+"/"+(last+1);
        }
        for (int i=0;i<capacity;i++) {
            int index=offset+i;
            int slot=layout.titleSlot(i);
            if (index<current.size() && current.get(index)!=null) {
                var t=current.get(index);
                entries[slot]=t;
                ItemStack next=titleIcon(slot,t,progress,text);
                if(next!=icons.getItem(slot))icons.setItem(slot,next);
            } else {
                entries[slot]=null;
                locked[slot]=null;
                if (current.isEmpty() && slot==layout.messageSlot()) continue;
                if (!ItemStack.matches(icons.getItem(slot),filler)) icons.setItem(slot,filler.copy());
            }
        }
        if(layout.size()==54 && !filler.isEmpty()) for(int slot=45;slot<54;slot++)
            if(layout.action(slot)<0 && !layout.accepts(slot) && icons.getItem(slot).isEmpty()) icons.setItem(slot,filler.copy());
        if (current.isEmpty()) {
            var empty=new ItemStack(Items.PAPER);
            empty.set(DataComponents.CUSTOM_NAME,Component.literal(secrets ? (zh?"尚未解锁隐藏称号":"No hidden titles unlocked") : (zh?"暂无称号":"No titles")));
            icons.setItem(layout.messageSlot(),empty);
        }
        button(Action.PREVIOUS,zh?"上一页":"Previous");
        button(Action.FILTER,filters[filter]);
        button(Action.CATEGORY,(zh?"分类 · ":"Category · ")+(zh&&category==0?"全部":categories.get(category)));
        button(Action.RARITY,(zh?"稀有度 · ":"Rarity · ")+(zh?(rarity==0?"全部":mod.config.rarities.get(rarities.get(rarity)).name()):rarities.get(rarity)));
        button(Action.PAGE,(page+1)+" / "+(last+1)+(zh?" · 点击切换排序":" · Change order"));
        button(Action.UNEQUIP,zh?"卸下":"Unequip");
        button(Action.SEARCH,query.isEmpty()?(zh?"搜索":"Search"):"× "+query);
        button(Action.CLOSE,zh?"关闭":"Close");
        button(Action.NEXT,zh?"下一页":"Next");
    }

    void reopen() {
        open(owner,query,page,this);
    }

    private boolean updateHeading() {
        String old=heading;
        draw();
        if (old.equals(heading)) return false;
        // Vanilla screen titles are sent only when a container opens.
        reopen();
        return true;
    }

    void refresh() {
        if (!updateHeading()) broadcastChanges();
    }

    // Inventory sorters issue the same PICKUPs as the player. Wait for an
    // isolated click so neither the first nor the last action of a burst runs.
    private static final long SINGLE_NS=150_000_000L, BURST_NS=300_000_000L;
    private record Click(int slot,int button,Config.Title title,long revision) {}
    private Click candidate;
    private boolean waiting;
    private long quietUntil;

    @Override public void clicked(int slot,int button,ContainerInput input,Player player) {
        if (owner!=player || owner.containerMenu!=this) return;
        boolean first=!waiting;
        if (first && input==ContainerInput.PICKUP && (button==0 || button==1)
                && slot>=0 && slot<entries.length && (entries[slot]!=null || layout.action(slot)>=0)) {
            candidate=new Click(slot,button,entries[slot],mod.profile(owner).menuRevision);
        } else {
            // Empty slots, shift clicks, drag operations and inventory slots also
            // invalidate a pending click and extend the quiet period.
            candidate=null;
        }
        waiting=true;
        quietUntil=System.nanoTime()+(candidate==null?BURST_NS:SINGLE_NS);
        if (first) sendAllDataToRemote();
    }

    boolean hasInput(){return waiting;}

    void pollInput(long now) {
        if (!waiting || now-quietUntil<0) return;
        waiting=false;
        var click=candidate;
        candidate=null;
        if (owner.containerMenu!=this || Titles.active!=mod) return;
        if (click==null || click.title()!=entries[click.slot()]
                || click.revision()!=mod.profile(owner).menuRevision) {
            sendAllDataToRemote();
            return;
        }
        applyClick(click.slot(),click.button());
    }

    private void applyClick(int slot,int button) {
        int action=layout.action(slot);
        if(action<0){
            var t=entries[slot];
            if(t==null){sendAllDataToRemote();return;}
            var user=mod.profile(owner);
            if(LegacyTitles.available(owner,user,t))
                CommandsTT.change(owner.createCommandSourceStack(),owner,button==0?"equip":"favorite",t.id);
            else if (button==1 && new Progress(mod,owner).trackable(t)) {
                boolean remove=user.tracked.equals(t.id);
                CommandsTT.track(owner,remove?"":t.id);
                if (!remove) page=0;
            } else {sendAllDataToRemote();return;}
        } else {
            var operation=BAR[action];
            if (operation!=Action.PREVIOUS && operation!=Action.NEXT) visible=null;
            switch(operation) {
                case PREVIOUS -> page--;
                case NEXT -> page++;
                case FILTER -> { filter=(filter+1)%filters.length; page=0; }
                case CATEGORY -> { category=(category+1)%categories.size(); page=0; }
                case RARITY -> { rarity=(rarity+1)%rarities.size(); page=0; }
                case PAGE -> { sortByRank=!sortByRank; page=0; }
                case UNEQUIP -> CommandsTT.change(owner.createCommandSourceStack(),owner,"unequip","");
                case CLOSE -> { owner.closeContainer(); return; }
                case SEARCH -> {
                    if (query.isEmpty()) {
                        owner.closeContainer();
                        owner.sendSystemMessage(Component.literal(zh?"[点击输入搜索词] /tt search ":"[Click to search] /tt search ")
                            .withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("/tt search "))));
                        return;
                    }
                    query="";
                    page=0;
                }
            }
        }
        if (!updateHeading()) sendAllDataToRemote();
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}

