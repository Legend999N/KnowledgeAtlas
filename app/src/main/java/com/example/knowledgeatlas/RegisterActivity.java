package com.example.knowledgeatlas;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class RegisterActivity extends AppCompatActivity {

    private TextInputEditText editEmail, editPassword, editConfirmPassword;
    private MaterialButton buttonRegister;
    private TextView textLogin;
    private ProgressBar progressBar;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        ThemeUtils.applySystemBarInsets(this);

        mAuth = FirebaseAuth.getInstance();

        editEmail = findViewById(R.id.edit_reg_email);
        editPassword = findViewById(R.id.edit_reg_password);
        editConfirmPassword = findViewById(R.id.edit_confirm_password);
        buttonRegister = findViewById(R.id.button_register);
        textLogin = findViewById(R.id.text_login_prompt);
        progressBar = findViewById(R.id.register_progress);

        buttonRegister.setOnClickListener(v -> registerUser());
        textLogin.setOnClickListener(v -> finish());
    }

    private void registerUser() {
        String email = getTextValue(editEmail).trim();
        String password = getTextValue(editPassword);
        String confirmPassword = getTextValue(editConfirmPassword);

        if (TextUtils.isEmpty(email)) {
            editEmail.setError("Email is required");
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            editEmail.setError("Enter a valid email");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            editPassword.setError("Password is required");
            return;
        }
        if (password.length() < 6) {
            editPassword.setError("Password must be at least 6 characters");
            return;
        }
        if (!password.equals(confirmPassword)) {
            editConfirmPassword.setError("Passwords do not match");
            return;
        }

        setLoading(true);
        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        FirebaseUser user = mAuth.getCurrentUser();
                        if (user != null) {
                            user.sendEmailVerification();
                        }
                        Toast.makeText(
                                RegisterActivity.this,
                                "Account created! Verification email sent.",
                                Toast.LENGTH_LONG
                        ).show();
                        startActivity(new Intent(RegisterActivity.this, MainActivity.class));
                        finishAffinity();
                    } else {
                        Exception ex = task.getException();
                        String message = ex != null && ex.getMessage() != null
                                ? ex.getMessage()
                                : "Please try again.";
                        Toast.makeText(
                                RegisterActivity.this,
                                "Registration Failed: " + message,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        buttonRegister.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        textLogin.setEnabled(!loading);
    }

    private String getTextValue(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString() : "";
    }
}
