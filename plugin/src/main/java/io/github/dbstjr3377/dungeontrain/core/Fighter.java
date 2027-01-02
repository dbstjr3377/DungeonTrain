package io.github.dbstjr3377.dungeontrain.core;

import java.util.function.LongUnaryOperator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** 게임에 참가한 플레이어. */
public final class Fighter extends Combatant {
    private static final class Buff {
        Stat stat;
        double value;
        int stacks;
        int maxStacks;
        long until;
        long total;
    }

    /** 화면에 보일 버프. left와 total은 남은 시간과 전체 시간(틱). */
    public record BuffView(String key, Stat stat, double value, int stacks, int maxStacks, long left, long total) {}

    /** 화면에 보일 장신구와 증강의 자체 재사용 대기시간(틱). */
    public record CooldownView(String key, long left, long total) {}

    /** owner는 아이템 uid나 증강 id, id는 기록에 남길 이름. */
    private record Active(Object owner, String id, Effect effect) {}

    public final UUID uuid;
    public final String name;
    public int team;
    public int money;

    /** 칸 수는 설정값. 빈 칸은 null. */
    public final ItemInstance[] weapons;
    public final ItemInstance[] accessories;
    /** 보조무기 칸. 하나뿐이다. */
    public final ItemInstance[] offhand = new ItemInstance[1];
    /** 얻은 아이템을 다루는 방식. 프로토타입 두 갈래이고 config.yml의 game.storage로 고른다. */
    public enum Storage {
        /** 바닥에 떨어진다. 보관은 예비 무기 1개만. */
        DROP,
        /** 바로 장착하고, 칸이 없으면 무기와 장신구가 함께 쓰는 예비칸에 넣는다. */
        RESERVE
    }

    /** 아이템을 얻은 결과. */
    public enum Got { EQUIPPED, STORED, DROPPED, NO_ROOM }

    public Storage storage = Storage.DROP;
    /** 예비칸 수(RESERVE). */
    public int reserveSlots = 16;
    /** 바닥에 떨어뜨리는 일. 게임 쪽에서 정한다. */
    public Consumer<ItemInstance> onDrop = i -> {};
    /** 예비칸. 장착하지 않은 아이템이고 효과가 없다. */
    public final List<ItemInstance> bag = new ArrayList<>();
    public final List<AugmentDef> augments = new ArrayList<>();
    /** 식당, 석상 등으로 얻은 영구 스탯. */
    public final Map<Stat, Double> permanent = new java.util.EnumMap<>(Stat.class);

    /** 들고 있는 무기 칸. */
    public int activeWeapon;
    public long attackReadyAt;
    public int attackCount;
    private final Map<String, Long> skillReadyAt = new HashMap<>();
    /** 지금 스킬을 쓰는 무기. 보조무기 스킬은 들고 있지 않은 무기의 피해로 나간다. */
    private ItemInstance casting;
    /** 마지막으로 쓴 스킬과 그 무기. onSkill에서 어떤 스킬인지 볼 때 쓴다. */
    public Skill lastSkill;
    public ItemInstance lastSkillWeapon;

    private final List<Active> active = new ArrayList<>();
    private final Map<String, Buff> buffs = new java.util.LinkedHashMap<>();
    /** 다시 쓸 수 있는 때와 전체 시간(틱). */
    private record Cooldown(long until, long total) {}

    private final Map<String, Cooldown> cooldowns = new java.util.LinkedHashMap<>();
    private StatSheet sheet = new StatSheet();
    private double lastMaxHp = Stat.MAX_HP.base;

    /** 게임 쪽에서 정한다. 죽었을 때 불린다. */
    public Consumer<DamageInfo> onDeath = d -> {};
    /** 장비, 돈이 바뀌면 불린다(화면 갱신). */
    public Runnable onChanged = () -> {};

    public Fighter(Player p, int team, int weaponSlots, int accessorySlots) {
        this.uuid = p.getUniqueId();
        this.name = p.getName();
        this.team = team;
        this.weapons = new ItemInstance[weaponSlots];
        this.accessories = new ItemInstance[accessorySlots];
        this.hp = lastMaxHp;
    }

    public Player player() { return Bukkit.getPlayer(uuid); }

    public boolean online() { return player() != null; }

    @Override public Player entity() { return player(); }

    @Override public int side() { return team; }

