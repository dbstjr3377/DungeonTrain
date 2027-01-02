package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.ui.Drops;
import io.github.dbstjr3377.dungeontrain.ui.Menus;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

/** 플레이어 입력(공격, 스킬), 바닐라 전투 차단, 체력 표시, 매 틱 처리. */
public final class Engine implements Listener, Combat.Listener {
    /** 클라이언트와 서버의 시간 오차로 이만큼 이른 공격은 받아 준다(틱). 다음 공격 시각은 당겨지지 않는다. */
    /** 끊을 수 없는 동작이 끝나기 전 이 안에 누른 무기 교체와 스킬은 끝나는 순간에 나간다(틱). */
    private static final int CANCEL_BUFFER = 6;
    private static final int EARLY_TICKS = 2;
    /** 그보다 더 이르면(서버 렉) 이 안에서는 버리지 않고 준비되는 순간에 나가게 미룬다. */
    private static final int QUEUE_TICKS = 6;
    /** 마지막으로 피해를 주거나 받은 뒤 이 시간 동안은 휠로 장비 칸에 닿아도 메뉴를 열지 않는다. */
    private static final int RECENT_COMBAT_TICKS = 100;

    /** 접속해 있는 참가자 한 명의 표시 상태. */
    private static final class State {
        /** 이미 보여준 번쩍임의 시각. */
        long blinked = -100;
        boolean stance, hidden;
        Puppet.Hand hand;
        final Fighter fighter;
        final Player player;
        long cooldown;
        boolean queued;
        long lastCombat = -RECENT_COMBAT_TICKS;
        long lastCast = -1;
        /** 마지막 우클릭 입력. 누르고 있으면 클라이언트가 4틱마다 다시 보낸다. */
        long lastRight = -100;
        boolean castThisPress;
        /** 동작이 끝나기 직전에 눌러 둔 무기 칸(-1이면 없음)과 스킬. */
        int wantSlot = -1;
        boolean wantCast;

        State(Fighter fighter, Player player) {
            this.fighter = fighter;
            this.player = player;
        }
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** 이번 틱에 이미 피격 연출을 한 참가자. */
    private static final Set<Fighter> HURT = new HashSet<>();

    private final JavaPlugin plugin;
    private StabHook hook;

    private Engine(JavaPlugin plugin) { this.plugin = plugin; }

    public static void start(JavaPlugin plugin) {
        Engine e = new Engine(plugin);
        try {
            e.hook = new StabHook();
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().log(Level.SEVERE, "공격 입력(STAB 패킷)을 읽을 수 없습니다. 왼클릭 공격이 되지 않습니다.", ex);
        }
        Bukkit.getPluginManager().registerEvents(e, plugin);
        Combat.addListener(e);
        Combat.addListener(new DuelBar.Hits());
        Bukkit.getScheduler().runTaskTimer(plugin, e::tick, 1, 1);
        Bukkit.getOnlinePlayers().forEach(e::hook);
    }

    // ---- 매 틱 ----

    private void tick() {
        HURT.clear();
        try {
            Combat.tick();
        } catch (RuntimeException ex) { // 효과 하나의 오류로 화면 갱신까지 멈추지 않게 한다
            plugin.getLogger().log(Level.SEVERE, "전투 처리 중 오류", ex);
        }
        long t = Combat.now();
        List<Fighter> fighters = Combat.fighters();
        for (Fighter f : fighters) {
            Player p = f.player();
            if (p == null) continue;
            State s = STATES.get(f.uuid);
            if (s == null || s.player != p || s.fighter != f) s = attach(f, p);
            update(s, t);
            if (t % 5 == 0) Hud.refresh(f);
            // 리소스팩이 없는 사람에게는 글자로만 보여준다.
            HeadBar.tick(plugin, f, p);
            Puppet.tick(plugin, f, p);
            Scabbard.tick(f, p);
            if (Puppet.hides(f)) Worn.forget(f.uuid, p); // 몸이 숨어도 입은 것은 보이므로 벗겨 두고 Puppet이 대신 단다
            else Worn.tick(f, p);
            DuelBar.tick(f, p);
            if (p.hasResourcePack()) HudOverlay.tick(f, p);
            else if (t % 5 == 0 && !f.dead) Hud.actionBar(f, p);
        }
        STATES.values().removeIf(s -> {
            if (fighters.contains(s.fighter)) return false;
            Hud.clear(s.fighter.uuid, s.player);
            HudOverlay.forget(s.fighter.uuid);
            HeadBar.forget(s.fighter.uuid);
            Puppet.forget(s.fighter.uuid);
            Scabbard.forget(s.fighter.uuid);
            Worn.forget(s.fighter.uuid, s.player);
            DuelBar.forget(s.fighter.uuid);
            if (s.player != null) s.player.sendActionBar(Component.empty());
            resetVanilla(s.player);
            return true;
        });
    }

