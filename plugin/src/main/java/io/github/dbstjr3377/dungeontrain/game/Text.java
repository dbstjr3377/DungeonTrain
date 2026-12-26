package io.github.dbstjr3377.dungeontrain.game;

import java.time.Duration;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

/** 문구 만들기. */
final class Text {
    static final TextColor INFO = NamedTextColor.GRAY;
    static final TextColor GOOD = NamedTextColor.GREEN;
    static final TextColor BAD = NamedTextColor.RED;
    static final TextColor MAIN = NamedTextColor.YELLOW;

    private Text() {}

    static Component of(String s, TextColor c) { return Component.text(s, c); }

    static void title(Player p, Component title, Component sub, double seconds) {
        p.showTitle(Title.title(title, sub,
                Title.Times.times(Duration.ZERO, Duration.ofMillis((long) (seconds * 1000)), Duration.ofMillis(300))));
    }

    /** 65 -> 1:05 */
    static String time(long seconds) {
        long s = Math.max(0, seconds);
        return "%d:%02d".formatted(s / 60, s % 60);
    }
}
