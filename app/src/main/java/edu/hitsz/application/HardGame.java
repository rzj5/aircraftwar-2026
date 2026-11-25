package edu.hitsz.application;

import android.content.Context;

import edu.hitsz.aircraft.SuperBossFactory;

/**
 * 困难模式：全场最快，但仍留出躲避空间；Boss 血量增长放缓。
 */
public class HardGame extends BaseGame {
    private double bossHpMul = 1.0;

    public HardGame(Context context) {
        super(context, "hard");
        // 敌机出场间隔：约 0.27 秒一台
        enemySpawnCycle = 16;
        // 英雄机射击间隔：约 0.23 秒一轮
        shootCycle = 14;
        // 敌机射击间隔：约 0.58 秒一轮
        enemyShootCycle = 35;
        enemySpeedMul = 0.95;
        enemyHpMul = 1.0;
        enemyBulletSpeedMul = 0.9;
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
        // 出场间隔收紧到 12 帧（约 0.2 秒）就不再继续压
        if (enemySpawnCycle > 12) {
            enemySpawnCycle -= 0.06;
        }
        // 英雄机射速随时间略降，但封顶在 22 帧，不会变成打不动
        if (shootCycle < 22) {
            shootCycle += 0.04;
        }
    }

    /** 每次超级 Boss 出战前把血量倍率 +0.1（原来 +0.2 太快变成打不动的血牛） */
    @Override
    protected void onBeforeSuperBossSpawn() {
        bossHpMul += 0.1;
        superBossFactory = new SuperBossFactory(bossHpMul);
    }
}
