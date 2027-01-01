package tt;

import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

/** Read-only chest. Navigation reuses a snapshot, never initiates a transfer. */
final class RankMenu extends ChestMenu {
    private static final List<String> TYPES=List.of("collection","rarity","progress");
    private final View view;
    private final SimpleContainer icons;
    private final int page;
    private final int opened;
    private record View(Titles mod,ServerPlayer player,Features.Rank cfg,String board,Config.Title target,
                        List<Config.Title> picker,List<Reports.Row> rows,boolean zh){
        int size(){return cfg.size-9;}
        boolean picking(){return board.equals("progress") && target==null;}
        int count(){return picking()?picker.size():Math.min(rows.size(),cfg.limit);}
        int pages(){return Math.max(1,(count()+size()-1)/size());}
        String label(String type){
            return switch(type){
                case "collection" -> zh?"称号收集":"Collection";
                case "rarity" -> zh?"稀有度总分":"Rarity";
                default -> zh?"累计排行":"Progress";
            };
        }
        String row(int i){
            var entry=rows.get(i);
            return cfg.row.replace("%rank%",Integer.toString(i+1)).replace("%score%",Long.toString(entry.score()))
                .replace("%name%",entry.name());
        }
        void show(int requested){
            int page=Math.clamp(requested,0,pages()-1);
            player.openMenu(new MenuProvider(){
                public RankMenu createMenu(int id,net.minecraft.world.entity.player.Inventory inv,Player owner){
                    return new RankMenu(id,View.this,page,new SimpleContainer(cfg.size));
                }
                public Component getDisplayName(){
                    return Component.literal(cfg.heading.replace("%page%",Integer.toString(page+1))
                        .replace("%pages%",Integer.toString(pages()))
                        .replace("%type%",target==null?label(board):target.name));
                }
            });
        }
    }

    static int open(CommandSourceStack source,String type,String id){
        var mod=Titles.active;
        var p=source.getPlayer();
        if(mod==null || p==null || Titles.bot(p) || !Access.player(source,"rank"))return 0;
        var cfg=mod.config.features.ranking;
        if(type.isEmpty())type=cfg.boards.getFirst();
        if(!cfg.enabled || !cfg.boards.contains(type))return CommandsTT.fail(source,"排行榜已关闭 / Disabled");
        var progress=new Progress(mod,p);
        var title=mod.config.titles.get(id);
        if(!id.isEmpty() && (title==null || !mod.config.ranked.contains(title) || !progress.visible(title)))
            return CommandsTT.fail(source,"未找到累计称号 / Unknown progress title");
        boolean pick=type.equals("progress") && title==null;
        var picker=pick?mod.config.ranked.stream().filter(progress::visible).toList():List.<Config.Title>of();
        if(!pick && (mod.rankSample==null || mod.ticks-mod.rankSample>=cfg.refreshTicks)){
            for(var online:mod.server.getPlayerList().getPlayers())
                if(Reports.snapshot(mod,online))mod.dirty.add(online.getUUID());
            mod.rankSample=mod.ticks;
        }
        var rows=pick?List.<Reports.Row>of():Reports.standings(mod,type,title);
        new View(mod,p,cfg,type,title,picker,rows,mod.chinese(p)).show(0);
        return 1;
    }
    private RankMenu(int id,View v,int page,SimpleContainer icons){
        super(v.cfg.size==27?MenuType.GENERIC_9x3:MenuType.GENERIC_9x6,id,v.player.getInventory(),icons,v.cfg.size/9);
        this.view=v;
        this.icons=icons;
        this.page=page;
        opened=v.mod.ticks;
        int base=v.size();
        if(!v.cfg.filler.isEmpty()){
            Item filler=item(v.cfg.filler,Items.GLASS_PANE);
            for(int i=0;i<v.cfg.size;i++)put(i,filler," ",0xFFFFFF);
        }
        for(int slot=0;slot<base && page*base+slot<v.count();slot++){
            int i=page*base+slot;
            if(v.picking()){
                var title=v.picker.get(i);
                put(slot,item(title.icon,Items.NAME_TAG),title.name,0x9CE8FF);
            }else{
                int style=Math.min(3,i);
                put(slot,item(v.cfg.icons.get(style),Items.PAPER),v.row(i),Integer.decode(v.cfg.colors.get(style)));
            }
        }
        if(v.count()==0)put(base/2,Items.PAPER,v.zh?"暂无记录":"No entries",0xAAAAAA);
        if(page>0)put(base,Items.ARROW,v.zh?"上一页":"Previous",0xFFFFFF);
        if(page+1<v.pages())put(base+8,Items.ARROW,v.zh?"下一页":"Next",0xFFFFFF);
        Item[] buttons={Items.BOOK,Items.DIAMOND,Items.IRON_PICKAXE};
        for(int i=0;i<TYPES.size();i++){
            String type=TYPES.get(i);
            if(v.cfg.boards.contains(type))put(base+1+i,buttons[i],v.label(type),type.equals(v.board)?0x85FFC5:0xFFFFFF);
        }
        put(base+4,Items.OAK_DOOR,v.zh?"关闭":"Close",0xFFB4AB);
        put(base+5,Items.CLOCK,v.zh?"刷新":"Refresh",0xFFFFFF);
        if(!v.picking()){
            String mine=v.zh?"暂未上榜":"Unranked";
            for(int i=0;i<v.rows.size();i++)if(v.rows.get(i).id().equals(v.player.getUUID())){mine=v.row(i);break;}
            var self=put(base+6,Items.PLAYER_HEAD,v.zh?"我的排名":"My position",0x93EAFF);
            self.set(DataComponents.LORE,new ItemLore(List.of(Component.literal(mine))));
        }
    }
    private static Item item(String id,Item fallback){
        var item=BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        return item==null || item==Items.AIR?fallback:item;
    }
    private ItemStack put(int slot,Item item,String label,int color){
        var stack=new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(label).withColor(color));
        icons.setItem(slot,stack);
        return stack;
    }
    @Override public void clicked(int slot,int button,ContainerInput input,Player player){
        var v=view;
        if(player!=v.player || player.containerMenu!=this)return;
        if(Titles.active!=v.mod || v.mod.config.features.ranking!=v.cfg || !Access.player(v.player.createCommandSourceStack(),"rank")){
            v.player.closeContainer();
            return;
        }
        int base=v.size();
        if(input!=ContainerInput.PICKUP || button!=0 || slot<0 || slot>=v.cfg.size || !getCarried().isEmpty()){
            sendAllDataToRemote();
            return;
        }
        int i=page*base+slot;
        var source=v.player.createCommandSourceStack();
        if(slot<base && v.picking() && i<v.count())open(source,"progress",v.picker.get(i).id);
        else if(slot==base && page>0)v.show(page-1);
        else if(slot==base+8 && page+1<v.pages())v.show(page+1);
        else if(slot>base && slot<=base+3 && v.cfg.boards.contains(TYPES.get(slot-base-1)))
            open(source,TYPES.get(slot-base-1),"");
        else if(slot==base+4)v.player.closeContainer();
        else if(slot==base+5 && v.mod.ticks-opened>=v.cfg.refreshTicks)
            open(source,v.board,v.target==null?"":v.target.id);
        else sendAllDataToRemote();
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}
