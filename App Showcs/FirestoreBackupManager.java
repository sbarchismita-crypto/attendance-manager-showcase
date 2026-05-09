package com.archismita.attendanceapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;
import java.util.HashMap;
import java.util.*;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import android.widget.Toast;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.List;

public class FirestoreBackupManager {

    private static final String TAG = "FirestoreSync";

// REPLACE these methods in FirestoreBackupManager.java

    public static void uploadAllData(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        // We call uploadFreshData directly. This is SAFER than deleting everything first.
        uploadFreshData(context, user.getUid());
    }

    public static void deleteClassFromCloud(String uid, int classId) {
        FirebaseFirestore.getInstance().collection("users").document(uid)
                .collection("classes").document(String.valueOf(classId)).delete()
                .addOnFailureListener(e -> Log.e("Firestore", "Delete failed", e));
    }

    private static void uploadFreshData(Context context, String uid) {
        DatabaseHelper dbHelper = new DatabaseHelper(context);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        List<Task<Void>> syncTasks = new ArrayList<>();

        Cursor classCursor = db.rawQuery("SELECT * FROM classes WHERE teacher_uid=?", new String[]{uid});
        while (classCursor.moveToNext()) {
            int classId = classCursor.getInt(classCursor.getColumnIndexOrThrow("id"));
            String sId = String.valueOf(classId);
            DocumentReference classRef = firestore.collection("users").document(uid).collection("classes").document(sId);

            // Class Data (Matches your restore keys: className, createdAt)
            java.util.Map<String, Object> classMap = new java.util.HashMap<>();
            classMap.put("className", classCursor.getString(classCursor.getColumnIndexOrThrow("class_name")));
            classMap.put("createdAt", classCursor.getLong(classCursor.getColumnIndexOrThrow("created_at")));
            syncTasks.add(classRef.set(classMap));

            // Students (Matches your restore keys: roll, name)
            Cursor sC = db.rawQuery("SELECT * FROM students WHERE class_id=?", new String[]{sId});
            while (sC.moveToNext()) {
                java.util.Map<String, Object> sMap = new java.util.HashMap<>();
                sMap.put("roll", sC.getInt(sC.getColumnIndexOrThrow("roll_number"))); // Changed to "roll"
                sMap.put("name", sC.getString(sC.getColumnIndexOrThrow("student_name")));
                syncTasks.add(classRef.collection("students").document(String.valueOf(sC.getInt(sC.getColumnIndexOrThrow("id")))).set(sMap));
            }
            sC.close();

            // Attendance (Matches your restore keys: studentId, date, status)
            Cursor aC = db.rawQuery("SELECT * FROM attendance WHERE class_id=?", new String[]{sId});
            while (aC.moveToNext()) {
                java.util.Map<String, Object> aMap = new java.util.HashMap<>();
                int studentId = aC.getInt(aC.getColumnIndexOrThrow("student_id"));
                String date = aC.getString(aC.getColumnIndexOrThrow("date"));
                aMap.put("studentId", studentId);
                aMap.put("date", date);
                aMap.put("status", aC.getString(aC.getColumnIndexOrThrow("status")));

                String attId = studentId + "_" + date.replace("/", "-");
                syncTasks.add(classRef.collection("attendance").document(attId).set(aMap));
            }
            aC.close();
        }
        classCursor.close();

        Tasks.whenAllComplete(syncTasks).addOnCompleteListener(t -> {
            if (t.isSuccessful()) {
                Log.d("FirestoreSync", "Cloud Sync Success");
            }
        });
    }
    private static void uploadSingleClass(Context context, String uid, int classId) {
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        DatabaseHelper dbHelper = new DatabaseHelper(context);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        WriteBatch batch = firestore.batch();

        DocumentReference classRef = firestore.collection("users").document(uid).collection("classes").document(String.valueOf(classId));

        // Class Data
        Cursor c = db.rawQuery("SELECT * FROM classes WHERE id=?", new String[]{String.valueOf(classId)});
        if (c.moveToFirst()) {
            java.util.Map<String, Object> classMap = new java.util.HashMap<>();
            classMap.put("className", c.getString(c.getColumnIndexOrThrow("class_name")));
            classMap.put("createdAt", c.getLong(c.getColumnIndexOrThrow("created_at")));
            batch.set(classRef, classMap);
        }
        c.close();

        // Students Data
        Cursor sC = db.rawQuery("SELECT * FROM students WHERE class_id=?", new String[]{String.valueOf(classId)});
        while (sC.moveToNext()) {
            DocumentReference sRef = classRef.collection("students").document(String.valueOf(sC.getInt(sC.getColumnIndexOrThrow("id"))));
            java.util.Map<String, Object> sMap = new java.util.HashMap<>();
            sMap.put("roll", sC.getInt(sC.getColumnIndexOrThrow("roll_number")));
            sMap.put("name", sC.getString(sC.getColumnIndexOrThrow("student_name")));
            batch.set(sRef, sMap);
        }
        sC.close();

        // Attendance Data
        Cursor aC = db.rawQuery("SELECT * FROM attendance WHERE class_id=?", new String[]{String.valueOf(classId)});
        while (aC.moveToNext()) {
            int studentId = aC.getInt(aC.getColumnIndexOrThrow("student_id"));
            String date = aC.getString(aC.getColumnIndexOrThrow("date"));
            DocumentReference aRef = classRef.collection("attendance").document(studentId + "_" + date.replace("/", "-"));

            java.util.Map<String, Object> aMap = new java.util.HashMap<>();
            aMap.put("studentId", studentId);
            aMap.put("date", date);
            aMap.put("status", aC.getString(aC.getColumnIndexOrThrow("status")));
            batch.set(aRef, aMap);
        }
        aC.close();

        batch.commit().addOnSuccessListener(aVoid -> Log.d(TAG, "Class " + classId + " synced."));
    }

