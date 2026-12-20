package com.xplugins.xbloodmoon.util;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

/** Utilidades de texto: colores &, HEX (&#RRGGBB) y componentes Adventure. */
public final class Text {

    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final String CODES = "0123456789AaBbCcDdEeFfKkLlMmNnOoRrXx";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private Text() {
    }

    /** Convierte &c y &#RRGGBB a codigos con el simbolo de seccion. */
    public static String color(String message) {
        if (message == null) {
            return "";
        }
        Matcher m = HEX.matcher(message);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            StringBuilder r = new StringBuilder("\u00a7x");
            for (char c : m.group(1).toCharArray()) {
                r.append('\u00a7').append(c);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        char[] b = sb.toString().toCharArray();
        for (int i = 0; i < b.length - 1; i++) {
            if (b[i] == '&' && CODES.indexOf(b[i + 1]) > -1) {
                b[i] = '\u00a7';
                b[i + 1] = Character.toLowerCase(b[i + 1]);
            }
        }
        return new String(b);
    }

    public static Component comp(String message) {
        return LEGACY.deserialize(color(message));
    }

    /** Componente para items: sin cursiva por defecto. */
    public static Component item(String message) {
        return comp(message).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** Envia el mensaje solo si no esta vacio (asi un mensaje vacio en lang.yml = desactivado). */
    public static void send(org.bukkit.command.CommandSender to, String colored) {
        if (colored != null && !colored.isEmpty()) {
            to.sendMessage(colored);
        }
    }

    public static void title(Player p, String title, String subtitle) {
        p.showTitle(Title.title(comp(title), comp(subtitle),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofSeconds(1))));
    }
}
