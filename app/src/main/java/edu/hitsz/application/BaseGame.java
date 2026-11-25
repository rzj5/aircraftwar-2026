package edu.hitsz.application;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;

import edu.hitsz.aircraft.AbstractAircraft;
import edu.hitsz.aircraft.BossEnemy;
import edu.hitsz.aircraft.BossEnemyFactory;
import edu.hitsz.aircraft.EliteEnemy;
import edu.hitsz.aircraft.EliteEnemyFactory;
import edu.hitsz.aircraft.ElitePlusEnemy;
import edu.hitsz.aircraft.ElitePlusEnemyFactory;
import edu.hitsz.aircraft.EnemyFactory;
import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.aircraft.MobEnemyFactory;
import edu.hitsz.aircraft.SuperBoss;
import edu.hitsz.aircraft.SuperBossFactory;
import edu.hitsz.basic.AbstractFlyingObject;
import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.prop.BaseProp;
import edu.hitsz.prop.BombProp;
import edu.hitsz.prop.FreezeProp;
import edu.hitsz.prop.PropSimpleFactory;
import edu.hitsz.music.GameAudio;

/**
 * 游戏主循环：从 Swing 的 JPanel + Timer 改成 SurfaceView + 独立渲染线程。
 *
 * 线程分工：
 *  - 本类的 run() 跑在子线程里，只做「算一帧 + 画一帧」；
 *  - 任何 UI 操作（Toast 之类）必须回到主线程，这里不碰。
 */
