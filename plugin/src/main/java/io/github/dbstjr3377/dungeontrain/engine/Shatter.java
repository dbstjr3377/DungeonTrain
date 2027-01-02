package io.github.dbstjr3377.dungeontrain.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 결투에서 진 사람의 몸이 머리, 몸통, 팔다리로 흩어지며 바로 터진다. 조각이 제 스킨 그대로 튕겨 나가고,
 * 가운데에서 2D 도트 폭발(tools/gen_burst.py)이 한 번 퍼진다.
 */
public final class Shatter {
    /** gen_burst.py의 값과 같다. */
    private static final int SIZE = 32, FRAMES = 10;
    /** 폭발 그림의 시안 번호(0 충격파, 1 별). 사용자가 고르면 나머지를 지운다. */
    static int style = 0;
    private static final Key FONT = Key.key("dungeontrain", "body_burst");

    /** 스킨 한 픽셀의 크기(블록). 바닐라가 플레이어를 그리는 크기와 같다. */
    private static final float SCALE = 0.9375f, PX = SCALE / 16;
    /** 조각이 남아 있는 시간과 마지막에 작아지는 시간(틱). */
    private static final int LIFE = 45, SHRINK = 6;
    /** 폭발이 다 퍼질 때까지의 시간. 그 전에 글자를 띄우면 터지는 몸을 가린다. */
    public static final int BURST_TICKS = FRAMES;
    /** 폭발 그림의 크기. */
    private static final float BURST_SCALE = 0.9555f;
    /** 블록 한 칸에서 나오는 파편 수. */
    private static final int DEBRIS = 16;
    private static final float GRAVITY = 0.055f, DRAG = 0.93f, BOUNCE = 0.5f;
    /** 조각이 튀는 속도의 배율(옆, 위). 날아가는 거리와 높이가 처음 값의 0.6배가 되게 맞춘 값. */
    private static final float SPREAD = 0.625f, LIFT = 0.765f;
    /** 서 있는 몸의 키. 폭발은 그 가운데에서 퍼진다. */
    private static final double HEIGHT = 32 * PX;

    private record Part(String bone, float up) {}

    /** 통째로 움직이는 조각. 가운데 위치(픽셀, 발 기준, 오른쪽이 +x)와 그 안의 부위. up은 부위의 관절이 가운데보다 얼마나 위인지. */
    private record Piece(float x, float y, float radius, List<Part> parts) {}

    private static final List<Piece> PIECES = List.of(
            new Piece(0, 28, 4, List.of(new Part("head", -4))),
            new Piece(0, 18, 3, List.of(new Part("chest", -6))),
            new Piece(6, 18, 2, List.of(new Part("arm_r", 4), new Part("fore_r", 0))),
            new Piece(-6, 18, 2, List.of(new Part("arm_l", 4), new Part("fore_l", 0))),
            new Piece(2, 6, 2, List.of(new Part("leg_r", 6), new Part("shin_r", 0))),
            new Piece(-2, 6, 2, List.of(new Part("leg_l", 6), new Part("shin_l", 0))));

    private static final List<Shatter> ACTIVE = new ArrayList<>();

    private final class Chunk {
        final Piece piece;
        final List<ItemDisplay> shown = new ArrayList<>();
        /** 발 자리에서 떨어진 위치와 속도(블록). */
        final Vector3f at, speed;
        final Quaternionf turn;
        final Vector3f axis;
        float spin;

        Chunk(Piece piece, float yaw, Vector push) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            this.piece = piece;
            turn = new Quaternionf().rotateY((float) Math.toRadians(180 - yaw));
            at = turn.transform(new Vector3f(piece.x * PX, piece.y * PX, 0));
            // 몸 가운데에서 바깥쪽으로, 때린 반대쪽으로 조금 더
            Vector3f out = turn.transform(new Vector3f(piece.x * 0.16f, 0, (float) r.nextDouble(-0.5, 0.5)));
            out.add((float) (push.getX() * 0.55 + r.nextDouble(-0.35, 0.35)), 0, (float) (push.getZ() * 0.55 + r.nextDouble(-0.35, 0.35)));
            if (out.lengthSquared() < 0.01f) out.set((float) push.getX(), 0, (float) push.getZ());
            out.normalize((float) r.nextDouble(0.42, 0.68) * SPREAD);
            speed = out.add(0, ((float) r.nextDouble(0.28, 0.42) + piece.y * 0.009f) * LIFT, 0);
            axis = new Vector3f((float) r.nextDouble(-1, 1), (float) r.nextDouble(-0.4, 0.4), (float) r.nextDouble(-1, 1)).add(0.01f, 0, 0).normalize();
            spin = (float) Math.toRadians(r.nextDouble(32, 58));
        }

