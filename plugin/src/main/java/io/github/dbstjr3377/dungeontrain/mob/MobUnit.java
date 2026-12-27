package io.github.dbstjr3377.dungeontrain.mob;

import io.github.dbstjr3377.dungeontrain.engine.HitFlash;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.engine.DuelBar;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.EntityEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Raider;
import org.bukkit.entity.Spellcaster;
import org.bukkit.entity.Spider;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** 소환된 몬스터 하나. */
public class MobUnit extends Combatant {
    private static final double SIGHT = 48;
    private static final double DASH_SPEED = 0.9;
    /** 이보다 멀면 벽 너머로 공격을 시작하지 않는다. */
    private static final double BLIND = 1.5;
    /** 공격할 수 있는 높이 차이. */
    private static final double REACH_Y = 3.5;
    private static final int CORPSE_TICKS = 14;
    /** 이어 치는 공격의 예고 시간. */
    private static final int REPEAT_WINDUP = 11;
    /** 보스가 빨라지는 체력 비율과 배율. */
    private static final double ENRAGE_AT = 0.5, ENRAGE_WINDUP = 0.8, ENRAGE_COOLDOWN = 0.65, ENRAGE_MOVE = 1.25;
    private static final int BOSS_MIN_WINDUP = 14;
    /** 이 횟수(0.5초마다) 동안 막혀 있으면 대상 옆으로 옮긴다. */
    private static final int STUCK_LIMIT = 16;

    public final MobDef def;
    /** 죽었을 때. 소환한 쪽(게임)이 정한다. 인자는 마지막 피해. */
    public Consumer<DamageInfo> onDeath = d -> {};

    private final double maxHp, damage;
    private final Location home;
    /** 같은 틱에 몰리지 않게 하는 값과, 대상 둘레에서 서는 각도. */
    private final int phase = ThreadLocalRandom.current().nextInt(10);
    private final double bias = ThreadLocalRandom.current().nextDouble(-0.8, 0.8);

    private Mob body;
    private TextDisplay tag;
    private TextDisplay mark;
    private int shownCells = -1;
    private final Set<Fighter> barViewers = new HashSet<>();

    private Fighter target;
    /** 처음 만난 팀만 노린다. 옆 줄의 다른 팀을 건드리지 않게 한다. */
    private Integer team;
    private Location lastGoal, lastPos;
    private double lastSpeed;
    private int stuck;

    private Attack cast;
    private int next, repeatLeft;
    private long castAt, hitAt, readyAt, hurtAt, corpseUntil;
    private float yaw;
    private final List<Location> spots = new ArrayList<>();
    private boolean dashing, stunned, enraged, gone;
    private int dashTicks;
    private Location dashFrom, dashPrev;
    private final Set<Combatant> dashHit = new HashSet<>();

    MobUnit(MobDef def, Location at, int stage, double hpMult) {
        this.def = def;
        int s = Math.max(0, stage - 1);
        maxHp = def.hp() * WeaponDef.DAMAGE_SCALE * Math.pow(Mobs.HP_PER_STAGE, s) * hpMult;
        damage = def.damage() * Math.pow(Mobs.DAMAGE_PER_STAGE, s);
        hp = maxHp;
        home = at.clone();
        next = ThreadLocalRandom.current().nextInt(def.attacks().size());
        readyAt = Combat.now() + ThreadLocalRandom.current().nextInt(20, 50);
        createBody(home);
        Fx.burst(center(), Particle.POOF, def.boss() ? 40 : 8, def.boss() ? 1 : 0.3);
        if (def.boss()) {
            Fx.sound(home, Sound.ENTITY_RAVAGER_ROAR, 1, 0.7);
        }
    }

    @Override public Mob entity() { return body; }
    @Override public int side() { return MOB_SIDE; }
    @Override public double maxHp() { return maxHp; }
    @Override public double defense() { return 0; }
    @Override protected boolean sturdy() { return def.boss(); }
    @Override protected String markOrigin() { return def.name(); }
    @Override public double baseDamage() { return damage; }

