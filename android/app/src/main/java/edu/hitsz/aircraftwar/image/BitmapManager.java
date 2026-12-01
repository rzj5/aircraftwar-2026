package edu.hitsz.aircraftwar.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import edu.hitsz.aircraftwar.R;

/**
 * 图片资源管理：一次性 decode 并缓存全部 Bitmap（实验2 p24 第②个坑：不要每帧重复加载）。
 * 对应桌面版 edu.hitsz.application.ImageManager。
 */
public final class BitmapManager {
    public static Bitmap BG_EASY;
    public static Bitmap BG_NORMAL;
    public static Bitmap BG_HARD;

    public static Bitmap HERO;
    public static Bitmap MOB_ENEMY;
    public static Bitmap ELITE_ENEMY;
    public static Bitmap ELITE_PLUS_ENEMY;
    public static Bitmap BOSS_ENEMY;
    public static Bitmap SUPER_BOSS;
    public static Bitmap HERO_BULLET;
    public static Bitmap ENEMY_BULLET;

    public static Bitmap HP_PROP;
    public static Bitmap BOMB_PROP;
    public static Bitmap FIRE_PROP;
    public static Bitmap FIRE_PLUS_PROP;
    public static Bitmap FREEZE_PROP;

    private static boolean loaded = false;

    /** 玩家机显示尺寸（虚拟坐标 px）：原图 100×83，手机上等比缩到约 58×48。 */
    private static final int HERO_W = 58;
    /** Boss 显示尺寸：原图 300×200 缩到约 150×100，避免挡满屏幕。 */
    private static final int BOSS_W = 150;

    private BitmapManager() {
    }

    public static synchronized void load(Context context) {
        if (loaded) {
            return;
        }
        Context app = context.getApplicationContext();
        BG_EASY = decode(app, R.drawable.bg_easy);
        BG_NORMAL = decode(app, R.drawable.bg_normal);
        BG_HARD = decode(app, R.drawable.bg_hard);

        HERO = scale(app, R.drawable.hero, HERO_W);
        MOB_ENEMY = decode(app, R.drawable.mob);
        ELITE_ENEMY = decode(app, R.drawable.elite);
        ELITE_PLUS_ENEMY = decode(app, R.drawable.elite_plus);
        BOSS_ENEMY = decode(app, R.drawable.elite_pro);
        SUPER_BOSS = scale(app, R.drawable.boss, BOSS_W);

        HERO_BULLET = decode(app, R.drawable.bullet_hero);
        ENEMY_BULLET = decode(app, R.drawable.bullet_enemy);

        HP_PROP = decode(app, R.drawable.prop_blood);
        BOMB_PROP = decode(app, R.drawable.prop_bomb);
        FIRE_PROP = decode(app, R.drawable.prop_bullet);
        FIRE_PLUS_PROP = decode(app, R.drawable.prop_bullet_plus);
        FREEZE_PROP = decode(app, R.drawable.prop_freeze);

        loaded = true;
    }

    private static Bitmap decode(Context context, int resId) {
        return BitmapFactory.decodeResource(context.getResources(), resId);
    }

    /** 按目标宽度等比缩放，用高采样保证缩图平滑（实验2 p24：图片只在加载时处理一次）。 */
    private static Bitmap scale(Context context, int resId, int targetWidth) {
        Bitmap src = decode(context, resId);
        if (src == null || src.getWidth() <= targetWidth) {
            return src;
        }
        int h = Math.max(1, Math.round(targetWidth * src.getHeight() / (float) src.getWidth()));
        return Bitmap.createScaledBitmap(src, targetWidth, h, true);
    }
}
