package edu.hitsz.application;

import android.content.Context;

/**
 * 简单模式：节奏最慢，敌机少、慢、脆，子弹稀。
 */
public class EasyGame extends BaseGame {

    public EasyGame(Context context) {
        super(context, "easy");
        // 敌机出场间隔：约 0.57 秒一台
        enemySpawnCycle = 34;
        // 英雄机射击间隔：约 0.37 秒一轮
        shootCycle = 22;
        // 敌机射击间隔：约 0.92 秒一轮（和英雄机独立）
        enemyShootCycle = 55;
        // 敌机移动速度降到原来的 55%
        enemySpeedMul = 0.55;
        // 敌机血量降到原来的 60%
        enemyHpMul = 0.6;
        // 敌方子弹速度降到原来的 65%
        enemyBulletSpeedMul = 0.65;
    }

    @Override
    protected void initBackground() {
        background = ImageManager.BG_EASY;
    }

    @Override
    public boolean allowSuperBoss() {
        return false;
    }

    @Override
    public void increaseDifficulty() {
        // 简单模式：不提升难度
    }
}
