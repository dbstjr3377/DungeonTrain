package io.github.dbstjr3377.dungeontrain.mob;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class Mobs {
    static final double HP_PER_STAGE = 1.35, DAMAGE_PER_STAGE = 1.16;
    /** 추가 방 번호. 이 이상은 모두 추가 방이다. */
    private static final int EXTRA_ROOM = 12;

    private static final Set<MobUnit> ALL = new LinkedHashSet<>();
    private static JavaPlugin plugin;

    private Mobs() {}

    /** 리스너 등록과 매 틱 AI 시작. */
    public static void start(JavaPlugin plugin) {
        Mobs.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(new Guard(), plugin);
        Combat.addListener(new Combat.Listener() {
            @Override public void onDamage(DamageInfo d) {
                if (d.target instanceof MobUnit m) m.damaged(d);
            }
        });
        Bukkit.getScheduler().runTaskTimer(plugin, Mobs::tick, 1, 1);
    }

    private static void tick() {
        if (ALL.isEmpty()) return;
        long now = Combat.now();
        List<Fighter> alive = Combat.fighters().stream().filter(f -> !f.dead && f.online()).toList();
        for (MobUnit m : List.copyOf(ALL)) m.tick(now, alive);
    }

    static void later(int ticks, Runnable r) { Bukkit.getScheduler().runTaskLater(plugin, r, ticks); }

    static void forget(MobUnit m) { ALL.remove(m); }

    /** 스테이지에 맞는 체력과 피해로 소환한다. hpMult는 인원수 보정 등. */
    public static MobUnit spawn(MobDef def, Location at, int stage, double hpMult) {
        MobUnit m = new MobUnit(def, at, stage, hpMult);
        ALL.add(m);
        return m;
    }

    /**
     * 몬스터 방 하나에 나올 몬스터들. room은 1,2,3,5,6 또는 추가 방(12 이상).
     * 마릿수와 근접/원거리/거한 비율은 방마다 고정이고 종류만 섞인다(팀마다 난이도가 같게).
     */
    public static List<MobDef> roomMobs(int stage, int room, int teamSize) {
        boolean extra = room >= EXTRA_ROOM;
        int n = extra ? 8 : switch (room) { case 1 -> 6; case 2, 3 -> 7; case 5 -> 8; case 6 -> 9; default -> 6; };
        n += Math.max(0, teamSize - 1);
        int elites = extra || room >= 5 ? (stage >= 4 ? 2 : 1) : room == 3 ? 1 : 0;
        int ranged = n / 4;
        MobList.Pool pool = MobList.POOLS.get(Math.clamp((stage - 1) / 2, 0, MobList.POOLS.size() - 1));
        List<MobDef> out = new ArrayList<>();
        for (int i = 0; i < elites; i++) out.add(any(pool.elite()));
        for (int i = 0; i < ranged; i++) out.add(any(pool.ranged()));
        while (out.size() < n) out.add(any(pool.basic()));
        return out;
    }

    private static MobDef any(List<MobDef> l) { return l.get(ThreadLocalRandom.current().nextInt(l.size())); }

    public static MobDef boss(int stage) {
        return MobList.BOSSES.get(Math.floorMod(stage - 1, MobList.BOSSES.size()));
    }

    /** 남아 있는 몬스터를 모두 없앤다. */
    public static void removeAll() {
        for (MobUnit m : List.copyOf(ALL)) m.remove();
    }

    /** 우리 몬스터에게 일어나는 바닐라 동작을 막는다. */
    private static final class Guard implements Listener {
        private static MobUnit unit(Entity e) { return Combat.of(e) instanceof MobUnit m ? m : null; }

        private static void block(Entity e, Cancellable c) { if (unit(e) != null) c.setCancelled(true); }

        @EventHandler(priority = EventPriority.LOWEST)
        void damage(EntityDamageEvent e) {
            if (e.getCause() != EntityDamageEvent.DamageCause.KILL) block(e.getEntity(), e);
            if (e instanceof EntityDamageByEntityEvent b) block(b.getDamager(), e);
        }

        @EventHandler void combust(EntityCombustEvent e) { block(e.getEntity(), e); }

        @EventHandler void transform(EntityTransformEvent e) { block(e.getEntity(), e); }

        @EventHandler void target(EntityTargetEvent e) { block(e.getEntity(), e); }

        @EventHandler void change(EntityChangeBlockEvent e) { block(e.getEntity(), e); }

        @EventHandler void death(EntityDeathEvent e) {
            MobUnit m = unit(e.getEntity());
            if (m == null) return;
            e.getDrops().clear();
            e.setDroppedExp(0);
            m.vanillaDeath();
        }
    }
}