    @Override public void knockback(Location from, double strength) {
        if (def.weight() > 0 && !dead && !dashing) super.knockback(from, strength * def.weight());
    }

    /** 보상 없이 없앤다. */
    public void remove() {
        if (gone) return;
        gone = true;
        dead = true;
        clearDisplays();
        Combat.unregister(body.getUniqueId());
        HitFlash.forget(body.getUniqueId());
        body.remove();
        Mobs.forget(this);
    }

    // ---- 몸 만들기 ----

    private void createBody(Location at) {
        if (body != null) {
            Combat.unregister(body.getUniqueId());
            HitFlash.forget(body.getUniqueId());
            clearMark();
            if (tag != null) tag.remove();
            body.remove();
        }
        cast = null;
        dashing = false;
        body = at.getWorld().spawn(at, def.type().getEntityClass().asSubclass(Mob.class),
                CreatureSpawnEvent.SpawnReason.CUSTOM, false, this::dress);
        Bukkit.getMobGoals().removeAllGoals(body);
        Combat.register(this, body.getUniqueId());
        float s = def.boss() ? 1.6f : 1f;
        tag = display(0.25f, s, s);
        body.addPassenger(tag);
        shownCells = -1;
        refreshTag();
    }

    private void dress(Mob m) {
        m.setPersistent(false);
        m.setPersistenceRequired(true); // 멀어져도 사라지지 않는다
        m.setDespawnInPeacefulOverride(TriState.FALSE);
        m.setCanPickupItems(false);
        m.setSilent(true);
        if (m instanceof Raider r) r.setCanJoinRaid(false);
        attribute(m, Attribute.SCALE, def.scale());
        attribute(m, Attribute.MOVEMENT_SPEED, def.speed());
        attribute(m, Attribute.FOLLOW_RANGE, 40);
        attribute(m, Attribute.STEP_HEIGHT, 1.1);
        attribute(m, Attribute.KNOCKBACK_RESISTANCE, 1);
        EntityEquipment eq = m.getEquipment();
        eq.setItemInMainHand(item(def.hand()));
        eq.setHelmet(item(def.head()));
        eq.setChestplate(item(def.chest()));
    }

    private static void attribute(Mob m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    private ItemStack item(Material m) {
        if (m == null) return null;
        ItemStack it = new ItemStack(m);
        if (def.dye() != null) it.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(def.dye()));
        return it;
    }

