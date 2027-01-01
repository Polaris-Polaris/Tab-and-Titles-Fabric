package tt.layout;

import java.util.*;

/** Slot numbers are zero-based. Omitted action keys are hidden. */
public final class ChestLayout {
    public static final List<String> KEYS=Collections.unmodifiableList(Arrays.asList(
        "previous","filter","category","rarity","page","unequip","search","close","next"));
    public static final List<String> GLASS=Collections.unmodifiableList(Arrays.asList(
        "clear","white","light_gray","gray","black","brown","red","orange","yellow","lime","green",
        "cyan","light_blue","blue","purple","magenta","pink"));
    private final int[] buttons=new int[KEYS.size()],actions;
    private final int[] titles;
    private final String pane;

    public static Map<String,Integer> defaults(){
        Map<String,Integer> result=new LinkedHashMap<>();
        for(int i=0;i<KEYS.size();i++)result.put(KEYS.get(i),18+i);
        return result;
    }
    public ChestLayout(Map<String,?> positions,String glass){
        this(positions,glass,27);
    }
    public ChestLayout(Map<String,?> positions,String glass,int size){
        if(size!=27 && size!=54)throw new IllegalArgumentException("Invalid chest size");
        actions=new int[size];
        if(positions==null)throw new IllegalArgumentException("menuButtons 需要填写按钮位置，用 {} 隐藏全部");
        Arrays.fill(buttons,-1);Arrays.fill(actions,-1);
        for(Map.Entry<String,?> e:positions.entrySet()){
            int index=KEYS.indexOf(e.getKey());
            if(index<0)throw new IllegalArgumentException("未知按钮 · "+e.getKey());
            if(!(e.getValue() instanceof Integer))throw new IllegalArgumentException("按钮格号必须是整数 · "+e.getKey());
            int slot=(Integer)e.getValue();
            if(slot<0 || slot>=size || actions[slot]!=-1)throw new IllegalArgumentException("按钮格号越界或重复 · "+e.getKey());
            buttons[index]=slot;
            actions[slot]=index;
        }
        boolean footer=size==54 && positions.equals(largeDefaults());
        int end=footer?45:size;
        titles=new int[footer?45:size-positions.size()];
        for(int i=0,j=0;i<end;i++)if(actions[i]<0)titles[j++]=i;
        if("none".equals(glass))pane=null;
        else if(GLASS.contains(glass))pane="minecraft:"+("clear".equals(glass)?"glass_pane":glass+"_stained_glass_pane");
        else throw new IllegalArgumentException("未知玻璃板颜色 · "+glass);
    }
    public static Map<String,Integer> largeDefaults(){
        Map<String,Integer> result=new LinkedHashMap<>();
        result.put("previous",45);result.put("close",49);result.put("next",53);return result;
    }
    public int size(){return actions.length;}
    public boolean accepts(int slot){return slot>=0 && slot<size() && Arrays.binarySearch(titles,slot)>=0;}
    public void validate(Map<String,Integer> pins){
        Set<Integer> used=new HashSet<>();
        for(Map.Entry<String,Integer> entry:pins.entrySet()){
            int value=entry.getValue();
            if(value<0 || value>=size()*100 || !accepts(value%size()) || !used.add(value))
                throw new IllegalArgumentException("格子重复、越界或与按钮冲突 · "+entry.getKey());
        }
    }
    public int action(int slot){return actions[slot];}
    public int slot(int role){return buttons[role];}
    public int capacity(){return titles.length;}
    public int titleSlot(int index){return titles[index];}
    public String pane(){return pane;}
    public int messageSlot(){return actions[4]<0?4:titles[titles.length/2];}
}
