package io.github.dbstjr3377.dungeontrain.items;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Trace;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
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
        String source = Trace.now();
        new BukkitRunnable() {
            int i;

            @Override public void run() {
                boolean[] on = {alive(self) && self.equipped().contains(weapon) && self.entity().getWorld() == world};
                if (on[0]) Trace.with(source, () -> self.withWeapon(weapon, () -> on[0] = step.test(i++)));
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

    /** 번개나 독안개처럼 스킬 자체가 속성 피해일 때. */
    static void hit(Fighter self, Collection<Combatant> targets, double mult, Status element, Consumer<Combatant> after) {
        for (Combatant t : targets)
            if (alive(t) && Combat.skill(self, t, mult, element) > 0 && alive(t)) after.accept(t);
    }

    static void hit(Fighter self, Collection<Combatant> targets, double mult) { hit(self, targets, mult, t -> {}); }

    /** 반드시 치명타가 나는 스킬 피해. 나머지는 {@link Combat#skill}과 같다. */
    static void critHit(Fighter self, Collection<Combatant> targets, double mult) {
        for (Combatant t : targets) {
            if (!alive(t)) continue;
            DamageInfo d = new DamageInfo(self, t, DamageInfo.Kind.SKILL, self.baseDamage() * mult)
                    .element(((WeaponDef) self.skillWeapon().def).element);
            d.bonusCritChance = 100;
            Combat.deal(d);
        }
    }

    /** 커서를 올려놓은 적. 눈에서 range블록 안에 없거나 벽에 가렸으면 null. */
    static Combatant aimed(Fighter self, double range) {
        if (self.player() == null) return null;
        Location eye = self.player().getEyeLocation();
        RayTraceResult r = eye.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, 0.1, e -> {
            Combatant c = Combat.of(e);
            return c != null && c != self && alive(c) && !c.invulnerable && Combat.isEnemy(self, c);
        });
        return r == null || r.getHitEntity() == null ? null : Combat.of(r.getHitEntity());
    }

    /** 보는 방향으로 약 blocks칸 돌진한다. 음수면 뒤로. */
    static void dash(Fighter self, double blocks) {
        self.entity().setVelocity(Combat.flat(self.location()).multiply(blocks * 0.25).setY(0.2));
    }

    /** 땅에서 보는 방향으로 blocks칸 미끄러지듯 내딛는다. 뜨지 않는다. */
    static void lunge(Fighter self, double blocks) {
        self.entity().setVelocity(Combat.flat(self.location()).multiply(blocks * 0.38)); // 땅에서는 속도의 약 2.6배만큼 간다(게임에서 잰 값)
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

    /** 빠르게 아래로 떨어지고, 땅에 닿거나 1초가 지나면 그 자리에서 land를 부른다. forward는 앞으로 나아가는 속도. */
    static void plunge(Fighter self, double forward, Color c, Consumer<Location> land) {
        Location[] last = {self.location()};
        boolean[] fell = {false};
        self.entity().setVelocity(Combat.flat(last[0]).multiply(forward).setY(-1.6));
        Fx.sound(last[0], Sound.ITEM_MACE_SMASH_AIR, 0.7, 1.2);
        loop(self, 1, 1, i -> {
            Location now = self.location();
            double dy = now.getY() - last[0].getY();
            // 착지하자마자 다시 뛰면 isOnGround를 놓칠 수 있어서, 떨어지다가 올라가는 것도 착지로 본다.
            if (self.entity().isOnGround() || fell[0] && dy > 0.1 || i >= 19) {
                land.accept(now);
                return false;
            }
            if (dy < -0.4) fell[0] = true;
            Fx.beam(last[0].add(0, 1, 0), now.clone().add(0, 1, 0), c);
            last[0] = now;
            return true;
        });
    }

    /**
     * dir(수평) 쪽으로 dist칸 안에서 순간 이동할 수 있는 가장 먼 자리. 갈 곳이 없으면 제자리.
     * 몸 크기로 조금씩 나아가며 재므로 벽, 닫힌 문, 가구를 넘지 않는다. 아래에 바닥이 있는 자리만 고른다.
     */
    static Location reachable(Fighter self, Vector dir, double dist) {
        Location from = self.location(), best = from;
        Vector step = dir.clone().normalize().multiply(0.25), down = new Vector(0, -1, 0);
        Location at = from.clone();
        for (double r = 0.25; r <= dist; r += 0.25) {
            at.add(step);
            if (self.entity().collidesAt(at)) break;
            if (at.getWorld().rayTraceBlocks(at.clone().add(0, 0.1, 0), down, 3, FluidCollisionMode.NEVER, true) != null)
                best = at.clone();
        }
        return best;
    }

    /** o 둘레 반지름 radius에 고르게 놓인 n곳. 파티클을 눈앞에 뿌리지 않을 때도 쓴다. */
    static void around(Location o, double radius, int n, Consumer<Location> step) {
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            step.accept(o.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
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
