package store.freshkartbyarrays.arrays;

import android.app.Activity;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.credentials.CreateCredentialResponse;
import androidx.credentials.CreatePublicKeyCredentialRequest;
import androidx.credentials.CreatePublicKeyCredentialResponse;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.GetPublicKeyCredentialOption;
import androidx.credentials.PublicKeyCredential;
import androidx.credentials.exceptions.CreateCredentialCancellationException;
import androidx.credentials.exceptions.CreateCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import java.util.concurrent.Executors;

public class NativeGoogleAuth {
    public interface Callback {
        void onSuccess(String idTokenOrJson);
        void onError(String message);
    }

    private static final String SERVER_CLIENT_ID =
            "952644589875-r722al1djjuukf8orkm5apkgievi5gue.apps.googleusercontent.com";

    public static void signIn(Activity activity, Callback cb) {
        // Explicit "Continue with Google" button -> use GetSignInWithGoogleOption first (always shows account chooser!)
        try {
            CredentialManager cm = CredentialManager.create(activity);
            GetSignInWithGoogleOption explicitOpt = new GetSignInWithGoogleOption.Builder(SERVER_CLIENT_ID).build();
            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(explicitOpt)
                    .build();

            cm.getCredentialAsync(
                    activity,
                    request,
                    new CancellationSignal(),
                    Executors.newSingleThreadExecutor(),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(@NonNull GetCredentialResponse result) {
                            handleGoogleResult(activity, result, cb);
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            if (e instanceof GetCredentialCancellationException) {
                                activity.runOnUiThread(() -> cb.onError("Google sign-in cancelled."));
                                return;
                            }
                            // Fallback to GetGoogleIdOption (One Tap / authorized accounts picker)
                            fallbackGoogleIdOption(activity, cb, e.getMessage());
                        }
                    }
            );
        } catch (Exception e) {
            fallbackGoogleIdOption(activity, cb, e.getMessage());
        }
    }

    private static void fallbackGoogleIdOption(Activity activity, Callback cb, String firstErr) {
        try {
            CredentialManager cm = CredentialManager.create(activity);
            GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(SERVER_CLIENT_ID)
                    .setAutoSelectEnabled(false)
                    .build();
            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build();

            cm.getCredentialAsync(
                    activity,
                    request,
                    new CancellationSignal(),
                    Executors.newSingleThreadExecutor(),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(@NonNull GetCredentialResponse result) {
                            handleGoogleResult(activity, result, cb);
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            String msg = e.getMessage();
                            if (msg == null || msg.isEmpty()) msg = firstErr;
                            if (msg == null || msg.isEmpty()) msg = "Google sign-in failed.";
                            String finalMsg = msg;
                            activity.runOnUiThread(() -> cb.onError(finalMsg));
                        }
                    }
            );
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : (firstErr != null ? firstErr : "Credential Manager unavailable.");
            activity.runOnUiThread(() -> cb.onError(msg));
        }
    }

    private static void handleGoogleResult(Activity activity, GetCredentialResponse result, Callback cb) {
        Credential cred = result.getCredential();
        if (cred instanceof CustomCredential &&
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(cred.getType())) {
            try {
                GoogleIdTokenCredential gCred = GoogleIdTokenCredential.createFrom(cred.getData());
                String token = gCred.getIdToken();
                activity.runOnUiThread(() -> cb.onSuccess(token));
                return;
            } catch (Exception e) {
                activity.runOnUiThread(() -> cb.onError("Invalid Google token: " + e.getMessage()));
                return;
            }
        }
        activity.runOnUiThread(() -> cb.onError("Unexpected credential type: " + cred.getType()));
    }

    public static void createPasskey(Activity activity, String requestJson, Callback cb) {
        try {
            CredentialManager cm = CredentialManager.create(activity);
            CreatePublicKeyCredentialRequest req = new CreatePublicKeyCredentialRequest(requestJson);
            cm.createCredentialAsync(
                    activity,
                    req,
                    new CancellationSignal(),
                    Executors.newSingleThreadExecutor(),
                    new CredentialManagerCallback<CreateCredentialResponse, CreateCredentialException>() {
                        @Override
                        public void onResult(@NonNull CreateCredentialResponse result) {
                            if (result instanceof CreatePublicKeyCredentialResponse) {
                                String json = ((CreatePublicKeyCredentialResponse) result).getRegistrationResponseJson();
                                activity.runOnUiThread(() -> cb.onSuccess(json));
                                return;
                            }
                            activity.runOnUiThread(() -> cb.onError("Unexpected passkey creation response."));
                        }

                        @Override
                        public void onError(@NonNull CreateCredentialException e) {
                            if (e instanceof CreateCredentialCancellationException) {
                                activity.runOnUiThread(() -> cb.onError("Passkey creation cancelled."));
                                return;
                            }
                            String msg = e.getType() + ": " + (e.getMessage() != null ? e.getMessage() : "Passkey creation failed.");
                            activity.runOnUiThread(() -> cb.onError(msg));
                        }
                    }
            );
        } catch (Exception e) {
            activity.runOnUiThread(() -> cb.onError(e.getMessage() != null ? e.getMessage() : "Passkey unavailable."));
        }
    }

    public static void signInWithPasskey(Activity activity, String requestJson, Callback cb) {
        try {
            CredentialManager cm = CredentialManager.create(activity);
            GetPublicKeyCredentialOption option = new GetPublicKeyCredentialOption(requestJson);
            GetCredentialRequest req = new GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build();
            cm.getCredentialAsync(
                    activity,
                    req,
                    new CancellationSignal(),
                    Executors.newSingleThreadExecutor(),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(@NonNull GetCredentialResponse result) {
                            Credential cred = result.getCredential();
                            if (cred instanceof PublicKeyCredential) {
                                String json = ((PublicKeyCredential) cred).getAuthenticationResponseJson();
                                activity.runOnUiThread(() -> cb.onSuccess(json));
                                return;
                            }
                            activity.runOnUiThread(() -> cb.onError("Unexpected passkey response."));
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            if (e instanceof GetCredentialCancellationException) {
                                activity.runOnUiThread(() -> cb.onError("Passkey sign-in cancelled."));
                                return;
                            }
                            String msg = e.getType() + ": " + (e.getMessage() != null ? e.getMessage() : "Passkey sign-in failed.");
                            activity.runOnUiThread(() -> cb.onError(msg));
                        }
                    }
            );
        } catch (Exception e) {
            activity.runOnUiThread(() -> cb.onError(e.getMessage() != null ? e.getMessage() : "Passkey sign-in unavailable."));
        }
    }
}
