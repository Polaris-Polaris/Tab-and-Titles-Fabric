package tt.client;

import tt.wire.DisplayWire;
import net.minecraft.client.gui.components.Button;
import java.util.*;

public final class ClientChecks {
    private static void check(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
    public static void main(String[] args){
        var keys=DisplayWire.KEYS;
        check(keys.equals(List.of("header","footer","tab","head","actionbar","bossbar","notices")),
                "v1 wire order must remain stable");
        var requests=new HashSet<Integer>();
        for(int i=0;i<keys.size();i++){
            var state=new DisplayWire.State((1<<i)|(256<<i)|(65536<<i)|(16777216<<i));
            for(int j=0;j<keys.size();j++)check(state.visible(j)==(j==i) && state.locked(j)==(j==i)
                    && state.custom(j)==(j==i) && state.unavailable(j)==(j==i),"wire flag isolation");
            for(boolean on:new boolean[]{false,true}){
                int code=DisplayWire.change(i,on);
                check(code>=2 && requests.add(code) && (code-2)/2==i && (code%2==1)==on,"wire action");
            }
        }
        for(int width:new int[]{320,480,854}){
            var screen=new Companion.Settings(null,null){
                // No input device in the headless verification JVM.
                @Override protected void setInitialFocus(){}
            };
            screen.width=width;screen.height=width*9/16;
            screen.init();
            var pending=screen.children().stream().map(b->(Button)b).toList();
            check(pending.size()==3 && !pending.get(0).active && !pending.get(1).active
                    && pending.get(2).active,"only Done available before reply");
            screen.accept(new DisplayWire.State(1|(256<<1)|(65536<<2)|(256<<2)|(16777216<<3)));
            var buttons=screen.children().stream().map(b->(Button)b).toList();
            check(buttons.size()==10 && buttons.getFirst().active && !buttons.get(1).active
                && !buttons.get(2).active && buttons.get(7).active,"server locks and reset");
            for(Button b:buttons)check(b.getX()>=0 && b.getY()>=0 && b.getX()+b.getWidth()<=screen.width
                && b.getY()+b.getHeight()<=screen.height,"button outside display");
            for(int i=0;i<buttons.size();i++)for(int j=0;j<i;j++){
                var a=buttons.get(i);
                var b=buttons.get(j);
                check(a.getX()+a.getWidth()<=b.getX() || b.getX()+b.getWidth()<=a.getX()
                    || a.getY()+a.getHeight()<=b.getY() || b.getY()+b.getHeight()<=a.getY(),
                    "overlapping controls at width "+width);
            }
            screen.accept(new DisplayWire.State(0x7f00));
            check(screen.children().stream().limit(8).noneMatch(b->((Button)b).active),"all seven locks");
            // The server can push a new policy while this same screen is open.
            for(int mask=0;mask<128;mask++){
                screen.accept(new DisplayWire.State(0x7f00007f | (mask<<8)));
                var controls=screen.children().stream().map(b->(Button)b).toList();
                check(controls.size()==10,"stale buttons after policy change");
                for(int i=0;i<keys.size();i++)
                    check(controls.get(i).active==((mask & (1<<i))==0),"wrong lock for "+keys.get(i));
                check(controls.get(7).active==(mask!=127) && controls.get(8).active
                    && controls.get(9).active,"reset must respect editable preferences");
            }
            screen.accept(new DisplayWire.State(0));
            check(screen.children().stream().limit(7).allMatch(b->((Button)b).active)
                && !((Button)screen.children().get(7)).active,"unlock after returning to defaults");
        }
        System.out.println("Companion checks passed: packet fields and native widgets");
    }
}
