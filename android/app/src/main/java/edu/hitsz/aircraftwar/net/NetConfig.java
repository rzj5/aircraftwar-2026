package edu.hitsz.aircraftwar.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

/**
 * 网络参数配置（实验五）。
 * <p>
 * 服务端地址<b>不写死</b>：模拟器访问宿主机用 {@code 10.0.2.2}，
 * 真机必须填电脑的局域网 IP（同一个 WiFi），两者的值完全不同，
 * 所以这里统一用 SharedPreferences 记住用户上一次填的地址与端口，
 * 换设备 / 换网络时在界面上改一次即可，不需要重新打包。
 */
public final class NetConfig {

    /** SharedPreferences 文件名。 */
    private static final String PREF_NAME = "aircraft_war_net";

    private static final String KEY_BATTLE_HOST = "battle_host";
    private static final String KEY_BATTLE_PORT = "battle_port";
    private static final String KEY_CLOUD_BASE = "cloud_base";

    /**
     * 首次安装的默认值：<b>本机 PC 的 WLAN 局域网 IPv4</b>（手机与电脑连同一 WiFi 即可直连）。
     * 换电脑 / 换 WiFi 后 IP 会变，界面上有「服务器设置」可改，不需要重新打包。
     * 注意：模拟器访问宿主机要用 10.0.2.2，真机上 10.0.2.2 是无效地址。
     */
    public static final String DEFAULT_BATTLE_HOST = "10.250.126.251";
    /** TCP 联机对战端口（服务端 BattleServer）。 */
    public static final int DEFAULT_BATTLE_PORT = 8888;
    /** 云排行榜 HTTP 基地址（服务端 RankHttpServer）。 */
    public static final String DEFAULT_CLOUD_BASE = "http://10.250.126.251:8080";

    private NetConfig() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    // ---------------- 联机对战：服务器 IP / 端口 ----------------

    public static String getBattleHost(Context context) {
        String host = prefs(context).getString(KEY_BATTLE_HOST, DEFAULT_BATTLE_HOST);
        return TextUtils.isEmpty(host) ? DEFAULT_BATTLE_HOST : host.trim();
    }

    public static int getBattlePort(Context context) {
        return prefs(context).getInt(KEY_BATTLE_PORT, DEFAULT_BATTLE_PORT);
    }

    public static void saveBattle(Context context, String host, int port) {
        prefs(context).edit()
                .putString(KEY_BATTLE_HOST, host == null ? "" : host.trim())
                .putInt(KEY_BATTLE_PORT, port)
                .apply();
    }

    // ---------------- 云排行榜：HTTP 基地址 ----------------

    public static String getCloudBase(Context context) {
        String base = prefs(context).getString(KEY_CLOUD_BASE, DEFAULT_CLOUD_BASE);
        return TextUtils.isEmpty(base) ? DEFAULT_CLOUD_BASE : base.trim();
    }

    public static void saveCloudBase(Context context, String base) {
        prefs(context).edit().putString(KEY_CLOUD_BASE, base == null ? "" : base.trim()).apply();
    }
}
