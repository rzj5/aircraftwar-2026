# 迭代说明（ITERATIONS）

按时间顺序记录每一轮迭代：**改了什么 / 为什么改 / 实测结果**。每轮的代码改动与本文件对应条目在同一提交里入库。

实测环境（后续各轮共用，不再重复）：
- 主机 Windows；Android SDK 置于**不含中文的路径**（写作时用 `C:/androidsdk`，可换成任意 ASCII 路径），已装 platform-tools、platforms android-30/34、build-tools 34.0.0、emulator、`system-images;android-30;google_apis;x86_64`。复现时请把下文命令里的 SDK 路径替换为你自己的。
- 构建：JDK 17（`jdk-17.0.2`，含 `jlink`）+ Gradle 8.7，`gradle --no-daemon assembleDebug`。
- 运行：Android Emulator 37.3.10.0，AVD `aw30`（Android 11 / API 30 / 1080×2340），`-gpu swiftshader_indirect` 软件渲染。

---

## 第 0 轮　基线：Windows 桌面版源码入库

**改动内容**
- 新建仓库，收录原始桌面版：`desktop/src`（`edu.hitsz` 包下 aircraft/application/audio/basic/bullet/dao/entity/prop/strategy/ui 共 3521 行）、`desktop/test`、`desktop/uml`、三个难度成绩文件、IntelliJ 模块文件 `desktop/AircraftWar-base.iml`。
- 新增 `README.md`、`.gitignore`（排除 `build/`、`out/`、`local.properties`、`.idea/`、`*.apk`、`*.class` 等）。

**改动原因**
- 迁移必须有可对照的"迁移前"版本。桌面版是课程的原始工程，先原样入库，后续每轮 Android 实现都能与它逐类对照。
- 该版本此前已在主机上实际编译运行通过（`javac` + `java -cp build edu.hitsz.application.Main`），并修过 3 个启动缺陷（UI Designer 空桩方法、音频资源不在 classpath、`mark/reset` 不支持），因此作为可信基线。

**实测结果**
- 桌面版可正常启动、进入游戏并完成一局：菜单三档难度 → 游戏内 `SCORE:0 / LIFE:100` → 敌机生成与自动射击 → 一局结束弹「游戏结束！输入姓名：」→ 成绩写入对应难度 txt → 排行榜显示 → 返回主菜单可重开。
- 该轮只做代码入库，未改动任何桌面版功能。

---

## 第 1 轮　Android 移植完成：从空壳到可玩

按 PPT《实验2》p5 的四步迁移路线推进，每步走完即提交，本轮的五个子步骤对应原工程的 5 次中间提交（step1–step5）。

