# 飞机大战 · 实验五 服务端（TCP 联机对战 + 云排行榜）

HITSZ《软件构造实践》实验五的独立 Java 服务端。**纯 Java + JDK 自带类，零第三方依赖**，不参与 Android 的 Gradle 构建。

对应 PPT：第 5 页（服务端三职责）、第 10 页（println / readLine 换行分帧）、第 16–18 页（HttpServer 排行榜）。

---

## 1. 目录结构

```
server/
├── build.sh                     编译脚本（javac → out/）
├── run.sh                       启动脚本（java -cp out ServerMain）
├── README.md                    本文档
├── src/main/java/
│   ├── ServerMain.java          入口：同时拉起 8888 与 8080，注册 shutdown hook
│   ├── BattleServer.java        TCP 8888 联机对战（ServerSocket + 每客户端一线程）
│   ├── RankHttpServer.java      HTTP 8080 云排行榜（com.sun.net.httpserver）
│   └── RankStore.java           排行榜存储（内存 List + ranks.txt 落盘）
├── test/
│   ├── run_all.sh               一键全量自测（9 组，48 项断言，输出到 test/evidence/）
│   ├── tcp_battle_test.py       8888 全流程自测（15 项断言）
│   ├── robustness_test.py       脏报文 / RST 断线 / 房间复用（6 项断言）
│   ├── concurrency_test.py      1000 次并发 POST + TCP 10 轮×50 帧（4 项断言）
│   ├── http_rank_test.py        8080 接口自测（15 项断言）
│   ├── shutdown_test.py         Ctrl+C 优雅退出 / 端口释放自测（8 项断言）
│   └── evidence/                run_all.sh 产出的日志与证据（可提交，便于老师复查）
└── ranks.txt                    运行时生成：每行 name,score（UTF-8）
```

---

## 2. 编译与运行

```bash
cd server

# 编译（自动找 JAVA_HOME / PATH / C:\jdk\jdk-17.0.2）
bash build.sh
bash build.sh clean      # 先清理 out/ 再编译

# 运行（前台，Ctrl+C 退出）
bash run.sh
bash run.sh --ranks-file /tmp/ranks.txt    # 指定榜单文件（也可用 -Dranks.file=... 或环境变量 RANKS_FILE）
```

> 本机 JDK 不在 PATH 时脚本会自动用 `/c/jdk/jdk-17.0.2/bin/javac.exe` / `java.exe`；
> 也可以先 `export JAVA_HOME=/c/jdk/jdk-17.0.2`。

启动成功的样子：

```
[09:35:15.770] [TCP] 监听 0.0.0.0:8888 已就绪
[09:35:16.030] [HTTP] 注册路由 /api/ranks（POST 入库 / GET 查询），监听 0.0.0.0:8080
[09:35:16.030] TCP  联机对战 : 8888   （模拟器访问 10.0.2.2:8888）
[09:35:16.032] HTTP 云排行榜 : 8080   GET/POST http://127.0.0.1:8080/api/ranks
[09:35:16.032] 按 Ctrl+C 退出
```

---

## 3. 端口

| 端口 | 协议 | 用途 | 客户端填的地址 |
| --- | --- | --- | --- |
| **8888** | TCP（长连接） | 双人联机对战：配对、分数转发、结算 | 模拟器 `10.0.2.2:8888`；真机 `PC 局域网 IP:8888` |
| **8080** | HTTP | 云排行榜：上传成绩、查询榜单 | 模拟器 `http://10.0.2.2:8080`；真机 `http://PC-IP:8080` |

> Android 9+ 访问 `http://` 需在 manifest 里开 `android:usesCleartextTraffic="true"`；
> TCP Socket 走自定义端口，不受明文流量策略影响。

---

## 4. 报文格式（TCP 8888）

**一行一帧 JSON**：发端 `println`（末尾 `\n`）、收端 `readLine`。
TCP 只传裸字节流、没有消息边界，换行就是帧边界——报文里不要出现裸换行。

### 4.1 客户端 → 服务端

| 报文 | 含义 | 服务端行为 |
| --- | --- | --- |
| `{"type":"SCORE","score":350}` | 我的分数变成 350 | 记分，并立刻转发给对手 |
| `{"type":"DEAD","score":1200}` | 我阵亡了，最终分 1200 | 标记阵亡；两人都 DEAD 时结算 |
| `{"type":"QUIT"}` | 我主动退出 | 关连接、从连接表移除、通知对手 |

### 4.2 服务端 → 客户端

