package es.scandic.minions;

import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

final class Texto {
    private static final Pattern HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final String CODIGOS = "0123456789abcdefklmnor";
    private static final String[] ETIQUETAS = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
        "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
        "yellow", "white", "obfuscated", "bold", "strikethrough", "underlined", "italic", "reset"};

    static Component de(String s) {
        s = HEX.matcher(s).replaceAll("<#$1>");
        for (int i = 0; i < CODIGOS.length(); i++) {
            char c = CODIGOS.charAt(i);
            String etiqueta = "<" + ETIQUETAS[i] + ">";
            s = s.replace("&" + c, etiqueta).replace("&" + Character.toUpperCase(c), etiqueta);
        }
        return MiniMessage.miniMessage().deserialize(s);
    }

    /** Para nombres y lore de objetos: sin la cursiva por defecto. */
    static Component item(String s) {
        return de(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
