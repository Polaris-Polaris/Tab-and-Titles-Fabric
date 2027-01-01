package tt;

import java.util.List;

final class TitleLanguage {
    static final List<String> MODES=List.of("zh_cn","en_us","auto","default");

    static boolean chinese(String personal,String server,String client){
        String mode=personal==null || "default".equals(personal)?server:personal;
        return "zh_cn".equals(mode) || "auto".equals(mode) && client.startsWith("zh");
    }

    static String name(String mode,boolean zh){
        return switch(mode==null?"default":mode){
            case "auto" -> zh?"跟随客户端":"Follow client";
            case "zh_cn" -> "简体中文";
            case "en_us" -> "English";
            default -> zh?"跟随服务器":"Server default";
        };
    }
}
