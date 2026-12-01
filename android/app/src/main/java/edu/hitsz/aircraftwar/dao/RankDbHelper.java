package edu.hitsz.aircraftwar.dao;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 排行榜数据库帮助类（实验4 PPT 第 15 页）。
 * <p>
 * 数据库文件位于 data/data/edu.hitsz.aircraftwar/databases/rank.db，
 * 表结构：rank(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, score INTEGER, time TEXT, difficulty TEXT)。
 * <p>
 * 相比 PPT 示例多出一个 difficulty 字段：实验要求不同难度各自维护一份榜单，
 * 用 WHERE difficulty=? 过滤即可，避免为每个难度建一张表。
 */
public class RankDbHelper extends SQLiteOpenHelper {

    /** 数据库文件名（PPT 硬性要求）。 */
    public static final String DB_NAME = "rank.db";
    /** 数据库版本号（PPT 硬性要求）。 */
    public static final int DB_VERSION = 1;
    /** 排行榜表名。 */
    public static final String TABLE_RANK = "rank";

    public static final String COL_ID = "_id";
    public static final String COL_NAME = "name";
    public static final String COL_SCORE = "score";
    public static final String COL_TIME = "time";
    public static final String COL_DIFFICULTY = "difficulty";

    /** 建表语句。 */
    private static final String SQL_CREATE_RANK = "CREATE TABLE " + TABLE_RANK + " ("
            + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
            + COL_NAME + " TEXT,"
            + COL_SCORE + " INTEGER,"
            + COL_TIME + " TEXT,"
            + COL_DIFFICULTY + " TEXT)";

    public RankDbHelper(Context context) {
        // 第三个参数 CursorFactory 传 null 表示使用系统默认实现
        super(context, DB_NAME, null, DB_VERSION);
    }

    /** 首次创建数据库时调用，执行建表 SQL。 */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CREATE_RANK);
    }

    /** 数据库版本号升高时调用：本实验直接删表重建。 */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_RANK);
        onCreate(db);
    }
}
