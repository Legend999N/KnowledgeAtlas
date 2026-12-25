package com.example.knowledgeatlas;

import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;

import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.GoogleAuthProvider;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText editEmail, editPassword;
    private MaterialButton buttonLogin, buttonGoogleSignIn;
    private TextView textRegister, textForgotPassword;
    private ProgressBar progressBar;
    private FirebaseAuth mAuth;
    private CredentialManager credentialManager;
    private CancellationSignal credentialCancellationSignal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        ThemeUtils.applySystemBarInsets(this);

        mAuth = FirebaseAuth.getInstance();
        credentialManager = CredentialManager.create(this);

        editEmail = findViewById(R.id.edit_email);
        editPassword = findViewById(R.id.edit_password);
        buttonLogin = findViewById(R.id.button_login);
        buttonGoogleSignIn = findViewById(R.id.button_google_sign_in);
        textRegister = findViewById(R.id.text_register_prompt);
        textForgotPassword = findViewById(R.id.text_forgot_password);
        progressBar = findViewById(R.id.login_progress);

        buttonGoogleSignIn.setOnClickListener(v -> startGoogleSignIn());
        buttonLogin.setOnClickListener(v -> loginUser());
        textForgotPassword.setOnClickListener(v -> sendPasswordReset());
        textRegister.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mAuth.getCurrentUser() != null) {
            goToMain();
        }
    }

    @Override
    protected void onDestroy() {
        if (credentialCancellationSignal != null) {
            credentialCancellationSignal.cancel();
            credentialCancellationSignal = null;
        }
        super.onDestroy();
    }

    private void startGoogleSignIn() {
        String webClientId = getString(R.string.default_web_client_id);
        GetSignInWithGoogleOption googleOption =
                new GetSignInWithGoogleOption.Builder(webClientId).build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build();

        if (credentialCancellationSignal != null) {
            credentialCancellationSignal.cancel();
        }
        credentialCancellationSignal = new CancellationSignal();
        setLoading(true);

        credentialManager.getCredentialAsync(
                this,
                request,
                credentialCancellationSignal,
                ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        credentialCancellationSignal = null;
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        credentialCancellationSignal = null;
                        setLoading(false);
                        if (e instanceof GetCredentialCancellationException) {
                            return;
                        }
                        String message = e.getErrorMessage() != null
                                ? e.getErrorMessage().toString()
                                : e.getMessage();
                        Toast.makeText(
                                LoginActivity.this,
                                "Google sign-in failed: " + (message != null ? message : "Unknown error"),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void handleGoogleCredential(@NonNull Credential credential) {
        if (credential instanceof CustomCredential
                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            try {
                GoogleIdTokenCredential googleCredential =
                        GoogleIdTokenCredential.createFrom(credential.getData());
                AuthCredential firebaseCredential =
                        GoogleAuthProvider.getCredential(googleCredential.getIdToken(), null);

                mAuth.signInWithCredential(firebaseCredential)
                        .addOnCompleteListener(this, task -> {
                            setLoading(false);
                            if (task.isSuccessful()) {
                                Toast.makeText(LoginActivity.this, "Login Successful", Toast.LENGTH_SHORT).show();
                                goToMain();
                            } else {
                                showAuthError("Google sign-in failed", task.getException());
                            }
                        });
                return;
            } catch (Exception e) {
                setLoading(false);
                Toast.makeText(this, "Invalid Google sign-in token.", Toast.LENGTH_LONG).show();
                return;
            }
        }
        setLoading(false);
        Toast.makeText(this, "Unexpected credential type.", Toast.LENGTH_LONG).show();
    }

    private void loginUser() {
        String email = getTextValue(editEmail).trim();
        String password = getTextValue(editPassword);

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

        setLoading(true);
        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        Toast.makeText(LoginActivity.this, "Login Successful", Toast.LENGTH_SHORT).show();
                        goToMain();
                    } else {
                        showAuthError("Authentication Failed", task.getException());
                    }
                });
    }

    private void sendPasswordReset() {
        String email = getTextValue(editEmail).trim();
        if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            editEmail.setError("Enter your valid email first");
            editEmail.requestFocus();
            return;
        }

        setLoading(true);
        mAuth.sendPasswordResetEmail(email)
                .addOnCompleteListener(this, task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        Toast.makeText(this, "Password reset email sent.", Toast.LENGTH_LONG).show();
                    } else {
                        showAuthError("Could not send reset email", task.getException());
                    }
                });
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        buttonLogin.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        buttonGoogleSignIn.setEnabled(!loading);
        textRegister.setEnabled(!loading);
        textForgotPassword.setEnabled(!loading);
    }

    private void goToMain() {
        startActivity(new Intent(LoginActivity.this, MainActivity.class));
        finish();
    }

    private String getTextValue(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString() : "";
    }

    private void showAuthError(String prefix, Exception exception) {
        String message = exception != null && exception.getMessage() != null
                ? exception.getMessage()
                : "Please try again.";
        Toast.makeText(LoginActivity.this, prefix + ": " + message, Toast.LENGTH_LONG).show();
    }
}
