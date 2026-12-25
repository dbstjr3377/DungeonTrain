package io.github.dbstjr3377.dungeontrain;

import org.bukkit.plugin.java.JavaPlugin;

public final class DungeonTrainPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();

        var pack = ResourcePackSender.fromConfig(getConfig(), getLogger());
        if (pack != null) {
            getServer().getPluginManager().registerEvents(pack, this);
        }

        getCommand("dtitem").setExecutor(new ModelItemCommand());
    }
}
