package edu.hitsz.music;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import edu.hitsz.R;

/**
 * SoundPool 封装：只负责「短促、要求反应快的音效」。
 *
 * 按指导书 4.3.2，需要播放的音效：
 *  - bullet_hit      敌机子弹击中英雄机 / 英雄子弹击中敌机
 *  - bomb_explosion  英雄机与炸弹道具碰撞（可选）
 *  - get_supply      英雄机与非炸弹道具碰撞
 *  - game_over       游戏结束
 */
public class MySoundPool {

    /** 最多同时播放 4 路，够子弹命中密集时用 */
    private static final int MAX_STREAMS = 4;

    private final SoundPool soundPool;
    private final int bulletHitId;
    private final int bombExplosionId;
    private final int getSupplyId;
    private final int gameOverId;
    private boolean released = false;

    public MySoundPool(Context context) {
        soundPool = new SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();

        // 先把音频解码进内存，播放时延迟低
        bulletHitId = soundPool.load(context, R.raw.bullet_hit, 1);
        bombExplosionId = soundPool.load(context, R.raw.bomb_explosion, 1);
        getSupplyId = soundPool.load(context, R.raw.get_supply, 1);
        gameOverId = soundPool.load(context, R.raw.game_over, 1);
    }

    public void playBulletHit() {
        play(bulletHitId);
    }

    public void playBombExplosion() {
        play(bombExplosionId);
    }

    public void playGetSupply() {
        play(getSupplyId);
    }

    public void playGameOver() {
        play(gameOverId);
    }

    private void play(int soundId) {
        if (released || soundId == 0) {
            return;
        }
        soundPool.play(soundId, 1.0f, 1.0f, 0, 0, 1.0f);
    }

    /** 释放 SoundPool 及其占用的音频解码内存 */
    public void release() {
        released = true;
        soundPool.release();
    }
}
