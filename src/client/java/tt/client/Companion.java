package tt.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import tt.wire.DisplayWire;
import tt.wire.DisplayWire.*;

public final class Companion implements ClientModInitializer {
    private static Component text(String key){return Component.translatable("ttclient."+key);}
    public void onInitializeClient(){
        DisplayWire.register();
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.tabandtitles_client.settings",
            com.mojang.blaze3d.platform.InputConstants.KEY_K,KeyMapping.Category.MULTIPLAYER));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client->{
            if(key.isUnbound())return;
            for(var other:client.options.keyMappings){
                if(other!=key && key.same(other))
                    org.slf4j.LoggerFactory.getLogger("TAB & Titles").warn(
                        "设置快捷键冲突 / Key conflict with {}. Controls > Multiplayer or /tt settings",other.getName());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(State.TYPE,(state,ctx)->{
            if(ctx.client().gui.screen() instanceof Settings screen)screen.accept(state);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            while(key.consumeClick()){
                if(client.player==null || client.getConnection()==null || client.gui.screen()!=null)continue;
                if(!ClientPlayNetworking.canSend(Request.TYPE)){
                    client.player.sendSystemMessage(text("unsupported"));continue;
                }
                var settings=new Settings(client,client.font);
                client.gui.setScreen(settings);
                settings.send(DisplayWire.QUERY);
            }
        });
    }

    static class Settings extends Screen {
        private State state;
        private int wait;
        private int x,y,w,step;
        Settings(net.minecraft.client.Minecraft client,net.minecraft.client.gui.Font font){super(client,font,text("title"));}
        @Override public boolean isPauseScreen(){return false;}
        private void send(int code){
            if(wait>0 || minecraft.getConnection()==null || !ClientPlayNetworking.canSend(Request.TYPE))return;
            wait=80;
            rebuildWidgets();
            ClientPlayNetworking.send(new Request(code));
        }
        void accept(State result){
            state=result;
            wait=0;
            rebuildWidgets();
        }
        @Override public void tick(){
            if(wait>0 && --wait==0){state=null;rebuildWidgets();}
        }
        private Button button(Component label,int left,int top,int width,int height,Button.OnPress action){
            return addRenderableWidget(Button.builder(label,action).bounds(left,top,width,height).build());
        }
        protected void init(){
            w=Math.min(328,width-24);
            x=(width-w)/2;
            step=Math.clamp((height-70)/7,16,24);
            y=(height-7*step-64)/2;
            boolean changed=false;
            if(state!=null)for(int i=0;i<DisplayWire.KEYS.size();i++){
                int index=i;
                boolean shown=state.visible(i);
                Component status=text(shown?"on":"off");
                if(state.unavailable(i))status=text("disabled");
                else if(state.locked(i))status=Component.translatable("ttclient.locked",status);
                else changed|=state.custom(i);
                var control=button(status,x+w-111,y+32+i*step,106,step-2,
                    b->send(DisplayWire.change(index,!shown)));
                control.active=!state.locked(i) && wait==0;
            }
            int base=y+36+step*7;
            int third=(w-8)/3;
            button(text("reset"),x,base,third,20,b->send(DisplayWire.RESET)).active=changed && wait==0;
            button(text("menu"),x+third+4,base,third,20,b->{
                onClose();
                var connection=minecraft.getConnection();
                if(connection!=null)connection.sendCommand("tt");
            }).active=state!=null && wait==0;
            button(text("done"),x+(third+4)*2,base,w-2*(third+4),20,b->onClose());
        }
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta){
            int right=x+w;
            g.fill(x-5,y-4,right+5,y+60+7*step,0xDF141924);
            g.fill(x-5,y-5,right+5,y-3,0xFF9EE7D1);
            g.text(font,Component.literal("TAB & Titles  /  ").append(title),x+4,y+3,0xFFFFFFFF);
            g.text(font,text(wait>0?"loading":state==null?"timeout":"hint"),x+4,y+16,0xFFB4BDD2);
            if(state!=null)for(int i=0;i<DisplayWire.KEYS.size();i++){
                int row=y+31+step*i;
                g.fill(x,row,right,row+step-1,0xFF222A38);
                g.fill(x,row,x+2,row+step-1,state.locked(i)?0xFF8892A5:state.visible(i)?0xFF7CEBC9:0xFFEEAF83);
                g.text(font,text(DisplayWire.KEYS.get(i)),x+9,row+(step-9)/2,0xFFE8EDF7);
            }
            super.extractRenderState(g,mouseX,mouseY,delta);
        }
    }
}
