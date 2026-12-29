package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.Equippable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 낀 장신구를 몸에 보이게 한다. 같은 부위에 여러 개면 등급이 높은 것, 같으면 먼저 낀 것 하나만 보인다. 겉모습뿐이고 능력치와는 상관없다.
 * <p>
 * 전부 바닐라 갑옷 칸으로 그려서 걷기, 휘두르기, 웅크리기를 그대로 따라 움직인다. 머리는 3D 모델을 씌우고, 나머지는 갑옷 그림이다.
 * 칸 하나에는 그림이 하나만 들어가므로 부위별 번호를 갑옷의 염색 색에 담아 보내고, 리소스팩의 core/entity.fsh가 그 번호의 그림들을 겹쳐 그린다.
 * 그림과 번호는 plugin/tools/gen_worn.py가 장신구 모양에서 만든다.
 */
final class Worn {
    enum Zone { HEAD, BODY, HANDS, NECK, BACK, SHOULDER, WAIST, HIP, FEET }

    private record Look(Zone zone, int number) {}

    private static final Map<String, Look> LOOKS = load();
    private static final Map<EquipmentSlot, Zone[]> SLOTS = Map.of(
            EquipmentSlot.HEAD, new Zone[] {Zone.HEAD},
            EquipmentSlot.CHEST, new Zone[] {Zone.BODY, Zone.HANDS, Zone.NECK, Zone.BACK, Zone.SHOULDER},
            EquipmentSlot.LEGS, new Zone[] {Zone.BODY, Zone.WAIST, Zone.HIP},
            EquipmentSlot.FEET, new Zone[] {Zone.FEET});

    private record State(Map<Zone, ItemInstance> shown, Map<EquipmentSlot, ItemStack> armor) {}

    private static final Map<UUID, State> STATES = new HashMap<>();

    private Worn() {}

    private static Map<String, Look> load() {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(Worn.class.getResourceAsStream("/worn.properties"), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Map<String, Look> m = new HashMap<>();
        p.forEach((k, v) -> {
            String[] a = v.toString().split(",");
            m.put(k.toString(), new Look(Zone.valueOf(a[0]), Integer.parseInt(a[1])));
        });
        return m;
    }

    /** 매 틱 부른다. 바뀐 칸만 다시 넣는다. */
    static void tick(Fighter f, Player p) {
        Map<Zone, ItemInstance> want = pick(f);
        State s = STATES.get(f.uuid);
        if (s == null || !s.shown.equals(want)) {
            s = new State(want, dress(want));
            STATES.put(f.uuid, s);
        }
        for (EquipmentSlot e : SLOTS.keySet()) {
            ItemStack w = s.armor.get(e), now = p.getInventory().getItem(e);
            if (w == null ? !now.isEmpty() : !w.equals(now)) p.getInventory().setItem(e, w);
        }
    }

    static void forget(UUID uuid, Player p) {
        State s = STATES.remove(uuid);
        if (s == null || p == null) return;
        s.armor.forEach((e, i) -> { if (i.equals(p.getInventory().getItem(e))) p.getInventory().setItem(e, null); });
    }

    /** 부위마다 하나. 등급이 높은 것이 먼저고, 같으면 앞 칸(먼저 낀 것)이다. */
    private static Map<Zone, ItemInstance> pick(Fighter f) {
        Map<Zone, ItemInstance> m = new EnumMap<>(Zone.class);
        for (ItemInstance i : f.accessories) {
            Look l = i == null ? null : LOOKS.get(i.def.id);
            if (l != null) m.merge(l.zone, i, (a, b) -> b.def.rarity.compareTo(a.def.rarity) > 0 ? b : a);
        }
        return m;
    }

    private static Map<EquipmentSlot, ItemStack> dress(Map<Zone, ItemInstance> shown) {
        Map<EquipmentSlot, ItemStack> armor = new EnumMap<>(EquipmentSlot.class);
        Map<Zone, Integer> n = new EnumMap<>(Zone.class);
        for (Zone z : Zone.values()) n.put(z, shown.containsKey(z) ? LOOKS.get(shown.get(z).def.id).number : 0);
        // 비트 배치는 셰이더의 wornTexel과 같다. 맨 위 비트가 1이면 하체
        int top = n.get(Zone.BODY) | n.get(Zone.HANDS) << 5 | n.get(Zone.NECK) << 10 | n.get(Zone.BACK) << 15 | n.get(Zone.SHOULDER) << 19;
        int legs = n.get(Zone.BODY) | n.get(Zone.WAIST) << 5 | n.get(Zone.HIP) << 8;
        if (shown.containsKey(Zone.HEAD)) armor.put(EquipmentSlot.HEAD, piece(EquipmentSlot.HEAD, shown.get(Zone.HEAD).def.id, 0));
        if (top != 0) armor.put(EquipmentSlot.CHEST, piece(EquipmentSlot.CHEST, null, top));
        if (legs != 0) armor.put(EquipmentSlot.LEGS, piece(EquipmentSlot.LEGS, null, 1 << 23 | legs));
        if (n.get(Zone.FEET) != 0) armor.put(EquipmentSlot.FEET, piece(EquipmentSlot.FEET, null, 1 << 23 | n.get(Zone.FEET) << 13));
        return armor;
    }

    private static ItemStack piece(EquipmentSlot slot, String head, int code) {
        ItemStack i = ItemStack.of(Material.PAPER);
        Equippable.Builder e = Equippable.equippable(slot).equipSound(Key.key("intentionally_empty")).damageOnHurt(false).swappable(false);
        if (head == null) {
            e.assetId(Key.key("dungeontrain", "worn"));
            i.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(code)));
        } else {
            i.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", head + "_worn"));
        }
        i.setData(DataComponentTypes.EQUIPPABLE, e.build());
        i.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        return i;
    }
}
