package edu.hitsz.application;

import android.content.Context;

import edu.hitsz.aircraft.SuperBossFactory;

public class HardGame extends BaseGame {
    private double bossHpMul = 1.0;

    public HardGame(Context context) {
        super(context, "hard");
        enemySpawnCycle = 12;
        shootCycle = 15;
    }

    @Override
    protected void initBackground() {
        background = ImageManager.BG_HARD;
    }

    @Override
    public boolean allowSuperBoss() {
        return true;
    }

    @Override
    public void increaseDifficulty() {
        if (enemySpawnCycle > 6) {
            enemySpawnCycle -= 0.08;
        }
        if (shootCycle < 30) {
            shootCycle += 0.05;
        }
    }

    /** 每次超级 Boss 出战前把血量倍率 +0.2（原来只在 toggle 时设一次，等于倍率没生效） */
    @Override
    protected void onBeforeSuperBossSpawn() {
        bossHpMul += 0.2;
        superBossFactory = new SuperBossFactory(bossHpMul);
    }
}
