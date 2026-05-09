package com.archismita.attendanceapp;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.text.TextUtils;
import android.util.Patterns;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import android.text.Editable;
import android.text.TextWatcher;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

import java.util.Calendar;

public class SignupFormActivity extends AppCompatActivity {

    private EditText etName, etEmail, etDOB, etPassword, etConfirmPassword;
    private MaterialButton btnCreateAccount;
    private ImageView eyePassword, eyeConfirmPassword;
    private LinearLayout passwordStrength, confirmPasswordDash;

    private FirebaseAuth mAuth;

    boolean passwordVisible = false;
    boolean confirmPasswordVisible = false;

    private android.widget.ScrollView scrollView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup_form);

        mAuth = FirebaseAuth.getInstance();

        // Connect XML
        etName = findViewById(R.id.etName);
        etEmail = findViewById(R.id.etEmail);
        etDOB = findViewById(R.id.etDOB);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        btnCreateAccount = findViewById(R.id.btnCreateAccount);
        eyePassword = findViewById(R.id.eyePassword);
        eyeConfirmPassword = findViewById(R.id.eyeConfirmPassword);
        passwordStrength = findViewById(R.id.passwordStrength);
        confirmPasswordDash = findViewById(R.id.confirmPasswordDash);
        scrollView = findViewById(R.id.signupScrollView);

        etName.addTextChangedListener(simpleWatcher(etName));
        etEmail.addTextChangedListener(simpleWatcher(etEmail));
        etDOB.addTextChangedListener(simpleWatcher(etDOB));
        etPassword.addTextChangedListener(simpleWatcher(etPassword));
        etConfirmPassword.addTextChangedListener(simpleWatcher(etConfirmPassword));

        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

// Fix: Keyboard hiding password fields - Scroll to bottom on focus
        View.OnFocusChangeListener focusListener = (v, hasFocus) -> {
            if (hasFocus) {
                scrollView.postDelayed(() -> {
                    scrollView.smoothScrollTo(0, v.getBottom());
                }, 300);
            }
        };
        etPassword.setOnFocusChangeListener(focusListener);
        etConfirmPassword.setOnFocusChangeListener(focusListener);

        etName.setOnFocusChangeListener((v, hasFocus) -> {
            // REMOVED setSoftInputMode from here to stop focus jumping
        });

        // Fix: Spacing only when typing (Hint stays normal)
        android.text.TextWatcher passwordWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                etPassword.setLetterSpacing(1.2f);
                updatePasswordStrength(s.length());
                updateConfirmPasswordStrength(etConfirmPassword.getText().toString().length());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };

        android.text.TextWatcher confirmWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                etConfirmPassword.setLetterSpacing(1.2f);
                updateConfirmPasswordStrength(s.length());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };

        etPassword.addTextChangedListener(passwordWatcher);
        etConfirmPassword.addTextChangedListener(confirmWatcher);

        // DOB Picker
        etDOB.setOnClickListener(v -> openDatePicker());

        // Show / Hide Password
        eyePassword.setOnClickListener(v -> togglePassword());
        eyeConfirmPassword.setOnClickListener(v -> toggleConfirmPassword());

        // Create Account Button
        btnCreateAccount.setOnClickListener(v -> createAccount());
    }

    private TextWatcher simpleWatcher(EditText field) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!TextUtils.isEmpty(s)) {
                    resetField(field);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        };
    }

    private void updateConfirmPasswordStrength(int length) {

        int max = confirmPasswordDash.getChildCount();

        String password = etPassword.getText().toString();
        String confirm = etConfirmPassword.getText().toString();

        for (int i = 0; i < max; i++) {

            View dash = confirmPasswordDash.getChildAt(i);

            // ⚪ DEFAULT STATE
            if (length == 0) {
                dash.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFF444444)
                );
                continue;
            }

            // ⚠ ONLY VALIDATE WHEN PASSWORD VALID
            if (password.length() >= 6) {

                if (!password.equals(confirm)) {
                    dash.setBackgroundTintList(
                            android.content.res.ColorStateList.valueOf(0xFFFF4444)
                    );
                } else {
                    dash.setBackgroundTintList(
                            android.content.res.ColorStateList.valueOf(0xFF4CAF50)
                    );
                }

            } else {
                // DO NOTHING (stay gray)
                dash.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFF444444)
                );
            }
        }
    }

    private void blinkView(View view) {
        android.animation.ObjectAnimator animator =
                android.animation.ObjectAnimator.ofFloat(view, "alpha", 1f, 0.3f, 1f);

        animator.setDuration(300);
        animator.setRepeatCount(2);
        animator.start();
    }

    private void updatePasswordStrength(int length) {

        int max = passwordStrength.getChildCount();

        for (int i = 0; i < max; i++) {

            View dash = passwordStrength.getChildAt(i);

            // 🔴 NO INPUT → ALL RED
            if (length == 0) {
                dash.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFFFF4444)
                );
                continue;
            }

            int color;

            if (length < 6) {
                color = 0xFFFF4444; // RED
            } else if (length < 8) {
                color = 0xFFFFC107; // YELLOW
            } else {
                color = 0xFF4CAF50; // GREEN
            }

            // ✔ APPLY SAME COLOR TO ALL DASHES (IMPORTANT FIX)
            dash.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(color)
            );
        }

        // 🔥 BLINK when weak
        if (length < 6) {
            blinkView(passwordStrength);
        }
    }
    private void setFieldError(EditText field, String message) {
        field.setError(message);
        field.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFFFF4444)
        );

