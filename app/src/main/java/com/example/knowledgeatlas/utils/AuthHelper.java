package com.example.knowledgeatlas.utils;

import android.app.Activity;
import android.content.Intent;
import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.example.knowledgeatlas.LoginActivity;
import com.google.firebase.auth.FirebaseAuth;

public final class AuthHelper {

    private AuthHelper() {}

    public static void signOut(@NonNull Activity activity) {
        FirebaseAuth.getInstance().signOut();

        CredentialManager credentialManager = CredentialManager.create(activity);
        ClearCredentialStateRequest request = new ClearCredentialStateRequest();
        credentialManager.clearCredentialStateAsync(
                request,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override
                    public void onResult(Void result) {
                        navigateToLogin(activity);
                    }

                    @Override
                    public void onError(@NonNull ClearCredentialException e) {
                        navigateToLogin(activity);
                    }
                }
        );
    }

    private static void navigateToLogin(@NonNull Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}
