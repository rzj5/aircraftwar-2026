package edu.hitsz.music;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 音频管理类（指导书 4.3 封装音频管理类）：游戏层唯一的音频入口。
 *
 * 职责边界：
 *  - 音效（SoundPool）在进程内直接播，走 MySoundPool；
 *  - 背景音乐（MediaPlayer）交给 MusicService 播，GameAudio 只负责发指令。
 * 这样 BaseGame 不用知道 MediaPlayer / Service 的存在，音频逻辑与界面解耦。
 */
public final class GameAudio {

    private static final String TAG = "AircraftWar";

    private static MySoundPool soundPool;
    private static Context appContext;
    private static boolean musicEnabled = true;
    private static boolean released = false;

    private GameAudio() {
    }

    /** 游戏页创建时初始化一次 */
    public static void init(Context context) {
        appContext = context.getApplicationContext();
        if (soundPool == null) {
            soundPool = new MySoundPool(appContext);
        }
        released = false;
    }

    /** 音乐开关：只控制背景音乐，音效照常播放 */
    public static void setMusicEnabled(boolean enabled) {
        musicEnabled = enabled;
    }

    public static boolean isMusicEnabled() {
        return musicEnabled;
    }

    // ==================== 背景音乐（Service） ====================

    public static void playBgm() {
        if (musicEnabled) {
            sendToService(MusicService.ACTION_PLAY_BGM);
        }
    }

    public static void playBossBgm() {
        if (musicEnabled) {
            sendToService(MusicService.ACTION_PLAY_BOSS_BGM);
        }
    }

    public static void pauseBgm() {
        sendToService(MusicService.ACTION_PAUSE);
    }

    public static void resumeBgm() {
        if (musicEnabled) {
            sendToService(MusicService.ACTION_RESUME);
        }
    }

    public static void stopBgm() {
        sendToService(MusicService.ACTION_STOP);
    }

    private static void sendToService(String action) {
        if (released || appContext == null) {
            return;
        }
        try {
            Intent intent = new Intent(appContext, MusicService.class);
            intent.setAction(action);
            appContext.startService(intent);
        } catch (Exception e) {
            Log.e(TAG, "startService failed: " + action, e);
        }
    }

    // ==================== 音效（SoundPool） ====================

    public static void playBulletHit() {
        if (!released && soundPool != null) {
            soundPool.playBulletHit();
        }
    }

    public static void playBombExplosion() {
        if (!released && soundPool != null) {
            soundPool.playBombExplosion();
        }
    }

    public static void playGetSupply() {
        if (!released && soundPool != null) {
            soundPool.playGetSupply();
        }
    }

    public static void playGameOver() {
        if (!released && soundPool != null) {
            soundPool.playGameOver();
        }
    }

    /** 退出游戏页：停 BGM、释放 SoundPool 占用的解码内存 */
    public static void release() {
        if (appContext != null) {
            try {
                // 直接 stopService，避免再走一次「先创建 Service 再自杀」
                appContext.stopService(new Intent(appContext, MusicService.class));
            } catch (Exception e) {
                Log.e(TAG, "stopService failed", e);
            }
        }
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
        released = true;
        Log.d(TAG, "GameAudio released");
    }
}
