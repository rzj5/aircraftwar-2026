# AI 使用日志（实验二 · 从 Windows 到 Android）

> 格式按指导书要求：**原本想怎么做 / 采纳了什么 / 我改了什么**。
> 下面每一条都是我实际遇到问题时的记录，提交前请核对"我改了什么"这一栏，确保写的是自己真实做过的修改。

## 1. 环境搭建：Gradle 本体下载卡死

- **原本想怎么做**：直接在 Android Studio 里新建工程、点 Sync，让 `gradlew` 自己下载 Gradle。
- **采纳了什么**：确认是 `services.gradle.org` 在这台机器上速度极差（半小时只下到 60 MB/131 MB）；改用腾讯镜像 `mirrors.cloud.tencent.com/gradle/` 下载同一版本 `gradle-9.4.1-bin.zip`，解压到 `D:\Android\gradle-9.4.1`，用 `gradle.bat` 直接构建。
- **我改了什么**：自己确认了 `gradle-wrapper.properties` 里的版本号是 9.4.1，保持工程配置不变，只换了下载渠道；后续构建命令改为 `D:\Android\gradle-9.4.1\bin\gradle.bat assembleDebug`。

## 2. 依赖拉不下来：Maven Central 解析失败

- **原本想怎么做**：报错是 `Could not GET '...kotlin-stdlib-jdk7-1.8.22.jar'`，第一反应是网络断了。
- **采纳了什么**：AI 指出是本机 DNS 解析不到 `repo.maven.apache.org`（错误信息"不知道这样的主机"），不是网络断开；解决方案是在 `settings.gradle` 的 `pluginManagement` 和 `dependencyResolutionManagement` 里，把阿里云镜像（google / public / gradle-plugin）放到 `google()`、`mavenCentral()` 前面。
- **我改了什么**：自己动手改了 `settings.gradle` 两处 repositories，镜像顺序放在最前，其余配置没动。

## 3. 代码迁移：Swing 依赖清理

- **原本想怎么做**：把 Windows 端的 46 个类整包复制到 Android 工程，指望编译报错再一个个改。
- **采纳了什么**：按"可复用/需替换"先盘点：`basic`、`aircraft`、`bullet`、`prop`、`strategy` 整包复用；`ImageIO`→`BitmapFactory`、`BufferedImage`→`Bitmap`、`JPanel`+`Timer`→`SurfaceView`+线程；`ui`（GameFrame/StartMenuPanel/RankPanel）和 `dao` 暂时不搬。
- **我改了什么**：自己做了 4 次全局替换（`BufferedImage`→`Bitmap`、`Main.WINDOW_*`→`GameConfig.*`），并手工清掉了 `javax.swing`、`java.awt`、`AudioManager`、`JOptionPane` 引用；`FireSupplyProp`/`FirePlusSupplyProp` 里的 `SwingUtilities.invokeLater` 改成直接切换策略对象。

## 4. 游戏循环：SurfaceView 与线程生命周期

- **原本想怎么做**：把 `BaseGame` 里的 `Timer` 换成 `while(true)` 死循环，靠一个 bool 控制。
- **采纳了什么**：按指导书要求实现 `SurfaceHolder.Callback` + `Runnable`：`surfaceCreated` 起线程，`surfaceChanged` 取真实宽高算缩放，`surfaceDestroyed` 把 `running` 置 false 并 `join`；绘制走 `lockCanvas → Canvas 绘制 → unlockCanvasAndPost`，帧间隔 `Thread.sleep(16)`。
- **我改了什么**：把 `paintComponent(Graphics)` 改写成 `drawFrame(Canvas)`，`drawImage` 换 `drawBitmap`；新增 512×768 设计坐标 + 等比 `scale`/`offset`，触摸坐标按同一套参数反算，避免分辨率写死。

## 5. 真机安装被拦：MIUI 的 INSTALL_FAILED_USER_RESTRICTED

- **原本想怎么做**：以为 `adb install` 失败是 APK 签名或 minSdk 问题。
- **采纳了什么**：报错是 MIUI/HyperOS 的"USB 安装"策略拦截（`INSTALL_FAILED_USER_RESTRICTED`），与 APK 本身无关；先在开发者选项打开「USB 安装」，若打不开就用 `adb push` 到 `/sdcard/Download` 手动点击安装。
- **我改了什么**：自己先在手机上手动装了一次验证功能，之后打开「USB 安装」，`adb install -r` 就能直接覆盖安装，改代码后的迭代快了很多。

## 6. 被挂起与无法重开（自查发现的体验问题）

