package com.archismita.attendanceapp;

import android.app.DatePickerDialog;
import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;
import android.widget.LinearLayout;
import java.util.*;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.ViewPager2;
import android.widget.ImageView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

import android.graphics.pdf.PdfDocument;
import android.graphics.Paint;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.os.Environment;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

public class AttendanceActivity extends AppCompatActivity {

    private TextView tvClassName, tvDate;
    private TextView headerRoll, headerName, headerSave, headerPercentage;

    private DatabaseHelper dbHelper;

    private int classId;
    private String className;

    private Calendar calendar;

    // 🔥 NEW
    private ViewPager2 viewPager;
    private AttendancePagerAdapter pagerAdapter;

    private LinearLayout selectionBar;
    private TextView tvSelectedCount, btnDelete;

    private StudentAdapter adapter;

    private boolean editMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance);

        dbHelper = new DatabaseHelper(this);

        ImageView ivMenu = findViewById(R.id.btnMoreOptions);
        ivMenu.setOnClickListener(v -> showOptionsMenu(v));

        classId = getIntent().getIntExtra("classId", -1);
        className = getIntent().getStringExtra("className");

        tvClassName = findViewById(R.id.tvClassName);
        tvDate = findViewById(R.id.tvDate);
        headerRoll = findViewById(R.id.headerRoll);
        headerName = findViewById(R.id.headerName);
        headerSave = findViewById(R.id.headerSave);
        headerPercentage = findViewById(R.id.headerPercentage);

        selectionBar = findViewById(R.id.selectionBar);
        tvSelectedCount = findViewById(R.id.tvSelectedCount);
        btnDelete = findViewById(R.id.btnDelete);

        viewPager = findViewById(R.id.viewPager);

        tvClassName.setText(className);

        calendar = Calendar.getInstance();

        setupViewPager();

        // DATE CLICK
        tvDate.setOnClickListener(v -> showDatePicker());

        // ROLL +
        headerRoll.setOnClickListener(v -> showAddRollRangeDialog());

        // NAME EDIT
        headerName.setOnClickListener(v -> {

            editMode = true;
            headerSave.setVisibility(View.VISIBLE);

            AttendanceDayFragment fragment =
                    (AttendanceDayFragment) getSupportFragmentManager()
                            .findFragmentByTag("f" + viewPager.getCurrentItem());

            if (fragment != null) {
                fragment.enableEditMode(true);
            }
        });

        headerSave.setOnClickListener(v -> {

            editMode = false;
            headerSave.setVisibility(View.GONE);

            AttendanceDayFragment fragment =
                    pagerAdapter.getFragment(viewPager.getCurrentItem());

            if (fragment != null) {
                fragment.saveEditedNames();
                fragment.enableEditMode(false);
            }

            Toast.makeText(this, "Names Updated", Toast.LENGTH_SHORT).show();
        });
        headerPercentage.setOnLongClickListener(v -> {
            showDateRangeDialog();
            return true;
        });
    }

    private void resetToolbar() {

        headerRoll.setText("Roll +");
        headerName.setText("St Names +");
        headerSave.setVisibility(View.GONE);

    }

        public void updateSelectionUI(int count) {

            if (count > 0) {

                selectionBar.setVisibility(View.VISIBLE);
                tvSelectedCount.setText(count + " Selected");

                btnDelete.setOnClickListener(v -> {

                    new AlertDialog.Builder(this)
                            .setTitle("Delete Selected?")
                            .setPositiveButton("Yes", (d,w) -> {

                                AttendanceDayFragment fragment =
                                        pagerAdapter.getFragment(viewPager.getCurrentItem());

                                if (fragment != null) {
                                    fragment.deleteSelected();
                                }

                            })
                            .setNegativeButton("No", null)
                            .show();
                });

            } else {
                selectionBar.setVisibility(View.GONE);
            }
        }

    @Override
    public void onBackPressed() {

        AttendanceDayFragment fragment =
                pagerAdapter.getFragment(viewPager.getCurrentItem());

        if (fragment != null && fragment.isInSelectionMode()) {
            fragment.clearSelection();
            updateSelectionUI(0); // 🔥 IMPORTANT FIX
        } else {
            super.onBackPressed();
        }
    }

    private void exportToPdf() {

        SQLiteDatabase db = dbHelper.getReadableDatabase();

        PdfDocument document = new PdfDocument();

        int pageWidth = 595;
        int pageHeight = 842;

        int margin = 40;
        int y = margin;

        Paint titlePaint = new Paint();
        Paint headerPaint = new Paint();
        Paint textPaint = new Paint();
        Paint linePaint = new Paint();

        Paint redPaint = new Paint();
        redPaint.setStyle(Paint.Style.FILL);
        redPaint.setColor(0xFFFFCDD2); // light red

        Paint yellowPaint = new Paint();
        yellowPaint.setStyle(Paint.Style.FILL);
        yellowPaint.setColor(0xFFFFF9C4); // light yellow

        titlePaint.setTextSize(18);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextAlign(Paint.Align.CENTER);

        headerPaint.setTextSize(12);
        headerPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        textPaint.setTextSize(11);

        linePaint.setStrokeWidth(1.5f);
        linePaint.setStyle(Paint.Style.STROKE);

        int pageNumber = 1;

        PdfDocument.PageInfo pageInfo =
                new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();

        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        // ===== TITLE CENTER =====
        canvas.drawText("Attendance Report", pageWidth / 2f, y, titlePaint);
        y += 25;

        // ===== CLASS LEFT =====
        canvas.drawText("Class: " + className, margin, y, textPaint);

        // ===== DATE RIGHT =====
        String today = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                .format(Calendar.getInstance().getTime());

        canvas.drawText("Date: " + today, pageWidth - 150, y, textPaint);

        y += 25;

        int totalMarkedDays = dbHelper.getTotalMarkedDays(classId);

        canvas.drawText("Total Marked Days: " + totalMarkedDays, margin, y, headerPaint);

        y += 20;

        // ===== TABLE HEADER =====
        int rollX = margin;
        int nameX = margin + 80;
        int presentX = margin + 280;
        int percentX = margin + 420;

        int tableLeft = margin;
        int tableRight = pageWidth - margin;
        int rowHeight = 25;


// ===== TABLE HEADER BOX =====
        canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, linePaint);