**改动内容（本仓库落地的最终树）**
- 新增独立 Android 工程 `android/`：`settings.gradle`、项目级与模块级 `build.gradle`（AGP 8.5.2 / namespace `edu.hitsz.aircraftwar` / `compileSdk 34` / **`minSdk 30`** / Java 17）、`gradle.properties`、`AndroidManifest.xml`（MainActivity 为 LAUNCHER、GameActivity、RankActivity 三个 `<activity>`，全部 portrait）。
- 新增布局与主题：`res/layout/activity_main.xml`（标题 + 三档难度按钮 `button_easy/normal/hard` + `button_rank` + `switch_music`）、`activity_rank.xml`（`rank_title` / `rank_list` / `button_back`）、`res/values/strings.xml`、`themes.xml`。
- 资源：`res/drawable` 16 张图（**全部改小写**：`elitePlus.png→elite_plus.png`、`elitePro.png→elite_pro.png`、`prop_bulletPlus.png→prop_bullet_plus.png`、`bg2/3/4.jpg→bg_easy/normal/hard.jpg`）；`res/raw` 6 个音频（`bgm.wav`、`bgm_boss.wav`、`bullet_hit.wav`、`bomb_explosion.wav`、`get_supply.wav`、`game_over.wav`）。
- 纯逻辑类照搬（改包名即可）：`basic/AbstractFlyingObject`、`aircraft/*`（含 4 类敌机 + 超级 Boss + 5 个工厂 + 观察者接口）、`bullet/*`、`strategy/*`（单发/双发/扇形/环射/不开火）、`prop/*`（5 种道具 + 工厂）。
- 平台相关实现替换：
  - `Main`(JFrame/JPanel) → `MainActivity`（三种难度按钮各建 Intent 带 `extra_difficulty` 跳 `GameActivity`，实验3 p17 三步式页面跳转）。
  - `BaseGame extends JPanel + javax.swing.Timer` → `BaseGame extends SurfaceView implements SurfaceHolder.Callback, Runnable`；`surfaceCreated` 起 `game-loop` 线程、`surfaceChanged` 取真实宽高算 `scale = min(w/512, h/768)` 与居中偏移、`surfaceDestroyed` 置 `running=false` 并 `join(1000)`；`run()` 内 `lockCanvas → 绘制 → unlockCanvasAndPost`，`TICK_INTERVAL = 40ms`。
  - `ImageManager`(`ImageIO.read` 相对路径) → `image/BitmapManager`（16 个静态 Bitmap，`load(Context)` 内 `if (loaded) return;` 一次性 `BitmapFactory.decodeResource`，用 `getApplicationContext()`）。
  - 鼠标拖拽(`HeroController.mouseDragged`) → `setOnTouchListener`，`ACTION_DOWN/MOVE` 里把屏幕坐标反算成 512×768 虚拟坐标并夹紧边界。
  - `AudioManager`(`AudioSystem`) → `music/MyMediaPlayer`（单例、`MediaPlayer.create` + `setLooping(true)`，同曲在播则早退）与 `music/MySoundPool`（`AudioAttributes` USAGE_GAME + `setMaxStreams(6)`，`load` 缓存 soundId）。
  - `JOptionPane.showInputDialog` → `BaseGame` 子线程结束时 `mainHandler.sendMessage(MSG_GAME_OVER, GameResult)`，由 `GameActivity` 在主线程弹 `AlertDialog + EditText`（实验3 p30-p32 的 Handler 用法）。
  - 成绩存储 `ScoreDaoImpl` 从「相对路径 txt」改为 `context.getFilesDir()/{difficulty}_score.txt`；时间字段用 `Date + SimpleDateFormat` 替代 `LocalDateTime`。
- 本轮实测中发现并修掉的三个问题：① 排行榜行文字在深色背景上不可见（`RankActivity` 动态 TextView 未设色）→ 加 `setTextColor(Color.WHITE)`；② BGM 开局不播放（`play()` 只在 Boss 相关处调用）→ `surfaceCreated` 开头补 `MyMediaPlayer.play(R.raw.bgm)`；③ 困难模式超级 Boss 血量倍率的方法没有调用点 → 见第 2 轮单独修复。

**改动原因**
- PPT 明确要求「纯逻辑照搬、平台实现替换」，保留原有类结构与调用关系才能让两版代码逐类对照。
- 资源必须全小写，否则 `R` 不生成、编译报 `Cannot resolve symbol R`。
- 绘制必须离开主线程，否则每帧绘制会把 UI 线程占满。

**实测结果（Android Emulator 37.3.10.0 / AVD `aw30` / API 30 / 1080×2340 / swiftshader 软件渲染）**
- 构建：`gradle --no-daemon assembleDebug` → `BUILD SUCCESSFUL`，产物 `app-debug.apk`（17,485,239 B）。
- 安装启动：`adb install -r` → `Success`；`am start` → `Displayed edu.hitsz.aircraftwar/.MainActivity: +1s27ms`，菜单三个难度按钮与音乐开关正常渲染。
- 进入游戏：点「普通模式」→ `Displayed ... GameActivity: +292ms`，HUD 显示 `SCORE: 10 / LIFE: 100`，英雄机、多类敌机、背景滚动、自动射击均正常，Logcat 无 `FATAL EXCEPTION`。
- 触屏拖动：`input swipe 540 1750 200 1500 500` 后英雄机移到左下；本局自然结束时 `SCORE: 80 / LIFE: 0` 并弹出「游戏结束 / 本局得分：80 / 输入姓名」。
- 成绩与排行榜：输入 `leadtest` 保存后落地 `leadtest,80,2026-11-25 09:42:09,normal`；排行榜显示「normal 难度 得分排行榜 / 1. leadtest 80 分」。
- 重开局：返回主菜单再选难度，HUD 从 `SCORE: 0 / LIFE: 100` 重新开始。
- 线程自查：游戏内 `ps -AT | grep -c game-loop` = 1，按返回键后 = 0（绘制线程已停）。
- 音频：进游戏 3 s 与 8 s 分别查 `dumpsys media.audio_flinger` 均为 `1 active` 的 BGM 轨；关掉音乐开关后 `0 active`。