        void spawn() {
            for (int i = 0; i < piece.parts.size(); i++) {
                Transformation pose = pose(i, 1);
                int n = i;
                shown.add(origin.getWorld().spawn(origin, ItemDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setViewRange(2);
                    d.setInterpolationDuration(1);
                    d.setItemStack(skin.item(piece.parts.get(n).bone, -1));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setTransformation(pose);
                }));
            }
        }

        private Transformation pose(int part, float size) {
            Vector3f pos = turn.transform(new Vector3f(0, piece.parts.get(part).up * PX * size, 0)).add(at);
            return new Transformation(pos, new Quaternionf(turn).rotateY((float) Math.PI), new Vector3f(SCALE * size), new Quaternionf());
        }

        void show(float size) {
            for (int i = 0; i < shown.size(); i++) {
                ItemDisplay d = shown.get(i);
                d.setInterpolationDelay(0);
                d.setTransformation(pose(i, size));
            }
        }

        void fly() {
            float r = piece.radius * PX;
            if (solid(at.x + speed.x, at.y, at.z)) speed.x *= -BOUNCE;
            if (solid(at.x, at.y, at.z + speed.z)) speed.z *= -BOUNCE;
            at.add(speed);
            speed.y -= GRAVITY;
            if (at.y < r && speed.y < 0) { // 바닥. 결투장은 평평해서 발 높이를 바닥으로 본다
                at.y = r;
                speed.y = speed.y < -0.12f ? -speed.y * BOUNCE : 0;
                speed.x *= 0.7f;
                speed.z *= 0.7f;
                spin *= speed.y > 0 ? 0.6f : 0.25f;
            }
            speed.x *= DRAG;
            speed.z *= DRAG;
            turn.premul(new Quaternionf().rotateAxis(spin, axis));
        }

        private boolean solid(float x, float y, float z) {
            return !origin.clone().add(x, Math.max(0.1, y), z).getBlock().isPassable();
        }
    }

    private final Location origin;
    private final BodySkin skin;
    private final List<Chunk> chunks = new ArrayList<>();
    private int age;

    private Shatter(Location origin, BodySkin skin) {
        this.origin = origin;
        this.skin = skin;
    }

    public static void start(JavaPlugin plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ACTIVE.removeIf(s -> !s.tick());
            Flipbook.tick();
        }, 1, 1);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onDisable(PluginDisableEvent e) {
                if (e.getPlugin() != plugin) return;
                ACTIVE.forEach(Shatter::remove);
                ACTIVE.clear();
                Flipbook.clear();
            }
        }, plugin);
    }

    /** p가 서 있는 자리에서 터뜨린다. push는 조각이 더 많이 날아갈 쪽. 몸을 숨기는 것은 부르는 쪽이 한다. */
    public static void play(Player p, Vector push) {
        Location o = p.getLocation();
        float yaw = p.getBodyYaw();
        o.setYaw(0);
        o.setPitch(0);
        Vector dir = push.clone().setY(0);
        dir = dir.lengthSquared() < 1e-4 ? new Vector(0, 0, 1) : dir.normalize();
        Shatter s = new Shatter(o, BodySkin.of(p));
        for (Piece piece : PIECES) s.chunks.add(s.new Chunk(piece, yaw, dir));
        s.chunks.forEach(Chunk::spawn);
        ACTIVE.add(s);
        s.pop();
        o.getWorld().playSound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1, 0.5f);
    }

    /** 끝났으면 false. */
    private boolean tick() {
        age++;
        int left = LIFE - age;
        if (left <= 0) {
            remove();
            return false;
        }
        for (Chunk c : chunks) {
            c.fly();
            c.show(Math.min(1, (float) left / SHRINK));
        }
        return true;
    }

    /** 몸 둘레 3x2x3블록에서 레드스톤 블록이 한꺼번에 부서지는 파편. */
    private void debris() {
        BlockData redstone = Material.REDSTONE_BLOCK.createBlockData();
        for (int x = -1; x <= 1; x++) for (int y = 0; y < 2; y++) for (int z = -1; z <= 1; z++) {
            Location cell = origin.clone().add(x, y + 0.5, z);
            if (cell.getBlock().isPassable()) cell.getWorld().spawnParticle(Particle.BLOCK, cell, DEBRIS, 0.25, 0.25, 0.25, 0, redstone);
        }
    }

    private void pop() {
        Location at = origin.clone().add(0, HEIGHT / 2, 0);
        World w = at.getWorld();
        debris();
        Flipbook.play(at, FONT, SIZE, style * FRAMES, FRAMES, BURST_SCALE, 0.5f);
        w.playSound(at, Sound.ENTITY_WIND_CHARGE_WIND_BURST, SoundCategory.PLAYERS, 1.2f, 0.7f);
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1, 0.5f);
        w.playSound(at, Sound.BLOCK_DECORATED_POT_SHATTER, SoundCategory.PLAYERS, 1, 0.6f);
    }

    private void remove() { chunks.forEach(c -> c.shown.forEach(ItemDisplay::remove)); }
}
