package io.github.dbstjr3377.dungeontrain.engine;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerTextures;

/**
 * 플레이어 스킨을 부위별 픽셀 색으로 나눈 것. items/body의 모델이 픽셀마다 색을 하나씩 받는다.
 * 겉옷 층은 아래층에 겹쳐 한 겹으로 만든다. 스킨은 접속할 때 받아 두고, 아직 없으면 기본 몸을 쓴다.
 */
public final class BodySkin {
    private static final Map<UUID, BodySkin> LOADED = new HashMap<>();
    private static BodySkin fallback;

    private final boolean slim;
    private final Map<String, List<Color>> tints = new HashMap<>();
    private final Map<String, Map<Integer, ItemStack>> items = new HashMap<>();

    private BodySkin(BufferedImage img, boolean slim) {
        this.slim = slim;
        boolean old = img.getHeight() < 64; // 옛날 스킨은 오른팔과 오른다리만 있다
        int w = slim ? 3 : 4;
        part(img, "head", 0, 0, 32, 0, 8, 8, 8, 0, 8);
        part(img, "chest", 16, 16, 16, 32, 8, 12, 4, 0, 12);
        limb(img, "arm_r", "fore_r", 40, 16, 40, 32, w);
        part(img, "hand_r", 40, 16, 40, 32, w, 12, 4, 0, 12); // 1인칭 팔은 나누지 않은 통짜다
        part(img, "hand_l", old ? 40 : 32, old ? 16 : 48, old ? 40 : 48, old ? 32 : 48, w, 12, 4, 0, 12);
        limb(img, "leg_r", "shin_r", 0, 16, 0, 32, 4);
        limb(img, "arm_l", "fore_l", old ? 40 : 32, old ? 16 : 48, old ? 40 : 48, old ? 32 : 48, w);
        limb(img, "leg_l", "shin_l", old ? 0 : 16, old ? 16 : 48, old ? 0 : 0, old ? 32 : 48, 4);
    }

    private void limb(BufferedImage img, String upper, String lower, int u, int v, int ou, int ov, int w) {
        part(img, upper, u, v, ou, ov, w, 12, 4, 0, 6);
        part(img, lower, u, v, ou, ov, w, 12, 4, 6, 12);
    }

    /** 모델과 같은 순서: 앞, 뒤, 오른쪽, 왼쪽, 위, 아래. from~to는 쓸 줄. 팔꿈치와 무릎의 자른 면은 옆면 끝 줄의 색이다. */
    private void part(BufferedImage img, String name, int u, int v, int ou, int ov, int w, int h, int d, int from, int to) {
        List<Color> c = new ArrayList<>();
        int[][] sides = {{d, w}, {2 * d + w, w}, {0, d}, {d + w, d}};
        for (int[] s : sides)
            for (int y = from; y < to; y++) for (int x = 0; x < s[1]; x++) c.add(pixel(img, u, v, ou, ov, s[0] + x, d + y));
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) c.add(pixel(img, u, v, ou, ov, d + x, from == 0 ? z : d + from));
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) c.add(pixel(img, u, v, ou, ov, to == h ? d + w + x : d + x, to == h ? z : d + to - 1));
        tints.put(name, c);
    }

    private static Color pixel(BufferedImage img, int u, int v, int ou, int ov, int x, int y) {
        int top = ou + x < img.getWidth() && ov + y < img.getHeight() ? img.getRGB(ou + x, ov + y) : 0;
        int rgb = top >>> 24 > 127 ? top : img.getRGB(u + x, v + y);
        return Color.fromRGB(rgb & 0xFFFFFF);
    }

    /** rgb가 -1이면 스킨 색, 아니면 전부 그 색. */
    ItemStack item(String bone, int rgb) {
        return items.computeIfAbsent(bone, b -> new HashMap<>()).computeIfAbsent(rgb, k -> {
            List<Color> c = tints.get(bone);
            String shape = bone.startsWith("arm") || bone.startsWith("fore") ? bone + (slim ? "_slim" : "_wide") : bone.replaceAll("_[rl]$", "");
            return Puppet.model("body/" + shape, k < 0 ? c : Collections.nCopies(c.size(), Color.fromRGB(k)));
        });
    }

    /** 1인칭 팔 두 개의 색. items/hand의 번호 순서와 같다. */
    List<Color> hands() {
        return Stream.of("hand_r", "hand_l").flatMap(b -> tints.get(b).stream()).toList();
    }

    String shape() { return slim ? "slim" : "wide"; }

    static BodySkin of(Player p) { return LOADED.getOrDefault(p.getUniqueId(), fallback); }

    public static void start(JavaPlugin plugin) {
        fallback = new BodySkin(plain(plugin), false);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onJoin(PlayerJoinEvent e) { load(plugin, e.getPlayer()); }

            @EventHandler void onQuit(PlayerQuitEvent e) { LOADED.remove(e.getPlayer().getUniqueId()); }
        }, plugin);
        Bukkit.getOnlinePlayers().forEach(p -> load(plugin, p));
    }

    private static void load(JavaPlugin plugin, Player p) {
        PlayerTextures t = p.getPlayerProfile().getTextures();
        URL skin = t.getSkin();
        if (skin == null || !skin.getHost().equals("textures.minecraft.net")) return;
        boolean slim = t.getSkinModel() == PlayerTextures.SkinModel.SLIM;
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                BufferedImage img = ImageIO.read(URI.create("https://textures.minecraft.net" + skin.getPath()).toURL());
                if (img == null || img.getWidth() != 64) return;
                BodySkin s = new BodySkin(img, slim);
                Bukkit.getScheduler().runTask(plugin, () -> { if (Bukkit.getPlayer(id) != null) LOADED.put(id, s); });
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "스킨을 받지 못해 모션에 기본 몸을 씁니다.", ex);
            }
        });
    }

    /** 스킨이 없는 사람의 몸. 서버 폴더의 default_skin.png가 있으면 그것, 없으면 단색 옷. */
    private static BufferedImage plain(JavaPlugin plugin) {
        File f = new File(plugin.getDataFolder(), "default_skin.png");
        try {
            BufferedImage img = f.isFile() ? ImageIO.read(f) : null;
            if (img != null && img.getWidth() == 64) return img;
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "default_skin.png를 읽지 못했습니다.", ex);
        }
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        fill(img, 0, 0, 32, 16, 0xFFD9A98A);
        fill(img, 0, 0, 32, 11, 0xFF3B3440);
        fill(img, 9, 10, 6, 1, 0xFFD9A98A);
        for (int x : new int[] {9, 13}) fill(img, x, 12, 2, 1, 0xFF2F2B38);
        fill(img, 16, 16, 24, 16, 0xFF3F4A6B);
        for (int[] arm : new int[][] {{40, 16}, {32, 48}}) {
            fill(img, arm[0], arm[1], 16, 16, 0xFF3F4A6B);
            fill(img, arm[0], arm[1] + 11, 16, 5, 0xFFD9A98A);
        }
        for (int[] leg : new int[][] {{0, 16}, {16, 48}}) {
            fill(img, leg[0], leg[1], 16, 16, 0xFF6B6672);
            fill(img, leg[0], leg[1] + 11, 16, 5, 0xFF33313D);
        }
        return img;
    }

    private static void fill(BufferedImage img, int x, int y, int w, int h, int argb) {
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) img.setRGB(i, j, argb);
    }
}
