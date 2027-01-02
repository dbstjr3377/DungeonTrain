package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.time.Duration;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.map.MinecraftFont;

/**
 * 결투 전 2초 컷씬. 화면이 비스듬히 둘로 갈라져 닫히고, 양쪽에서 상반신이 미끄러져 들어와 부딪히듯 멈춘 뒤 다시 열린다.
 * 서버는 시작할 때 타이틀을 한 번만 보낸다. 배치와 움직임은 모두 셰이더(core/text)가 월드 시간을 보고 매 프레임 그린다.
 * 상반신은 얼굴 글자에 붙어 오는 스킨 그림에서 셰이더가 직접 뽑으므로 유저의 진짜 스킨이 나온다.
 */
public final class Versus {
    public static final int TICKS = 40;
    /** 양쪽이 부딪히는 때. 셰이더의 CUT_HIT와 같다. */
    public static final int HIT = 6;
    private static final Key FONT = Key.key("dungeontrain", "hud_cut");
    /** 셰이더가 알아보는 초록 값. 상반신과 이름은 오른쪽이면 8을 더하고, 상반신은 반 칸 단위 자리(-2~2)에 2를 더해 더한다. */
    private static final int BACK = 82, PORTRAIT = 96, NAME = 112, VS = 128;

    private Versus() {}

    /** 보는 사람 쪽이 항상 왼쪽이다. */
    public static void play(Player viewer, String ownName, List<Fighter> own, String foeName, List<Fighter> foes) {
        if (!viewer.hasResourcePack()) {
            viewer.showTitle(Title.title(Component.text(ownName + "  VS  " + foeName), Component.empty(), times()));
            return;
        }
        int start = (int) (viewer.getWorld().getGameTime() % 240);
        HudOverlay.Painter back = new HudOverlay.Painter(), front = new HudOverlay.Painter();
        back.scene(FONT, "cut_back", BACK, start);
        back.move(0);
        side(front, own, ownName, 0, start);
        side(front, foes, foeName, 8, start);
        front.scene(FONT, "cut_vs", VS, start);
        front.move(0);
        viewer.showTitle(Title.title(back.out.build(), front.out.build(), times()));
    }

    private static void side(HudOverlay.Painter t, List<Fighter> team, String name, int right, int start) {
        for (int i = 0; i < team.size(); i++) {
            Player p = team.get(i).player();
            if (p != null) t.scene(Component.object(ObjectContents.playerHead(p)), 8, 0, PORTRAIT + right + 2 + 2 * i - (team.size() - 1), start);
        }
        int width = MinecraftFont.Font.isValid(name) ? MinecraftFont.Font.getWidth(name) + 1 : name.length() * 8;
        t.scene(Component.text(name), width, -width / 2, NAME + right, start);
    }

    /** 화면 밖에 그리는 얼굴들. 처음 그릴 때 스킨을 받아 오므로, 컷씬 전에 아무 글자에나 한 번 붙여 보내면 컷씬 첫 장면부터 제 스킨이 나온다. */
    public static Component preload(Player viewer, List<Fighter> all) {
        if (!viewer.hasResourcePack()) return Component.empty();
        HudOverlay.Painter t = new HudOverlay.Painter();
        int over = (int) ((viewer.getWorld().getGameTime() + 240 - 2 * TICKS) % 240); // 이미 끝난 컷씬의 시작 시각
        for (Fighter f : all) if (f.player() != null) t.scene(Component.object(ObjectContents.playerHead(f.player())), 8, 0, PORTRAIT + 2, over);
        t.move(0);
        return t.out.build();
    }

    private static Title.Times times() {
        return Title.Times.times(Duration.ZERO, Duration.ofMillis((TICKS + 2) * 50L), Duration.ZERO);
    }

    /** 컷씬 소리. age는 시작한 뒤의 틱. */
    public static void sound(Player p, int age) {
        switch (age) {
            case 1 -> p.playSound(p, Sound.ENTITY_BREEZE_SHOOT, 0.8f, 0.7f);
            case HIT -> {
                p.playSound(p, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.7f);
                p.playSound(p, Sound.BLOCK_ANVIL_LAND, 0.5f, 0.6f);
            }
            case TICKS - 5 -> p.playSound(p, Sound.ENTITY_BREEZE_SHOOT, 0.8f, 1.1f);
            default -> {}
        }
    }
}
