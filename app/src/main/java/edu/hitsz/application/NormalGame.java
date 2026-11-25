package edu.hitsz.application;

import android.content.Context;

/**
 * 普通模式：中等节奏，随时间缓慢加压，但设了上限。
 */
public class NormalGame extends BaseGame {

    public NormalGame(Context context) {
        super(context, "normal");
        // 敌机出场间隔：约 0.4 秒一台
        enemySpawnCycle = 24;
        // 英雄机射击间隔：约 0.3 秒一轮
        shootCycle = 18;
        // 敌机射击间隔：约 0.75 秒一轮
        enemyShootCycle = 45;
        enemySpeedMul = 0.75;
        enemyHpMul = 0.8;
        enemyBulletSpeedMul = 0.8;
    }

    @Override
    protected void initBackground() {
        background = ImageManager.BG_NORMAL;
    }

    @Override
    public boolean allowSuperBoss() {
        return true;
    }

    @Override
    public void increaseDifficulty() {
        // 缓慢加压，但不会像原来那样一直压到 10（那已经接近满屏弹幕）
        if (enemySpawnCycle > 16) {
            enemySpawnCycle -= 0.04;
        }
    }
}