- **原本想怎么做**：以为游戏"卡死"是渲染线程的问题。
- **采纳了什么**：看 Logcat 发现是手机自动锁屏导致 `surfaceDestroyed`、渲染线程正常退出（不是 bug）；但确实没有重开机制，死亡后只能杀进程。于是加 `FLAG_KEEP_SCREEN_ON`、`surfaceCreated` 里线程判重，以及"GAME OVER 后点击屏幕重开"。
- **我改了什么**：自己确认了日志顺序 `surfaceDestroyed → render thread exit` 说明线程确实被管住，并手测了点击重开。

# AI 使用日志（实验三 · 页面、音频、线程通信）

## 7. 开局背景下方一道黑边

- **原本想怎么做**：以为是背景图铺放的位置算错了，想直接改 `backGroundTop` 初值。
- **采纳了什么**：算了一下比例才明白，512×768 的背景等比放到 1440×3200 屏上，`scale=2.8125`，画面只有 1440×2160，上下各多出 520px；原来只画了两张背景（覆盖 −768~768），下方 520px 开局时没有内容，要等背景滚约 185 帧才被第二张盖住。
- **我改了什么**：把 `drawFrame` 里写死的"画两张"改成按 `designBottom = ceil(surfaceHeight / scale)` 动态算要铺几张，`surfaceChanged` 里记下真实宽高；重新编译后启动 0.9s 截图确认从顶铺到底没有黑条。

## 8. 难度选择页不要照 PPT 样式

- **原本想怎么做**：直接照指导书截图做三个紫色圆角按钮，白底居中，两分钟能写完。
- **采纳了什么**：明确要求"好看、有科技感、能吸引玩家"，于是改成自绘背景（深空渐变 + 网格 + 循环扫描亮带 + 闪烁星点，靠 `postInvalidateDelayed(24)` 自驱动）+ 霓虹描边按钮（`layer-list` 做外发光、半透明渐变、底部高亮条）+ 标题辉光 + 英雄机展示。
- **我改了什么**：把按钮从 `Button` 换成 `TextView`（否则 `backgroundTint` 会把自定义 drawable 盖掉），点击反馈改用 `selectableItemBackground` 前景；难度页逻辑放在 `MainActivity`，游戏页拆成新的 `GameActivity` 接收 `Intent` 传来的难度。

## 9. 音频怎么分层

- **原本想怎么做**：想着把 BGM 和音效都塞进 `BaseGame`，用两个静态 `MediaPlayer`/`SoundPool` 字段就完事。
- **采纳了什么**：按指导书 4.3 拆成 `music` 包：`MyMediaPlayer` 只管长音频，`MySoundPool` 只管短音效，`GameAudio` 作为唯一入口（`BaseGame` 只调它）；BGM 按知识点 4 交给 `MusicService` 用 Intent 指令控制，音效在进程内直接播。
- **我改了什么**：自己定了 `MusicService` 的五个 action（放 BGM / 放 Boss BGM / 暂停 / 继续 / 停止）；Boss 出现时用"换资源"而不是"再开一个播放器"，保证同一时刻只有一首 BGM；`surfaceDestroyed` 和页面 `onDestroy` 都做了停音乐、释放 SoundPool，避免退出后还在响。

## 10. Boss 切曲与结束音效的落点

- **原本想怎么做**：打算在 `updateGame` 里每帧判断一下有没有 Boss，有就切曲子。
- **采纳了什么**：每帧判断会重复发指令，改成在"事件点"触发：超级 Boss 加入列表时切 Boss 曲，它被打掉时切回游戏曲；子弹命中双方各播一次 `bullet_hit`，吃炸弹道具播 `bomb_explosion`，吃其它道具播 `get_supply`，死亡播 `game_over` 并停 BGM。
- **我改了什么**：把原来散落在三处的 `gameOverFlag = true` 收敛成一个 `triggerGameOver()`，保证音效、停曲、通知主线程只做一次。

## 11. 游戏结束怎么通知界面

- **原本想怎么做**：想在渲染线程里直接弹 `Toast`/对话框。
- **采纳了什么**：指导书知识点 3 说明子线程不能碰 UI，于是 `GameActivity` 在主线程建 `Handler(Looper.getMainLooper())` 并重写 `handleMessage`，`BaseGame` 死亡时 `sendMessage` 把得分带回去，主线程再弹结算框。
- **我改了什么**：结算框做成深色科技风（`Theme.AircraftWar.Dialog` + 深空底描边 drawable），两个按钮「再来一局」调 `restartGame()`、「返回首页」`finish()`；另外加了 `gameOverNotified` 标志，防止一局弹两次。

## 12. 三个模式都太难（手感调参）