| 报文 | 何时收到 | 含义 |
| --- | --- | --- |
| `{"type":"START","player":1}` | 两人凑齐 | 开局。先连的是 `player:1`，后连的是 `player:2` |
| `{"type":"SCORE","score":350}` | 对手分数变化 | 对手当前分数（**不会**回显自己发的分数） |
| `{"type":"GAMEOVER","scores":[1200,900],"winner":1}` | 两人都 DEAD | 结算。`scores[0]`=玩家1、`scores[1]`=玩家2；`winner` 为 `1` / `2`，**同分 `0`** |
| `{"type":"ROOM_FULL"}` | 第三个人连进来 | 房间已满，服务端随即关闭该连接 |
| `{"type":"OPPONENT_LEFT"}` | 对手断线 / QUIT | 对手离开，可提示"对方已退出" |
| `{"type":"SERVER_STOP"}` | 服务端被 Ctrl+C | 服务端要关了 |

### 4.3 时序

```
玩家A                服务端                玩家B
  |--- connect ------->|<---- connect ------|
  |<-- START player:1 -|--> START player:2 -|
  |--- SCORE 350 ----->|                    |
  |                    |--- SCORE 350 ----->|
  |                    |<---- SCORE 420 ----|
  |<--- SCORE 420 -----|                    |
  |--- DEAD 1200 ----->|                    |
  |                    |<---- DEAD 900 -----|
  |<-- GAMEOVER [1200,900] winner:1 ------->|
```

### 4.4 服务端的三条硬性处理

| 情况 | 处理 |
| --- | --- |
| 客户端断线 / 抛异常 | `finally` 里从连接表移除座位、关闭 Socket、通知对手；**主 accept 循环不退出** |
| 超过 2 人 | 回 `{"type":"ROOM_FULL"}` 后立即关闭该连接 |
| 一方 DEAD 后对手掉线 | 座位清空、房间重置，新客户端可直接配对再开一局 |

### 4.5 脏报文策略

| 收到的帧 | 处理 |
| --- | --- |
| 空行 | 跳过 |
| 非 JSON / 缺 `type` | 记日志，忽略，**不踢人**（客户端可灰度升级） |
| 未知 `type` | 记日志，忽略 |
| `SCORE` 缺 `score` 或不是数字 | 忽略，**不转发**（否则会把对手分数打成 0） |
| `DEAD` 缺 `score` | 沿用该玩家最后一次上报的分数 |

---

## 5. 云排行榜接口（HTTP 8080）

统一路由 `/api/ranks`，按请求方法分流（PPT 第 18 页）。
响应头一律 `Content-Type: application/json; charset=utf-8`。

### POST `/api/ranks` —— 上传成绩

请求体：

```json
{"name":"胡欢欢","score":980}
```

响应：

| 状态码 | 响应体 | 说明 |
| --- | --- | --- |
| 200 | `{"code":200,"msg":"ok","name":"胡欢欢","score":980}` | 入库成功 |
| 400 | `{"code":400,"msg":"name is required"}` | 名字为空 |
| 400 | `{"code":400,"msg":"score is required and must be an integer"}` | 缺分数 / 不是整数 |
| 400 | `{"code":400,"msg":"score must be >= 0"}` | 负数分数 |
| 405 | `{"code":405,"msg":"method not allowed, use GET or POST"}` | 方法不对 |

> 名字超过 32 字符会被截断；同分按提交先后排。

### GET `/api/ranks` —— 查询榜单

按 `score` 降序，**最多 20 条**（可选 `?limit=5`，上限仍是 20）：

```json
[{"name":"胡欢欢","score":980},{"name":"李烨萍","score":850}]
```

空榜单返回 `[]`（不是 `null`）。

### 存储

内存 `List` + 落盘 `server/ranks.txt`，**重启自动恢复**：

```
# 飞机大战 云排行榜：每行 name,score（UTF-8），逗号与反斜杠以反斜杠转义
胡欢欢,980
李烨萍,850
```

写盘用「临时文件 + 原子替换」，进程被杀不会留下半截文件。最多保留 200 条。

---

## 6. 验证命令

### 6.1 云排行榜（PPT 要求的两条）

```bash
curl -X POST http://127.0.0.1:8080/api/ranks -d '{"name":"test","score":100}'
# {"code":200,"msg":"ok","name":"test","score":100}

curl http://127.0.0.1:8080/api/ranks
# [{"name":"胡欢欢","score":980},{"name":"test","score":100}]
```

带状态码看：

```bash
curl -s -w "\nHTTP %{http_code}\n" http://127.0.0.1:8080/api/ranks
```

### 6.2 一键全量自测

```bash
# 先确保 8888 / 8080 空闲（脚本也会自己清理）
bash test/run_all.sh
```

9 组、48 项断言，日志写 `test/evidence/`：

