package io.github.dbstjr3377.dungeontrain;

import io.github.dbstjr3377.dungeontrain.arena.Arena;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsA;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsB;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.engine.BloodBurst;
import io.github.dbstjr3377.dungeontrain.engine.Danger;
import io.github.dbstjr3377.dungeontrain.engine.DeathCam;
import io.github.dbstjr3377.dungeontrain.engine.Gash;
import io.github.dbstjr3377.dungeontrain.engine.Lava;
import io.github.dbstjr3377.dungeontrain.engine.Shatter;
import io.github.dbstjr3377.dungeontrain.engine.BodySkin;
import io.github.dbstjr3377.dungeontrain.engine.DamageText;
import io.github.dbstjr3377.dungeontrain.engine.Engine;
import io.github.dbstjr3377.dungeontrain.engine.HitFlash;
import io.github.dbstjr3377.dungeontrain.game.Game;
import io.github.dbstjr3377.dungeontrain.items.AccessoriesA;
import io.github.dbstjr3377.dungeontrain.items.AccessoriesArt;
import io.github.dbstjr3377.dungeontrain.items.AccessoriesB;
import io.github.dbstjr3377.dungeontrain.items.AccessoriesRequested;
import io.github.dbstjr3377.dungeontrain.items.Armors;
import io.github.dbstjr3377.dungeontrain.items.Offhands;
import io.github.dbstjr3377.dungeontrain.items.Weapons;
import io.github.dbstjr3377.dungeontrain.items.WeaponsArt;
import io.github.dbstjr3377.dungeontrain.mob.Mobs;
import io.github.dbstjr3377.dungeontrain.pack.ModelItemCommand;
import io.github.dbstjr3377.dungeontrain.pack.PackServer;
import io.github.dbstjr3377.dungeontrain.ui.Menus;
import org.bukkit.plugin.java.JavaPlugin;

public final class DungeonTrainPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();

        Weapons.register();
        WeaponsArt.register();
        Offhands.register();
        AccessoriesA.register();
        AccessoriesB.register();
        AccessoriesRequested.register();
        Armors.register();
        AccessoriesArt.register();
        AugmentsA.register();
        AugmentsB.register();

        Arena.start(this);
        Engine.start(this);
        DamageText.start(this);
        HitFlash.start(this);
        BodySkin.start(this);
        BloodBurst.start();
        Shatter.start(this);
        DeathCam.start(this);
        Lava.start(this);
        Gash.start(this);
        Danger.start(this);
        Mobs.start(this);
        Menus.start(this);
        Game.start(this);
        PackServer.start(this);
        getCommand("dtitem").setExecutor(new ModelItemCommand());
    }

    @Override
    public void onDisable() {
        PackServer.stop();
        Mobs.removeAll();
    }
}