    /** 새로 등록됐거나 다시 접속한 참가자를 붙인다. */
    private State attach(Fighter f, Player p) {
        State s = new State(f, p);
        s.cooldown = cooldown(f);
        STATES.put(f.uuid, s);
        base(p, Attribute.MAX_HEALTH, 20);
        base(p, Attribute.MAX_ABSORPTION, 20);
        p.setFoodLevel(20);
        Hud.refresh(f);
        p.getInventory().setHeldItemSlot(f.activeWeapon);
        return s;
    }

    private void update(State s, long t) {
        Fighter f = s.fighter;
        Player p = s.player;
        boolean stunned = !f.dead && f.has(Status.STUN);
        float walk = f.rooted() ? 0 : 0.2f; // 걷는 속도가 0이면 클라이언트가 속도에 따라 시야를 좁히지 않는다
        if (p.getWalkSpeed() != walk) p.setWalkSpeed(walk);
        base(p, Attribute.MOVEMENT_SPEED,
                f.dead ? 0.1 : 0.1 * Math.max(0.1, 1 + f.stat(Stat.MOVE_SPEED) / 100) * f.statusSpeed() * f.actSpeed());
        base(p, Attribute.JUMP_STRENGTH, stunned || f.rooted() ? 0 : 0.42);

        long cd = cooldown(f);
        if (cd != s.cooldown) { // 쿨타임 도중에 공격 속도가 바뀌면 클라이언트처럼 마지막 공격 시각부터 다시 잰다
            f.attackReadyAt += cd - s.cooldown;
            s.cooldown = cd;
        }
        // 기절 중에는 쿨타임이 차지 않은 것으로 보이게 해서 팔도 휘두르지 못하게 한다
        // 자세를 잡고 있으면 언제든 좌클릭으로 기술을 쓸 수 있어야 한다
        boolean stance = f.inStance();
        boolean hidden = Puppet.hides(f);
        Puppet.Hand hand = Puppet.hand(f);
        if (hand != null && !hand.equals(s.hand)) p.setCooldown(hand.group(), hand.length() - (int) (Combat.now() - hand.start()));
        if (f.primedAt != s.blinked) {
            s.blinked = f.primedAt;
            if (f.weapon() != null) p.setCooldown(ItemRenderer.blinkGroup((WeaponDef) f.weapon().def), ItemRenderer.BLINK_TICKS);
        }
        if (stance != s.stance || hidden != s.hidden || !Objects.equals(hand, s.hand)) {
            s.stance = stance;
            s.hidden = hidden;
            s.hand = hand;
            Hud.refresh(f);
        }
        base(p, Attribute.ATTACK_SPEED, stunned ? 0.01 : stance ? 100 : 20.0 / cd);
        if (f.dead) {
            s.queued = s.wantCast = false;
            s.wantSlot = -1;
            return;
        }

        double hearts = Math.clamp(Math.ceil(f.hpRatio() * 20), 1, 20);
        if (!p.isDead() && p.getHealth() != hearts) p.setHealth(hearts);
        double absorb = f.shield() <= 0 ? 0 : Math.clamp(Math.ceil(f.shield() / f.maxHp() * 20), 1, 20);
        if (p.getAbsorptionAmount() != absorb) p.setAbsorptionAmount(absorb);
        if (p.getInventory().getHeldItemSlot() != f.activeWeapon) p.getInventory().setHeldItemSlot(f.activeWeapon);

        if (f.lockedTicks() == 0) {
            switchWanted(s);
            if (s.wantCast && castHeld(f)) s.castThisPress = true;
            s.wantCast = false;
        }
        if (s.queued && t >= f.attackReadyAt - EARLY_TICKS && f.lockedTicks() == 0) {
            s.queued = false;
            tryAttack(f);
        }
    }

