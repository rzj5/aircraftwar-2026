package edu.hitsz.music;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import edu.hitsz.R;

/**
 * 背景音乐服务（指导书知识点 4：飞机大战的 Service 使用场景就是背景音乐播放）。
 *
 * Service 没有 UI、生命周期由系统管理，适合承载「长时间运行的 BGM」；
 * 具体播放动作交给 MyMediaPlayer，游戏页通过 Intent 指令控制它。
 */
public class MusicService extends Service {

    private static final String TAG = "AircraftWar";

    public static final String ACTION_PLAY_BGM = "edu.hitsz.action.PLAY_BGM";
    public static final String ACTION_PLAY_BOSS_BGM = "edu.hitsz.action.PLAY_BOSS_BGM";
    public static final String ACTION_PAUSE = "edu.hitsz.action.PAUSE";
    public static final String ACTION_RESUME = "edu.hitsz.action.RESUME";
    public static final String ACTION_STOP = "edu.hitsz.action.STOP";

    private MyMediaPlayer mediaPlayer;

    @Override
    public void onCreate() {
        super.onCreate();
        mediaPlayer = new MyMediaPlayer(this);
        Log.d(TAG, "MusicService onCreate");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = (intent == null) ? null : intent.getAction();
        if (action == null) {
            return START_NOT_STICKY;
        }
        switch (action) {
            case ACTION_PLAY_BGM:
                mediaPlayer.play(R.raw.bgm);
                break;
            case ACTION_PLAY_BOSS_BGM:
                // Boss 机背景音乐出现时，游戏背景音乐被它替换（同一时刻只有一首）
                mediaPlayer.play(R.raw.bgm_boss);
                break;
            case ACTION_PAUSE:
                mediaPlayer.pause();
                break;
            case ACTION_RESUME:
                mediaPlayer.resume();
                break;
            case ACTION_STOP:
                mediaPlayer.stop();
                stopSelf();
                break;
            default:
                break;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "MusicService onDestroy");
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
        super.onDestroy();
    }

    /** 本 Service 不需要绑定方式使用 */
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