    /** 머리 위에 붙는 글자. 몸에 태워서 같이 움직인다. */
    private TextDisplay display(float y, float width, float height) {
        return body.getWorld().spawn(body.getLocation(), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0));
            d.setShadowed(true);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(transform(y, width, height));
        });
    }

    private static Transformation transform(float y, float width, float height) {
        return new Transformation(new Vector3f(0, y, 0), new AxisAngle4f(), new Vector3f(width, height, 1), new AxisAngle4f());
    }

    // ---- 체력 표시 ----

    private void refreshTag() {
        int cells = (int) Math.ceil(hpRatio() * 10);
        if (cells == shownCells || tag == null) return;
        shownCells = cells;
        TextColor c = cells > 6 ? TextColor.color(0x6FD64A) : cells > 3 ? TextColor.color(0xF2C53D) : TextColor.color(0xE8443A);
        tag.text(Component.text(def.name(), def.boss() ? NamedTextColor.GOLD : NamedTextColor.WHITE)
                .appendNewline()
                .append(Component.text("█".repeat(cells), c))
                .append(Component.text("█".repeat(10 - cells), TextColor.color(0x3A3A3A))));
    }

    /** 피해가 들어간 뒤 {@link Mobs}가 부른다. */
    void damaged(DamageInfo d) {
        if (gone) return;
        refreshTag();
        long now = Combat.now();
        if (d.kind == DamageInfo.Kind.DOT || now < hurtAt) return;
        hurtAt = now + 5;
        body.playHurtAnimation(0);
        Sound s = body.getHurtSound();
        if (s != null) Fx.sound(location(), s, 0.35, def.boss() ? 0.7 : 1);
    }

    /** 싸우는 팀에게 화면 위 체력바를 보여준다. */
    private void showBar() {
        for (Fighter f : Combat.fighters()) {
            Player p = f.player();
            boolean near = p != null && (team == null || f.side() == team) && p.getWorld() == body.getWorld()
                    && p.getLocation().distanceSquared(body.getLocation()) < SIGHT * SIGHT;
            if (near && barViewers.add(f)) DuelBar.show(f, List.of(this));
            else if (!near && barViewers.remove(f)) DuelBar.forget(f.uuid);
        }
    }

    private void clearDisplays() {
        clearMark();
        if (tag != null) tag.remove();
        for (Fighter f : barViewers) { // 쓰러뜨렸으면 막대가 다 줄어드는 것까지 보여준다
            if (hp <= 0) DuelBar.finish(f, 24);
            else DuelBar.forget(f.uuid);
        }
        barViewers.clear();
    }

    private void clearMark() {
        if (mark != null) mark.remove();
        mark = null;
    }

    /** 머리 위 느낌표. 크게 나타났다가 살짝 줄어든다. */
    private void showMark(boolean strong) {
        clearMark();
        float s = def.boss() ? 7 : 4.5f, y = def.boss() ? 1.1f : 0.75f;
        TextDisplay m = display(y, s * 1.4f, s * 1.4f);
        m.text(Component.text("!", strong ? TextColor.color(0xFF3B30) : TextColor.color(0xFFD21F), TextDecoration.BOLD));
        body.addPassenger(m);
        mark = m;
        Mobs.later(2, () -> {
            if (!m.isValid()) return;
            m.setInterpolationDelay(0);
            m.setInterpolationDuration(3);
            m.setTransformation(transform(y, s, s));
        });
        Fx.sound(location(), Sound.BLOCK_NOTE_BLOCK_BIT, def.boss() ? 0.9 : 0.35, strong ? 1.2 : 1.7);
    }

    // ---- 죽음 ----

    @Override protected void die(DamageInfo last) {
        long now = Combat.now();
        corpseUntil = now + CORPSE_TICKS;
        cast = null;
        dashing = false;
        clearDisplays();
        if (body.isValid()) {
            body.getPathfinder().stopPathfinding();
            body.setAI(false);
            body.setCollidable(false);
            body.playEffect(EntityEffect.ENTITY_DEATH);
            Sound s = body.getDeathSound();
            if (s != null) Fx.sound(location(), s, 0.7, def.boss() ? 0.6 : 1);
            if (def.boss()) {
                Fx.burst(center(), Particle.EXPLOSION_EMITTER, 1, 0);
                Fx.sound(location(), Sound.ENTITY_GENERIC_EXPLODE, 1, 0.7);
            }
        }
        onDeath.accept(last);
    }

    /** /kill처럼 전투 계산 밖에서 죽었을 때. */
    void vanillaDeath() {
        if (dead) return;
        hp = 0;
        dead = true;
        die(new DamageInfo(null, this, DamageInfo.Kind.EFFECT, 0));
    }

    // ---- 매 틱 ----

    void tick(long now, List<Fighter> alive) {
        if (gone) return;
        if (dead) {
            if (now < corpseUntil) return;
            Fx.burst(center(), Particle.POOF, def.boss() ? 40 : 12, 0.3 * def.scale());
            remove();
            return;
        }
        if (!body.isValid()) {
            // 청크가 내려가는 등으로 몸이 사라지면 다시 만든다. 방이 안 열리는 일을 막는다.
            if (now % 20 == 0 && alive.stream().anyMatch(f -> f.location().getWorld() == home.getWorld()
                    && f.location().distanceSquared(home) < SIGHT * SIGHT)) createBody(home);
            return;
        }
        boolean slot = (now + phase) % 10 == 0;
        if (slot) upkeep(alive);
        if (has(Status.STUN)) {
            if (!stunned) {
                stunned = true;
                stopCast(now, 15);
                halt();
            }
            return;
        }
        stunned = false;
        if (dashing) dashTick(now);
        else if (cast != null) castTick(now);
        else {
            if (slot) move();
            if ((now + phase) % 2 == 0) {
                if (lastGoal == null) lookAtTarget();
                tryAttack(now);
            }
        }
    }

    private void upkeep(List<Fighter> alive) {
        refreshTag();
        Location p = location();
        if (p.getY() < home.getY() - 8) {
            warp(home);
            p = home;
        }
        target = null;
        double best = SIGHT * SIGHT;
        for (Fighter f : alive) {
            if (team != null && f.side() != team) continue;
            Location q = f.location();
            if (q.getWorld() != p.getWorld() || Math.abs(q.getY() - p.getY()) > 10) continue;
            double dd = q.distanceSquared(p);
            if (dd < best) {
                best = dd;
                target = f;
            }
        }
        if (target != null && team == null) team = target.side();
        if (def.boss()) showBar();
        if (def.boss() && !enraged && hpRatio() <= ENRAGE_AT) {
            enraged = true;
            Fx.sound(p, Sound.ENTITY_RAVAGER_ROAR, 1.2, 0.9);
            Fx.burst(center(), Particle.ANGRY_VILLAGER, 12, 1);
        }
        Location c = center();
        double w = body.getWidth() * 0.35, h = body.getHeight() * 0.3;
        for (Status s : Status.values()) {
            int n = stacks(s);
            if (n > 0) c.getWorld().spawnParticle(Attack.particle(s), s == Status.STUN ? c.clone().add(0, body.getHeight() * 0.6, 0) : c,
                    1 + n / 5, w, s == Status.STUN ? 0.1 : h, w, 0.01);
        }
    }

    // ---- 이동 ----

    private void halt() {
        stuck = 0;
        if (lastGoal == null) return;
        lastGoal = null;
        // 거미는 경로가 없어져도 마지막 목적지로 계속 가서, 목적지를 제자리로 바꾼다.
        if (body instanceof Spider) body.getPathfinder().findPath(location());
        body.getPathfinder().stopPathfinding();
    }

    private void lookAtTarget() {
        if (target != null && !target.dead && target.online()) body.lookAt(target.entity());
    }

    private void warp(Location to) {
        clearMark();
        if (tag != null) tag.remove();
        body.teleport(to);
        float s = def.boss() ? 1.6f : 1f;
        tag = display(0.25f, s, s);
        body.addPassenger(tag);
        shownCells = -1;
        refreshTag();
        halt();
    }

    private void walk(Location to, double speed) {
        double m = speed * statusSpeed() * (enraged ? ENRAGE_MOVE : 1);
        if (m <= 0) return;
        if (lastGoal != null && m == lastSpeed && body.getPathfinder().hasPath() && lastGoal.distanceSquared(to) < 0.6) return;
        lastGoal = to;
        lastSpeed = m;
        body.getPathfinder().moveTo(to, m);
    }

    private void move() {
        if (target == null || target.dead || !target.online()) {
            halt();
            return;
        }
        Location me = location(), it = target.location();
        double dist = flatDistance(me, it);
        Vector away = me.toVector().subtract(it.toVector()).setY(0);
        away = away.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : away.normalize();
        double near = def.keep() > 0 ? def.keep() + 1.5 : def.near();
        if (def.keep() > 0 && dist < def.keep() - 2.5) {
            walk(it.clone().add(away.rotateAroundY(bias).multiply(def.keep())), 1);
            stuck = 0;
            return;
        }
        boolean blocked = Math.abs(me.getY() - it.getY()) > REACH_Y || dist > BLIND && !body.hasLineOfSight(target.entity());
        if (dist <= near && !blocked) {
            halt();
            return;
        }
        if (lastPos != null && (blocked || dist > near + 4)
                && lastPos.getWorld() == me.getWorld() && lastPos.distanceSquared(me) < 0.09) {
            if (++stuck >= STUCK_LIMIT) {
                Fx.burst(center(), Particle.POOF, 10, 0.3);
                warp(it);
                return;
            }
        } else stuck = 0;
        lastPos = me;
        // 가까워지면 각자 다른 각도로 붙어서 덜 겹친다.
        walk(blocked || dist > near + 3 ? it : it.clone().add(away.rotateAroundY(bias).multiply(near * 0.8)), 1);
    }

    private static double flatDistance(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    // ---- 공격 ----

    private void tryAttack(long now) {
        if (now < readyAt || target == null || target.dead || !target.online()) return;
        Location me = location(), it = target.location();
        if (me.getWorld() != it.getWorld() || Math.abs(me.getY() - it.getY()) > REACH_Y) return;
        double dist = flatDistance(me, it);
        List<Attack> all = def.attacks();
        for (int i = 0; i < all.size(); i++) {
            Attack a = all.get((next + i) % all.size());
            if (dist > a.start()) continue;
            if (dist > BLIND && !body.hasLineOfSight(target.entity())) return;
            next = (next + i + 1) % all.size();
            repeatLeft = a.repeat();
            int windup = enraged ? Math.max(BOSS_MIN_WINDUP, (int) (a.windup() * ENRAGE_WINDUP)) : a.windup();
            beginCast(a, now, windup);
            return;
        }
    }

    /** 멈춰서 느낌표와 바닥 범위를 보여준다. 방향과 위치는 이때 정해진다. */
    private void beginCast(Attack a, long now, int windup) {
        cast = a;
        castAt = now;
        hitAt = now + windup;
        halt();
        body.setVelocity(new Vector(0, Math.min(0, body.getVelocity().getY()), 0));
        Location me = location(), it = target.location();
        yaw = (float) Math.toDegrees(Math.atan2(me.getX() - it.getX(), it.getZ() - me.getZ()));
        face();
        spots.clear();
        if (a.shape() == Attack.Shape.BLAST) pickSpots(a, me, it);
        body.setAggressive(true);
        if (body instanceof Spellcaster s) s.setSpell(Spellcaster.Spell.FANGS);
        showMark(def.boss() || a.shape() == Attack.Shape.SLAM);
        a.telegraph(origin(), spots, 0);
    }

    /** 첫 원은 대상 발밑. 나머지는 같은 팀의 다른 사람, 그다음은 대상 주변. */
    private void pickSpots(Attack a, Location me, Location it) {
        spots.add(ground(it));
        for (Fighter f : Combat.fighters()) {
            if (spots.size() >= a.count()) return;
            if (f == target || f.dead || !f.online() || f.side() != target.side()) continue;
            Location l = f.location();
            if (l.getWorld() == me.getWorld() && flatDistance(l, me) <= a.start() + 3) spots.add(ground(l));
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        while (spots.size() < a.count()) {
            double t = r.nextDouble(2 * Math.PI), d = r.nextDouble(a.range() * 1.3, a.range() * 2.6);
            Location l = it.clone().add(Math.cos(t) * d, 0, Math.sin(t) * d);
            l.setY(spots.getFirst().getY());
            spots.add(l);
        }
    }

    private void face() {
        body.setRotation(yaw, 0);
        body.setBodyYaw(yaw);
    }

    /** 공격 기준점. 발밑 바닥이고, 방향은 예고할 때 정한 방향. */
    private Location origin() {
        Location o = ground(location());
        o.setYaw(yaw);
        o.setPitch(0);
        return o;
    }

    private static Location ground(Location l) {
        Block b = l.getBlock();
        for (int i = 0; i < 5 && b.isPassable(); i++) b = b.getRelative(BlockFace.DOWN);
        Location g = l.clone();
        if (!b.isPassable()) g.setY(b.getBoundingBox().getMaxY());
        return g;
    }

    private void castTick(long now) {
        if (now == castAt + 1) face();
        if (now < hitAt) {
            if ((now - castAt) % 5 == 0) cast.telegraph(origin(), spots, (now - castAt) / (double) (hitAt - castAt));
            return;
        }
        clearMark();
        face();
        Attack a = cast;
        Location o = origin();
        body.swingMainHand();
        a.impact(o, spots);
        Fx.sound(a.shape() == Attack.Shape.BLAST ? spots.getFirst() : o, sound(a), def.boss() ? 0.9 : 0.5, def.boss() ? 0.75 : 1);
        if (a.shape() == Attack.Shape.DASH) {
            dashing = true;
            dashTicks = 0;
            dashFrom = o;
            dashPrev = null;
            dashHit.clear();
            return;
        }
        for (Combatant c : a.targets(this, o, spots)) hit(c, a);
        if (!dead) endCast(now);
    }

    private static Sound sound(Attack a) {
        return switch (a.shape()) {
            case SECTOR -> Sound.ENTITY_PLAYER_ATTACK_SWEEP;
            case LINE -> a.range() > 8 ? Sound.ENTITY_ARROW_SHOOT : Sound.ITEM_SPEAR_ATTACK;
            case CROSS -> Sound.ENTITY_BLAZE_SHOOT;
            case SLAM, DONUT -> Sound.ITEM_MACE_SMASH_GROUND;
            case BLAST -> Sound.ENTITY_GENERIC_EXPLODE;
            case DASH -> Sound.ITEM_SPEAR_LUNGE_1;
        };
    }

    private void dashTick(long now) {
        Location p = location();
        for (Combatant c : Combat.circle(this, p, cast.size() / 2)) if (dashHit.add(c)) hit(c, cast);
        if (dead) return;
        boolean blocked = dashPrev != null && dashTicks > 2 && flatDistance(p, dashPrev) < 0.15;
        if (blocked || flatDistance(p, dashFrom) >= cast.range() || ++dashTicks > cast.range() / DASH_SPEED + 6) {
            dashing = false;
            body.setVelocity(new Vector(0, 0, 0));
            endCast(now);
            return;
        }
        dashPrev = p;
        body.setVelocity(Combat.flat(origin()).multiply(DASH_SPEED).setY(-0.1));
        if (dashTicks % 2 == 0) Fx.burst(p.add(0, 0.3, 0), Particle.CLOUD, 2, 0.2);
    }

    private void hit(Combatant c, Attack a) {
        if (dead || c.side() == MOB_SIDE || (team != null && c.side() != team)) return;
        DamageInfo d = new DamageInfo(this, c, DamageInfo.Kind.ATTACK, damage * a.mult()).element(a.element());
        if (Combat.deal(d) <= 0 || c.dead) return;
        if (a.status() != null) c.inflict(this, a.status(), a.seconds(), a.stacks());
        if (a.push() > 0) c.knockback(location(), a.push());
    }

    private void endCast(long now) {
        Attack a = cast;
        if (repeatLeft > 0 && target != null && !target.dead && target.online()
                && target.location().getWorld() == body.getWorld() && flatDistance(location(), target.location()) <= a.start() + 2) {
            repeatLeft--;
            beginCast(a, now, REPEAT_WINDUP);
            return;
        }
        double wait = a.cooldown() * ThreadLocalRandom.current().nextDouble(0.8, 1.3) * (enraged ? ENRAGE_COOLDOWN : 1);
        stopCast(now, (int) wait);
    }

    private void stopCast(long now, int wait) {
        if (cast == null) return;
        cast = null;
        dashing = false;
        clearMark();
        readyAt = now + wait;
        body.setAggressive(false);
        if (body instanceof Spellcaster s) s.setSpell(Spellcaster.Spell.NONE);
    }
}
