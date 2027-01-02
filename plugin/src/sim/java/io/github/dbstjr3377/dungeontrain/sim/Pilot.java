package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import io.github.dbstjr3377.dungeontrain.engine.Engine;

/**
 * 한 사람을 조종한다. 항상 상대를 보고, 사거리 안이면 공격하고, 준비된 스킬은 바로 쓴다.
 * 사람 손에 맞춰 스킬, F키, 무기 바꾸기는 각각 6틱(0.3초)에 한 번까지다.
 */
final class Pilot {
    /** swap: 다른 무기 스킬이 준비되면 바꿔 든다. hold: 발도술처럼 참았다가 때린다. near: 붙어서 싸운다. */
    record Style(boolean swap, boolean hold, boolean near) {
        static final Style DEFAULT = new Style(true, false, false);
        static final Style[] ALL = {DEFAULT, new Style(false, false, false), new Style(true, false, true),
            new Style(false, false, true), new Style(true, true, false), new Style(false, true, false)};
        @Override public String toString() { return (swap ? "교체" : "고정") + (hold ? "+참기" : "") + (near ? "+근접" : ""); }
    }

    private static final int CLICK = 6;
    final Fighter f;
    final SimPlayer p;
    final Style style;
    private final boolean still;
    private long clickAt, offhandAt, swapAt, cooldown, lastAttack = -1000;
    private int strafe = 1;

    Pilot(Fighter f, SimPlayer p, Style style, boolean still) {
        this.f = f;
        this.p = p;
        this.style = style;
        this.still = still;
        cooldown = cooldown();
    }

    private long cooldown() { return f.weapon() == null ? 5 : f.attackCooldownTicks((WeaponDef) f.weapon().def); }

    /** Engine.update처럼 쿨타임 도중에 바뀐 공격 속도를 반영한다. */
    void sync() {
        long cd = cooldown();
        if (cd != cooldown) {
            f.attackReadyAt += cd - cooldown;
            cooldown = cd;
        }
    }

    /** Engine.switchWeapon과 같다. */
    private void hold(int slot) {
        swapAt = Combat.now() + CLICK;
        f.activeWeapon = slot;
        f.attackCount = 0;
        f.refresh();
        cooldown = cooldown();
        f.attackReadyAt = Combat.now() + cooldown;
    }

    private static double reach(Fighter f) {
        return ((WeaponDef) f.weapon().def).range * Math.max(0.2, 1 + f.stat(Stat.REACH) / 100);
    }

    private boolean ready(ItemInstance w, Skill s, double dist) {
        return f.skillCooldownLeft(w, s) == 0 && s.usable().test(f) && dist <= Content.range(s) + 0.2;
    }

    private Skill pick(ItemInstance w, double dist) {
        if (w == null) return null;
        for (Skill s : ((WeaponDef) w.def).skills) if (ready(w, s, dist)) return s;
        return null;
    }

    void act(SimPlayer foe, Fighter target) {
        p.walkX = p.walkZ = 0;
        p.sneaking = false;
        if (f.dead || f.has(Status.STUN)) return;
        double dx = foe.x - p.x, dz = foe.z - p.z, dist = Math.hypot(dx, dz);
        if (dist > 1e-3) p.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        move(dx, dz, dist);
        if (target.dead) return;
        long now = Combat.now();

        // 보조무기(F)
        ItemInstance o = f.offhand[0];
        if (o != null && now >= offhandAt && ready(o, ((OffhandDef) o.def).skill, dist) && f.castOffhand()) offhandAt = now + CLICK;

        // 자세를 잡았으면 더 센 우클릭 기술로 끝낸다
        if (now >= clickAt && f.inStance() && dist <= 5.2) {
            Source.with("스킬:거합", () -> f.castSkill(Skill.Key.RMB));
            f.attackReadyAt = now + 7 + cooldown;
            clickAt = now + CLICK;
            return;
        }
        if (f.inStance()) return;

        // 이어지는 기술(비늘검의 후려치기)
        if (now >= clickAt && f.canRecast() && f.lockedTicks() == 0 && dist <= 5) {
            if (f.castSkill(Skill.Key.RMB)) clickAt = now + CLICK;
            return;
        }

        // 스킬
        if (now >= clickAt) {
            Skill s = pick(f.weapon(), dist);
            if (s == null && style.swap && f.weapons[1] != null && now >= swapAt) {
                if (f.activeWeapon == 0 && pick(f.weapons[1], dist) != null) {
                    hold(1);
                    s = pick(f.weapon(), dist);
                } else if (f.activeWeapon == 1) hold(0);
            }
            if (s != null) cast(s, now);
        }

        // 평타
        double r = reach(f) + p.getWidth() / 2;
        if (dist <= r * 0.98 && now >= f.attackReadyAt - 2 && (!style.hold || now - lastAttack >= cooldown + 17)) {
            long before = f.attackReadyAt;
            Engine.tryAttack(f);
            if (f.attackReadyAt != before) lastAttack = now;
        }
    }

    private void cast(Skill s, long now) {
        switch (s.key()) {
            case AIR_RMB -> {
                if (p.isOnGround()) { p.jump(); return; } // 다음 틱에 공중에서 쓴다
                if (f.castSkill(Skill.Key.AIR_RMB)) clickAt = now + CLICK;
            }
            case SHIFT_LMB -> {
                if (now < f.attackReadyAt - 2) return;
                p.sneaking = true;
                Engine.tryAttack(f);
                p.sneaking = false;
            }
            default -> { if (f.castSkill(s.key())) clickAt = now + CLICK; }
        }
    }

    private void move(double dx, double dz, double dist) {
        if (dist < 1e-3) return;
        double want = style.near ? 1.6 : Math.max(1.6, reach(f) * 0.85), nx = dx / dist, nz = dz / dist;
        double speed = Math.max(0.1, 1 + f.stat(Stat.MOVE_SPEED) / 100) * f.statusSpeed();
        double run = 0.28 * speed, walk = 0.215 * speed;
        if (dist > want + 0.3) { p.walkX = nx * Math.min(run, dist - want); p.walkZ = nz * Math.min(run, dist - want); }
        else if (dist < want - 0.5) { p.walkX = -nx * walk; p.walkZ = -nz * walk; }
        else if (!still) { // 옆으로 돈다. 벽에 닿으면 반대로
            if (!SimWorld.inside(p.x - nz * strafe * 0.6, p.z + nx * strafe * 0.6)) strafe = -strafe;
            p.walkX = -nz * strafe * walk;
            p.walkZ = nx * strafe * walk;
        }
    }
}
