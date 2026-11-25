package edu.hitsz.application;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.util.HashMap;
import java.util.Map;

import edu.hitsz.R;
import edu.hitsz.aircraft.BossEnemy;
import edu.hitsz.aircraft.EliteEnemy;
import edu.hitsz.aircraft.ElitePlusEnemy;
import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.aircraft.MobEnemy;
import edu.hitsz.aircraft.SuperBoss;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import edu.hitsz.prop.BombProp;
import edu.hitsz.prop.FirePlusSupplyProp;
import edu.hitsz.prop.FireSupplyProp;
import edu.hitsz.prop.FreezeProp;
import edu.hitsz.prop.HpProp;

/**
 * 图片管理器：原来是 ImageIO.read(new FileInputStream("src/images/xx.png"))，
 * Android 上换成 BitmapFactory.decodeResource(res, R.drawable.xx)。
 * 图片一次性加载后缓存，绝不在每帧里 decode（防 OOM）。
 */
public class ImageManager {

    // 三个难度对应的背景图
    public static Bitmap BG_EASY;    // bg2.jpg
    public static Bitmap BG_NORMAL;  // bg3.jpg
    public static Bitmap BG_HARD;    // bg4.jpg

    public static Bitmap HERO_IMAGE;
    public static Bitmap MOB_ENEMY_IMAGE;
    public static Bitmap ELITE_ENEMY_IMAGE;
    public static Bitmap ELITE_PLUS_ENEMY_IMAGE;
    public static Bitmap BOSS_ENEMY_IMAGE;
    public static Bitmap SUPER_BOSS_IMAGE;

    public static Bitmap HERO_BULLET_IMAGE;
    public static Bitmap ENEMY_BULLET_IMAGE;

    public static Bitmap HP_PROP_IMAGE;
    public static Bitmap BOMB_PROP_IMAGE;
    public static Bitmap FIRE_SUPPLY_PROP_IMAGE;
    public static Bitmap FIRE_PLUS_PROP_IMAGE;
    public static Bitmap FREEZE_PROP_IMAGE;

    /** 类名 -> 图片，供按对象类型取图使用 */
    private static final Map<String, Bitmap> CLASSNAME_IMAGE_MAP = new HashMap<>();
    private static boolean loaded = false;

    private ImageManager() {
    }

    /**
     * 必须在创建任何飞机对象之前调用一次（BaseGame 构造函数里已经调用了）。
     * 只做一次 decode，后续都读静态字段。
     */
    public static synchronized void load(Context context) {
        if (loaded) {
            return;
        }
        Resources res = context.getResources();
        // inScaled=false：不让系统按屏幕密度再缩放一次，保证 512×768 设计坐标下尺寸稳定
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;

        BG_EASY = BitmapFactory.decodeResource(res, R.drawable.bg2, opts);
        BG_NORMAL = BitmapFactory.decodeResource(res, R.drawable.bg3, opts);
        BG_HARD = BitmapFactory.decodeResource(res, R.drawable.bg4, opts);

        HERO_IMAGE = BitmapFactory.decodeResource(res, R.drawable.hero, opts);
        MOB_ENEMY_IMAGE = BitmapFactory.decodeResource(res, R.drawable.mob, opts);
        ELITE_ENEMY_IMAGE = BitmapFactory.decodeResource(res, R.drawable.elite, opts);
        ELITE_PLUS_ENEMY_IMAGE = BitmapFactory.decodeResource(res, R.drawable.elite_plus, opts);
        BOSS_ENEMY_IMAGE = BitmapFactory.decodeResource(res, R.drawable.elite_pro, opts);
        SUPER_BOSS_IMAGE = BitmapFactory.decodeResource(res, R.drawable.boss, opts);

        HERO_BULLET_IMAGE = BitmapFactory.decodeResource(res, R.drawable.bullet_hero, opts);
        ENEMY_BULLET_IMAGE = BitmapFactory.decodeResource(res, R.drawable.bullet_enemy, opts);

        HP_PROP_IMAGE = BitmapFactory.decodeResource(res, R.drawable.prop_blood, opts);
        BOMB_PROP_IMAGE = BitmapFactory.decodeResource(res, R.drawable.prop_bomb, opts);
        FIRE_SUPPLY_PROP_IMAGE = BitmapFactory.decodeResource(res, R.drawable.prop_bullet, opts);
        FIRE_PLUS_PROP_IMAGE = BitmapFactory.decodeResource(res, R.drawable.prop_bullet_plus, opts);
        FREEZE_PROP_IMAGE = BitmapFactory.decodeResource(res, R.drawable.prop_freeze, opts);

        CLASSNAME_IMAGE_MAP.put(HeroAircraft.class.getName(), HERO_IMAGE);
        CLASSNAME_IMAGE_MAP.put(MobEnemy.class.getName(), MOB_ENEMY_IMAGE);
        CLASSNAME_IMAGE_MAP.put(EliteEnemy.class.getName(), ELITE_ENEMY_IMAGE);
        CLASSNAME_IMAGE_MAP.put(ElitePlusEnemy.class.getName(), ELITE_PLUS_ENEMY_IMAGE);
        CLASSNAME_IMAGE_MAP.put(BossEnemy.class.getName(), BOSS_ENEMY_IMAGE);
        CLASSNAME_IMAGE_MAP.put(SuperBoss.class.getName(), SUPER_BOSS_IMAGE);
        CLASSNAME_IMAGE_MAP.put(HeroBullet.class.getName(), HERO_BULLET_IMAGE);
        CLASSNAME_IMAGE_MAP.put(EnemyBullet.class.getName(), ENEMY_BULLET_IMAGE);
        CLASSNAME_IMAGE_MAP.put(HpProp.class.getName(), HP_PROP_IMAGE);
        CLASSNAME_IMAGE_MAP.put(BombProp.class.getName(), BOMB_PROP_IMAGE);
        CLASSNAME_IMAGE_MAP.put(FireSupplyProp.class.getName(), FIRE_SUPPLY_PROP_IMAGE);
        CLASSNAME_IMAGE_MAP.put(FirePlusSupplyProp.class.getName(), FIRE_PLUS_PROP_IMAGE);
        CLASSNAME_IMAGE_MAP.put(FreezeProp.class.getName(), FREEZE_PROP_IMAGE);

        loaded = true;
    }

    /** 按对象类型取图 */
    public static Bitmap get(Object obj) {
        return obj == null ? null : CLASSNAME_IMAGE_MAP.get(obj.getClass().getName());
    }
}