    @Override public double maxHp() { return lastMaxHp; }

    @Override protected boolean sturdy() { return true; }

    @Override protected String markOrigin() { return uuid + "/" + (skillWeapon() == null ? "" : skillWeapon().def.id); }

    /** 위력으로 곱해지는 값. 화상에 걸려 있으면 위력이 15 줄어든다. */
    public double powerMult() { return powerMult(1); }

    /** 위력의 영향을 scale배로 받는 피해의 배율. 화상으로 줄어든 위력도 같이 커진다. */
    public double powerMult(double scale) { return Math.max(0, 100 + scale * (stat(Stat.POWER) - (has(Status.BURN) ? Status.BURN_POWER : 0))) / 100; }

    @Override public double defense() { return stat(Stat.DEFENSE); }

    @Override public double tenacity() { return stat(Stat.TENACITY); }

    @Override public double baseDamage() {
        ItemInstance w = skillWeapon();
        return w == null ? 3.5 : ((WeaponDef) w.def).damage * w.levelMult();
    }

    /** 피해를 계산할 무기. 스킬을 쓰는 동안은 그 스킬의 무기, 아니면 든 무기. */
    public ItemInstance skillWeapon() { return casting != null ? casting : weapon(); }

    /** r을 하는 동안 w의 피해와 속성을 쓴다. 나중에 나가는 스킬 타격도 이것으로 감싼다. */
    public void withWeapon(ItemInstance w, Runnable r) {
        ItemInstance before = casting;
        casting = w;
        try { r.run(); } finally { casting = before; }
    }

    public ItemInstance weapon() { return weapons[Math.min(activeWeapon, weapons.length - 1)]; }

    public double stat(Stat s) { return sheet.get(s); }

    // ---- 장비 ----

    /** 이 아이템이 들어가는 칸들. */
    public ItemInstance[] slotsFor(ItemDef d) { return d.isWeapon() ? weapons : d instanceof OffhandDef ? offhand : accessories; }

    /** 지금 예비칸에 하나 더 넣을 수 있는지. */
    public boolean canStore(ItemDef d) {
        return storage == Storage.RESERVE ? bag.size() < reserveSlots : d.isWeapon() && bag.isEmpty();
    }

    /** 보상으로 아이템을 얻는다. DROP이면 바닥에 떨어진다. 무기가 하나도 없을 때 얻은 무기만 바로 든다. */
    public Got obtain(ItemInstance item) {
        boolean unarmed = item.def.isWeapon() && java.util.Arrays.stream(weapons).allMatch(java.util.Objects::isNull);
        Got got = storage == Storage.RESERVE || unarmed ? take(item) : Got.NO_ROOM;
        if (got != Got.NO_ROOM) return got;
        onDrop.accept(item);
        return Got.DROPPED;
    }