> 提交组织说明：原工程的 step1–step5 五次中间提交里有三次（step1/step2/step4）单独编译会失败（`MainActivity` 提前引用了尚未加入的 `music` 包与 `GameActivity`）。为了让老师拿到的每一个提交都能编译运行，本仓库把这一段重组为一个完整的「第 1 轮」，逐子步骤的改动仍按 step1–step5 在下面写清。

---

## 第 2 轮　修复：困难模式超级 Boss 血量倍率不生效

**问题现象**
困难模式下超级 Boss 血量与普通模式完全相同（均为 300），三档难度只有敌机生成节奏和射击节奏不同，"困难"缺少设计中的血量加成。

**原因**
桌面版 `edu.hitsz.application.HardGame.action()` 的每局开始时调用 `applyBossHpMultiplier()`：`bossHpMul += 0.2; superBossFactory = new SuperBossFactory(bossHpMul);`。
迁移时按 PPT「照搬纯逻辑」把 `applyBossHpMultiplier()` 方法原样搬进了 Android 的 `business/HardGame.java`，但没有搬调用点（桌面版在 `action()` 里，Android 的循环已上移到 `BaseGame.run()`）→ 方法成为死代码，倍率永远停留在初始值 `1.0`。

**改动内容**
- `android/app/src/main/java/edu/hitsz/aircraftwar/business/HardGame.java`：在构造器末尾（设置 `enemySpawnCycle = 12; shootCycle = 15;` 之后）调用一次 `applyBossHpMultiplier();`，并补 `Log.i(TAG, "困难模式开局，超级Boss血量倍率=" + bossHpMul);`（`TAG = "HardGame"`），使倍率可在 Logcat 直接核对。
- `android/app/src/main/java/edu/hitsz/aircraftwar/business/BaseGame.java`：`enemySpawnProcess()` 中生成超级 Boss 时先取出实例再入列，并 `Log.i(TAG, "生成超级 Boss，血量=" + superBoss.getMaxHp());`（异常分支 `Log.e(TAG, "生成超级 Boss 失败", e);`），用于实测取证。

**改动原因**
- 最小改动：不改变类结构、不引入新状态，只补回漏掉的调用点，与桌面版语义一致（每开一局困难模式倍率累加 0.2）。
- 加日志是为了让"倍率确实生效"这件事有可复核的运行时证据，而不是只靠读代码推断。

**实测结果**
- 构建：`assembleDebug` → `BUILD SUCCESSFUL`。
- 困难模式进游戏后 Logcat：`HardGame: 困难模式开局，超级Boss血量倍率=1.2`。
- 普通模式打到 200 分以上时 Logcat：`BaseGame: 生成超级 Boss，血量=300`（无倍率），画面出现巨型 Boss 且可被击落。
- 困难模式超级 Boss 血量应为 300 × 1.2 = 360：倍率 `1.2`（Logcat 实测）与基础血量 `300`（普通模式 Logcat 实测）都有运行时证据，但**困难模式下未直接观测到超级 Boss 血条**（困难模式节奏快，自动化脚本打到 110 分即结束），360 这一数值由两个实测值按 `SuperBossFactory((int)(300*hpMultiplier))` 推算得出，不作为独立实测结论。

---

## 第 4 轮　实验四：排行榜页 ListView + SQLite 改造

**问题现象**
实验二/三阶段排行榜页是 `LinearLayout` 动态 `addView` 的临时实现，成绩存在 `context.getFilesDir()/<difficulty>_score.txt`，没有列表适配器、没有删除、没有数据库，不符合《实验四》PPT「ListView + 自定义 Adapter + 删除 + SQLite」的四项硬性要求。

**原因**
实验四 PPT p4/p9/p12 要求：ListView 纵向排列、第一名高亮、自定义 Adapter + `notifyDataSetChanged()`、行末删除按钮同步移除数据源、`SQLiteOpenHelper` 子类 `RankDbHelper`（`rank.db`，表 `rank(_id INTEGER PRIMARY KEY, name TEXT, score INTEGER, time TEXT)`）、存储实现可替换而对外 DAO 接口不变。

