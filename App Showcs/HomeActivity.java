package com.archismita.attendanceapp;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;

public class HomeActivity extends AppCompatActivity {

    private RecyclerView recyclerView;
    private ArrayList<Classroom> classList;
    private ClassAdapter adapter;
    private Button btnCreateClass;
    private ImageView profileIcon, helpIcon;
    private TextView txtGreeting;

    private FirebaseAuth mAuth;
    private String uid;

    private DatabaseHelper dbHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        mAuth = FirebaseAuth.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();

        if (currentUser == null) {
            startActivity(new Intent(this, LoginOptionActivity.class));
            finish();
            return;
        }

        uid = currentUser.getUid();
        dbHelper = new DatabaseHelper(this);

        recyclerView = findViewById(R.id.recyclerClasses);
        btnCreateClass = findViewById(R.id.btnCreateClass);
        profileIcon = findViewById(R.id.profileIcon);
        helpIcon = findViewById(R.id.helpIcon);
        TextView tvGreeting = findViewById(R.id.tvGreeting);
        txtGreeting = findViewById(R.id.tvGreeting);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

// FIRST: check locally saved name
        String savedName = getSharedPreferences("user_prefs", MODE_PRIVATE)
                .getString("user_name", null);

        String displayName;

        if (savedName != null && !savedName.isEmpty()) {
            displayName = savedName;
        } else {
            displayName = user.getDisplayName();

            if (displayName == null || displayName.isEmpty()) {
                String email = user.getEmail();
                displayName = email.substring(0, email.indexOf("@"));
            }
        }

        tvGreeting.setText("Hi " + displayName);
        classList = new ArrayList<>();
        adapter = new ClassAdapter(this, classList, this::loadClassesFromSQLite);
        loadClassesFromSQLite(); // ensures UI is never empty

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

// 1. Load local data immediately so UI isn't blank
        loadClassesFromSQLite();

// Only pull from cloud if local database is totally empty (Fresh Install/Login)
        if (classList.isEmpty()) {
            FirestoreBackupManager.restoreIfEmpty(this, () -> {
                runOnUiThread(() -> {
                    loadClassesFromSQLite();
                    Toast.makeText(HomeActivity.this, "Data Restored ✅", Toast.LENGTH_SHORT).show();
                });
            });
        }
        btnCreateClass.setOnClickListener(v -> showCreateClassDialog());
        helpIcon.setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class)));
        profileIcon.setOnClickListener(v -> showProfileMenu());
    }

    @Override
    protected void onResume() {
        super.onResume();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) return;

        String savedName = getSharedPreferences("user_prefs", MODE_PRIVATE)
                .getString("user_name", null);

        String displayName;

        if (savedName != null && !savedName.isEmpty()) {
            displayName = savedName;
        } else {
            displayName = user.getDisplayName();

            if (displayName == null || displayName.isEmpty()) {
                String email = user.getEmail();
                displayName = email.substring(0, email.indexOf("@"));
            }
        }

        txtGreeting.setText("Hi " + displayName);
    }



    // ============================================================
    // CREATE CLASS + AUTO GENERATE ROLLS (1–100)
    // ============================================================

    private void showCreateClassDialog() {

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Create New Class");

        final EditText input = new EditText(this);
        input.setHint("Class Name");
        builder.setView(input);

        builder.setPositiveButton("Create", (dialog, which) -> {
            String className = input.getText().toString().trim();
            if (className.isEmpty()) {
                Toast.makeText(this, "Enter class name", Toast.LENGTH_SHORT).show();
                return;
            }

            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("class_name", className);
            values.put("teacher_uid", uid);
            values.put("created_at", System.currentTimeMillis());

            long newClassId = db.insert("classes", null, values);

            if (newClassId != -1) {
                dbHelper.generateDefaultRolls((int) newClassId);
                loadClassesFromSQLite(); // Refresh list immediately

                //  ONLY CALL THIS ONCE HERE
                Toast.makeText(this, "Saving to Cloud...", Toast.LENGTH_SHORT).show();
                FirestoreBackupManager.uploadAllData(this);
            } else {
                Toast.makeText(this, "Error creating class", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    // ============================================================
    // LOAD CLASSES FROM SQLITE
    // ============================================================

    private void loadClassesFromSQLite() {

        classList.clear();

        SQLiteDatabase db = dbHelper.getReadableDatabase();

        Cursor cursor = db.rawQuery(
                "SELECT * FROM classes WHERE teacher_uid = ? ORDER BY created_at DESC",
                new String[]{uid}
        );
        android.util.Log.d("DB", "Loading classes for UID: " + uid);

        if (cursor.moveToFirst()) {
            do {
                int id = cursor.getInt(cursor.getColumnIndexOrThrow("id"));
                String name = cursor.getString(cursor.getColumnIndexOrThrow("class_name"));
                long createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));

                classList.add(new Classroom(id, name, uid, createdAt));

            } while (cursor.moveToNext());
        }

        cursor.close();
        adapter.notifyDataSetChanged();
    }

    // ============================================================
    // PROFILE MENU
    // ============================================================

    private void showProfileMenu() {

        androidx.appcompat.widget.PopupMenu menu =
                new androidx.appcompat.widget.PopupMenu(this, profileIcon);

        menu.getMenu().add("Edit Profile");
        menu.getMenu().add("Logout");

        menu.setOnMenuItemClickListener(item -> {

            if (item.getTitle().equals("Edit Profile")) {
                startActivity(new Intent(this, EditProfileActivity.class));
            }else {
                // 1. Wipe local SQLite data so "Ghosts" are cleared from the phone
                SQLiteDatabase db = dbHelper.getWritableDatabase();
                db.delete("attendance", null, null);
                db.delete("students", null, null);
                db.delete("classes", null, null);

                // 2. Sign out from Firebase
                mAuth.signOut();

                // 3. Go to login screen
                Intent intent = new Intent(HomeActivity.this, LoginOptionActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            return true;
        });

        menu.show();
    }
}