package io.github.dbstjr3377.dungeontrain.augments;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.List;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** AugmentsB 증강들이 같이 쓰는 도구. */
final class AugmentsBKit {
    private static final String NAMESPACE = "dungeontrain";
    private static final String SIZE_PREFIX = "augment_size_";

    private AugmentsBKit() {}

    /** 전투 중인지, 마지막으로 맞은 때, 몸 크기를 관리하는 바탕. */
    abstract static class Base implements Effect {
        protected boolean battle;
        private long lastHurt = -10_000;

        @Override public void onBattleStart(Fighter self) { battle = true; }

        @Override public void onBattleEnd(Fighter self) { battle = false; }

        @Override public void onHurt(Fighter self, DamageInfo d) { lastHurt = Combat.now(); }

        /** 이 시간(초) 동안 피해를 받지 않았으면 true. */
        protected boolean unhurtFor(double seconds) { return Combat.now() - lastHurt >= seconds * 20; }
    }

    /** 몸 크기를 바꾸는 증강. size()는 더할 배율(0.3이면 30% 커짐). */
    abstract static class Sized extends Base {
        private final String key;

        Sized(String key) { this.key = key; }

        abstract double size();

        @Override public void onEquip(Fighter self) { resize(self); }

        @Override public void onUnequip(Fighter self) { setSize(self.player(), key, 0); }

        /** 재접속하면 풀리므로 틱마다 다시 맞춘다. 값이 같으면 아무 일도 하지 않는다. */
        @Override public void onTick(Fighter self) { resize(self); }

        protected void resize(Fighter self) { setSize(self.player(), key, size()); }
    }

    /** 영구 최대 체력 성장. addPermanent가 무거워서 모았다가 5초에 한 번, 그리고 전투가 끝날 때 반영한다. */
    static final class Growth {
        private final double cap;
        private double gained;
        private double pending;
        private long nextFlush;

        Growth(double cap) { this.cap = cap; }

        void add(double v) { pending = Math.min(cap - gained, pending + v); }

        /** 상한까지 얼마나 찼는지 0~1. */
        double progress() { return gained / cap; }

        void tick(Fighter self) { if (pending > 0 && Combat.now() >= nextFlush) flush(self); }

        void flush(Fighter self) {
            if (pending <= 0) return;
            double v = pending;
            pending = 0;
            gained += v;
            nextFlush = Combat.now() + 100;
            self.addPermanent(Stat.MAX_HP, v);
        }
    }

    /** onTick마다 걸은 거리(수평)를 잰다. 순간이동은 세지 않는다. */
    static final class Steps {
        private Location last;

        double next(Fighter self) {
            Location now = self.location(), old = last;
            last = now;
            if (old == null || old.getWorld() != now.getWorld()) return 0;
            double d = Math.hypot(now.getX() - old.getX(), now.getZ() - old.getZ());
            return d > 4 ? 0 : d;
        }
    }

    static double hit(Fighter self, Combatant t, double amount, Status element, boolean empowered) {
        DamageInfo d = new DamageInfo(self, t, DamageInfo.Kind.EFFECT, amount).element(element);
        d.empowered = empowered;
        return Combat.deal(d);
    }

    /** 원 안의 적 모두에게 추가 피해. 살아남은 적을 돌려준다. */
    static List<Combatant> blast(Fighter self, Location at, double radius, double amount, Status element, boolean empowered) {
        List<Combatant> l = Combat.circle(self, at, radius);
        for (Combatant c : l) hit(self, c, amount, element, empowered);
        l.removeIf(c -> c.dead);
        return l;
    }

    // ---- 크기 ----

    static void setSize(Player p, String key, double add) {
        AttributeInstance a = p == null ? null : p.getAttribute(Attribute.SCALE);
        if (a == null) return;
        NamespacedKey k = new NamespacedKey(NAMESPACE, SIZE_PREFIX + key);
        AttributeModifier cur = a.getModifier(k);
        if (cur == null ? add == 0 : add != 0 && Math.abs(cur.getAmount() - add) < 0.002) return;
        if (cur != null) a.removeModifier(k);
        if (add != 0) a.addTransientModifier(new AttributeModifier(k, add, AttributeModifier.Operation.ADD_SCALAR));
    }

    static void clearSizes(Player p) {
        AttributeInstance a = p == null ? null : p.getAttribute(Attribute.SCALE);
        if (a == null) return;
        for (AttributeModifier m : List.copyOf(a.getModifiers()))
            if (m.getKey().getNamespace().equals(NAMESPACE) && m.getKey().getKey().startsWith(SIZE_PREFIX)) a.removeModifier(m);
    }

    // ---- 이동 ----

    static boolean canSee(Fighter self, Combatant t) {
        Player p = self.player();
        return p != null && t.entity() != null && t.entity().isValid()
                && p.getWorld() == t.entity().getWorld() && p.hasLineOfSight(t.entity());
    }

    /** 대상 건너편으로 순간이동해 대상을 바라본다. 벽이나 낭떠러지면 가지 않는다. */
    static boolean blinkBehind(Fighter self, Combatant t) {
        if (!canSee(self, t) || self.distance(t) > 8) return false;
        Player p = self.player();
        Location tl = t.location();
        Vector dir = tl.toVector().subtract(p.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 0.01) dir = Combat.flat(p.getLocation());
        dir.normalize();
        double gap = t.entity().getWidth() / 2 + 1.2;
        if (tl.getWorld().rayTraceBlocks(tl.clone().add(0, 1, 0), dir, gap + 0.4, FluidCollisionMode.NEVER, true) != null) return false;
        Location to = tl.clone().add(dir.clone().multiply(gap));
        if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()
                || to.clone().add(0, -0.6, 0).getBlock().isPassable()) return false;
        to.setDirection(dir.multiply(-1));
        to.setPitch(p.getLocation().getPitch());
        return Combat.teleport(p, to);
    }

    /** 대상 쪽으로 낮게 뛰어 돌진한다. */
    static void dashTo(Fighter self, Combatant t) {
        Vector v = t.location().toVector().subtract(self.location().toVector()).setY(0);
        double dist = v.length();
        if (dist < 0.1) return;
        self.player().setVelocity(v.normalize().multiply(Math.min(1.6, 0.2 + dist / 6)).setY(0.25));
    }
}
