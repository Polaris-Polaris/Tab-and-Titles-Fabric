package tt.layout;

import java.util.*;

/** Check aliases before converting a parsed YAML tree to JSON or walking conditions. */
public final class YamlTree {
    private YamlTree(){}
    public static Object checked(Object data) {
        walk(data,Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>()),new int[]{500000});
        return data;
    }
    private static void walk(Object value,Set<Object> branch,int[] remaining){
        if(--remaining[0]<0 || branch.size()>64)throw new IllegalArgumentException("YAML structure too large");
        if(!(value instanceof Collection) && !(value instanceof Map))return;
        if(!branch.add(value))throw new IllegalArgumentException("Recursive YAML alias");
        if(value instanceof Map){
            for(Map.Entry<?,?> entry:((Map<?,?>)value).entrySet()){
                walk(entry.getKey(),branch,remaining);walk(entry.getValue(),branch,remaining);
            }
        }else for(Object child:(Collection<?>)value)walk(child,branch,remaining);
        branch.remove(value);
    }
}