**改动内容**
- 新增 `adapter/RankAdapter.java`：继承 `BaseAdapter`，实现 `getView/getCount/getItem/getItemId` 四方法；`ViewHolder` 复用 `convertView`；`position == 0` 第一名高亮；Adapter 内部绑定行末删除按钮，点击后通过 DAO 删除并 `notifyDataSetChanged()`。
- 新增 `dao/RankDbHelper.java`：`SQLiteOpenHelper` 子类，`DB_NAME="rank.db"`、`DB_VERSION=1`，`onCreate` 建表 `rank(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, score INTEGER, time TEXT, difficulty TEXT)`，`onUpgrade` 先 DROP 再重建。
- 改写 `dao/ScoreDaoImpl.java`：类名与构造器签名 `(Context, String)` 不变，`ScoreDao` 接口一字未改；内部由文件读写换成 SQLite CRUD；`difficulty` 作 WHERE 条件实现三档隔离；首次启动把旧 `*_score.txt` 一次性迁入数据库并把原文件重命名为 `.migrated`。
- 改写 `RankActivity`、`activity_rank.xml`；新增 `item_rank.xml`；`strings.xml` 追加相关文案。

**改动原因**
PPT 明确要求「数据视图分离」：Activity 与 Adapter 只依赖 `ScoreDao` 接口，存储从文件换成 SQLite 时上层无需改动。保留接口与类名是最小改动的体现。

**实测结果**
在 `emulator-5554`（API 30）上 10 项全部通过：空榜提示、列表渲染、①高亮、`＋添加 Bob/900`、删除后列表与数据源同步、force-stop 重进数据仍在、`run-as edu.hitsz.aircraftwar cat databases/rank.db` 见 20480 字节、三档难度数据隔离、困难模式 90 分经真实游戏链路写入、旧 txt 迁移成功。截图：`exp4_rank_final.png`。本人复核 `git diff --stat dao/ScoreDao.java` 为空、独立 `assembleDebug` 成功。

---

## 第 5 轮　实验五：联机对战 + 云排行榜（网络功能）

**问题现象**
原工程无任何网络功能：Manifest 无 INTERNET 权限，客户端无 Socket / HTTP 代码，主菜单无联机入口。不满足《实验五》PPT「联机对战（必做）+ 至少一项其他网络功能（必做）」两项硬性要求。

**原因**
实验五 PPT 要求：C/S 架构、独立 Java 服务端 `ServerSocket` 监听 8888；客户端子线程联网、Handler 回主线程刷 UI；TCP 一行一帧 JSON（`println`/`readLine`）；Android 9+ 明文流量需 `usesCleartextTraffic`；云排行榜走 OkHttp `POST/GET /api/ranks`。

**改动内容**
- 新增独立 Java 服务端 `server/`（纯 JDK 17 零依赖）：`BattleServer.java`（8888，配对/转发/结算）、`RankHttpServer.java`（8080，HTTP 云排行榜）、`RankStore.java`（文件持久化）、`ServerMain.java`；`build.sh`/`run.sh`/`README.md`/`test/` 测试脚本。
- 客户端新增 `net/` 包：`BattleClient.java`（Socket 长连接、子线程 `readLine()`、Handler 主线程回调、报文解析与失败兜底）、`CloudRankClient.java`（OkHttp `enqueue` 异步、Gson 解析、回调切主线程）、`NetConfig.java`（SharedPreferences 记住服务器地址，默认 `10.250.126.251` / `8888` / `http://10.250.126.251:8080`，界面可改）。
- 新增 `CloudRankActivity` + `activity_cloud_rank.xml` + `CloudRankAdapter`：云排行榜 GET 展示、POST 上传成绩、服务器地址可改、失败提示带实际地址。
- 新增 `overlay_battle.xml` 联机浮层；`GameActivity` 增加联机分支（`EXTRA_ONLINE`/`EXTRA_SERVER_HOST`/`EXTRA_SERVER_PORT`）：叠浮层显示对手分数与连接状态，我方阵亡先发 DEAD 等服务端结算，双方分数与胜负弹窗后再存成绩跳排行榜。
- `BaseGame`：分数变化时 `reportScoreIfChanged()` 发 SCORE 帧，阵亡时 `sendDead(score)`；`setBattleClient()` 注入客户端。
- `MainActivity`：主菜单新增「联机对战」（弹窗填 IP/端口）与「云排行榜」两个入口；`AndroidManifest.xml` 加 INTERNET 权限与 `usesCleartextTraffic="true"`，注册 `CloudRankActivity`。
- `build.gradle` 加 okhttp 4.12.0（排除 kotlin-stdlib-jdk7/jdk8 + force kotlin-stdlib 1.9.22）与 gson 2.10.1。

