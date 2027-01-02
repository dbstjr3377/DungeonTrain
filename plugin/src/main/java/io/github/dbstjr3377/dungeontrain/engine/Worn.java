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
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 낀 장신구를 몸에 보이게 한다. 같은 부위에 여러 개면 등급이 높은 것, 같으면 먼저 낀 것 하나만 보인다. 겉모습뿐이고 능력치와는 상관없다.
 * <p>
 * 머리에 쓰는 것은 바닐라가 머리에 모델을 씌워 준다. 나머지는 상의와 하의 칸에 투명한 갑옷을 입히고, 리소스팩의 core/entity 셰이더가
 * 그 갑옷에서 몸통과 팔다리의 위치와 방향을 읽어 아이템의 3D 모델을 그 자리에 그린다. 그래서 몸이 어떻게 움직여도 떨어지지 않는다.
 * 어떤 모델인지는 갑옷의 염색 색에 부위별 번호로 담는다. 번호와 자리는 plugin/tools/gen_worn.py가 만든다.
 */
final class Worn {
    enum Zone { HEAD, BODY, HANDS, NECK, BACK, SHOULDER, WAIST, HIP, FEET }

    private record Look(Zone zone, int number, List<Piece> pieces) {}

    /** 모션용 몸에 다는 모델 하나. 부위 기준 자리(블록), 방향, 크기. 장갑과 신발은 두 짝이다. */
    record Piece(String bone, String model, Vector3f at, Quaternionf turn, Vector3f size) {}

    private static final Key WORN = Key.key("dungeontrain", "worn");
    private static final Map<String, Look> LOOKS = load();
    private static final Map<EquipmentSlot, Zone[]> SLOTS = Map.of(
            EquipmentSlot.HEAD, new Zone[] {Zone.HEAD},
            EquipmentSlot.CHEST, new Zone[] {Zone.BODY, Zone.NECK, Zone.HANDS},
            EquipmentSlot.LEGS, new Zone[] {Zone.WAIST, Zone.SHOULDER, Zone.BACK},
            EquipmentSlot.FEET, new Zone[] {Zone.FEET, null, Zone.HIP}); // 가운데 5비트는 크기
    /** 깜빡임 색. 순서대로 1부터 번호의 15~17번째 비트에 넣는다. gen_worn.py, 셰이더와 같다. */
    private static final List<Integer> FLASH = List.of(0xFFFFFF, 0xFF9136, 0x63D64B, 0xC4202F, 0x8C86FF, 0x7CD9FF);
    /** 번호가 차지하는 비트. 나머지는 5비트. */
    private static final Map<Zone, Integer> BITS = Map.of(Zone.WAIST, 4, Zone.SHOULDER, 4);

    private record State(int size, Map<Zone, ItemInstance> shown, Map<EquipmentSlot, ItemStack> armor) {}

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
            String[] parts = v.toString().split(";"), a = parts[0].split(",");
            m.put(k.toString(), new Look(Zone.valueOf(a[0]), Integer.parseInt(a[1]), Arrays.stream(parts).skip(1).map(Worn::piece).toList()));
        });
        return m;
    }

    private static Piece piece(String text) {
        String[] a = text.split(",");
        float[] n = new float[10];
        for (int i = 0; i < n.length; i++) n[i] = Float.parseFloat(a[i + 2]);
        return new Piece(a[0], "worn/" + a[1], new Vector3f(n[0], n[1], n[2]), new Quaternionf(n[3], n[4], n[5], n[6]), new Vector3f(n[7], n[8], n[9]));
    }

    /** 지금 몸에 보여야 하는 모델들. 모션용 몸({@link Puppet})이 단다. */
    static List<Piece> pieces(Fighter f) { return pick(f).values().stream().flatMap(i -> LOOKS.get(i.def.id).pieces.stream()).toList(); }

    /** 매 틱 부른다. 바뀐 칸만 다시 넣는다. */
    static void tick(Fighter f, Player p) {
        Map<Zone, ItemInstance> want = pick(f);
        State s = STATES.get(f.uuid);
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        int size = (int) Math.clamp(Math.round(((scale == null ? 1 : scale.getValue()) - 0.4) / 0.05), 0, 30); // 0.4~1.9배
        if (s == null || s.size != size || !s.shown.equals(want)) {
            s = new State(size, want, dress(want, size));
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

    private static Map<EquipmentSlot, ItemStack> dress(Map<Zone, ItemInstance> shown, int size) {
        Map<EquipmentSlot, ItemStack> armor = new EnumMap<>(EquipmentSlot.class);
        if (shown.containsKey(Zone.HEAD)) armor.put(EquipmentSlot.HEAD, piece(EquipmentSlot.HEAD, shown.get(Zone.HEAD).def.id, 0));
        for (Map.Entry<EquipmentSlot, Zone[]> slot : SLOTS.entrySet()) {
            EquipmentSlot e = slot.getKey();
            int code = 0, at = 0;
            if (e == EquipmentSlot.HEAD) continue;
            for (Zone z : slot.getValue()) {
                if (z != null && shown.containsKey(z)) code |= LOOKS.get(shown.get(z).def.id).number << at;
                at += z == null ? 5 : BITS.getOrDefault(z, 5);
            }
            if (code == 0) continue;
            // 비트 배치는 entity 셰이더와 같다. 맨 위 비트는 하의와 신발, 그 아래 5비트는 몸 크기(신발은 31이고 크기는 번호 위에)
            code |= e == EquipmentSlot.FEET ? 1 << 23 | 31 << 18 | size << 5 : (e == EquipmentSlot.LEGS ? 1 << 23 : 0) | size << 18;
            armor.put(e, piece(e, null, code));
        }
        return armor;
    }

    /** 몸에 붙인 장신구라면 피격 깜빡임 색으로 칠한 것. 아니면 null. 색은 gen_worn.py의 FLASH에 있어야 한다. */
    static ItemStack flash(ItemStack worn, int rgb) {
        Equippable e = worn.getData(DataComponentTypes.EQUIPPABLE);
        if (e == null || !WORN.equals(e.assetId())) return null;
        ItemStack i = worn.clone();
        int n = FLASH.indexOf(rgb) + 1, code = worn.getData(DataComponentTypes.DYED_COLOR).color().asRGB();
        if (n == 0) return null;
        i.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(code | n << 15)));
        if (n > 1) i.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(e.slot()).assetId(Key.key("dungeontrain", "worn_%06x".formatted(rgb))).build());
        return i;
    }

    private static ItemStack piece(EquipmentSlot slot, String head, int code) {
        ItemStack i = ItemStack.of(Material.PAPER);
        Equippable.Builder e = Equippable.equippable(slot).equipSound(Key.key("intentionally_empty")).damageOnHurt(false).swappable(false);
        if (head == null) {
            e.assetId(WORN);
            i.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(code)));
        } else {
            i.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", head + "_worn"));
        }
        i.setData(DataComponentTypes.EQUIPPABLE, e.build());
        i.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        return i;
    }
}