// 🔥 BLINK EFFECT
        blinkView(field);
    }

    private void resetField(EditText field) {
        field.setError(null);
        field.setBackgroundTintList(null);
    }

    private void openDatePicker() {
        Calendar calendar = Calendar.getInstance();

        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (DatePicker view, int year, int month, int dayOfMonth) ->
                        etDOB.setText(dayOfMonth + "/" + (month + 1) + "/" + year),
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        );

        dialog.show();
    }

    private void togglePassword() {
        if (passwordVisible) {
            etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            passwordVisible = false;
        } else {
            etPassword.setInputType(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            passwordVisible = true;
        }
        etPassword.setSelection(etPassword.length());
    }

    private void toggleConfirmPassword() {
        if (confirmPasswordVisible) {
            etConfirmPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            confirmPasswordVisible = false;
        } else {
            etConfirmPassword.setInputType(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            confirmPasswordVisible = true;
        }
        etConfirmPassword.setSelection(etConfirmPassword.length());
    }

    private void createAccount() {
        String name = etName.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String dob = etDOB.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        String confirmPassword = etConfirmPassword.getText().toString().trim();

        // Reset all fields first
        resetField(etName);
        resetField(etEmail);
        resetField(etDOB);
        resetField(etPassword);
        resetField(etConfirmPassword);

        boolean isValid = true;

        // Check all fields simultaneously
        if (TextUtils.isEmpty(name)) {
            setFieldError(etName, "Enter your name");
            isValid = false;
        }
        if (TextUtils.isEmpty(email)) {
            setFieldError(etEmail, "Enter email");
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            setFieldError(etEmail, "Invalid email");
            isValid = false;
        }
        if (TextUtils.isEmpty(dob)) {
            setFieldError(etDOB, "Select DOB");
            isValid = false;
        }
        if (TextUtils.isEmpty(password)) {
            setFieldError(etPassword, "Enter password");

            // 🔥 FORCE FULL RED DASH
            for (int i = 0; i < passwordStrength.getChildCount(); i++) {
                View dash = passwordStrength.getChildAt(i);
                dash.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFFFF4444)
                );
            }

            blinkView(passwordStrength);
            isValid = false;
        }
        else if (password.length() < 6) {
            setFieldError(etPassword, "Min 6 characters");
            blinkView(passwordStrength);
            isValid = false;
        }

        if (TextUtils.isEmpty(confirmPassword)) {
            setFieldError(etConfirmPassword, "Confirm password");

            for (int i = 0; i < confirmPasswordDash.getChildCount(); i++) {
                View dash = confirmPasswordDash.getChildAt(i);
                dash.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFFFF4444)
                );
            }

            blinkView(confirmPasswordDash);
            isValid = false;
        }
        else if (!password.equals(confirmPassword)) {
            setFieldError(etConfirmPassword, "Passwords do not match");
            blinkView(confirmPasswordDash);
            isValid = false;
        }

        if (!isValid) return;

        // Firebase Signup logic continues...
        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Toast.makeText(SignupFormActivity.this, "Account Created Successfully", Toast.LENGTH_SHORT).show();

                        Intent intent = new Intent(SignupFormActivity.this, HomeActivity.class);
                        startActivity(intent);
                        finish(); // 🔥 closes signup screen
                    } else {
                        Toast.makeText(SignupFormActivity.this, "Signup Failed: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }
}