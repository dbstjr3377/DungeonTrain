package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 출혈이 꽉 차 터질 때 피가 뿜어지는 도트 애니메이션. 그림은 plugin/tools/gen_blood.py가 만든다. */
public final class BloodBurst implements Combat.Listener, Listener {
    /** gen_blood.py의 값과 같다. */
    private static final int SIZE = 64, FRAMES = 9, VARIANTS = 2;
    private static final Key FONT = Key.key("dungeontrain", "blood_burst");
    /** TextDisplay에서 글자 단위 1의 크기(블록)와, 한 도트를 1/16블록으로 만드는 배율. */
    private static final float UNIT = 0.025f, DOT = 1 / 16f / UNIT;

    private static final class Burst {
        final TextDisplay display;
        final int variant;
        int frame;

        Burst(TextDisplay display, int variant) {
            this.display = display;
            this.variant = variant;
        }
    }

    private final JavaPlugin plugin;
    private final List<Burst> bursts = new ArrayList<>();

    private BloodBurst(JavaPlugin plugin) { this.plugin = plugin; }

    public static void start(JavaPlugin plugin) {
        BloodBurst b = new BloodBurst(plugin);
        Combat.addListener(b);
        Bukkit.getPluginManager().registerEvents(b, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, b::tick, 1, 1);
    }

    @Override public void onDamage(DamageInfo d) {
        // 정해진 피해(flat)로 들어오는 출혈은 폭발뿐이다
        if (!d.flat || d.element != Status.BLEED || d.kind != DamageInfo.Kind.EFFECT) return;
        LivingEntity body = d.target.entity();
        if (body == null) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int variant = r.nextInt(VARIANTS);
        Location at = body.getLocation().add(0, body.getHeight() * 0.6, 0);
        at.setYaw(0);
        at.setPitch(0);
        World w = at.getWorld();
        float scale = (float) Math.clamp(body.getHeight() / 1.9, 0.8, 1.6);
        bursts.add(new Burst(w.spawn(at, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setBackgroundColor(Color.fromARGB(0));
            t.setLineWidth(10000);
            t.setViewRange(1);
            t.text(frame(variant, 0));
            // 그림 가운데를 몸에 맞추고, 몸에 가려지지 않게 보는 사람 쪽으로 조금 뺀다
            float s = DOT * scale, half = SIZE / 2f * UNIT * s;
            t.setTransformation(new Transformation(new Vector3f(0, -half, (float) (body.getWidth() * 0.5 + 0.35)), new Quaternionf(),
                    new Vector3f(s, s, s), new Quaternionf()));
        }), variant));
        // 바닥으로 떨어지는 핏방울
        double spread = body.getWidth() * 0.3;
        w.spawnParticle(Particle.BLOCK, at, (int) (26 * scale), spread, 0.3, spread, 0.35, Material.REDSTONE_BLOCK.createBlockData());
        w.spawnParticle(Particle.BLOCK, at, (int) (18 * scale), spread, 0.3, spread, 0.2, Material.NETHER_WART_BLOCK.createBlockData());
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.5f);
        w.playSound(at, Sound.BLOCK_HONEY_BLOCK_BREAK, 1, 0.6f);
        w.playSound(at, Sound.ENTITY_GENERIC_SPLASH, 0.35f, 1.5f);
    }

    private static Component frame(int variant, int frame) {
        return Component.text(String.valueOf((char) (0xE000 + variant * FRAMES + frame))).font(FONT);
    }

    private void tick() {
        for (Iterator<Burst> i = bursts.iterator(); i.hasNext();) {
            Burst b = i.next();
            if (++b.frame >= FRAMES || !b.display.isValid()) {
                b.display.remove();
                i.remove();
            } else {
                b.display.text(frame(b.variant, b.frame));
            }
        }
    }

    @EventHandler void onDisable(PluginDisableEvent e) {
        if (e.getPlugin() != plugin) return;
        bursts.forEach(b -> b.display.remove());
        bursts.clear();
    }
}