**改动原因**
服务端独立进程便于部署到 PC / 局域网 / 云服务器，手机客户端只负责连接与 UI；默认地址填本机 WLAN IPv4，避免真机上误用模拟器专用地址 `10.0.2.2`。

**实测结果**
- 服务端 PC 自测 9 组 / 48 断言全过：TCP 15/15、HTTP 15/15、健壮性 6/6、并发 4/4（约 374 req/s）、重启恢复、Ctrl+C 端口释放。
- 客户端：`gradle clean assembleDebug` → `BUILD SUCCESSFUL in 23s`，APK 18,947,538 字节；`lintDebug` → `BUILD SUCCESSFUL`，Errors 0 / Fatal 0 / Warnings 39；Manifest 权限与 Cleartext、线程边界、换行分帧、失败兜底、计分上报挂点均已静态审查通过。
- **按用户 2026-12-01 最新要求，未再启动模拟器做双端联调**；双端配对、实时同步、结算在手机上的表现留给用户在真机上验证。详见 `aw/test-report.md`。

---

## 第 6 轮　真机反馈修复：模型尺寸、子弹可见度、菜单视觉

**问题现象**
用户真机截图反馈三点：① 英雄机与 Boss 在屏幕上过大（英雄机几乎占满屏宽）；② 子弹几乎看不见；③ 开始的难度选择页过于简陋，与成熟射击游戏差距明显。

**原因**
- 桌面版 512×768 虚拟坐标下的原图（英雄机 100×83、Boss 300×200）在高分屏等比放大后视觉过大；子弹原图仅 10×25 px，缩放后只有几像素宽，且红色 HUD 字压在亮背景上对比度差。
- `activity_main.xml` 是默认 Button 竖排，没有主题化设计；参考了 GitHub 上成熟的雷电类项目 `HurTeng/StormPlane`（SurfaceView 纵版射击，深色仪表盘/高对比战斗配色）的视觉方向后重做菜单。

**改动内容**
- `image/BitmapManager.java`：新增 `scale()` 方法，加载时一次性把英雄机缩到 58 px 宽、超级 Boss 缩到 150 px 宽（高采样缩放，符合实验2 p24「图片只 decode 一次并缓存」）。
- `business/BaseGame.java`：HUD 改为半透明圆角底板 + 白色带阴影文字（不再红色裸字）；子弹绘制时叠加一条半透明发光轨迹（`bulletGlowPaint`），碰撞与速度逻辑不变。
- `res/layout/activity_main.xml`：重做难度选择页——深空背景 `bg_menu.xml`（bg_easy + 深色渐变遮罩）、战机图标、分组标题「选择作战难度 / 其他功能」、全宽主按钮 `btn_mode.xml`（青蓝渐变+描边+按下态）、次按钮 `btn_secondary.xml`、更清晰的音乐开关。
- 参考来源：`https://github.com/HurTeng/StormPlane`（1,075★，雷电类 SurfaceView 射击游戏，战斗特效与 UI 配色成熟）。仅借鉴视觉方向，未引入其代码或资源。

**改动原因**
只针对用户反馈的三点做最小修改：缩放和发光都在加载/绘制层，不改游戏逻辑、碰撞判定和实验4/5的网络代码；菜单只换布局与 drawable，所有按钮 id 与监听保持不变。

**实测结果**
`gradle clean assembleDebug`/`assembleDebug` → BUILD SUCCESSFUL，APK 19,075,631 字节，已复制到交付路径。**按用户要求不在模拟器上实机验证**，视觉与操控效果待用户手机安装后确认。

---

## 第 7 轮　依据真机录屏的问题修复：菜单首屏、HUD、视觉缩放与碰撞解耦、子弹可见度

