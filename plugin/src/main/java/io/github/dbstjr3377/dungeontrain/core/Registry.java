package io.github.dbstjr3377.dungeontrain.core;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 아이템과 증강 목록. */
public final class Registry {
    private static final Map<String, ItemDef> ITEMS = new LinkedHashMap<>();
    private static final Map<String, AugmentDef> AUGMENTS = new LinkedHashMap<>();

    private Registry() {}

    public static <T extends ItemDef> T add(T def) {
        if (ITEMS.putIfAbsent(def.id, def) != null) throw new IllegalStateException("중복 아이템 id: " + def.id);
        return def;
    }

    public static AugmentDef add(AugmentDef def) {
        if (AUGMENTS.putIfAbsent(def.id, def) != null) throw new IllegalStateException("중복 증강 id: " + def.id);
        return def;
    }

    public static ItemDef item(String id) { return ITEMS.get(id); }

    public static AugmentDef augment(String id) { return AUGMENTS.get(id); }

    public static Collection<ItemDef> items() { return ITEMS.values(); }

    public static Collection<AugmentDef> augments() { return AUGMENTS.values(); }

    public static List<WeaponDef> weapons() {
        return ITEMS.values().stream().filter(WeaponDef.class::isInstance).map(WeaponDef.class::cast).toList();
    }

    public static List<ItemDef> accessories() {
        return ITEMS.values().stream().filter(i -> !i.isWeapon()).toList();
    }
}
