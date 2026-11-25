package edu.hitsz.music;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.util.Log;

/**
 * MediaPlayer 封装：只负责「长时间的背景音乐」（bgm / bgm_boss）。
 *
 * 按指导书 4.3.1：Boss 机背景音乐出现时，必须暂停/切换游戏背景音乐。
 * 这里用「切换资源」的方式实现，同一时刻只有一个 BGM 在播。
 */
public class MyMediaPlayer {

    private static final String TAG = "AircraftWar";

    private final Context context;
    private MediaPlayer player;
    /** 当前正在播放（或正在准备）的资源 id，0 表示没有 */
    private int currentResId = 0;
    /** release 之后置 true，防止 prepareAsync 回调里再去 start 已释放的对象 */
    private boolean released = false;

    public MyMediaPlayer(Context context) {
        this.context = context.getApplicationContext();
    }

    /**
     * 播放指定 BGM，循环播放。会先停掉当前音乐，再异步准备新音乐。
     * 用 prepareAsync 而不是 prepare，避免 6MB 的 boss 音乐阻塞主线程。
     */
    public void play(int resId) {
        if (released) {
            return;
        }
        if (resId == currentResId && player != null) {
            if (!player.isPlaying()) {
                player.start();
            }
            return;
        }
        stopInternal();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            AssetFileDescriptor afd = context.getResources().openRawResourceFd(resId);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setLooping(true);
            mp.setOnPreparedListener(p -> {
                if (!released) {
                    p.start();
                }
            });
            mp.setOnErrorListener((p, what, extra) -> {
                Log.e(TAG, "MediaPlayer error what=" + what + " extra=" + extra);
                return true;
            });
            mp.prepareAsync();
            player = mp;
            currentResId = resId;
            Log.d(TAG, "bgm play res=" + resId);
        } catch (Exception e) {
            Log.e(TAG, "bgm play failed", e);
        }
    }

    /** 暂停当前音乐（例如切到 Boss 音乐前的准备、或者游戏结束） */
    public void pause() {
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.pause();
                }
            } catch (IllegalStateException e) {
                Log.e(TAG, "bgm pause failed", e);
            }
        }
    }

    /** 从暂停状态恢复 */
    public void resume() {
        if (player != null) {
            try {
                player.start();
            } catch (IllegalStateException e) {
                Log.e(TAG, "bgm resume failed", e);
            }
        }
    }

    /** 停止播放并清空音频源，停止后要重新 play 才能响 */
    public void stop() {
        stopInternal();
        currentResId = 0;
    }

    private void stopInternal() {
        if (player != null) {
            try {
                player.stop();
            } catch (IllegalStateException ignored) {
                // 还没 prepared 就 stop 会抛异常，直接忽略
            }
            player.release();
            player = null;
        }
        currentResId = 0;
    }

    /** 彻底释放资源，退出游戏页时调用 */
    public void release() {
        released = true;
        stopInternal();
    }
}
