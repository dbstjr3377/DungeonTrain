package io.github.dbstjr3377.dungeontrain.catalog;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.dbstjr3377.dungeontrain.DungeonTrainPlugin;
import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.ui.Foods;
import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.IntToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** 서버 없이 Registry를 채워 아이템 도감(catalog/items.html)을 만든다. 인자는 plugin 폴더. */
public final class CatalogExport {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String[] PLAIN_ICON = {"cube", "#9A9A9A", "#5E5E5E", "#D8D8D8"};

    private CatalogExport() {}

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT); // Stat.format의 소수점이 컴퓨터마다 달라지지 않게
        Path plugin = Path.of(args[0]);
        registerContent();

        String worn = "\n" + Files.readString(plugin.resolve("src/main/resources/worn.properties"));
        List<String> bare = Registry.items().stream().filter(d -> !(d instanceof WeaponDef) && !(d instanceof OffhandDef))
                .map(d -> d.id).filter(id -> !worn.contains("\n" + id + "=")).toList();
        if (!bare.isEmpty()) throw new IllegalStateException("몸에 입힌 그림이 없는 장신구 " + bare
                + ": models/*.txt에 줄이 있는지 보고 python3 plugin/tools/gen_worn.py를 돌린다");

        Map<String, String[]> icons = icons(plugin);
        List<Object> entries = new ArrayList<>();
        for (ItemDef d : Registry.items()) entries.add(item(d, icons.getOrDefault(d.id, PLAIN_ICON)));
        for (AugmentDef a : Registry.augments()) entries.add(augment(a));
        for (Foods.Food f : Foods.ALL) entries.add(food(f));

        String html = Files.readString(plugin.resolve("catalog/template.html"))
                .replace("__SHAPES__", Files.readString(plugin.resolve("catalog/shapes.json")).strip())
                .replace("__DATA__", data(entries));
        Files.writeString(plugin.resolve("catalog/items.html"), html);
    }

    /**
     * 플러그인의 onEnable이 부르는 items, augments 패키지의 register()를 똑같이 부른다.
     * 등록 클래스가 새로 생겨도 이 파일은 고치지 않아도 된다.
     */
    private static void registerContent() throws Exception {
        String root = DungeonTrainPlugin.class.getPackageName();
        List<String> owners = new ArrayList<>();
        try (InputStream in = DungeonTrainPlugin.class.getResourceAsStream("DungeonTrainPlugin.class")) {
            ClassFile.of().parse(in.readAllBytes()).methods().stream()
                    .filter(m -> m.methodName().equalsString("onEnable"))
                    .flatMap(m -> m.code().orElseThrow().elementStream())
                    .forEach(e -> {
                        if (e instanceof InvokeInstruction i && i.opcode() == Opcode.INVOKESTATIC
                                && i.name().equalsString("register") && i.type().equalsString("()V"))
                            owners.add(i.owner().asInternalName().replace('/', '.'));
                    });
        }
        for (String owner : owners)
            if (owner.startsWith(root + ".items.") || owner.startsWith(root + ".augments."))
                Class.forName(owner).getMethod("register").invoke(null);
        if (Registry.items().isEmpty() || Registry.augments().isEmpty())
            throw new IllegalStateException("DungeonTrainPlugin.onEnable에서 아이템과 증강의 register() 호출을 찾지 못했다: " + owners);
    }

    /** models/*.txt와 catalog/icons.txt의 "id|모양|#색1|#색2|#색3". */
    private static Map<String, String[]> icons(Path plugin) throws IOException {
        TreeSet<Path> files = new TreeSet<>();
        try (DirectoryStream<Path> models = Files.newDirectoryStream(plugin.resolve("models"), "*.txt")) {
            models.forEach(files::add);
        }
        Map<String, String[]> icons = new HashMap<>();
        readIcons(plugin.resolve("catalog/icons.txt"), icons);
        for (Path f : files) readIcons(f, icons);
        return icons;
    }

    private static void readIcons(Path file, Map<String, String[]> into) throws IOException {
        for (String line : Files.readAllLines(file)) {
            String[] p = line.strip().split("\\s*\\|\\s*");
            if (p.length == 5) into.put(p[0], new String[] {p[1], p[2], p[3], p[4]});
        }
    }

    // ---- 내보내기 ----

    private static Map<String, Object> item(ItemDef d, String[] icon) {
        ItemInstance inst = new ItemInstance(d);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.id);
        m.put("name", d.name);
        m.put("kind", d.isWeapon() ? "weapon" : d instanceof OffhandDef ? "offhand" : "accessory");
        m.put("grade", d.rarity.name());
        m.put("type", d.type().name());
        m.put("tags", names(d.tags));
        m.put("stats", IntStream.rangeClosed(0, ItemInstance.MAX_LEVEL).mapToObj(l -> {
            inst.level = l;
            return stats(inst.stats());
        }).toList());
        m.put("desc", d.description);
        m.put("price", d.rarity.price);
        m.put("sell", perLevel(l -> {
            inst.level = l;
            return inst.sellPrice();
        }));
        if (d instanceof WeaponDef w) {
            IntToDoubleFunction damage = l -> {
                inst.level = l;
                return w.damage * inst.levelMult(); // Fighter.baseDamage와 같다
            };
            m.put("damage", perLevel(damage));
            m.put("dps", perLevel(l -> damage.applyAsDouble(l) / w.cooldownSeconds));
            m.put("cooldown", number(w.cooldownSeconds));
            m.put("shape", w.shape.name());
            m.put("size", number(w.size));
            m.put("range", number(w.range));
            if (w.element != null) m.put("element", List.of(w.element.name(), w.element.label));
            List<Object> skills = new ArrayList<>();
            for (Skill s : w.skills) skills.add(List.of(s.name(), number(s.cooldownSeconds()), s.description(), s.key().label));
            m.put("skills", skills);
        }
        if (d instanceof OffhandDef o)
            m.put("skills", List.of(List.of(o.skill.name(), number(o.skill.cooldownSeconds()), o.skill.description(), o.skill.key().label)));
        m.put("icon", icon);
        return m;
    }

    private static Map<String, Object> augment(AugmentDef a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.id);
        m.put("name", a.name);
        m.put("kind", "augment");
        m.put("grade", a.tier.name());
        m.put("tags", names(a.tags));
        m.put("stats", List.of(stats(a.stats))); // 증강은 강화가 없다
        m.put("desc", a.description);
        return m;
    }

    /** 수치와 가격은 1스테이지 기준. */
    private static Map<String, Object> food(Foods.Food f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", f.id());
        m.put("name", f.name());
        m.put("kind", "food");
        m.put("grade", f.special() ? "FOOD_SPECIAL" : "FOOD");
        m.put("tags", List.of());
        m.put("stats", List.of(stats(f.stats())));
        m.put("desc", List.of("체력 " + f.heal() + "% 회복"));
        m.put("prices", IntStream.rangeClosed(1, 6).mapToObj(s -> number(Math.round(f.price() * (1 + Foods.PRICE_PER_STAGE * (s - 1)) / 5) * 5)).toList());
        m.put("icon", List.of("lemonade", "sparkling_water").contains(f.id()) || f.id().endsWith("soup") ? new String[] {"potion", "#E07A4A", "#8A5A3A", "#FFD9A0"}
                : new String[] {"orb", "#D89A4A", "#8A5A2A", "#FFE0A0"});
        return m;
    }

    /** [코드, 값, 화면에 쓰는 글] 목록. */
    private static List<Object> stats(Map<Stat, Double> stats) {
        List<Object> out = new ArrayList<>();
        stats.forEach((s, v) -> {
            double x = Math.round(v * 100) / 100.0;
            out.add(List.of(s.name(), number(x), s.format(x)));
        });
        return out;
    }

    private static List<Number> perLevel(IntToDoubleFunction f) {
        return IntStream.rangeClosed(0, ItemInstance.MAX_LEVEL).mapToObj(l -> number(f.applyAsDouble(l))).toList();
    }

    private static Number number(double v) {
        double x = Math.round(v * 100) / 100.0;
        if (x == Math.rint(x)) return (long) x;
        return x;
    }

    private static List<String> names(Collection<? extends Enum<?>> c) {
        return c.stream().<String>map(Enum::name).toList();
    }

    /** 아이템마다 한 줄. 커밋했을 때 무엇이 바뀌었는지 바로 보인다. */
    private static String data(List<Object> entries) {
        List<Object> stats = new ArrayList<>(), tags = new ArrayList<>(), grades = new ArrayList<>();
        for (Stat s : Stat.values()) stats.add(List.of(s.name(), s.label, s.percent, number(s.base)));
        for (Tag t : Tag.values()) tags.add(List.of(t.name(), t.label));
        for (Rarity r : Rarity.values()) grades.add(List.of(r.name(), r.label, "item"));
        for (AugmentDef.Tier t : AugmentDef.Tier.values()) grades.add(List.of(t.name(), t.label, "augment"));
        grades.add(List.of("FOOD_SPECIAL", "특별 음식", "food"));
        grades.add(List.of("FOOD", "일반 음식", "food"));
        String json = "{\"maxLevel\":" + ItemInstance.MAX_LEVEL
                + ",\n\"stats\":" + GSON.toJson(stats)
                + ",\n\"tags\":" + GSON.toJson(tags)
                + ",\n\"grades\":" + GSON.toJson(grades)
                + ",\n\"entries\":[\n" + entries.stream().map(GSON::toJson).collect(Collectors.joining(",\n")) + "\n]}";
        return json.replace("<", "\\u003c"); // 설명에 </script>가 들어가도 깨지지 않게
    }
}
