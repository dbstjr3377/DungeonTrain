package io.github.dbstjr3377.dungeontrain.core;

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
        long until;
    }

    private record Active(Object owner, Effect effect) {}

    public final UUID uuid;
    public final String name;
    public int team;
    public int money;

    /** 칸 수는 설정값. 빈 칸은 null. */
    public final ItemInstance[] weapons;
    public final ItemInstance[] accessories;
    /** 장착하지 않은 아이템. 효과 없음. */
    public final List<ItemInstance> bag = new ArrayList<>();
    public final List<AugmentDef> augments = new ArrayList<>();
    /** 식당, 석상 등으로 얻은 영구 스탯. */
    public final Map<Stat, Double> permanent = new java.util.EnumMap<>(Stat.class);

    /** 들고 있는 무기 칸. */
    public int activeWeapon;
    public long attackReadyAt;
    public int attackCount;
    private final Map<UUID, Long> skillReadyAt = new HashMap<>();

    private final List<Active> active = new ArrayList<>();
    private final Map<String, Buff> buffs = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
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

    @Override public double defense() { return stat(Stat.DEFENSE); }

    @Override public double tenacity() { return stat(Stat.TENACITY); }

    @Override public double baseDamage() {
        ItemInstance w = weapon();
        return w == null ? 10 : ((WeaponDef) w.def).damage * w.levelMult();
    }

    public ItemInstance weapon() { return weapons[Math.min(activeWeapon, weapons.length - 1)]; }

    public double stat(Stat s) { return sheet.get(s); }

    // ---- 장비 ----

    /** 빈 칸이 있으면 장착하고 없으면 가방에 넣는다. 장착했으면 true. */
    public boolean obtain(ItemInstance item) {
        ItemInstance[] slots = item.def.isWeapon() ? weapons : accessories;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) {
                slots[i] = item;
                refresh();
                return true;
            }
        }
        bag.add(item);
        onChanged.run();
        return false;
    }

    /** 가방의 아이템을 칸에 끼운다. 원래 있던 것은 가방으로 간다. */
    public void equipFromBag(ItemInstance item, int slot) {
        ItemInstance[] slots = item.def.isWeapon() ? weapons : accessories;
        if (slot < 0 || slot >= slots.length || !bag.remove(item)) return;
        if (slots[slot] != null) bag.add(slots[slot]);
        slots[slot] = item;
        refresh();
    }

    /** 장착 칸과 가방 어디에 있든 없앤다. */
    public boolean remove(ItemInstance item) {
        boolean r = bag.remove(item);
        for (ItemInstance[] slots : List.of(weapons, accessories))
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
        for (AugmentDef a : augments) if (a.effect != null) want.put(a.id, a.effect);
        for (Active a : List.copyOf(active)) {
            if (want.remove(a.owner) == null) {
                active.remove(a);
                a.effect.onUnequip(this);
            }
        }
        want.forEach((owner, s) -> {
            Effect e = s.get();
            active.add(new Active(owner, e));
            e.onEquip(this);
        });
        recalc();
        onChanged.run();
    }

    /** 판이 끝나 이 Fighter를 버릴 때 부른다. 효과가 바꿔 둔 것(몸 크기 등)을 되돌린다. */
    public void dispose() {
        for (Active a : List.copyOf(active)) a.effect.onUnequip(this);
        active.clear();
        if (online()) io.github.dbstjr3377.dungeontrain.augments.AugmentsB.resetSize(player());
    }

    public void fire(Consumer<Effect> c) {
        for (Active a : List.copyOf(active)) c.accept(a.effect);
    }

    /** 스탯을 다시 계산한다. 2틱마다 자동으로 불린다. */
    public void recalc() {
        StatSheet s = new StatSheet();
        s.addAll(permanent, 1);
        ItemInstance w = weapon();
        if (w != null) s.addAll(w.stats(), 1);
        for (ItemInstance a : accessories) if (a != null) s.addAll(a.stats(), 1);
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
        if (b.until <= Combat.now()) b.stacks = 0;
        b.stat = stat;
        b.value = valuePerStack;
        b.stacks = Math.min(maxStacks, b.stacks + 1);
        b.until = Combat.now() + Math.round(seconds * 20);
    }

    public int buffStacks(String key) {
        Buff b = buffs.get(key);
        return b != null && b.until > Combat.now() ? b.stacks : 0;
    }

    public void clearBuff(String key) { buffs.remove(key); }

    /** 전투가 끝날 때 임시 버프, 쿨타임, 상태이상, 보호막을 지운다. */
    public void clearTemporary() {
        buffs.clear();
        cooldowns.clear();
        skillReadyAt.clear();
        clearStatuses();
        shield = 0;
        recalc();
    }

    /** 준비됐으면 true를 돌려주고 쿨타임을 시작한다. key는 "아이템id"처럼 겹치지 않게. */
    public boolean ready(String key, double seconds) {
        if (cooldowns.getOrDefault(key, 0L) > Combat.now()) return false;
        cooldowns.put(key, Combat.now() + Math.round(seconds * 20));
        return true;
    }

    // ---- 공격과 스킬 ----

    public long attackCooldownTicks(WeaponDef w) {
        return Math.max(3, Math.round(w.cooldownSeconds * 20 * 100 / (100 + Math.max(-60, stat(Stat.ATTACK_SPEED)))));
    }

    /** 남은 스킬 쿨타임(틱). 무기마다 따로 돈다. */
    public long skillCooldownLeft(ItemInstance w) {
        return Math.max(0, skillReadyAt.getOrDefault(w.uid, 0L) - Combat.now());
    }

    /** 든 무기의 스킬을 쓴다. 쿨타임이거나 스킬이 없으면 false. */
    public boolean castSkill() {
        ItemInstance w = weapon();
        if (dead || w == null || has(Status.STUN)) return false;
        Skill s = ((WeaponDef) w.def).skill;
        if (s == null || skillCooldownLeft(w) > 0) return false;
        skillReadyAt.put(w.uid, Combat.now() + Math.round(s.cooldownSeconds() * 20 * 100 / (100 + Math.max(0, stat(Stat.HASTE)))));
        s.cast().accept(this);
        fire(e -> e.onSkill(this));
        return true;
    }

    /** 스킬 쿨타임을 줄인다. */
    public void reduceSkillCooldown(double seconds) {
        skillReadyAt.replaceAll((k, v) -> v - Math.round(seconds * 20));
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