**问题现象**
用户提供真机录屏 `Screenrecording_20261201_101654.mp4`（1080×2400，19.76 s），逐秒抽帧通读后发现：
1. 00:00–00:02 难度选择页首屏底部截断，音乐/音效开关需要下滑才能看到、碰到。
2. 00:14–00:17 战斗 HUD（SCORE/LIFE）字号偏小、半透明底板偏暗，压在亮背景上可读性一般。
3. 00:04–00:16 大型敌机（BossEnemy，原图 elitePro.png 100×83）在虚拟 512 宽中占位偏大，对比视觉缩小后的英雄机显得失衡。
4. 全程子弹（原图 bullet_hero.png 10×25）与敌机相比不显眼，第6轮叠的半透明发光在亮云背景上对比不足。
5. 回查第6轮改动发现一处隐患：`BitmapManager` 用 `createScaledBitmap` 缩图后，`AbstractFlyingObject.getWidth()/getHeight()` 在 `width == -1` 时取 `image.getWidth()`，英雄机与超级Boss的碰撞宽高/边界/子弹发射点被连带改变，违反"缩放只影响视觉"的约束。

**原因**
- 菜单 LinearLayout 顶部 padding 48dp + 图标 60dp + 标题/副标题 + 3×56dp 主按钮 + 3×50dp 功能按钮 + 各段 margin + Switch 总高度超过首屏可视高度；ScrollView 能滚动但开关不在首屏。
- HUD 18f 字、176×50 底板（alpha 120）与亮云背景对比不足。
- 第6轮只缩放了 HERO 与 SUPER_BOSS 的 Bitmap，`BOSS_ENEMY = decode(R.drawable.elite_pro)` 未做视觉缩放；同时缩放 Bitmap 改变了逻辑尺寸。
- 子弹原图仅 10×25 px，10f 宽半透明光晕（alpha 180）在亮背景下不突出。

**改动内容（均为最小改动，不改碰撞/血量/速度/得分/道具/生成规则，难度按钮 id 与监听不变）**
- `image/BitmapManager.java`：全部实体 Bitmap 恢复加载原图（不再 `createScaledBitmap`）；新增三个只在绘制阶段使用的视觉缩放常量 `HERO_VISUAL_SCALE=0.58f`、`SUPER_BOSS_VISUAL_SCALE=0.50f`、`BOSS_ENEMY_VISUAL_SCALE=0.72f`。
- `basic/AbstractFlyingObject.java`：新增 `public float getVisualScale()` 默认返回 1f；`getWidth()/getHeight()/forward()/crash()` 完全不变，逻辑尺寸仍按原图 100×83 / 300×200 / 100×83 计算。
- `aircraft/HeroAircraft.java`、`aircraft/SuperBoss.java`、`aircraft/BossEnemy.java`：各自 override `getVisualScale()` 返回对应常量，不覆写任何逻辑方法。
- `business/BaseGame.java`：新增 `drawFlyingObject()`，绘制时 `canvas.translate(locationX, locationY) + canvas.scale(visualScale, visualScale)` 后画原图，绘制完 restore；`paintObjects()` 与英雄机绘制统一走该方法；子弹叠高对比核心 + 描边（先 alpha235 的暖色圆角底，再白色 2px 核心），HUD 改为 20f 字 + 196×54 底板（alpha 165）。碰撞判定、敌人生成、计分、输入映射全部不变。
- `res/layout/activity_main.xml`：压缩首屏高度——top padding 48→20dp、底 padding 32→12dp、图标 60→46dp、标题 34→28sp、副标题下边距 28→14dp、主按钮 56→50dp、次按钮 50→44dp、各段 margin 收紧；按钮 id 与 MainActivity 监听保持原样。

**改动原因**
第6轮的视觉缩放改正为纯绘制缩放，恢复与桌面版逐行一致的逻辑尺寸；录屏中确认的三处观感问题按"外观/布局层最小修改"处理，不触碰游戏平衡、网络功能与实验4/5成果，保证老师验收时功能口径一致。

**实测结果（构建与静态检查，按用户要求不跑模拟器，真机由用户验证）**
- 在工程 `android/` 目录下以 `JAVA_HOME=<JDK17> ANDROID_HOME=<SDK路径> gradle --no-daemon clean assembleDebug lintDebug` 构建 → `BUILD SUCCESSFUL in 44s`（45 actionable tasks），编译无错误。
- lint XML 报告 `app/build/reports/lint-results-debug.xml`：40 issues，全部 Warning，Errors 0 / Fatal 0（与第4/5轮基线持平，无新增 Error/Fatal）。
- APK `app/build/outputs/apk/debug/app-debug.apk` = 18,951,203 字节，已复制到本工作区 `aw/AircraftWar2026-exp45.apk` 供手机安装。
- 视觉与操控效果待用户手机安装后确认；本次没有模拟器/真机运行证据，不声称"已验证通过"。
