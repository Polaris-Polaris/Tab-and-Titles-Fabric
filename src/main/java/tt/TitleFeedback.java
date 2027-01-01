package tt;

final class TitleFeedback {
    private TitleFeedback() {}

    static String success(boolean zh,String action,String title,String player,boolean favorite) {
        String label=zh?"「"+title+"」":"“"+title+"”";
        return "✓ "+switch(action) {
            case "equip" -> zh?"已佩戴"+label:"Equipped "+label;
            case "unequip" -> zh?"已卸下称号":"Title removed";
            case "favorite" -> zh?(favorite?"已收藏":"已取消收藏")+label
                :(favorite?"Added to favorites: ":"Removed from favorites: ")+label;
            case "give" -> zh?"已向 "+player+" 发放"+label:"Granted "+label+" to "+player;
            case "revoke" -> zh?"已收回 "+player+" 的"+label:"Revoked "+label+" from "+player;
            case "setfirst" -> zh?"已将 "+player+" 设为"+label+"的首获玩家":"Set "+player+" as the first to earn "+label;
            case "resetfirst" -> zh?"已重置"+label+"的首获记录":"Reset first unlock for "+label;
            default -> throw new IllegalArgumentException(action);
        };
    }
}
