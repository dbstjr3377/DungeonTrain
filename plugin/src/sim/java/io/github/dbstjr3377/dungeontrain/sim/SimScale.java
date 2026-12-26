package io.github.dbstjr3377.dungeontrain.sim;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.key.Key;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;

/** 몸 크기 속성. */
public abstract class SimScale implements AttributeInstance {
    private final List<AttributeModifier> mods = new ArrayList<>();
    double value = 1;

    private void update() {
        double add = 1, mul = 1;
        for (AttributeModifier m : mods) {
            if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_SCALAR_1) mul *= 1 + m.getAmount();
            else add += m.getAmount();
        }
        value = Math.max(0.0625, add * mul);
    }

    @Override public Collection<AttributeModifier> getModifiers() { return List.copyOf(mods); }
    @Override public AttributeModifier getModifier(Key k) {
        for (AttributeModifier m : mods) if (m.getKey().equals(k)) return m;
        return null;
    }
    @Override public void addTransientModifier(AttributeModifier m) { mods.add(m); update(); }
    @Override public void removeModifier(Key k) { mods.removeIf(m -> m.getKey().equals(k)); update(); }
    @Override public void removeModifier(AttributeModifier m) { removeModifier(m.getKey()); }
}
