package edu.hitsz.application;

/**
 * 全局常量：设计分辨率。
 * 所有游戏对象的坐标都在这个 512×768 的坐标系里计算，
 * 绘制时再整体缩放到真实屏幕大小，避免把手机像素写死进逻辑。
 */
public final class GameConfig {
    public static final int WINDOW_WIDTH = 512;
    public static final int WINDOW_HEIGHT = 768;

    private GameConfig() {
    }
}
