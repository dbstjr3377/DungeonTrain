package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.Equippable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * 맞으면 몸 전체가 짧게 깜빡인다. 외곽선 발광은 쓰지 않는다.
 * <ul>
 * <li>맞은 순간: 흰색. 몸을 잠깐 투명 상태로 바꾸면 같은 팀에게는 반투명하게 보이는데, 리소스팩의 core/entity.fsh가 그것을
 * 불투명한 흰색으로 칠한다. 입고 있는 갑옷은 흰 옷으로 바꿔 보여준다.</li>
 * <li>화상, 중독처럼 속성이 있는 지속 피해와 추가 피해: 그 색. 몸을 덮는 단색 옷을 잠깐 입혀 보여준다. 갑옷을 입는 모양의 몸에만 된다.</li>
 * </ul>
 * 옷은 보이는 것만 바꾸는 패킷이라 실제 장비는 그대로다.
 */
public final class HitFlash implements Combat.Listener, Listener {
    /** 깜빡이는 시간과, 다음 깜빡임까지 원래 모습으로 있는 최소 시간(틱). */
    private static final int ON = 2, OFF = 2;
    private static final double VIEW_SQ = 64 * 64;
    private static final String TEAM = "dt_flash";
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** 갑옷이 몸 전체를 덮는 종류. */
    private static final Set<EntityType> WEARS = Set.of(EntityType.PLAYER, EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED,
            EntityType.ZOMBIE_VILLAGER, EntityType.ZOMBIFIED_PIGLIN, EntityType.SKELETON, EntityType.STRAY, EntityType.WITHER_SKELETON);
    private static final int WHITE = 0xFFFFFF;

    /** 숫자가 클수록 먼저다. 흰색은 색 깜빡임을 끊고 나온다. */
    private static final int DOT = 0, EFFECT = 1, DIRECT = 2;

    private static final class Flash {
        final LivingEntity body;
        final int level;
        final long end;
        boolean on = true, ghost;
        Set<Player> dressed = Set.of();

        Flash(LivingEntity body, int level) {
            this.body = body;
            this.level = level;
            end = Combat.now() + ON;
        }
    }

    private final JavaPlugin plugin;
    private final Map<UUID, Flash> flashes = new HashMap<>();
    private final Map<Integer, Map<EquipmentSlot, ItemStack>> suits = new HashMap<>();

    private HitFlash(JavaPlugin plugin) { this.plugin = plugin; }

    public static void start(JavaPlugin plugin) {
        HitFlash h = new HitFlash(plugin);
        Combat.addListener(h);
        Bukkit.getPluginManager().registerEvents(h, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, h::tick, 1, 1);
    }

    @Override public void onDamage(DamageInfo d) {
        LivingEntity body = d.target.entity();
        if (body == null || !body.isValid()) return;
        int level = d.isDirect() ? DIRECT : d.kind == DamageInfo.Kind.DOT ? DOT : EFFECT;
        boolean colored = level != DIRECT && d.element != null, wears = WEARS.contains(body.getType());
        if (level == DOT && !(colored && wears)) return; // 색을 입힐 수 없는 몸은 지속 피해로 깜빡이지 않는다
        Flash old = flashes.get(body.getUniqueId());
        if (old != null && old.level >= level) return; // 계속 맞아도 색이 켜진 채로 있지 않게 한 번 끝나고 다시 켠다
        if (old != null) off(old);
        Flash f = new Flash(body, level);
        flashes.put(body.getUniqueId(), f);
        if (colored && wears) dress(f, DamageTextStyle.element(d.element).value(), true);
        else {
            joinTeams(body);
            f.ghost = true;
            body.setInvisible(true);
            dress(f, WHITE, false);
        }
    }

    private void tick() {
        long now = Combat.now();
        for (Iterator<Flash> i = flashes.values().iterator(); i.hasNext();) {
            Flash f = i.next();
            if (f.on && now >= f.end) off(f);
            if (now >= f.end + OFF) i.remove();
        }
    }

    private static void off(Flash f) {
        if (!f.on) return;
        f.on = false;
        if (f.ghost) f.body.setInvisible(false);
        EntityEquipment eq = f.body.getEquipment();
        if (f.dressed.isEmpty() || eq == null || !f.body.isValid()) return;
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot s : ARMOR) real.put(s, eq.getItem(s));
        for (Player p : f.dressed) if (p.isOnline()) p.sendEquipmentChange(f.body, real);
    }

    /** 단색 옷을 입은 것처럼 보여준다. all이 아니면 원래 입고 있던 칸만. */
    private void dress(Flash f, int rgb, boolean all) {
        EntityEquipment eq = f.body.getEquipment();
        if (eq == null) return;
        Map<EquipmentSlot, ItemStack> worn = suits.computeIfAbsent(rgb, HitFlash::suit);
        if (!all) {
            worn = new EnumMap<>(worn);
            worn.keySet().removeIf(s -> eq.getItem(s).isEmpty());
        }
        if (worn.isEmpty()) return;
        f.dressed = new HashSet<>();
        for (Player p : f.body.getWorld().getPlayers()) {
            if (p == f.body || p.getLocation().distanceSquared(f.body.getLocation()) > VIEW_SQ || !p.canSee(f.body)) continue;
            p.sendEquipmentChange(f.body, worn);
            f.dressed.add(p);
        }
    }

    private static Map<EquipmentSlot, ItemStack> suit(int rgb) {
        Map<EquipmentSlot, ItemStack> m = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot s : ARMOR) {
            ItemStack i = ItemStack.of(Material.LEATHER_CHESTPLATE);
            i.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(s).assetId(Key.key("dungeontrain", "flash")).build());
            i.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(rgb)));
            m.put(s, i);
        }
        return m;
    }

    /** 투명한 몸은 같은 팀에게만 보인다. 보는 사람마다 점수판이 다르므로 모든 점수판에 같은 팀을 둔다. */
    private static void joinTeams(LivingEntity body) {
        String entry = body instanceof Player p ? p.getName() : body.getUniqueId().toString();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Team t = team(p.getScoreboard());
            if (!t.hasEntry(p.getName())) t.addEntry(p.getName());
            if (!t.hasEntry(entry)) t.addEntry(entry);
        }
    }

    private static Team team(Scoreboard b) {
        Team t = b.getTeam(TEAM);
        if (t == null) {
            t = b.registerNewTeam(TEAM);
            t.setCanSeeFriendlyInvisibles(true);
            t.setAllowFriendlyFire(true);
            // 팀에 들어가면 바닐라 이름표가 되살아나 HeadBar의 이름과 겹친다
            t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        }
        return t;
    }

    /** 없어진 몬스터를 팀에서 뺀다. */
    public static void forget(UUID mob) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Team t = p.getScoreboard().getTeam(TEAM);
            if (t != null) t.removeEntry(mob.toString());
        }
    }

    /** 깜빡이는 중에 서버가 꺼졌으면 투명한 채로 저장됐을 수 있다. */
    @EventHandler void onJoin(PlayerJoinEvent e) { e.getPlayer().setInvisible(false); }

    @EventHandler void onDisable(PluginDisableEvent e) {
        if (e.getPlugin() != plugin) return;
        flashes.values().forEach(HitFlash::off);
        flashes.clear();
    }
}
