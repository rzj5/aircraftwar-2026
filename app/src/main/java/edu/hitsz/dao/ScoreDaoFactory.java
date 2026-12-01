package edu.hitsz.dao;

import android.content.Context;

/**
 * DAO 工厂：页面通过它拿当前使用的实现类。
 *
 * 实验要求「文件存储与数据库存储对外提供同一套 DAO 接口，只需替换实现类」，
 * 切换实现就是改 getDao() 里的那一行 new。
 */
public final class ScoreDaoFactory {

    /** 默认使用 SQLite（实验最后一步的形态） */
    private static volatile ScoreDao instance;

    private ScoreDaoFactory() {
    }

    public static ScoreDao getDao(Context context) {
        if (instance == null) {
            synchronized (ScoreDaoFactory.class) {
                if (instance == null) {
                    // ↓↓↓ 切换存储实现只需要改这一行 ↓↓↓
                    instance = new DbScoreDao(context.getApplicationContext());
                    // instance = new FileScoreDao(context.getApplicationContext());
                }
            }
        }
        return instance;
    }
}