// Vertical column lines
        canvas.drawLine(nameX - 10, y, nameX - 10, y + rowHeight, linePaint);
        canvas.drawLine(presentX - 10, y, presentX - 10, y + rowHeight, linePaint);
        canvas.drawLine(percentX - 10, y, percentX - 10, y + rowHeight, linePaint);

// Header text
        canvas.drawText("Roll", rollX, y + 17, headerPaint);
        canvas.drawText("Name", nameX, y + 17, headerPaint);
        canvas.drawText("Total Days Present", presentX, y + 17, headerPaint);
        canvas.drawText("%", percentX, y + 17, headerPaint);

        y += rowHeight;

        Cursor cursor = db.rawQuery(
                "SELECT * FROM students WHERE class_id=? ORDER BY roll_number ASC",
                new String[]{String.valueOf(classId)}
        );

        if (cursor.moveToFirst()) {
            do {

                int studentId = cursor.getInt(cursor.getColumnIndexOrThrow("id"));
                int roll = cursor.getInt(cursor.getColumnIndexOrThrow("roll_number"));
                String name = cursor.getString(cursor.getColumnIndexOrThrow("student_name"));

                int presentDays = dbHelper.getPresentDays(studentId);

                double percent = 0;
                if (totalMarkedDays > 0) {
                    percent = (presentDays * 100.0) / totalMarkedDays;
                }

                // ===== PAGE BREAK =====
                if (y > pageHeight - 100) {

                    document.finishPage(page);
                    pageNumber++;

                    pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                    page = document.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = margin;

                    canvas.drawText("Attendance Report", pageWidth / 2f, y, titlePaint);
                    y += 40;

                    // 🔁 REDRAW HEADER ON NEW PAGE
                    canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, linePaint);

                    canvas.drawLine(nameX - 10, y, nameX - 10, y + rowHeight, linePaint);
                    canvas.drawLine(presentX - 10, y, presentX - 10, y + rowHeight, linePaint);
                    canvas.drawLine(percentX - 10, y, percentX - 10, y + rowHeight, linePaint);

                    canvas.drawText("Roll", rollX, y + 17, headerPaint);
                    canvas.drawText("Name", nameX, y + 17, headerPaint);
                    canvas.drawText("Total Days Present", presentX, y + 17, headerPaint);
                    canvas.drawText("%", percentX, y + 17, headerPaint);

                    y += rowHeight;
                }
                // ===== DRAW ROW BOX =====
                // ===== HIGHLIGHT LOGIC =====
                if (presentDays == 0 && totalMarkedDays > 0) {
                    canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, redPaint);
                } else if (percent < 75) {
                    canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, yellowPaint);
                }

