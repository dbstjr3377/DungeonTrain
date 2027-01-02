package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.configuration.file.FileConfiguration;

/** config.yml의 game, rules, combat 값. 판을 시작할 때마다 새로 읽는다. */
final class Rules {
    final int teamSize;
    final int maxTeams;
    final int weaponSlots;
    final int accessorySlots;
    final Fighter.Storage storage;
    final int reserveSlots;
    final int maxAugments;
    final int stages;
    final List<Integer> duelStages;
    final List<Integer> augmentStages;

    final int stageSeconds;
    final int duelSeconds;
    final int duelCountdown;
    final int duelResultSeconds;
    final int respawnSeconds;
    final double respawnHealth;
    final double deathMoneyLoss;

    final int killMoneyMin;
    final int killMoneyMax;
    final double foodChance;
    final double foodHeal;
    final double potionChance;
    final double potionSeconds;
    final double roomExtraItemChance;
    final double bossHeal;
    final double bossHpPerMember;
    final int extraDelay;
    final int choiceSeconds;
    final int augmentChoiceSeconds;

    final double noHitBase;
    final double noHitDivisor;

    private final FileConfiguration config;

    Rules(FileConfiguration c, int teamSize) {
        config = c;
        this.teamSize = Math.clamp(teamSize > 0 ? teamSize : c.getInt("game.team-size"), 1, 3);
        maxTeams = Math.max(1, c.getInt("game.max-teams"));
        weaponSlots = Math.max(1, c.getInt("game.weapon-slots"));
        accessorySlots = Math.max(1, c.getInt("game.accessory-slots"));
        storage = "reserve".equalsIgnoreCase(c.getString("game.storage")) ? Fighter.Storage.RESERVE : Fighter.Storage.DROP;
        reserveSlots = Math.max(0, c.getInt("game.reserve-slots", 16));
        maxAugments = c.getInt("game.max-augments");
        stages = Math.max(1, c.getInt("game.stages"));
        duelStages = c.getIntegerList("game.duel-stages");
        augmentStages = c.getIntegerList("game.augment-stages");

        stageSeconds = c.getInt("rules.stage-time-limit");
        duelSeconds = c.getInt("rules.duel-time-limit");
        duelCountdown = c.getInt("rules.duel-countdown");
        duelResultSeconds = c.getInt("rules.duel-result-seconds");
        respawnSeconds = c.getInt("rules.respawn-seconds");
        respawnHealth = c.getDouble("rules.respawn-health") / 100;
        deathMoneyLoss = c.getDouble("rules.death-money-loss") / 100;

        killMoneyMin = c.getInt("rules.kill-money-min");
        killMoneyMax = Math.max(killMoneyMin, c.getInt("rules.kill-money-max"));
        foodChance = c.getDouble("rules.food-chance");
        foodHeal = c.getDouble("rules.food-heal") / 100;
        potionChance = c.getDouble("rules.potion-chance");
        potionSeconds = c.getDouble("rules.potion-seconds");
        roomExtraItemChance = c.getDouble("rules.room-extra-item-chance");
        bossHeal = c.getDouble("rules.boss-heal") / 100;
        bossHpPerMember = c.getDouble("rules.boss-hp-per-member");
        extraDelay = c.getInt("rules.extra-delay");
        choiceSeconds = c.getInt("rules.choice-seconds");
        augmentChoiceSeconds = c.getInt("rules.augment-choice-seconds");

        noHitBase = c.getDouble("combat.no-hit-base");
        noHitDivisor = c.getDouble("combat.no-hit-divisor");
        Combat.duelDamage = c.getDouble("combat.duel-damage", 1);
    }

    int killMoney(int stage) {
        return ThreadLocalRandom.current().nextInt(killMoneyMin, killMoneyMax + 1) + stage;
    }

    /** name은 room, boss, chest, extra. */
    int money(String name, int stage) {
        return config.getInt("rules." + name + "-money") + stage * config.getInt("rules." + name + "-money-per-stage");
    }

    /** 안 맞기 상자 수령 확률(%). */
    int noHitChance(int hits) {
        return (int) Math.round(100 * Math.pow(noHitBase, hits / noHitDivisor));
    }
}