    /** 든 무기의 공격 쿨타임(틱). 빈손이면 바닐라 기본값. */
    private static long cooldown(Fighter f) {
        ItemInstance w = f.weapon();
        return w == null ? 5 : f.attackCooldownTicks((WeaponDef) w.def);
    }

    private static void base(Player p, Attribute a, double v) {
        AttributeInstance i = p.getAttribute(a);
        if (i != null && Math.abs(i.getBaseValue() - v) > 1e-6) i.setBaseValue(v);
    }

    private static void resetVanilla(Player p) {
        p.setWalkSpeed(0.2f);
        base(p, Attribute.MOVEMENT_SPEED, 0.1);
        base(p, Attribute.JUMP_STRENGTH, 0.42);
        base(p, Attribute.ATTACK_SPEED, 4);
        base(p, Attribute.MAX_HEALTH, 20);
        p.setAbsorptionAmount(0);
        base(p, Attribute.MAX_ABSORPTION, 0);
        if (!p.isDead()) p.setHealth(20);
    }

    // ---- 공격 ----

    /** 든 무기로 한 번 휘두른다. 쿨타임이 덜 찼으면 아무 일도 없다. 맞은 적이 없어도 onSwing과 onSwingEnd는 불린다. */
    public static void tryAttack(Fighter f) {
        Player p = f.player();
        ItemInstance item = f.weapon();
        if (p == null || item == null || f.dead || f.has(Status.STUN) || p.getGameMode() == GameMode.SPECTATOR) return;
        long now = Combat.now();
        if (f.strike(false)) {
            f.attackReadyAt = Math.max(f.attackReadyAt, now + f.attackCooldownTicks((WeaponDef) item.def));
            return;
        }
        long early = f.attackReadyAt - now;
        if (early > EARLY_TICKS || f.lockedTicks() > 0) { // 굳어 있는 후딜레이는 조금도 일찍 끊지 않는다
            State s = STATES.get(f.uuid);
            if (s != null && early <= QUEUE_TICKS && early < s.cooldown - EARLY_TICKS) s.queued = true;
            return;
        }
        WeaponDef w = (WeaponDef) item.def;
        // 쉬프트+좌클릭 스킬이 준비됐으면 공격 대신 나간다.
        if (p.isSneaking() && f.castSkill(Skill.Key.SHIFT_LMB)) {
            f.attackReadyAt = Math.max(now, f.attackReadyAt) + f.attackCooldownTicks(w);
            return;
        }
        f.attackReadyAt = Math.max(now, f.attackReadyAt) + f.attackCooldownTicks(w);
        f.cutRecovery();
        if (w.release != null && f.spendPrimed()) { // 담아 둔 기술이 평타 대신 나간다
            w.release.accept(f);
            return;
        }

        Swing swing = new Swing(w, ++f.attackCount);
        f.fire(e -> e.onSwing(f, swing));
        WeaponDef.Strike strike = w.strike(f.attackCount);
        swing.hits = strikeOnce(f, w, swing, strike, 0);
        f.fire(e -> e.onSwingEnd(f, swing));
        // 한 번에 여러 대를 때리는 타는 나머지가 잇달아 나간다. 도중에 무기를 바꾸면 그만둔다
        for (int i = 1; i < strike.hits(); i++) {
            int nth = i;
            Bukkit.getScheduler().runTaskLater(JavaPlugin.getProvidingPlugin(Engine.class), () -> {
                if (f.player() == null || f.dead || f.has(Status.STUN) || f.weapon() != item) return;
                if (!strike.oneSwing()) f.player().swingMainHand();
                strikeOnce(f, w, swing, strike, nth);
            }, (long) i * strike.gap());
        }
    }

