package io.github.dbstjr3377.dungeontrain.sim;

import org.bukkit.block.Block;

public abstract class SimBlock implements Block {
    boolean passable;
    @Override public boolean isPassable() { return passable; }
}
