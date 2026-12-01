package edu.hitsz.dao;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 排行榜数据库的建库/升级类（对应指导书 SQLiteOpenHelper 一节）。
 *
 * 库文件：data/data/edu.hitsz/databases/rank.db（系统自动放沙箱，不用手写路径）
 * 表结构在指导书示例的 (_id, name, score, time) 基础上加了 difficulty，
 * 因为本实验要做「总榜 + 可切换难度」，需要按难度筛选。
 */
public class RankDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "rank.db";
    private static final int DB_VERSION = 1;

    public static final String TABLE = "rank";
    public static final String COL_ID = "_id";
    public static final String COL_NAME = "name";
    public static final String COL_SCORE = "score";
    public static final String COL_TIME = "time";
    public static final String COL_DIFFICULTY = "difficulty";

    public RankDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABLE + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_NAME + " TEXT, "
                + COL_SCORE + " INTEGER, "
                + COL_TIME + " TEXT, "
                + COL_DIFFICULTY + " TEXT)";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }
}
