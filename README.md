# 飞机大战 AircraftWar2026 —— 从 Windows 到 Android 的移植过程

本仓库用于完整记录《移动应用开发》课程实验的**逐轮迭代过程**：不仅保存最终代码，也保存每一轮的代码改动、改动原因与实测结果，便于老师按提交历史逐条对照检查。

> ⚠️ **把 APK 装到手机上跑「联机对战 / 云排行榜」之前，请先读 [怎么在手机上测试（真机必读）](#怎么在手机上测试真机必读)**。
> 最关键的一条：手机里的服务器地址要填 **PC 的局域网 IP**（本机为 `10.250.126.251`），
> **不是 `10.0.2.2`** —— `10.0.2.2` 只有 Android 模拟器访问宿主机时才有效，真机上填它一定连不上。

## 仓库结构

| 目录 | 内容 |
| --- | --- |
| `desktop/` | 第 0 轮基线：原始 Windows 桌面版（Java Swing + Timer 游戏循环），即迁移来源 |
| `android/` | Android 工程 `AircraftWar2026`（Java，minSdk 30），逐轮迭代的成果 |
| `server/` | 实验五服务端：纯 Java、零第三方依赖，一个进程同时开 **TCP 8888 联机对战** 与 **HTTP 8080 云排行榜**；独立工程，不参与 Gradle 构建 |
| `docs/` | 移植与实测报告、开题任务书（Word） |
| `docs/evidence/` | 关键实测截图（模拟器内真机流程证据） |
| `ITERATIONS.md` | **逐轮迭代说明**：每轮改了什么、为什么改、实测结果如何 |

## 迭代主线

0. 基线：桌面版源码入库（可编译、可玩的原始版本）
1. step1 空壳先跑起来：Gradle 工程 + Manifest + 布局 + Activity 骨架
2. step2 资源与图片：资源改名进 `res/drawable`、`res/raw`，`ImageIO.read` → `BitmapFactory.decodeResource`
3. step3 游戏循环：`BaseGame` 改 `SurfaceView` + 子线程 `lockCanvas/unlockCanvasAndPost`
4. step4 交互与逻辑：触屏拖动替代鼠标、碰撞计分接回循环、`Handler` 回主线程弹窗存成绩
5. step5 音频与排行榜：`music` 包 `MyMediaPlayer`/`MySoundPool`，分难度排行榜持久化
6. fix 困难模式超级 Boss 血量倍率（迁移漏接的调用点）
7. **第 4 轮（实验四）排行榜页改造**：`LinearLayout.addView` → `ListView` + 自定义 `BaseAdapter`（`ViewHolder` 复用、Adapter 内绑删除事件、第一名高亮），成绩存储由 `txt` 换成 `SQLite`（`RankDbHelper` + `rank.db`，`ScoreDao` 接口不变、只换实现）
8. **第 5 轮（实验五）网络功能**：新增独立 Java 服务端 `server/`（TCP 8888 双人联机对战 + HTTP 8080 云排行榜）；客户端新增 `net` 包（`BattleClient` Socket 长连接、`CloudRankClient` OkHttp 异步），新增云排行榜页与联机对战浮层，入口挂在主菜单

## 如何编译运行

```bash
# 需要 JDK 17（含 jlink）、Android SDK（platform 34、build-tools 34.0.0、platform-tools）、Gradle 8.7
cd android
echo "sdk.dir=<你的 Android SDK 路径>" > local.properties
gradle assembleDebug            # 产物：app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n edu.hitsz.aircraftwar/.MainActivity
```

桌面版（第 0 轮基线）用 IntelliJ IDEA 直接打开 `desktop/` 编译运行，或用 JDK 11+ 命令行：

```bash
cd desktop && javac -encoding UTF-8 -d build $(find src -name "*.java") && java -cp build edu.hitsz.application.Main
```

> 说明：桌面版通过相对路径读取 `src/images/`、`src/videos/`，因此**必须在 `desktop/` 目录下启动**。

## 怎么在手机上测试（真机必读）

实验五的两项网络功能（联机对战、云排行榜）都**必须有一个正在运行的服务端**，服务端跑在 PC 上，手机是客户端。真机与模拟器的唯一区别就是"服务器地址填什么"，这一步搞错，App 里只会一直提示"连接失败"。

### 第 1 步：PC 上先启动服务端

```bash
cd C:\aircraftwar-2026\server
bash build.sh          # 编译到 server/out/（首次或改了服务端代码后需要）
bash run.sh            # 前台运行；Ctrl+C 干净退出并释放端口
```

看到下面这样的输出就说明两个端口都起来了：

```
[HH:mm:ss.mmm] [TCP] 监听 0.0.0.0:8888 已就绪
[HH:mm:ss.mmm] [HTTP] 注册路由 /api/ranks（POST 入库 / GET 查询），监听 0.0.0.0:8080
```

> `run.sh` 会自动找 JDK（`JAVA_HOME` → `PATH` → `C:\jdk\jdk-17.0.2`）。
> 找不到 java 时先 `export JAVA_HOME=/c/jdk/jdk-17.0.2` 再跑。

### 第 2 步：放行 PC 防火墙的 8888 与 8080

Windows 防火墙默认拦截入站连接，手机就连不上。首次启动服务端时若弹出"允许访问"对话框，勾选**专用网络**并允许即可；**若没有弹窗**，用管理员权限的 PowerShell / CMD 手工加两条规则：

```powershell
netsh advfirewall firewall add rule name="AircraftWar-TCP8888" dir=in action=allow protocol=TCP localport=8888
netsh advfirewall firewall add rule name="AircraftWar-TCP8080" dir=in action=allow protocol=TCP localport=8080
```

> 8888 是联机对战（TCP 长连接），8080 是云排行榜（HTTP），**两个都要放行**，只放行一个会出现"云排行榜能刷、联机连不上"这种半通不通的现象。
> 用完想删掉规则：`netsh advfirewall firewall delete rule name="AircraftWar-TCP8888"`（8080 同理）。

### 第 3 步：查 PC 的局域网 IP

```powershell
ipconfig                    # 看 "无线局域网适配器 WLAN" 下的 IPv4 地址
# 或者更精确地只看 WLAN 接口：
Get-NetIPAddress -AddressFamily IPv4 | Where-Object InterfaceAlias -like "*WLAN*"
```

本机当前实测的 WLAN IPv4 是 **`10.250.126.251`**（`Get-NetIPAddress` 查到的 WLAN 接口地址）。下面的示例都用这个值，换成你自己查到的即可。

### 第 4 步：手机连同一个 WiFi，App 里填 PC 的局域网 IP

把 `app-debug.apk` 装到手机上（`adb install -r`，或直接把 APK 拷进手机点击安装），然后：

| 功能 | 入口 | 填什么 |
| --- | --- | --- |
| **联机对战** | 主菜单 →「联机对战」→ 弹窗 | 服务器地址 **`10.250.126.251`**，端口 **`8888`** |
| **云排行榜** | 主菜单 →「云排行榜」→ 底部「服务器设置」 | **`http://10.250.126.251:8080`** |

两处地址都会被 `SharedPreferences` 记住，下次进 App 不用重填；换网络时改一次即可，**不需要重新打包 APK**。

> 🔴 **真机必须填局域网 IP，不能填 `10.0.2.2`。** `10.0.2.2` 是 Android 模拟器内部指向"宿主机 127.0.0.1"的特殊别名，只存在于模拟器的虚拟网络里；真机上没有这个地址，填了必然连接超时。App 里首次安装的默认值就是 `10.0.2.2`（为模拟器准备的），所以**装到手机上第一件事就是把地址改成 PC 的局域网 IP**。

### 第 5 步：验证服务端可达（强烈建议先做这一步）

手机浏览器打开：

```
http://10.250.126.251:8080/api/ranks
```

- 看到一段 JSON 数组（例如 `[{"name":"胡欢欢","score":980}]`，空榜是 `[]`）→ 网络链路通了，App 里也一定能连上；
- 一直转圈 / 报"无法访问此网站"→ 依次检查：服务端是否在跑（PC 上 `netstat -ano | findstr :8080`）、防火墙是否放行（第 2 步）、手机与 PC 是否真的在同一个 WiFi（有些校园网 / 访客 WiFi 开了 AP 隔离，设备之间互相不可见，这种情况只能换热点）。

联机对战没有浏览器可测，直接进 App 点「联机对战」，看到"已连接服务器，等待对手加入…"就说明 8888 通了；这时第二台设备（或模拟器）连同一个地址就能开局。

### 模拟器 vs 真机：地址对照

| 运行环境 | 联机对战地址 | 云排行榜地址 | 说明 |
| --- | --- | --- | --- |
| **Android 模拟器**（AVD，跑在 PC 上） | `10.0.2.2` : `8888` | `http://10.0.2.2:8080` | `10.0.2.2` 是模拟器内部指向宿主机的别名，**只在模拟器里有效** |
| **真机**（手机连 PC 的 WiFi） | `PC 局域网 IP` : `8888`，如 `10.250.126.251` | `http://PC 局域网 IP:8080`，如 `http://10.250.126.251:8080` | 用 `ipconfig` 查 WLAN 的 IPv4；手机与 PC 必须在同一网段 |

### 换了网络怎么办

路由器重新分配 IP、换一个 WiFi、或从宿舍换到教室，PC 的局域网 IP 都可能变。这时：

1. 在 PC 上重新查：`ipconfig` 看 WLAN 的 IPv4 地址（或 `Get-NetIPAddress -AddressFamily IPv4`）；
2. 在 App 里改：联机对战 → 弹窗改地址；云排行榜 → 「服务器设置」改地址；
3. 不需要重装 APK、不需要重新编译。

> 如果查到的 IP 变成了 `169.254.x.x`，说明这台机器没拿到 DHCP 地址，先连上 WiFi 再说。

### 联机对战怎么玩

两台设备（两台手机，或一台手机 + 一个模拟器）都填同一个 PC 地址，都点「联机对战」并进入同一难度：

1. 先进的那台显示"已连接服务器，等待对手加入…"；
2. 第二台连上后，双方同时开局，右上角浮层显示自己是玩家 1 还是 2，以及**对手的实时分数**；
3. 一方阵亡不会立刻结算，等两人都阵亡后服务端广播 `GAMEOVER`，弹出双方分数与胜负；
4. 点「保存成绩并查看排行榜」把本局分数存进本地 SQLite 并跳到排行榜页；
5. 中途退出会向服务端发 `QUIT`，让出座位并通知对手"对手已离开对战"。

> 第三台设备连进来会收到"房间已满（只能两人对战）"，这是服务端的设计，不是 bug。

## 提交约定

- 每轮迭代的**代码与 `ITERATIONS.md` 说明同批提交**，不事后补写。
- 提交信息统一为 `第N轮 <阶段名>：<本轮做了什么>`，正文列出改动文件与验证方式。
- 不含任何访问凭据、本机绝对路径配置（`local.properties`、`.idea/`）与构建产物，规则见 `.gitignore`。

## 老师如何检查

1. 打开 **`ITERATIONS.md`**：按"第 0 轮 / 第 1 轮 / 第 2 轮 ……"顺序，每轮固定写 **改动内容 / 改动原因 / 实测结果** 三段（第 2、4、5 轮另有 **问题现象 / 原因** 两段）。实测结论全部来自模拟器上的真实 adb 与 Logcat 输出；第 5 轮的网络功能只在 PC 上自测过服务端，**客户端与服务端的真实双端联调尚未进行**，文中已逐条标明，不作"已验证"的结论。
2. 对照 **提交历史**（`git log --oneline`）：每轮的代码改动与该轮 `ITERATIONS.md` 条目在**同一个提交**里，可以 `git show <hash>` 看到"哪些文件 + 哪段说明"一起进来。
3. 需要原件时看 `docs/`：`AircraftWar2026_移植与实测报告.docx`（PPT 要求对照表、移植方案、自主改动、模拟方案选型、可复制命令、问题与修改、遗留问题）、`开题任务书_飞机大战Android版.docx`；`docs/evidence/` 是模拟器实测截图（`15_rank_list_sqlite.png` / `16_rank_after_delete.png` 为实验四排行榜页的 SQLite 版本与删除后重排）。
4. 服务端可独立复现：`cd server && bash build.sh && bash run.sh`，再 `bash test/run_all.sh` 跑全部自测（5 组脚本 / 48 项断言），证据写到 `server/test/evidence/*.txt`。
5. 复现编译：见上节命令。**注意 `android/` 必须放在不含中文的路径下**（AGP 会检查项目路径，含中文直接 `BUILD FAILED`）。

### 关于早期提交的可编译性

原工程的中间提交（step1 空壳、step2 资源、step4 交互）引用了尚未加入的 `music` 包与 `GameActivity`，逐提交单独编译会失败；因此本仓库把历史重组为 **第 0 轮基线 / 第 1 轮移植完成 / 第 2 轮修复 / 第 3 轮文档 / 第 4 轮实验四 / 第 5 轮实验五** 这几个"每轮都可编译运行"的提交，而不是照搬原工程的 6 次提交。这一取舍在 `ITERATIONS.md` 各轮末尾也有说明。