- **原本想怎么做**：觉得只要把敌机数量和出厂间隔的数字改小一点就行。
- **采纳了什么**：先算了帧率账——渲染是 16ms 一帧（约 60fps），所以 `speedY=5` 相当于 300px/s，在 768 高的设计坐标里 2.5 秒就飞到底；而敌机子弹 `speed=12` 是 720px/s，1 秒就打穿全屏。更要命的是 `shootProcess` 里英雄机和**所有**敌机共用同一个 `shootCycle`，等于每 15~25 帧全屏敌机同时开火，这才是"子弹太多"的根因。
- **我改了什么**：把敌机的射击节奏拆成独立的 `enemyShootCycle`（简单 55 / 普通 45 / 困难 35 帧），英雄机仍按自己的 `shootCycle`；三个模式各自加了 `enemySpeedMul / enemyHpMul / enemyBulletSpeedMul`，在 `BaseGame.addEnemy()` 里统一乘到工厂产出的敌机上；敌机血量倍率用新加的 `AbstractAircraft.scaleHp()` 同时缩放 `maxHp` 和 `hp`（只改 hp 会被 `setHp` 的上限夹住，也会被加血道具补回原值）；`restartGame()` 里补了 `enemyShootCounter` 归零。

# AI 使用日志（实验四 · 排行榜与 SQLite 存储）

## 13. 排行榜用文件存还是数据库存

- **原本想怎么做**：直接把 Windows 端的 `ScoreDaoImpl` 用 `PrintWriter` 复刻一份搬到 Android，写进 `getFilesDir()` 下一个记录文件就完事。
- **采纳了什么**：指导书知识点 2 讲了文件存储的三个局限（只能整体读写、没法按条件检索、文件损坏就全丢），又明确要求"换成数据库只需替换 DAO 实现类"。于是保留 `ScoreDao` 接口 + 两套实现（`FileScoreDao` / `DbScoreDao`），由 `ScoreDaoFactory` 决定运行时用哪个，默认走 SQLite。
- **我改了什么**：接口收敛成三个方法 `getAllRecords(difficulty)` / `addRecord` / `deleteRecord`；文件版用 `\t` 分隔五列、删除是"整体读→过滤→整体写回"，正好把指导书说的局限演出来；数据库版把排序交给 SQL（`score DESC, time DESC`），`Cursor` 在 `finally` 里 close。

## 14. 删除一行怎么才算"同步移除数据源"

- **原本想怎么做**：点了删除就 `records.remove(position); notifyDataSetChanged()`。
- **采纳了什么**：ListView 复用 `convertView`，`getView` 里如果直接捕获 `position` 做删除，列表滚动后点一个可能删到另一个。改成在 `getView` 里捕获当行的 `ScoreRecord` 对象，点击时用 `records.indexOf(record)` 回查真实位置。
- **我改了什么**：删除顺序定为"先落库 `dao.deleteRecord(id)` → 再从内存列表移除 → 最后 `notifyDataSetChanged()`"；删到空时回调给页面显示"暂无记录"空态。

## 15. 排行榜要不要能筛难度

- **原本想怎么做**：只做一个总榜，照着指导书"第一名高亮"简单实现。
- **采纳了什么**：指导书只有总榜，但游戏本身分三个难度、分数不可比，所以加了四个 chip（全部/简单/中等/困难）作为筛选入口，默认看全部；`rank` 表相应多了一列 `difficulty`（比指导书示例多）。
- **我改了什么**：`ScoreRecord` 加了 `long id`（删除要用 id 而不是名次，避免文件版与数据库版语义打架）、时间改存 `String`（绕开 `java.time` 的兼容问题）、并加 `getDifficultyLabel()` 把 `easy/normal/hard` 映射成中文；`getAllRecords(null)` 表示总榜，`getAllRecords("easy")` 表示只查简单模式。

## 16. 结算时玩家名字从哪来

- **原本想怎么做**：结算框只显示分数，名字写死成"玩家"。
- **采纳了什么**：名字写死排行榜里全是"玩家"，没意义。于是把结算框从 `setMessage` 改成自定义布局，加一个 `EditText`（默认填上次用的名字，空则回落"玩家"）。
- **我改了什么**：三个按钮（再来一局 / 查看排行榜 / 返回首页）**都先落库**，用 `scoreSaved` 标志保证一局只写一条；"查看排行榜"跳 `RankActivity` 后 `finish()` 掉游戏页；输入框默认不弹软键盘（`SOFT_INPUT_STATE_ALWAYS_HIDDEN`），避免把按钮顶出屏幕。

## 尚未采纳 / 自己判断后放弃的建议

- 建议用模拟器替代真机：指导书写明"鼓励使用真机"，最终用 Redmi 真机（Android 15 / API 35）验证，放弃装模拟器。
- 建议把 `ui` 包里的难度选择页一起搬过来：属于实验三范围，本次不迁移。
- 建议排行榜只显示前 10 名：指导书没要求、用户也没提，保留全部记录可滚动查看。
- 建议把排行榜读写放子线程：当前数据量只有几十条，SQLite 本地读写耗时可忽略，为保持与指导书示例一致仍在主线程完成。
