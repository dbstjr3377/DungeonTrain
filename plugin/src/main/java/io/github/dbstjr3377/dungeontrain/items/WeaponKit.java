package io.github.dbstjr3377.dungeontrain.items;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** 무기 스킬이 함께 쓰는 도구. */
final class WeaponKit {
    private WeaponKit() {}

    static boolean alive(Combatant c) { return !c.dead && c.entity() != null && c.entity().isValid(); }

    /**
     * interval틱마다 step을 부른다. step이 false를 돌려주면 끝난다.
     * 죽거나, 나가거나, 월드가 바뀌거나, 스킬을 쓴 무기를 빼면 멈춘다. 피해는 끝까지 스킬을 쓴 무기 기준이다.
     */
    static void loop(Fighter self, int delay, int interval, IntPredicate step) {
        ItemInstance weapon = self.skillWeapon();
        World world = self.entity().getWorld();
        new BukkitRunnable() {
            int i;

            @Override public void run() {
                boolean[] on = {alive(self) && self.equipped().contains(weapon) && self.entity().getWorld() == world};
                if (on[0]) self.withWeapon(weapon, () -> on[0] = step.test(i++));
                if (!on[0]) cancel();
            }
        }.runTaskTimer(JavaPlugin.getProvidingPlugin(Weapons.class), delay, interval);
    }

    static void repeat(Fighter self, int delay, int times, int interval, Consumer<Integer> step) {
        loop(self, delay, interval, i -> {
            if (i < times) step.accept(i);
            return i < times - 1;
        });
    }

    static void later(Fighter self, int delay, Runnable r) { repeat(self, delay, 1, 1, i -> r.run()); }

    /** 스킬 피해를 주고, 맞고 살아남은 적에게 after를 부른다. */
    static void hit(Fighter self, Collection<Combatant> targets, double mult, Consumer<Combatant> after) {
        for (Combatant t : targets)
            if (alive(t) && Combat.skill(self, t, mult) > 0 && alive(t)) after.accept(t);
    }

    static void hit(Fighter self, Collection<Combatant> targets, double mult) { hit(self, targets, mult, t -> {}); }

    /** 보는 방향으로 약 blocks칸 돌진한다. 음수면 뒤로. */
    static void dash(Fighter self, double blocks) {
        self.entity().setVelocity(Combat.flat(self.location()).multiply(blocks * 0.25).setY(0.2));
    }

    /** 돌진하면서 스치는 적마다 한 번씩 onHit을 부른다. */
    static void dashThrough(Fighter self, double blocks, double radius, Color c, Consumer<Combatant> onHit) {
        dash(self, blocks);
        Set<Combatant> seen = new HashSet<>();
        Location[] last = {self.center()};
        repeat(self, 1, 8, 1, i -> {
            Location now = self.center();
            Fx.beam(last[0], now, c);
            last[0] = now;
            for (Combatant t : Combat.circle(self, self.location(), radius)) if (seen.add(t)) onHit.accept(t);
        });
    }

    /** 가까운 순서로 최대 n명. */
    static List<Combatant> closest(Fighter self, Location at, double radius, int n) {
        return Combat.circle(self, at, radius).stream()
                .sorted(Comparator.comparingDouble(c -> c.location().distanceSquared(at)))
                .limit(n).toList();
    }

    /** 보는 방향으로 dist칸 앞의 위치. */
    static Location ahead(Location o, double dist) { return o.clone().add(Combat.flat(o).multiply(dist)); }

    /** 하늘에서 떨어지는 번개 모양. */
    static void bolt(Location at, Color c) {
        Vector bend = new Vector(Math.random() - 0.5, 3, Math.random() - 0.5);
        Location mid = at.clone().add(bend);
        Fx.beam(at.clone().add(0, 6, 0), mid, c);
        Fx.beam(mid, at, c);
        Fx.burst(at.clone().add(0, 0.5, 0), Particle.ELECTRIC_SPARK, 12, 0.3);
        Fx.sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5, 1.6);
    }

    /** target을 self 쪽으로 끌어온다. 넉백과 같은 길을 쓰므로 넉백을 안 받는 적은 안 끌려온다. */
    static void pull(Fighter self, Combatant target) {
        Location t = target.location();
        Vector away = t.toVector().subtract(self.location().toVector()).setY(0);
        target.knockback(t.clone().add(away), Math.min(1.6, 0.32 * (away.length() - 1.5)));
    }
}