    public static void restoreIfEmpty(Context context, Runnable onComplete) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { if (onComplete != null) onComplete.run(); return; }

        DatabaseHelper dbHelper = new DatabaseHelper(context);
        FirebaseFirestore.getInstance().collection("users").document(user.getUid()).collection("classes").get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot == null || snapshot.isEmpty()) {
                        if (onComplete != null) onComplete.run();
                        return;
                    }

                    SQLiteDatabase writeDb = dbHelper.getWritableDatabase();
                    List<Task<?>> tasks = new ArrayList<>();

                    for (DocumentSnapshot classDoc : snapshot.getDocuments()) {
                        int classId = Integer.parseInt(classDoc.getId());
                        ContentValues cv = new ContentValues();
                        cv.put("id", classId);
                        cv.put("class_name", classDoc.getString("className"));
                        cv.put("teacher_uid", user.getUid());
                        cv.put("created_at", classDoc.getLong("createdAt"));
                        writeDb.insertWithOnConflict("classes", null, cv, SQLiteDatabase.CONFLICT_REPLACE);

                        tasks.add(classDoc.getReference().collection("students").get().addOnSuccessListener(sSnap -> {
                            for (DocumentSnapshot sDoc : sSnap.getDocuments()) {
                                ContentValues scv = new ContentValues();
                                scv.put("id", Integer.parseInt(sDoc.getId()));
                                scv.put("class_id", classId);
                                scv.put("roll_number", sDoc.getLong("roll") != null ? sDoc.getLong("roll").intValue() : 0);
                                scv.put("student_name", sDoc.getString("name"));
                                writeDb.insertWithOnConflict("students", null, scv, SQLiteDatabase.CONFLICT_REPLACE);
                            }
                        }));

                        tasks.add(classDoc.getReference().collection("attendance").get().addOnSuccessListener(aSnap -> {
                            for (DocumentSnapshot aDoc : aSnap.getDocuments()) {
                                ContentValues acv = new ContentValues();
                                acv.put("student_id", aDoc.getLong("studentId") != null ? aDoc.getLong("studentId").intValue() : 0);
                                acv.put("class_id", classId);
                                acv.put("date", aDoc.getString("date"));
                                acv.put("status", aDoc.getString("status"));
                                writeDb.insertWithOnConflict("attendance", null, acv, SQLiteDatabase.CONFLICT_REPLACE);
                            }
                        }));
                    }
                    Tasks.whenAllComplete(tasks).addOnCompleteListener(t -> {
                        if (onComplete != null) onComplete.run();
                        android.widget.Toast.makeText(context, "Cloud Sync Complete ✅", android.widget.Toast.LENGTH_SHORT).show();
                    });
                });
    }
}