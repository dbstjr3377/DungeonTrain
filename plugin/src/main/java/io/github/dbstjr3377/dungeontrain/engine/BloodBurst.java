package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;

/** 출혈이 꽉 차 터질 때 피가 뿜어지는 도트 애니메이션. 그림은 plugin/tools/gen_blood.py가 만든다. */
public final class BloodBurst implements Combat.Listener {
    /** gen_blood.py의 값과 같다. */
    private static final int SIZE = 64, FRAMES = 9, VARIANTS = 2;
    private static final Key FONT = Key.key("dungeontrain", "blood_burst");

    private BloodBurst() {}

    public static void start() { Combat.addListener(new BloodBurst()); }

    @Override public void onDamage(DamageInfo d) {
        // 정해진 피해(flat)로 들어오는 출혈은 폭발뿐이다
        if (!d.flat || d.element != Status.BLEED || d.kind != DamageInfo.Kind.EFFECT) return;
        LivingEntity body = d.target.entity();
        if (body == null) return;
        Location at = body.getLocation().add(0, body.getHeight() * 0.6, 0);
        World w = at.getWorld();
        float scale = (float) Math.clamp(body.getHeight() / 1.9, 0.8, 1.6);
        Flipbook.play(at, FONT, SIZE, ThreadLocalRandom.current().nextInt(VARIANTS) * FRAMES, FRAMES, scale, (float) (body.getWidth() * 0.5 + 0.35));
        // 바닥으로 떨어지는 핏방울
        double spread = body.getWidth() * 0.3;
        w.spawnParticle(Particle.BLOCK, at, (int) (26 * scale), spread, 0.3, spread, 0.35, Material.REDSTONE_BLOCK.createBlockData());
        w.spawnParticle(Particle.BLOCK, at, (int) (18 * scale), spread, 0.3, spread, 0.2, Material.NETHER_WART_BLOCK.createBlockData());
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.5f);
        w.playSound(at, Sound.BLOCK_HONEY_BLOCK_BREAK, 1, 0.6f);
        w.playSound(at, Sound.ENTITY_GENERIC_SPLASH, 0.35f, 1.5f);
    }
}
