package tt;

import java.lang.reflect.Proxy;
import net.luckperms.api.cacheddata.*;
import net.luckperms.api.model.user.User;
import net.luckperms.api.util.Tristate;

/** Bind the real API signatures to an isolated, in-memory user. */
final class LuckChecks {
    static <T> T stub(Class<T> api,java.lang.reflect.InvocationHandler handler){
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},handler));
    }
    static void run(){
        var data=stub(CachedPermissionData.class,(proxy,method,args)->switch((String)args[0]){
            case "tt.admin.give" -> Tristate.TRUE;
            case "tt.admin.revoke" -> Tristate.FALSE;
            default -> Tristate.UNDEFINED;
        });
        var cache=stub(CachedDataManager.class,(proxy,method,args)->data);
        var user=stub(User.class,(proxy,method,args)->cache);
        if(!Boolean.TRUE.equals(LuckBridge.check(user,"tt.admin.give")) ||
                !Boolean.FALSE.equals(LuckBridge.check(user,"tt.admin.revoke")) ||
                LuckBridge.check(user,"tt.admin.backup.restore")!=null ||
                LuckBridge.check(null,"tt.admin.give")!=null)throw new AssertionError("LuckPerms adapter");
        System.out.println("LuckPerms cached API checks passed");
    }
}
