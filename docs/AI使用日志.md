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

## 尚未采纳 / 自己判断后放弃的建议

- 建议用模拟器替代真机：指导书写明"鼓励使用真机"，最终用 Redmi 真机（Android 15 / API 35）验证，放弃装模拟器。
- 建议把 `ui` 包里的难度选择页一起搬过来：属于实验三范围，本次不迁移。