public abstract class BaseGame extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    private static final String TAG = "AircraftWar";
    /** 目标帧间隔，约 60 帧/秒 */
    private static final int FRAME_INTERVAL_MS = 16;

    protected Bitmap background;
    protected final String gameDifficulty;
    protected final List<BaseProp> props = new ArrayList<>();
    protected int backGroundTop = 0;
    protected final HeroAircraft heroAircraft;
    public final List<AbstractAircraft> enemyAircrafts;
    protected final List<BaseBullet> heroBullets;
    protected final List<BaseBullet> enemyBullets;

    protected final EnemyFactory mobEnemyFactory = new MobEnemyFactory();
    protected final EnemyFactory eliteEnemyFactory = new EliteEnemyFactory();
    protected final EnemyFactory elitePlusEnemyFactory = new ElitePlusEnemyFactory();
    protected final EnemyFactory bossEnemyFactory = new BossEnemyFactory();
    protected SuperBossFactory superBossFactory;

    protected double enemySpawnCycle = 20;
    protected int enemySpawnCounter = 0;
    protected double shootCycle = 20;
    protected int shootCounter = 0;

    // ===== 难度调参：各模式在构造方法里覆盖这几个值 =====
    /** 敌机移动速度倍率（作用于工厂生成的 speedX/speedY） */
    protected double enemySpeedMul = 1.0;
    /** 敌机血量倍率（作用于工厂生成的血量上限） */
    protected double enemyHpMul = 1.0;
    /** 敌方子弹速度倍率 */
    protected double enemyBulletSpeedMul = 1.0;
    /** 敌机独立射击周期（帧）：和英雄机的 shootCycle 解耦，避免全屏子弹 */
    protected double enemyShootCycle = 40;
    protected int enemyShootCounter = 0;

    protected int score = 0;
    protected boolean superBossAlive = false;
    protected volatile boolean gameOverFlag = false;
    protected static final int SUPER_BOSS_SCORE = 200;

    // ===== SurfaceView 渲染相关 =====
    private final SurfaceHolder holder;
    private Thread gameThread;
    private volatile boolean running = false;
    /** 设计坐标 → 真实屏幕的等比缩放与居中偏移 */
    private float scale = 1f;
    private float offsetX = 0f;
    private float offsetY = 0f;
    /** Surface 真实像素尺寸，用于背景铺满整屏 */
    private int surfaceWidth = 0;
    private int surfaceHeight = 0;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 记录初始难度参数，重开一局时复原 */
    private double initialEnemySpawnCycle = -1;
    private double initialShootCycle = -1;

    /** 游戏结束消息：渲染线程 sendEmptyMessage，主线程 Handler 接收处理 */
    public static final int MSG_GAME_OVER = 1;
    /** 主线程 Handler，由 GameActivity 创建并注入 */
    private Handler gameOverHandler;
    /** 保证一局只通知一次，避免 gameOverFlag 多次置位时重复弹窗 */
    private boolean gameOverNotified = false;

    public BaseGame(Context context, String difficulty) {
        super(context);
        // 先加载图片：后面创建英雄机时要用 ImageManager.HERO_IMAGE
        ImageManager.load(context.getApplicationContext());
        // 音频初始化：音效解码进内存，BGM 之后交给 MusicService
        GameAudio.init(context);

        this.gameDifficulty = difficulty;
        this.superBossFactory = new SuperBossFactory();
        heroAircraft = HeroAircraft.getInstance(
                GameConfig.WINDOW_WIDTH / 2,
                GameConfig.WINDOW_HEIGHT - ImageManager.HERO_IMAGE.getHeight(),
                0, 0, 100);
        enemyAircrafts = new LinkedList<>();
        heroBullets = new LinkedList<>();
        enemyBullets = new LinkedList<>();

        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);

        textPaint.setColor(Color.RED);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(22);

        HeroAircraft.getInstance().reset();
        initBackground();
        Log.d(TAG, "BaseGame created, difficulty=" + difficulty);
    }

    protected abstract void initBackground();

    public abstract boolean allowSuperBoss();

    public abstract void increaseDifficulty();

    /** 超级 Boss 出战前的钩子，困难模式在这里提高血量倍率 */
    protected void onBeforeSuperBossSpawn() {
    }

    /** GameActivity 注入主线程 Handler，用来接收「游戏结束」消息 */
    public void setGameOverHandler(Handler handler) {
        this.gameOverHandler = handler;
    }

    /** 音乐开关由难度页传入，本局沿用 */
    public void setMusicEnabled(boolean enabled) {
        GameAudio.setMusicEnabled(enabled);
    }

    public int getScore() {
        return score;
    }

    public boolean isGameOver() {
        return gameOverFlag;
    }

    // ==================== SurfaceHolder.Callback ====================

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        Log.d(TAG, "surfaceCreated");
        if (initialEnemySpawnCycle < 0) {
            initialEnemySpawnCycle = enemySpawnCycle;
            initialShootCycle = shootCycle;
        }
        // 画面就绪即开始播游戏 BGM（音乐开关关闭时 GameAudio 内部直接忽略）
        GameAudio.playBgm();
        startGameLoop();
    }

    private void startGameLoop() {
        Thread t = gameThread;
        if (t != null && t.isAlive()) {
            return;
        }
        running = true;
        gameThread = new Thread(this, "game-loop-thread");
        gameThread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        surfaceWidth = width;
        surfaceHeight = height;
        // 等比缩放：整幅游戏画面完整可见，多出来的地方留黑边（不拉伸变形）
        scale = Math.min(width / (float) GameConfig.WINDOW_WIDTH,
                height / (float) GameConfig.WINDOW_HEIGHT);
        offsetX = (width - GameConfig.WINDOW_WIDTH * scale) / 2f;
        offsetY = (height - GameConfig.WINDOW_HEIGHT * scale) / 2f;
        Log.d(TAG, "surfaceChanged " + width + "x" + height + ", scale=" + scale);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        Log.d(TAG, "surfaceDestroyed, stopping loop");
        stopGameLoop();
        // 离开游戏页就停 BGM 并让服务退出
        GameAudio.stopBgm();
    }

    /** 停线程并 join，防止界面销毁后线程还在往已释放的 Surface 上画 */
    private void stopGameLoop() {
        running = false;
        Thread t = gameThread;
        gameThread = null;
        if (t != null && t.isAlive()) {
            t.interrupt();
            try {
                t.join(2000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // ==================== 渲染线程 ====================

    @Override
    public void run() {
        Log.d(TAG, "render thread start");
        while (running) {
            long frameStart = SystemClock.uptimeMillis();
            if (gameOverFlag) {
                drawFrame();
                break;
            }
            updateGame();
            drawFrame();
            long elapsed = SystemClock.uptimeMillis() - frameStart;
            long rest = FRAME_INTERVAL_MS - elapsed;
            if (rest > 0) {
                try {
                    Thread.sleep(rest);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }
        Log.d(TAG, "render thread exit");
    }

    private void updateGame() {
        propsUpdate();
        enemySpawnProcess();
        shootProcess();
        bulletsMoveAction();
        aircraftsMoveAction();
        crashCheckAction();
        postProcessAction();
        if (heroAircraft.getHp() <= 0) {
            triggerGameOver();
        }
    }

    /**
     * 游戏结束统一入口（可能被渲染线程多个分支触发）：
     * 置标志、播音效、停 BGM、并用 Handler 把消息发回主线程。
     */
    private void triggerGameOver() {
        if (gameOverFlag) {
            return;
        }
        gameOverFlag = true;
        GameAudio.playGameOver();
        GameAudio.stopBgm();
        Log.d(TAG, "game over, score=" + score);
        if (gameOverNotified || gameOverHandler == null) {
            return;
        }
        gameOverNotified = true;
        // 渲染线程不能直接更新 UI，用 Handler 把消息交给主线程的 GameActivity
        Message msg = gameOverHandler.obtainMessage(MSG_GAME_OVER, score, 0);
        msg.sendToTarget();
    }

    private void drawFrame() {
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas == null) {
                return;
            }
            canvas.drawColor(Color.BLACK);
            canvas.save();
            canvas.translate(offsetX, offsetY);
            canvas.scale(scale, scale);

            // 背景无缝滚动：按「真实可见的设计坐标高度」铺够张数，
            // 否则手机比 512:768 更竖长时，下方会先露出一块黑色，要等背景滚下来才补齐
            int bgHeight = background.getHeight();
            int designBottom = GameConfig.WINDOW_HEIGHT;
            if (scale > 0 && surfaceHeight > 0) {
                designBottom = Math.max(designBottom,
                        (int) Math.ceil(surfaceHeight / (double) scale));
            }
            for (int top = backGroundTop - bgHeight; top < designBottom; top += bgHeight) {
                canvas.drawBitmap(background, 0, top, null);
            }
            backGroundTop++;
            if (backGroundTop >= bgHeight) {
                backGroundTop = 0;
            }

            paintImage(canvas, enemyBullets);
            paintImage(canvas, heroBullets);
            paintImage(canvas, enemyAircrafts);
            paintImage(canvas, props);

            Bitmap hero = ImageManager.HERO_IMAGE;
            canvas.drawBitmap(hero,
                    heroAircraft.getLocationX() - hero.getWidth() / 2,
                    heroAircraft.getLocationY() - hero.getHeight() / 2, null);

            paintScore(canvas);
            if (gameOverFlag) {
                paintGameOver(canvas);
            }
            canvas.restore();
        } catch (Exception e) {
            Log.e(TAG, "drawFrame failed", e);
        } finally {
            if (canvas != null) {
                holder.unlockCanvasAndPost(canvas);
            }
        }
    }

    private void paintImage(Canvas canvas, List<? extends AbstractFlyingObject> list) {
        for (AbstractFlyingObject o : list) {
            Bitmap img = o.getImage();
            if (img == null) {
                continue;
            }
            canvas.drawBitmap(img,
                    o.getLocationX() - img.getWidth() / 2,
                    o.getLocationY() - img.getHeight() / 2, null);
        }
    }

    private void paintScore(Canvas canvas) {
        String s = "SCORE: " + score + "   LIFE: " + heroAircraft.getHp();
        canvas.drawText(s, 10, 25, textPaint);
    }

    private void paintGameOver(Canvas canvas) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(40);
        canvas.drawText("GAME OVER", GameConfig.WINDOW_WIDTH / 2f, GameConfig.WINDOW_HEIGHT / 2f, p);
        p.setTextSize(22);
        canvas.drawText("SCORE: " + score, GameConfig.WINDOW_WIDTH / 2f,
                GameConfig.WINDOW_HEIGHT / 2f + 40, p);
        p.setTextSize(18);
        canvas.drawText("点击屏幕重新开始", GameConfig.WINDOW_WIDTH / 2f,
                GameConfig.WINDOW_HEIGHT / 2f + 90, p);
    }

    /** 手指拖动控制英雄机；游戏结束后点一下屏幕重开一局 */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (gameOverFlag) {
                if (action == MotionEvent.ACTION_DOWN) {
                    restartGame();
                }
                return true;
            }
            int x = (int) ((event.getX() - offsetX) / scale);
            int y = (int) ((event.getY() - offsetY) / scale);
            int halfW = ImageManager.HERO_IMAGE.getWidth() / 2;
            int halfH = ImageManager.HERO_IMAGE.getHeight() / 2;
            x = Math.max(halfW, Math.min(GameConfig.WINDOW_WIDTH - halfW, x));
            y = Math.max(halfH, Math.min(GameConfig.WINDOW_HEIGHT - halfH, y));
            heroAircraft.setLocation(x, y);
            return true;
        }
        return super.onTouchEvent(event);
    }

    /** 重开一局：清空场上对象、复位英雄机与难度参数，再启动渲染线程 */
    public void restartGame() {
        Log.d(TAG, "restart game");
        enemyAircrafts.clear();
        heroBullets.clear();
        enemyBullets.clear();
        props.clear();
        score = 0;
        enemySpawnCounter = 0;
        shootCounter = 0;
        enemyShootCounter = 0;
        backGroundTop = 0;
        superBossAlive = false;
        gameOverNotified = false;
        if (initialEnemySpawnCycle > 0) {
            enemySpawnCycle = initialEnemySpawnCycle;
            shootCycle = initialShootCycle;
        }
        heroAircraft.reset();
        gameOverFlag = false;
        // 重开一局，BGM 重新开始（若音乐开关关闭则内部忽略）
        GameAudio.playBgm();
        startGameLoop();
    }

    // ==================== 原有游戏逻辑（保持不变） ====================

    private void propsUpdate() {
        Iterator<BaseProp> propIterator = props.iterator();
        while (propIterator.hasNext()) {
            BaseProp prop = propIterator.next();
            prop.forward();
            if (prop.notValid()) {
                propIterator.remove();
            }
        }
    }

    private void enemySpawnProcess() {
        enemySpawnCounter++;
        if (allowSuperBoss() && score >= SUPER_BOSS_SCORE && !superBossAlive) {
            try {
                onBeforeSuperBossSpawn();
                AbstractAircraft superBoss = superBossFactory.createEnemy();
                applyEnemyDifficulty(superBoss);
                enemyAircrafts.add(superBoss);
                superBossAlive = true;
                // Boss 机背景音乐出现时，暂停/替换游戏背景音乐
                GameAudio.playBossBgm();
            } catch (Exception e) {
                Log.e(TAG, "create super boss failed", e);
            }
        }

        if (enemySpawnCounter >= enemySpawnCycle) {
            enemySpawnCounter = 0;
            double random = Math.random();
            if (random < 0.5) {
                addEnemy(mobEnemyFactory);
            } else if (random < 0.8) {
                addEnemy(eliteEnemyFactory);
            } else if (random < 0.95) {
                addEnemy(elitePlusEnemyFactory);
            } else {
                addEnemy(bossEnemyFactory);
            }
            increaseDifficulty();
        }
    }

    /** 生成敌机并按当前模式的速度/血量倍率调整 */
    private void addEnemy(EnemyFactory factory) {
        AbstractAircraft enemy = factory.createEnemy();
        applyEnemyDifficulty(enemy);
        enemyAircrafts.add(enemy);
    }

    private void applyEnemyDifficulty(AbstractAircraft enemy) {
        if (enemySpeedMul != 1.0) {
            enemy.setSpeedX((int) Math.round(enemy.getSpeedX() * enemySpeedMul));
            enemy.setSpeedY((int) Math.round(enemy.getSpeedY() * enemySpeedMul));
        }
        if (enemyHpMul != 1.0) {
            enemy.scaleHp(enemyHpMul);
        }
    }

    private void shootProcess() {
        // 英雄机保持自己的射击节奏
        shootCounter++;
        if (shootCounter >= shootCycle) {
            shootCounter = 0;
            heroBullets.addAll(heroAircraft.shoot());
        }

        // 敌机用自己的节奏开火：原来所有敌机都跟着英雄机的 shootCycle 一起打，
        // 后期场上一堆敌机时子弹成片，这是「子弹太多」的主因
        enemyShootCounter++;
        if (enemyShootCounter >= enemyShootCycle) {
            enemyShootCounter = 0;
            for (AbstractAircraft enemy : enemyAircrafts) {
                for (BaseBullet b : enemy.shoot()) {
                    if (enemyBulletSpeedMul != 1.0) {
                        b.setSpeedX((int) Math.round(b.getSpeedX() * enemyBulletSpeedMul));
                        b.setSpeedY((int) Math.round(b.getSpeedY() * enemyBulletSpeedMul));
                    }
                    enemyBullets.add(b);
                }
            }
        }
    }

    protected void bulletsMoveAction() {
        for (BaseBullet bullet : heroBullets) {
            bullet.forward();
        }
        for (BaseBullet bullet : enemyBullets) {
            bullet.forward();
        }
    }

    protected void aircraftsMoveAction() {
        for (AbstractAircraft e : enemyAircrafts) {
            e.forward();
        }
    }

    protected void crashCheckAction() {
        // 1. 英雄子弹撞敌机
        for (BaseBullet bullet : heroBullets) {
            for (AbstractAircraft enemy : enemyAircrafts) {
                if (bullet.crash(enemy)) {
                    bullet.vanish();
                    GameAudio.playBulletHit();   // 英雄子弹击中敌机
                    enemy.decreaseHp(bullet.getPower());
                    if (enemy.getHp() <= 0) {
                        enemy.vanish();
                        score += getEnemyScore(enemy);
                        dropProp(enemy);
                        if (enemy instanceof SuperBoss) {
                            superBossAlive = false;
                            // 超级 Boss 被击落，BGM 切回游戏背景音乐
                            GameAudio.playBgm();
                        }
                    }
                }
            }
        }

        // 2. 敌机子弹撞英雄机
        for (BaseBullet bullet : enemyBullets) {
            if (bullet.crash(heroAircraft)) {
                bullet.vanish();
                GameAudio.playBulletHit();   // 敌机子弹击中英雄机
                heroAircraft.decreaseHp(bullet.getPower());
                if (heroAircraft.getHp() <= 0) {
                    triggerGameOver();
                }
            }
        }

        // 3. 英雄机撞敌机
        for (AbstractAircraft enemy : enemyAircrafts) {
            if (enemy.crash(heroAircraft)) {
                enemy.vanish();
                heroAircraft.decreaseHp(Integer.MAX_VALUE);
                triggerGameOver();
            }
        }

        // 4. 英雄机吃道具
        Iterator<BaseProp> pIter = props.iterator();
        while (pIter.hasNext()) {
            BaseProp prop = pIter.next();
            if (prop.crash(heroAircraft) && prop.isValid()) {
                prop.vanish();
                pIter.remove();
                handleProp(prop);
            }
        }
    }

    private int getEnemyScore(AbstractAircraft e) {
        if (e instanceof EliteEnemy) {
            return 10;
        }
        if (e instanceof ElitePlusEnemy) {
            return 30;
        }
        if (e instanceof BossEnemy) {
            return 100;
        }
        if (e instanceof SuperBoss) {
            return 300;
        }
        return 10;
    }

    private void dropProp(AbstractAircraft e) {
        int x = e.getLocationX();
        int y = e.getLocationY();
        double r = Math.random();
        if (e instanceof EliteEnemy) {
            if (r < 0.3) {
                createProp(x, y);
            }
        } else if (e instanceof ElitePlusEnemy) {
            if (r < 0.6) {
                createProp(x, y);
            }
        } else if (e instanceof BossEnemy) {
            createProp(x, y);
        } else if (e instanceof SuperBoss) {
            for (int i = 0; i < 3; i++) {
                createProp(x + (i - 1) * 40, y);
            }
        }
    }

    private void createProp(int x, int y) {
        double r = Math.random();
        String t;
        if (r < 0.2) {
            t = "hp";
        } else if (r < 0.4) {
            t = "fire";
        } else if (r < 0.6) {
            t = "firePlus";
        } else if (r < 0.8) {
            t = "bomb";
        } else {
            t = "freeze";
        }
        BaseProp p = PropSimpleFactory.createProp(t, x, y, 0, 6);
        if (p != null) {
            props.add(p);
        }
    }

    /** 场上是否还有存活的超级 Boss */
    private boolean hasAliveSuperBoss() {
        for (AbstractAircraft e : enemyAircrafts) {
            if (e instanceof SuperBoss && e.isValid()) {
                return true;
            }
        }
        return false;
    }

    private void handleProp(BaseProp p) {
        Log.d(TAG, "prop picked: " + p.getClass().getSimpleName());
        if (p instanceof BombProp) {
            // 英雄机与炸弹道具碰撞
            GameAudio.playBombExplosion();
            BombProp bp = (BombProp) p;
            for (AbstractAircraft e : enemyAircrafts) {
                bp.addObserver(e);
            }
            for (BaseBullet b : enemyBullets) {
                bp.addObserver(b);
            }
            bp.notifyBomb();
            if (superBossAlive && !hasAliveSuperBoss()) {
                superBossAlive = false;
            }
        } else if (p instanceof FreezeProp) {
            // 非炸弹道具：吃到补给
            GameAudio.playGetSupply();
            FreezeProp fp = (FreezeProp) p;
            for (AbstractAircraft e : enemyAircrafts) {
                fp.addObserver(e);
            }
            for (BaseBullet b : enemyBullets) {
                fp.addObserver(b);
            }
            fp.notifyFreeze();
        } else {
            // 非炸弹道具：吃到补给
            GameAudio.playGetSupply();
            p.active(heroAircraft);
        }
    }

    protected void postProcessAction() {
        enemyBullets.removeIf(o -> o.notValid());
        heroBullets.removeIf(o -> o.notValid());
        enemyAircrafts.removeIf(o -> o.notValid());
        props.removeIf(o -> o.notValid());
    }

    public List<BaseBullet> getHeroBullets() {
        return heroBullets;
    }

    public List<BaseBullet> getEnemyBullets() {
        return enemyBullets;
    }

    public List<BaseProp> getProps() {
        return props;
    }
}