    /** 평타 한 대. 맞은 적들을 돌려준다. */
    private static List<Combatant> strikeOnce(Fighter f, WeaponDef w, Swing swing, WeaponDef.Strike strike, int nth) {
        Player p = f.player();
        double range = strike.range() * Math.max(0.2, 1 + f.stat(Stat.REACH) / 100) * swing.rangeMult;
        Location at = p.getLocation();
        List<Combatant> targets = switch (strike.shape()) {
            case ARC -> Combat.sector(f, range, strike.size());
            case LINE -> Combat.line(f, range, strike.size());
            case CIRCLE -> Combat.circle(f, at, range);
        };
        if (nth == 0 && w.bite) Gash.bite(at, range, swing.count % 2 == 0);
        else if (nth == 0 || !strike.oneSwing()) drawSwing(w, strike, at, range, nth);

        double damage = f.baseDamage() * swing.mult * strike.mult();
        List<Combatant> hits = new ArrayList<>();
        for (Combatant t : targets) {
            if (f.dead) break;
            DamageInfo d = new DamageInfo(f, t, DamageInfo.Kind.ATTACK, damage).element(w.element);
            d.empowered = swing.empowered;
            d.converted = w.converted;
            d.convertedTo = w.convertedTo;
            if (Combat.deal(d) <= 0) continue;
            hits.add(t);
            if (!(t instanceof Fighter) && !t.dead && t.entity() != null) t.knockback(at, w.knockback);
        }
        if (!hits.isEmpty()) Fx.sound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.7, 1);
        return hits;
    }

    private static void drawSwing(WeaponDef w, WeaponDef.Strike s, Location at, double range, int nth) {
        Color c = Color.fromRGB((w.element != null ? color(w.element) : !w.combo.isEmpty() && w.convertedTo != null ? color(w.convertedTo) : w.rarity.color).value());
        double pitch = Math.clamp(1.5 - w.cooldownSeconds * 0.5, 0.7, 1.4); // 느린 무기는 낮은 소리
        switch (s.shape()) {
            case ARC -> Fx.arc(at.clone().add(0, nth * 0.35, 0), range, Math.min(360, s.size()), c);
            case LINE -> {
                if (w.combo.isEmpty()) Fx.line(at, range, c);
                else Fx.chop(at, range, c);
            }
            case CIRCLE -> Fx.ring(at.clone().add(0, 0.8, 0), range, c);
        }
        Fx.sound(at, s.shape() == WeaponDef.Shape.LINE && w.combo.isEmpty() ? Sound.ITEM_SPEAR_ATTACK : Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7, pitch);
    }

    /** 상태이상(속성) 색. */
    static TextColor color(Status s) {
        return TextColor.color(switch (s) {
            case BURN -> 0xFF7A26;
            case POISON -> 0x7ED23C;
            case BLEED -> 0xC81E28;
            case SHOCK -> 0xFFE45C;
            case CHILL -> 0x9CE4FF;
            case STUN -> 0xFFF0A0;
            case FREEZE -> 0xD8F4FF;
            case VULNERABLE -> 0xE68CFF;
            case WEAK -> 0x9696A0;
        });
    }

    private void cast(Fighter f) {
        State s = STATES.get(f.uuid);
        long now = Combat.now();
        // 엔티티를 우클릭하면 같은 틱에 이벤트가 두 번 온다
        if (s == null || s.lastCast == now || s.player.getGameMode() == GameMode.SPECTATOR) return;
        // 누르고 있는 동안에는 스킬 하나만 나간다. 떼었다 눌러야 다음 스킬을 쓴다.
        boolean held = now - s.lastRight <= 5;
        s.lastRight = now;
        if (!held) s.castThisPress = false;
        if (s.castThisPress) return;
        long locked = f.lockedTicks();
        if (locked > 0) {
            if (!held && locked <= CANCEL_BUFFER) s.wantCast = true;
            return;
        }
        switchWanted(s); // 잠금이 풀린 틱에는 눌러 둔 교체보다 스킬 입력이 먼저 올 수 있다
        boolean stance = f.inStance();
        if (!castHeld(f)) return;
        if (stance) f.attackReadyAt = Math.max(f.attackReadyAt, now + f.attackCooldownTicks((WeaponDef) f.weapon().def));
        s.lastCast = now;
        s.castThisPress = true;
    }

    /** 웅크리고 있으면 쉬프트 스킬만 나간다. 떠 있을 때는 점프 스킬이 먼저고, 없거나 쿨타임이면 기본 스킬이 나간다. */
    private static boolean castHeld(Fighter f) {
        if (f.player().isSneaking() && f.weapon() != null && ((WeaponDef) f.weapon().def).skill(Skill.Key.SHIFT_RMB) != null) return f.castSkill(Skill.Key.SHIFT_RMB);
        return !f.player().isOnGround() && f.castSkill(Skill.Key.AIR_RMB) || f.castSkill();
    }