// Border on top of color
                canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, linePaint);

// Vertical lines
                canvas.drawLine(nameX - 10, y, nameX - 10, y + rowHeight, linePaint);
                canvas.drawLine(presentX - 10, y, presentX - 10, y + rowHeight, linePaint);
                canvas.drawLine(percentX - 10, y, percentX - 10, y + rowHeight, linePaint);

// Text inside row (centered properly)
                canvas.drawText(String.valueOf(roll), rollX, y + 17, textPaint);
                canvas.drawText(name, nameX + 5, y + 17, textPaint);
                canvas.drawText(String.valueOf(presentDays), presentX, y + 17, textPaint);
                canvas.drawText(String.format("%.0f%%", percent), percentX, y + 17, textPaint);

                y += rowHeight;

            } while (cursor.moveToNext());
        }

        cursor.close();

        document.finishPage(page);

        File file = new File(
                getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
                "Attendance_" + className + ".pdf"
        );

        try {
            document.writeTo(new FileOutputStream(file));
            Toast.makeText(this, "PDF Created Successfully", Toast.LENGTH_SHORT).show();
            openPdf(file);
        } catch (IOException e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        document.close();
    }

    private void openPdf(File file) {

        android.net.Uri uri =
                androidx.core.content.FileProvider.getUriForFile(
                        this,
                        getPackageName() + ".provider",
                        file
                );

        android.content.Intent intent =
                new android.content.Intent(android.content.Intent.ACTION_VIEW);

        intent.setDataAndType(uri, "application/pdf");
        intent.setFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);

        startActivity(intent);
    }
    private double calculateStudentPercentage(int studentId) {

        SQLiteDatabase db = dbHelper.getReadableDatabase();

        Cursor totalCursor = db.rawQuery(
                "SELECT COUNT(*) FROM attendance WHERE student_id=? AND status IN ('Present','Absent')",
                new String[]{String.valueOf(studentId)}
        );

        Cursor presentCursor = db.rawQuery(
                "SELECT COUNT(*) FROM attendance WHERE student_id=? AND status='Present'",
                new String[]{String.valueOf(studentId)}
        );

        int total = 0;
        int present = 0;

        if (totalCursor.moveToFirst()) total = totalCursor.getInt(0);
        if (presentCursor.moveToFirst()) present = presentCursor.getInt(0);

        totalCursor.close();
        presentCursor.close();

        if (total == 0) return 0;

        return (present * 100.0) / total;
    }

    private void showOptionsMenu(View view) {

        androidx.appcompat.widget.PopupMenu menu =
                new androidx.appcompat.widget.PopupMenu(this, view);

        menu.getMenu().add("Export PDF");
        menu.getMenu().add("Class Details");

        menu.setOnMenuItemClickListener(item -> {

            if (item.getTitle().equals("Export PDF")) {
                exportToPdf();
            } else {
                Toast.makeText(this,
                        "Class: " + className,
                        Toast.LENGTH_SHORT).show();
            }

            return true;
        });

        menu.show();
    }

    // 🔥 VIEWPAGER SETUP
    private void setupViewPager() {

        pagerAdapter = new AttendancePagerAdapter(
                this,
                classId,
                dbHelper
        );

        viewPager.setAdapter(pagerAdapter);

        viewPager.setCurrentItem(
                AttendancePagerAdapter.getStartPosition(),
                false
        );

        updateDateFromPosition(AttendancePagerAdapter.getStartPosition());

        viewPager.registerOnPageChangeCallback(
                new ViewPager2.OnPageChangeCallback() {
                    @Override
                    public void onPageSelected(int position) {
                        updateDateFromPosition(position);
                    }
                });
    }

    private void updateDateFromPosition(int position) {

        int offset = position - AttendancePagerAdapter.getStartPosition();

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offset);

        SimpleDateFormat sdf =
                new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

        tvDate.setText(sdf.format(cal.getTime()));
    }

    public void showSelectionToolbar() {

        findViewById(R.id.selectionBar).setVisibility(View.VISIBLE);

    }

    // DATE PICKER SYNC WITH SWIPE
    private void showDatePicker() {
        new DatePickerDialog(this,
                (view, year, month, day) -> {

                    Calendar selected = Calendar.getInstance();
                    selected.set(year, month, day);

                    long diff = (selected.getTimeInMillis()
                            - Calendar.getInstance().getTimeInMillis())
                            / (1000 * 60 * 60 * 24);

                    int targetPosition =
                            AttendancePagerAdapter.getStartPosition()
                                    + (int) diff;

                    viewPager.setCurrentItem(targetPosition, false);

                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    // ================= ADD ROLL RANGE =================
    private void showAddRollRangeDialog() {

        android.widget.EditText input =
                new android.widget.EditText(this);

        input.setHint("Enter number of rolls to add");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);

        new AlertDialog.Builder(this)
                .setTitle("Add Roll Numbers")
                .setView(input)
                .setPositiveButton("Add", (dialog, which) -> {

                    String value = input.getText().toString().trim();

                    if (value.isEmpty()) {
                        Toast.makeText(this,
                                "Enter valid number",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    int count = Integer.parseInt(value);

                    if (count <= 0) {
                        Toast.makeText(this,
                                "Invalid number",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    dbHelper.addRollCount(classId, count);

                    Toast.makeText(this,
                            count + " Rolls Added",
                            Toast.LENGTH_SHORT).show();

                    refreshCurrentFragment(); // IMPORTANT
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refreshCurrentFragment() {

        int current = viewPager.getCurrentItem();

        pagerAdapter.notifyItemChanged(current);
    }

    // ================= DATE RANGE DIALOG =================
    private void showDateRangeDialog() {

        Calendar startCal = Calendar.getInstance();
        Calendar endCal = Calendar.getInstance();

        DatePickerDialog startPicker = new DatePickerDialog(this,
                (view, y1, m1, d1) -> {

                    startCal.set(y1, m1, d1);
                    String startDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                            .format(startCal.getTime());

                    DatePickerDialog endPicker = new DatePickerDialog(this,
                            (view2, y2, m2, d2) -> {

                                endCal.set(y2, m2, d2);
                                String endDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                                        .format(endCal.getTime());

                                Toast.makeText(this,
                                        "Range Applied",
                                        Toast.LENGTH_SHORT).show();

                            },
                            endCal.get(Calendar.YEAR),
                            endCal.get(Calendar.MONTH),
                            endCal.get(Calendar.DAY_OF_MONTH));

                    endPicker.show();

                },
                startCal.get(Calendar.YEAR),
                startCal.get(Calendar.MONTH),
                startCal.get(Calendar.DAY_OF_MONTH));

        startPicker.show();
    }
}