| 组 | 文件 | 断言 | 内容 |
| --- | --- | --- | --- |
| 1 编译 | `01-build.txt` | — | javac 输出 |
| 2 启动 | `02-server.log` / `02-ports.txt` | 1 | 8888 与 8080 均在监听 |
| 3 curl | `03-curl.txt` | 1 | PPT 要求的两条命令，POST 200 + GET 数组含 test |
| 4 对战 | `04-tcp.txt` | 15 | START / SCORE 双向 / ROOM_FULL / GAMEOVER / 同分 / QUIT / 房间复用 |
| 5 健壮性 | `05-robustness.txt` | 6 | 空行·非 JSON·缺字段·未知类型不打死主循环；RST 断线通知对手 |
| 6 并发 | `06-concurrency.txt` | 4 | 20 线程 1000 次并发 POST；TCP 10 轮×50 帧顺序不乱 |
| 7 接口 | `07-http.txt` | 15 | 状态码 / 响应头 / 排序 / 限 20 条 / limit / 中文往返 / 400 / 落盘 |
| 8 恢复 | `08-ranks.txt` | 1 | 重启后从 ranks.txt 恢复，条数一致 |
| 9 退出 | `09-shutdown.txt` | 8 | 真 Ctrl+C（Win32 `GenerateConsoleCtrlEvent`）→ shutdown hook → 端口可重新 bind |

单独跑某一项：

```bash
bash run.sh                        # 终端 1
python test/tcp_battle_test.py     # 终端 2
python test/robustness_test.py
python test/concurrency_test.py
python test/http_rank_test.py
# shutdown_test.py 会自己起一个服务端再 Ctrl+C 它，先停掉终端 1 的
```

### 6.3 手动用两个 Python 客户端联调

```python
# client_a.py —— 玩家 1
import socket, json
s = socket.create_connection(("127.0.0.1", 8888))
f = s.makefile("rwb")
while True:
    line = f.readline()
    if not line: break
    print("A 收到:", line.decode("utf-8").strip())
```

玩家 2 同理。任一端 `f.write(b'{"type":"SCORE","score":350}\n'); f.flush()`，
另一端就能收到 `{"type":"SCORE","score":350}`。

---

## 7. 设计说明（对照 PPT）

| PPT 要求 | 实现位置 |
| --- | --- |
| `new ServerSocket(8888)` 监听 | `BattleServer` 构造器，`setReuseAddress(true)` 避免 TIME_WAIT 占用 |
| `accept()` 后每客户端开独立线程 | `BattleServer.run()` → `new Thread(handler, "client-" + id)` |
| `println` 发 / `readLine` 收（换行分帧） | `ClientHandler.send()` / `ClientHandler.run()` |
| ① 配对开局广播 START | `BattleServer.trySeat()` |
| ② 得分实时转发 | `BattleServer.onFrame()` 的 `SCORE` 分支 |
| ③ 双方阵亡裁决 | `BattleServer.settle()` |
| 断线从连接表移除并关 Socket | `BattleServer.onDisconnect()`（`finally` 里调用） |
| 异常不退出主循环 | `run()` 里 `catch (IOException / RuntimeException)` 后继续 |
| `HttpServer.create(...)` 8080 | `RankHttpServer` 构造器 |
| 一个路由按方法分流 | `handleRanks()` → `handlePost()` / `handleGet()` |
| `sendResponseHeaders` 写回 | `sendJson()` |
| 零第三方依赖（不用 Gson） | 手写 `Json.str()` / `Json.intValue()`，字段固定 |
| 按 score 降序 LIMIT 20 | `RankStore.top()` |

### 并发安全

- `roomLock` 一把锁保护「座位表 + 分数 + 阵亡标记」，配对、转发、结算都在锁内，两个读线程不会把分数写乱。
- `RankStore` 的所有方法 `synchronized`，HTTP 的 4 个 worker 线程并发写也安全。
- 每个 `PrintWriter` 的写操作在 `synchronized (out)` 内，避免两个线程把两帧字节交错。

---

## 8. 常见问题

| 现象 | 原因 / 解决 |
| --- | --- |
| `Address already in use: bind` | 上次没退干净。`netstat -ano \| findstr :8888` 找 PID，`taskkill /PID <pid> /F` |
| 客户端连不上（模拟器） | 地址必须写 `10.0.2.2`，不是 `localhost`/`127.0.0.1` |
| 客户端连不上（真机） | 手机和 PC 同一 WiFi；PC 防火墙放行 8888 / 8080 |
| 收不到消息 | 报文末尾必须有 `\n`；服务端 `readLine()` 阻塞等换行 |
| 一直收不到 START | 房间要**两个人**才开局，单独连一个只会静默等待 |
| 排行榜中文乱码 | 请求体按 UTF-8 发送；服务端已强制 `charset=utf-8` 并按 UTF-8 读写文件 |
| Windows 控制台日志乱码 | `ServerMain` 启动时把 stdout/stderr 切成 UTF-8；重定向到文件也是 UTF-8 |