    // ---- 입력 ----

    private void hook(Player p) {
        if (hook == null) return;
        UUID id = p.getUniqueId();
        try {
            hook.inject(p, () -> { // netty 스레드
                if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> {
                    Fighter f = Combat.fighter(Bukkit.getPlayer(id));
                    if (f != null) tryAttack(f);
                });
            });
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().log(Level.SEVERE, p.getName() + "의 공격 입력을 읽을 수 없습니다.", ex);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        hook(e.getPlayer());
        // 게임 도중에 나갔던 사람의 속성이 저장돼 있을 수 있다. 참가 중이면 다음 틱에 다시 붙는다.
        resetVanilla(e.getPlayer());
    }

    /** 종이 등을 받을 때 뜨는 제작법 알림을 막는다. */
    @EventHandler
    public void onRecipe(org.bukkit.event.player.PlayerRecipeDiscoverEvent e) { e.setCancelled(true); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        STATES.remove(e.getPlayer().getUniqueId());
        Puppet.forget(e.getPlayer().getUniqueId());
        Scabbard.forget(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onArmSwing(PlayerArmSwingEvent e) {
        Fighter f = Combat.fighter(e.getPlayer());
        if (f != null && e.getHand() == EquipmentSlot.HAND) tryAttack(f);
    }

    /** 1인칭 모션은 아이템 쿨다운으로 재생한다. 쿨다운 중에 가까운 블록을 누르면 서버가 처음부터 DENY로 보내므로, 다른 리스너가 취소한 것과 헷갈리지 않게 되돌린다. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractDuringMotion(PlayerInteractEvent e) {
        if (e.getItem() != null && e.getAction().isRightClick() && e.getPlayer().hasCooldown(e.getItem()) && Combat.fighter(e.getPlayer()) != null) e.setUseItemInHand(Event.Result.DEFAULT);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        Fighter f = Combat.fighter(e.getPlayer());
        if (f == null || !e.getAction().isRightClick()) return;
        // 다른 리스너가 취소했으면 방 물체를 누른 것이라 스킬을 쓰지 않는다.
        // isCancelled와 useInteractedBlock은 허공이나 엔티티 너머 블록이면 처음부터 DENY라서 보지 않는다.
        boolean used = e.useItemInHand() == Event.Result.DENY;
        e.setUseInteractedBlock(Event.Result.DENY);
        if (!used && e.getHand() == EquipmentSlot.HAND) cast(f);
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) { interactEntity(e); }

    @EventHandler
    public void onInteractAtEntity(PlayerInteractAtEntityEvent e) { interactEntity(e); }

    private void interactEntity(PlayerInteractEntityEvent e) {
        Fighter f = Combat.fighter(e.getPlayer());
        if (f == null || Combat.of(e.getRightClicked()) == null) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) cast(f);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        Fighter f = Combat.fighter(p);
        if (f == null) return;
        int n = Math.min(f.weapons.length, Hud.GEAR_SLOT);
        int to = e.getNewSlot();
        long locked = f.lockedTicks();
        if (locked > 0) { // 끊을 수 없는 동작 중에는 무기를 바꾸지 못한다
            e.setCancelled(true);
            State s = STATES.get(f.uuid);
            if (s != null && locked <= CANCEL_BUFFER && to < n) s.wantSlot = to;
            return;
        }
        if (to >= n) {
            State s = STATES.get(f.uuid);
            boolean fighting = s != null && Combat.now() - s.lastCombat < RECENT_COMBAT_TICKS;
            // 휠로 마지막 무기에서 아래로, 0번에서 위로 넘기면 반대쪽 무기로 돌아간다.
            // 0번에서 장비 칸은 휠인지 숫자 9인지 알 수 없어서 싸우는 중일 때만 휠로 본다.
            int wrap = -1;
            if (to == n && e.getPreviousSlot() == n - 1) wrap = 0;
            else if (to == Hud.GEAR_SLOT && e.getPreviousSlot() == 0 && fighting) wrap = n - 1;
            else if (to == Hud.GEAR_SLOT) openGear(p);
            e.setCancelled(true);
            if (wrap < 0 || wrap == f.activeWeapon) return;
            p.getInventory().setHeldItemSlot(wrap);
            to = wrap;
        }
        if (to != f.activeWeapon) switchWeapon(f, to);
    }

    private void openGear(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) Menus.openGear(p); });
    }

    /** 동작이 끝나기 직전에 눌러 둔 무기로 바꾼다. */
    private void switchWanted(State s) {
        int to = s.wantSlot;
        s.wantSlot = -1;
        if (to < 0 || to == s.fighter.activeWeapon) return;
        s.player.getInventory().setHeldItemSlot(to);
        if (s.fighter.activeWeapon != to) switchWeapon(s.fighter, to);
    }

    private void switchWeapon(Fighter f, int slot) {
        f.activeWeapon = slot;
        f.cutRecovery();
        f.attackCount = 0;
        f.refresh();
        long cd = cooldown(f);
        f.attackReadyAt = Combat.now() + cd;
        State s = STATES.get(f.uuid);
        if (s == null) return;
        s.queued = false;
        s.cooldown = cd;
        base(s.player, Attribute.ATTACK_SPEED, 20.0 / cd);
    }

    // ---- 바닐라 차단 ----

    private static void block(Cancellable e, Entity who) { if (Combat.of(who) != null) e.setCancelled(true); }

    /** 공허 피해도 막는다. 떨어진 사람은 게임 쪽이 처리한다. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) { block(e, e.getEntity()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreAttack(PrePlayerAttackEntityEvent e) { block(e, e.getPlayer()); }

    @EventHandler
    public void onCombust(EntityCombustEvent e) { block(e, e.getEntity()); }

    @EventHandler
    public void onRegain(EntityRegainHealthEvent e) { block(e, e.getEntity()); }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) { block(e, e.getEntity()); }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) { block(e, e.getPlayer()); }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        block(e, e.getPlayer());
        Fighter f = Combat.fighter(e.getPlayer());
        if (f != null && e.getPlayer().getGameMode() != GameMode.SPECTATOR) {
            if (!Drops.pickLooked(f)) f.castOffhand(); // F: 바닥 아이템을 보고 있으면 착용, 아니면 보조무기 스킬
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) { block(e, e.getPlayer()); }

    @EventHandler
    public void onBlockDamage(BlockDamageEvent e) { block(e, e.getPlayer()); }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) { block(e, e.getPlayer()); }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) { block(e, e.getEntity()); }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) { block(e, e.getPlayer()); }

    /** 자기 인벤토리 화면만. 다른 메뉴는 ui 쪽이 막는다. */
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!ownInventory(e.getView().getTopInventory().getType()) || Combat.fighter(e.getWhoClicked()) == null) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == e.getWhoClicked().getInventory() && e.getSlot() == Hud.GEAR_SLOT)
            openGear((Player) e.getWhoClicked());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (ownInventory(e.getView().getTopInventory().getType())) block(e, e.getWhoClicked());
    }

    private static boolean ownInventory(InventoryType t) {
        return t == InventoryType.CRAFTING || t == InventoryType.CREATIVE;
    }

    // ---- 피격 연출 ----

    @Override
    public void onDamage(DamageInfo d) {
        for (Combatant c : new Combatant[] {d.source, d.target}) {
            State s = c instanceof Fighter x ? STATES.get(x.uuid) : null;
            if (s != null) s.lastCombat = Combat.now();
        }
        // 몬스터의 피격 연출은 mob/에서 한다
        if (d.kind == DamageInfo.Kind.DOT || !(d.target instanceof Fighter f) || !HURT.add(f)) return;
        Player e = f.player();
        Location at = e.getLocation();
        float yaw = 0;
        LivingEntity by = d.source == null ? null : d.source.entity();
        if (by != null && by != e && by.getWorld() == e.getWorld()) {
            Location from = by.getLocation();
            yaw = (float) Math.toDegrees(Math.atan2(from.getZ() - at.getZ(), from.getX() - at.getX())) - 90 - at.getYaw();
        }
        e.playHurtAnimation(yaw);
        Fx.sound(at, Sound.ENTITY_PLAYER_HURT, 0.8, 1);
    }
}