    /** 빈 칸에 장착하고, 없으면 예비칸에 넣는다. 둘 다 없으면 NO_ROOM이고 아무것도 바뀌지 않는다. */
    public Got take(ItemInstance item) {
        ItemInstance[] slots = slotsFor(item.def);
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) {
                slots[i] = item;
                refresh();
                return Got.EQUIPPED;
            }
        }
        if (!canStore(item.def)) return Got.NO_ROOM;
        bag.add(item);
        onChanged.run();
        return Got.STORED;
    }

    /** 가진 아이템 old가 있던 자리(장착 칸이나 예비칸)에 now를 넣는다. old는 돌려받은 쪽이 챙긴다. old가 없으면 false. */
    public boolean swap(ItemInstance old, ItemInstance now) {
        if (old == null) return false;
        ItemInstance[] slots = slotsFor(old.def);
        int slot = java.util.Arrays.asList(slots).indexOf(old), spare = bag.indexOf(old);
        if (slot >= 0) slots[slot] = now;
        else if (spare >= 0) bag.set(spare, now);
        else return false;
        refresh();
        return true;
    }

    /** 예비칸의 아이템을 칸에 끼운다. 원래 있던 것은 예비칸으로 간다. */
    public void equipFromBag(ItemInstance item, int slot) {
        ItemInstance[] slots = slotsFor(item.def);
        if (slot < 0 || slot >= slots.length || !bag.remove(item)) return;
        if (slots[slot] != null) bag.add(slots[slot]);
        slots[slot] = item;
        refresh();
    }

    /** 장착 칸과 예비칸 어디에 있든 없앤다. */
    public boolean remove(ItemInstance item) {
        boolean r = bag.remove(item);
        for (ItemInstance[] slots : List.of(weapons, accessories, offhand))
            for (int i = 0; i < slots.length; i++)
                if (slots[i] == item) { slots[i] = null; r = true; }
        refresh();
        return r;
    }

    public void addAugment(AugmentDef a) {
        augments.add(a);
        refresh();
    }

    public void addPermanent(Stat s, double v) {
        permanent.merge(s, v, Double::sum);
        refresh();
    }

    public List<ItemInstance> equipped() {
        List<ItemInstance> l = new ArrayList<>();
        for (ItemInstance i : weapons) if (i != null) l.add(i);
        for (ItemInstance i : accessories) if (i != null) l.add(i);
        if (offhand[0] != null) l.add(offhand[0]);
        return l;
    }

    public List<ItemInstance> allItems() {
        List<ItemInstance> l = equipped();
        l.addAll(bag);
        return l;
    }

    public boolean owns(ItemDef def) { return allItems().stream().anyMatch(i -> i.def == def); }

    /** 장착한 아이템과 증강 중 이 태그를 가진 개수. 무기는 두 칸 모두 센다. */
    public int countTag(Tag t) {
        int n = 0;
        for (ItemInstance i : equipped()) if (i.def.tags.contains(t)) n++;
        for (AugmentDef a : augments) if (a.tags.contains(t)) n++;
        return n;
    }

    public void addMoney(int base) {
        money += (int) Math.round(base * (1 + stat(Stat.GOLD_GAIN) / 100));
        onChanged.run();
    }

    public boolean spend(int cost) {
        if (money < cost) return false;
        money -= cost;
        onChanged.run();
        return true;
    }

    /** 장비가 바뀐 뒤 부른다. 켜져 있어야 할 효과만 남기고 스탯을 다시 계산한다. */
    public void refresh() {
        Map<Object, java.util.function.Supplier<Effect>> want = new java.util.LinkedHashMap<>();
        ItemInstance w = weapon();
        if (w != null && w.def.effect != null) want.put(w.uid, w.def.effect);
        for (ItemInstance a : accessories) if (a != null && a.def.effect != null) want.put(a.uid, a.def.effect);
        if (offhand[0] != null && offhand[0].def.effect != null) want.put(offhand[0].uid, offhand[0].def.effect);
        for (AugmentDef a : augments) if (a.effect != null) want.put(a.id, a.effect);
        for (Active a : List.copyOf(active)) {
            if (want.remove(a.owner) == null) {
                active.remove(a);
                a.effect.onUnequip(this);
            }
        }
        want.forEach((owner, s) -> {
            Effect e = s.get();
            active.add(new Active(owner, sourceId(owner), e));
            e.onEquip(this);
        });
        recalc();
        onChanged.run();
    }

    private String sourceId(Object owner) {
        for (ItemInstance i : equipped()) if (i.uid.equals(owner)) return i.def.id;
        return owner.toString();
    }

    /** 판이 끝나 이 Fighter를 버릴 때 부른다. 효과가 바꿔 둔 것(몸 크기 등)을 되돌린다. */
    public void dispose() {
        for (Active a : List.copyOf(active)) a.effect.onUnequip(this);
        active.clear();
        if (online()) io.github.dbstjr3377.dungeontrain.augments.AugmentsB.resetSize(player());
    }

    public void fire(Consumer<Effect> c) {
        for (Active a : List.copyOf(active)) Trace.with(a.id, () -> c.accept(a.effect));
    }

    /** 스탯을 다시 계산한다. 2틱마다 자동으로 불린다. */
    public void recalc() {
        StatSheet s = new StatSheet();
        s.addAll(permanent, 1);
        ItemInstance w = weapon();
        if (w != null) s.addAll(w.stats(), 1);
        for (ItemInstance a : accessories) if (a != null) s.addAll(a.stats(), 1);
        if (offhand[0] != null) s.addAll(offhand[0].stats(), 1);
        for (AugmentDef a : augments) s.addAll(a.stats, 1);
        long now = Combat.now();
        buffs.values().removeIf(b -> b.until <= now);
        for (Buff b : buffs.values()) if (b.stat != null) s.add(b.stat, b.value * b.stacks);
        for (Active a : active) a.effect.stats(this, s);
        sheet = s;
        double max = Math.max(1, s.get(Stat.MAX_HP) * (1 + s.get(Stat.MAX_HP_PCT) / 100));
        if (max != lastMaxHp) {
            double diff = max - lastMaxHp;
            lastMaxHp = max;
            if (!dead) hp = diff > 0 ? hp + diff : Math.max(1, Math.min(hp, max));
        }
    }

    // ---- 버프와 쿨타임 ----

    /** 같은 key를 다시 걸면 중첩이 늘고 시간이 갱신된다. stat이 null이면 중첩만 센다. */
    public void buff(String key, Stat stat, double valuePerStack, double seconds, int maxStacks) {
        Buff b = buffs.computeIfAbsent(key, k -> new Buff());
        if (b.until <= Combat.now()) {
            b.stacks = 0;
            buffs.remove(key); // 다시 걸리면 맨 뒤로 보낸다
            buffs.put(key, b);
        }
        b.stat = stat;
        b.value = valuePerStack;
        b.stacks = Math.min(maxStacks, b.stacks + 1);
        b.maxStacks = maxStacks;
        b.total = Math.max(1, Math.round(seconds * 20));
        b.until = Combat.now() + b.total;
    }

    /** 걸려 있는 버프. 먼저 걸린 것부터. */
    public List<BuffView> buffs() {
        long now = Combat.now();
        List<BuffView> l = new ArrayList<>();
        buffs.forEach((k, b) -> {
            if (b.until > now) l.add(new BuffView(k, b.stat, b.value * b.stacks, b.stacks, b.maxStacks, b.until - now, b.total));
        });
        return l;
    }

    public int buffStacks(String key) {
        Buff b = buffs.get(key);
        return b != null && b.until > Combat.now() ? b.stacks : 0;
    }

    public void clearBuff(String key) { buffs.remove(key); }

    /** 전투가 끝날 때 임시 버프, 쿨타임, 상태이상, 보호막을 지운다. */
    public void clearTemporary() {
        primed = null;
        recast = null;
        stance = null;
        buffs.clear();
        cooldowns.clear();
        skillReadyAt.clear();
        clearStatuses();
        shield = 0;
        recalc();
    }

    /** 준비됐으면 true를 돌려주고 쿨타임을 시작한다. key는 "아이템id"처럼 겹치지 않게. */
    public boolean ready(String key, double seconds) {
        Cooldown c = cooldowns.get(key);
        if (c != null && c.until > Combat.now()) return false;
        long total = Math.round(seconds * 20);
        cooldowns.put(key, new Cooldown(Combat.now() + total, total));
        return true;
    }

    /** 돌고 있는 자체 쿨타임. 한 번 휘두를 때 겹쳐 발동하지 않게 막는 아주 짧은 것(0.5초 미만)은 뺀다. */
    public List<CooldownView> cooldowns() {
        long now = Combat.now();
        List<CooldownView> l = new ArrayList<>();
        cooldowns.forEach((k, c) -> { if (c.until > now && c.total >= 10) l.add(new CooldownView(k, c.until - now, c.total)); });
        return l;
    }

    // ---- 공격과 스킬 ----

    public long attackCooldownTicks(WeaponDef w) {
        return Math.max(3, Math.round(w.cooldownSeconds * 20 * 100 / (100 + Math.max(-60, stat(Stat.ATTACK_SPEED)))));
    }

    private static String skillId(ItemInstance w, Skill s) { return w.uid + "/" + s.key(); }

    /** 남은 스킬 쿨타임(틱). 무기와 스킬마다 따로 돈다. */
    public long skillCooldownLeft(ItemInstance w, Skill s) {
        return Math.max(0, skillReadyAt.getOrDefault(skillId(w, s), 0L) - Combat.now());
    }

    /** 스킬의 전체 쿨타임(틱). 스킬 가속 반영. */
    public long skillCooldownTotal(Skill s) {
        return Math.max(1, Math.round(s.cooldownSeconds() * 20 * 100 / (100 + Math.max(0, stat(Stat.HASTE)))));
    }

    /** 들지 않은 주무기. 그 스킬은 무기를 바꿔 들어야 쓸 수 있다. 없으면 null. */
    public ItemInstance offWeapon() {
        ItemInstance held = weapon();
        for (ItemInstance w : weapons) if (w != null && w != held) return w;
        return null;
    }

    /** 든 무기에서 이 키의 스킬을 쓴다. 없거나 쿨타임이면 false. */
    public boolean castSkill(Skill.Key key) {
        ItemInstance w = weapon();
        if (key == Skill.Key.RMB && (strike(true) || castAgain())) return true;
        return w != null && cast(w, w, ((WeaponDef) w.def).skill(key));
    }

    /** 든 무기의 기본 스킬을 쓴다. */
    public boolean castSkill() { return castSkill(Skill.Key.RMB); }

    /** 보조무기 스킬을 쓴다. */
    public boolean castOffhand() {
        ItemInstance o = offhand[0];
        return o != null && weapon() != null && cast(o, weapon(), ((OffhandDef) o.def).skill);
    }

    /** owner는 스킬이 붙은 아이템(쿨타임), w는 피해를 계산할 주무기. */
    private boolean cast(ItemInstance owner, ItemInstance w, Skill s) {
        if (dead || s == null || has(Status.STUN) || skillCooldownLeft(owner, s) > 0 || !s.usable().test(this)) return false;
        if (inStance() && stance.queued != null) return false;
        Act a = act();
        if (a != null) { // 베는 중에는 아무 스킬도 못 쓰고, 후딜레이는 끊는다
            if (Combat.now() < a.cancelAt) return false;
            act = null;
            attackReadyAt = Math.min(attackReadyAt, Combat.now() + attackCooldownTicks((WeaponDef) w.def));
        }
        skillReadyAt.put(skillId(owner, s), Combat.now() + skillCooldownTotal(s));
        lastSkill = s;
        lastSkillWeapon = w;
        Stance before = stance;
        withWeapon(w, () -> {
            Trace.with(owner.def.id + ":" + s.name(), () -> s.cast().accept(this));
            if (stance == before) fire(e -> e.onSkill(this)); // 자세를 잡는 스킬은 그 기술이 나갈 때 한 번만 친다
        });
        return true;
    }

    // ---- 자세 ----

    /** 스킬로 잡은 자세. 시간 안에 좌클릭이나 우클릭을 누르면 공격이나 스킬 대신 그 기술이 나간다. */
    private static final class Stance {
        final ItemInstance weapon;
        final Skill attack, use;
        final double speed;
        final long start = Combat.now(), readyAt, until;
        Skill queued;

        Stance(ItemInstance weapon, double speed, Skill attack, Skill use, long readyAt, long until) {
            this.speed = speed;
            this.weapon = weapon;
            this.attack = attack;
            this.use = use;
            this.readyAt = readyAt;
            this.until = until;
        }
    }

    private Stance stance;
    private static final String STANCE_BUFF = "stance";
    /** 칼을 넣는 동작의 배율. 자세를 잡은 뒤의 기술에는 걸리지 않는다. */
    private static final double DRAW_SPEED = 2;
    /** 자세를 잡은 동안의 이동 속도. 55% 둔화. */
    private static final double STANCE_SPEED = 0.45;

    /** 자세를 잡고 타격이 나갈 때까지의 최소 시간과 동작 하나의 최소 길이(0.5초). 상대가 보고 반응할 수 있게 한다. */
    private static final int REACT_TICKS = 10;

    /** 공격 속도만큼 빨라지는 동작의 배율. */
    private double actRate() { return 1 + Math.max(0, stat(Stat.ATTACK_SPEED)) / 100; }

    /** 든 무기로 자세를 잡는다. draw초 동안은 자세를 잡는 중이라 눌러 둔 기술이 그 뒤에 나간다. draw는 공격 속도만큼 짧아진다. */
    public void takeStance(double draw, double hold, Skill attack, Skill use) {
        double speed = actRate() * DRAW_SPEED;
        long ready = Combat.now() + Math.round(draw * 20 / speed);
        stance = new Stance(skillWeapon(), speed, attack, use, ready, ready + Math.round(hold * 20));
        buff(STANCE_BUFF, null, 0, draw / speed + hold, 1);
    }

    /** 자세를 잡는 동작의 배율. 자세가 아니면 1. */
    public double stanceSpeed() { return inStance() ? stance.speed : 1; }

    /** 자세를 잡고 있는지. 기절하거나, 무기를 바꾸거나, 시간이 지나면 풀린다. */
    public boolean inStance() {
        if (stance == null) return false;
        if (!dead && !has(Status.STUN) && weapon() == stance.weapon && (stance.queued != null || Combat.now() < stance.until)) return true;
        endStance();
        return false;
    }

    /** 자세에서 기술을 쓴다. use면 우클릭, 아니면 좌클릭. 자세가 아니면 false. */
    public boolean strike(boolean use) {
        if (!inStance()) return false;
        if (stance.queued == null) stance.queued = use ? stance.use : stance.attack;
        tickStance();
        return true;
    }

    void tickStance() {
        if (!inStance() || stance.queued == null || Combat.now() < stance.readyAt) return;
        Skill s = stance.queued;
        ItemInstance w = stance.weapon;
        earliestHit = stance.start + REACT_TICKS;
        endStance();
        lastSkill = s;
        lastSkillWeapon = w;
        withWeapon(w, () -> {
            Trace.with(w.def.id + ":" + s.name(), () -> s.cast().accept(this));
            fire(e -> e.onSkill(this));
        });
    }

    // ---- 동작 ----

    /**
     * 몸을 쓰는 긴 공격. 끝날 때까지 제 발로 움직이거나 뛰지 못한다. cancelAt까지는 끊을 수 없고, 그 뒤 end까지의 후딜레이는
     * 평타, 스킬, 무기 교체 어느 것으로든 끊긴다.
     * clip은 모션 이름. 시각은 모두 틱. speed는 모션을 몇 배로 빨리 보여줄지다.
     */
    public record Act(ItemInstance weapon, String clip, double speed, long start, long cancelAt, long end) {
        /** 지금 보여줄 모션의 장면 번호. */
        public int frame() { return (int) ((Combat.now() - start) * speed); }
    }

    private Act act;
    /** 자세에서 나온 기술의 타격이 이 틱보다 먼저 나가지 않는다. */
    private long earliestHit;

    /**
     * 지금 스킬을 쓰는 무기로 동작을 시작한다. 틱 수는 공격 속도만큼 짧아진다.
     * 자세를 잡은 지 0.5초가 안 됐으면 타격이 그때까지 늦어지도록 느리게 움직인다.
     * @return 타격이 나갈 때까지의 틱
     */
    public int act(String clip, int hitAfter, int cancelAfter, int length) {
        long now = Combat.now();
        double speed = Math.min(actRate(), (double) length / REACT_TICKS);
        int hit = Math.max((int) Math.round(hitAfter / speed), (int) (earliestHit - now));
        speed = Math.min(speed, (double) hitAfter / hit);
        begin(clip, speed, cancelAfter, length);
        return hit;
    }

    /** act와 같지만 공격 속도와 상관없이 늘 같은 빠르기다. 뛰어오르는 시간처럼 줄일 수 없는 것과 맞물린 동작에 쓴다. */
    public Act actFixed(String clip, int cancelAfter, int length) {
        begin(clip, 1, cancelAfter, length);
        return act;
    }

    /** 하던 동작을 끝내고 후딜레이로 넘어간다. locked틱이 지나면 끊을 수 있다. */
    public void recover(String clip, int locked, int length) {
        act = null;
        attackReadyAt = Combat.now();
        begin(clip, 1, locked, length);
    }

    /** 끊을 수 있게 된 후딜레이를 끊는다. */
    public void cutRecovery() { if (act != null && Combat.now() >= act.cancelAt) act = null; }

    /** 다음 평타에 기술을 담아 둔 무기. 그 무기로 평타를 칠 때까지 남는다. */
    private ItemInstance primed;

    /** 마지막으로 담은 시각. 그때 칼이 잠깐 깜빡인다(WeaponDef.blink). */
    public long primedAt = -100;

    public void prime() {
        primed = skillWeapon();
        primedAt = Combat.now();
    }

    public boolean primed(ItemInstance w) { return primed != null && primed == w; }

    /** 담아 둔 것을 쓴다. 담아 둔 것이 없으면 false. */
    public boolean spendPrimed() {
        if (!primed(skillWeapon())) return false;
        primed = null;
        return true;
    }

    /** 기본 스킬을 한 번 더 눌러 쓰는 뒷부분. from부터 until까지 그 무기를 들고 있으면 쿨타임과 상관없이 나간다. */
    private record Recast(ItemInstance weapon, Skill skill, long from, long until) {}

    private Recast recast;

    /** after틱 뒤부터 window틱 동안 기본 스킬 키를 다시 누르면 next가 나가게 한다. */
    public void allowRecast(Skill next, int after, int window) {
        long from = Combat.now() + after;
        recast = new Recast(skillWeapon(), next, from, from + window);
    }

    /** 지금 기본 스킬 키를 누르면 이어지는 기술이 나가는지. */
    public boolean canRecast() {
        long now = Combat.now();
        return recast != null && !dead && now >= recast.from && now < recast.until && weapon() == recast.weapon;
    }

    private boolean castAgain() {
        if (!canRecast() || has(Status.STUN) || lockedTicks() > 0) return false;
        Recast r = recast;
        recast = null;
        act = null;
        lastSkill = r.skill;
        lastSkillWeapon = r.weapon;
        withWeapon(r.weapon, () -> Trace.with(r.weapon.def.id + ":" + r.skill.name(), () -> r.skill.cast().accept(this)));
        return true;
    }

    private void begin(String clip, double speed, int cancelAfter, int length) {
        long now = Combat.now();
        act = new Act(skillWeapon(), clip, speed, now, now + Math.round(cancelAfter / speed), now + Math.round(length / speed));
        attackReadyAt = Math.max(attackReadyAt, act.cancelAt);
    }

    /** 하고 있는 동작. 죽거나 기절하거나 그 무기를 빼면 끝난다. 없으면 null. */
    public Act act() {
        if (act != null && (dead || Combat.now() >= act.end || has(Status.STUN) || !equipped().contains(act.weapon))) act = null;
        return act;
    }

    /** 끊을 수 없는 동작이 얼마나 남았는지(틱). 0이면 끊을 수 있다. 자세에서 기술을 눌러 두고 아직 안 나갔으면 길게 본다. */
    public long lockedTicks() {
        if (inStance() && stance.queued != null) return 100;
        Act a = act();
        return a == null ? 0 : Math.max(0, a.cancelAt - Combat.now());
    }

    /** 자세를 잡은 시각. 자세가 아니면 -1. */
    public long stanceStart() { return inStance() ? stance.start : -1; }

    /** 자세를 잡은 무기. 자세가 아니면 null. */
    public ItemInstance stanceWeapon() { return inStance() ? stance.weapon : null; }

    /** 동작을 하는 동안에는 후딜레이가 끝나거나 끊길 때까지 제 발로 움직이거나 뛰지 못한다. */
    public boolean rooted() { return act() != null; }

    /** 자세를 잡고 있으면 느려지고, 동작을 하는 동안에는 멈춘다. */
    public double actSpeed() { return rooted() ? 0 : inStance() ? STANCE_SPEED : 1; }

    private void endStance() {
        stance = null;
        clearBuff(STANCE_BUFF);
    }

    /** 스킬의 남은 쿨타임을 줄인다. 지금 든 주무기와 보조무기의 스킬만 줄고, 들지 않은 주무기는 그대로다. */
    public void reduceSkillCooldown(double seconds) {
        changeCooldown(left -> left - Math.round(seconds * 20));
    }

    /** 남은 쿨타임에 ratio를 곱한다. 줄어드는 범위는 reduceSkillCooldown과 같다. */
    public void scaleSkillCooldown(double ratio) {
        changeCooldown(left -> Math.round(left * ratio));
    }

    private void changeCooldown(LongUnaryOperator change) {
        long now = Combat.now();
        for (ItemInstance w : new ItemInstance[] {weapon(), offhand[0]}) {
            if (w == null) continue;
            String own = w.uid + "/";
            skillReadyAt.replaceAll((k, v) -> k.startsWith(own) && v > now ? now + change.applyAsLong(v - now) : v);
        }
    }

    // ---- 체력 ----

    private boolean inHeal;

    @Override public double heal(double amount) {
        double r = super.heal(amount * (1 + stat(Stat.HEAL_POWER) / 100));
        if (r > 0 && !inHeal) {
            inHeal = true;
            try { fire(e -> e.onHeal(this, r)); } finally { inHeal = false; }
        }
        return r;
    }

    public void revive(double ratio) {
        dead = false;
        clearStatuses();
        setHp(maxHp() * ratio);
    }

    @Override protected void die(DamageInfo last) { onDeath.accept(last); }
}
