package com.archismita.attendanceapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.Cursor;

/**
 * FINAL PROFESSIONAL DATABASE STRUCTURE
 * Supports:
 * - Auto roll generation (1–100)
 * - Editable names
 * - Attendance per date
 * - Percentage by date range
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "attendance_manager.db";
    private static final int DATABASE_VERSION = 3; // Increased version

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {

        // ================= CLASSES TABLE =================
        db.execSQL("CREATE TABLE classes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "class_name TEXT NOT NULL," +
                "teacher_uid TEXT," +
                "created_at INTEGER" +
                ")");

        // ================= STUDENTS TABLE =================
        db.execSQL("CREATE TABLE students (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "class_id INTEGER," +
                "roll_number INTEGER," +
                "student_name TEXT," +
                "FOREIGN KEY(class_id) REFERENCES classes(id)" +
                ")");

        // ================= ATTENDANCE TABLE =================
        db.execSQL("CREATE TABLE attendance (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "student_id INTEGER," +
                "class_id INTEGER," +
                "date TEXT," +
                "status TEXT," +
                "UNIQUE(student_id, date)," +  // prevents duplicate entries
                "FOREIGN KEY(student_id) REFERENCES students(id)," +
                "FOREIGN KEY(class_id) REFERENCES classes(id)" +
                ")");
    }

    // Total marked days (skip blank days)
    public int getTotalMarkedDays(int classId) {

        SQLiteDatabase db = this.getReadableDatabase();

        Cursor cursor = db.rawQuery(
                "SELECT COUNT(DISTINCT date) FROM attendance WHERE class_id=?",
                new String[]{String.valueOf(classId)}
        );

        int count = 0;

        if (cursor.moveToFirst()) {
            count = cursor.getInt(0);
        }

        cursor.close();
        return count;
    }
    // Present days of student
    public int getPresentDays(int studentId) {

        SQLiteDatabase db = this.getReadableDatabase();

        Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM attendance WHERE student_id=? AND status='Present'",
                new String[]{String.valueOf(studentId)}
        );

        int count = 0;

        if (cursor.moveToFirst()) {
            count = cursor.getInt(0);
        }

        cursor.close();
        return count;
    }

    public void addRollCount(int classId, int count) {

        SQLiteDatabase db = this.getWritableDatabase();

        // Get current max roll number
        Cursor cursor = db.rawQuery(
                "SELECT MAX(roll_number) FROM students WHERE class_id=?",
                new String[]{String.valueOf(classId)}
        );

        int maxRoll = 0;

        if (cursor.moveToFirst()) {
            maxRoll = cursor.getInt(0);
        }

        cursor.close();

        // Insert new rolls
        for (int i = 1; i <= count; i++) {

            int newRoll = maxRoll + i;

            ContentValues values = new ContentValues();
            values.put("class_id", classId);
            values.put("roll_number", newRoll);
            values.put("student_name", "Std " + newRoll);

            db.insert("students", null, values);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {

        db.execSQL("DROP TABLE IF EXISTS attendance");
        db.execSQL("DROP TABLE IF EXISTS students");
        db.execSQL("DROP TABLE IF EXISTS classes");

        onCreate(db);
    }

    public void deleteAttendance(int studentId, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete("attendance",
                "student_id=? AND date=?",
                new String[]{String.valueOf(studentId), date});
    }

    // =============================================================
    //  AUTO GENERATE ROLL NUMBERS 1–100 WHEN CLASS CREATED
    // =============================================================

    public void generateDefaultRolls(int classId) {

        SQLiteDatabase db = this.getWritableDatabase();

        for (int i = 1; i <= 100; i++) {

            ContentValues values = new ContentValues();
            values.put("class_id", classId);
            values.put("roll_number", i);
            values.put("student_name", "Std " + i);

            db.insert("students", null, values);
        }
    }

    // =============================================================
    //  ADD EXTRA ROLL RANGE (101–150 etc.)
    // =============================================================

    public void addRollRange(int classId, int startRoll, int endRoll) {

        SQLiteDatabase db = this.getWritableDatabase();

        for (int i = startRoll; i <= endRoll; i++) {

            ContentValues values = new ContentValues();
            values.put("class_id", classId);
            values.put("roll_number", i);
            values.put("student_name", "");

            db.insert("students", null, values);
        }
    }
}