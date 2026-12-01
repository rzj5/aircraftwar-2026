package edu.hitsz.aircraftwar.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import edu.hitsz.aircraftwar.R;

/**
 * 图片资源管理：一次性 decode 并缓存全部 Bitmap（实验2 p24 第②个坑：不要每帧重复加载）。
 * 对应桌面版 edu.hitsz.application.ImageManager。
 *
 * 第7轮起，所有 Bitmap 均保持原图像素尺寸，不再用 createScaledBitmap 生成缓存图。
 * 视觉大小由各实体 getVisualScale() 在绘制阶段控制，碰撞/边界/子弹发射点仍按原图尺寸计算，
 * 与桌面版逐行一致。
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

    /** 视觉缩放常量：只用于 canvas 绘制，不参与碰撞、边界与坐标计算。 */
    public static final float HERO_VISUAL_SCALE = 0.58f;
    public static final float SUPER_BOSS_VISUAL_SCALE = 0.50f;
    public static final float BOSS_ENEMY_VISUAL_SCALE = 0.72f;

    private static boolean loaded = false;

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

        HERO = decode(app, R.drawable.hero);
        MOB_ENEMY = decode(app, R.drawable.mob);
        ELITE_ENEMY = decode(app, R.drawable.elite);
        ELITE_PLUS_ENEMY = decode(app, R.drawable.elite_plus);
        BOSS_ENEMY = decode(app, R.drawable.elite_pro);
        SUPER_BOSS = decode(app, R.drawable.boss);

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
}
