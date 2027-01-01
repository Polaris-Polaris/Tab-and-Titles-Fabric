package tt.legacy;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/** 把 & 颜色代码转成 Component（只用原版 ChatFormatting，够用）。 */
public final class Text {

    private Text() {}

    /**
     * 颜色与装饰是叠加关系：&b&l 应该是「青色+粗体」，
     * 早期版本只用单个 ChatFormatting 字段，&l 会把前面的颜色顶掉（显示成白色粗体）。
     */
    public static MutableComponent of(String s) {
        MutableComponent out = Component.empty();
        if (s == null || s.isEmpty()) return out;
        StringBuilder buf = new StringBuilder();
        List<ChatFormatting> style = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                ChatFormatting f = map(s.charAt(i + 1));
                if (f != null) {
                    if (buf.length() > 0) {
                        out = out.append(part(buf.toString(), style));
                        buf.setLength(0);
                    }
                    if (f == ChatFormatting.RESET) {
                        style.clear();
                    } else if (isColor(f)) {
                        style.removeIf(Text::isColor);
                        style.add(f);
                    } else {
                        style.add(f);
                    }
                    i += 2;
                    continue;
                }
            }
            buf.append(c);
            i++;
        }
        if (buf.length() > 0) out = out.append(part(buf.toString(), style));
        return out;
    }

    private static MutableComponent part(String text, List<ChatFormatting> style) {
        MutableComponent c = Component.literal(text);
        for (ChatFormatting f : style) c = c.withStyle(f);
        return c;
    }

    /** 26.3 的 ChatFormatting 没有 isColor()，用枚举名判断。 */
    private static boolean isColor(ChatFormatting f) {
        switch (f) {
            case BLACK: case DARK_BLUE: case DARK_GREEN: case DARK_AQUA:
            case DARK_RED: case DARK_PURPLE: case GOLD: case GRAY:
            case DARK_GRAY: case BLUE: case GREEN: case AQUA:
            case RED: case LIGHT_PURPLE: case YELLOW: case WHITE:
                return true;
            default:
                return false;
        }
    }

    /** 取字符串里第一个颜色代码（&a～&f、&0～&9），没有就返回 &f。 */
    public static String colorOf(String s) {
        if (s != null) {
            for (int i = 0; i + 1 < s.length(); i++) {
                if (s.charAt(i) == '&') {
                    char c = Character.toLowerCase(s.charAt(i + 1));
                    if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')) return "&" + c;
                }
            }
        }
        return "&f";
    }

    private static ChatFormatting map(char c) {
        switch (Character.toLowerCase(c)) {
            case '0': return ChatFormatting.BLACK;
            case '1': return ChatFormatting.DARK_BLUE;
            case '2': return ChatFormatting.DARK_GREEN;
            case '3': return ChatFormatting.DARK_AQUA;
            case '4': return ChatFormatting.DARK_RED;
            case '5': return ChatFormatting.DARK_PURPLE;
            case '6': return ChatFormatting.GOLD;
            case '7': return ChatFormatting.GRAY;
            case '8': return ChatFormatting.DARK_GRAY;
            case '9': return ChatFormatting.BLUE;
            case 'a': return ChatFormatting.GREEN;
            case 'b': return ChatFormatting.AQUA;
            case 'c': return ChatFormatting.RED;
            case 'd': return ChatFormatting.LIGHT_PURPLE;
            case 'e': return ChatFormatting.YELLOW;
            case 'f': return ChatFormatting.WHITE;
            case 'k': return ChatFormatting.OBFUSCATED;
            case 'l': return ChatFormatting.BOLD;
            case 'm': return ChatFormatting.STRIKETHROUGH;
            case 'n': return ChatFormatting.UNDERLINE;
            case 'o': return ChatFormatting.ITALIC;
            case 'r': return ChatFormatting.RESET;
            default: return null;
        }
    }

    public static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&[0-9a-fk-or]", "");
    }
}
