package com.pocketide.app.ui.playstore;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Environment;
import android.util.Base64;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.pocketide.app.R;
import com.pocketide.app.data.api.ApiClient;
import com.pocketide.app.data.model.GitHubModels;
import com.pocketide.app.databinding.ActivityPlaystoreBinding;
import com.pocketide.app.util.KeystoreGuard;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import okhttp3.ResponseBody;
import retrofit2.Response;

public class PlayStoreActivity extends AppCompatActivity {
    private ActivityPlaystoreBinding b;
    private static final String PREF = "pocketide_playstore_keys";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityPlaystoreBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.btnBack.setOnClickListener(v -> finish());

        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
        b.etAppId.setText(sp.getString("app_id", "com.pocketide.app"));
        b.etKeyAlias.setText(sp.getString("alias", "release-key"));
        b.etStorePass.setText(sp.getString("store_pass", ""));
        b.etKeyPass.setText(sp.getString("key_pass", ""));
        updateStatusUi();

        b.btnSaveDownloadKeys.setOnClickListener(v -> {
            String appId = b.etAppId.getText().toString().trim();
            String alias = b.etKeyAlias.getText().toString().trim();
            String spass = b.etStorePass.getText().toString().trim();
            String kpass = b.etKeyPass.getText().toString().trim();
            if (alias.isEmpty() || spass.isEmpty()) {
                Toast.makeText(this, "Enter Key Alias and Keystore Password first", Toast.LENGTH_SHORT).show();
                return;
            }
            sp.edit().putString("app_id", appId).putString("alias", alias)
                    .putString("store_pass", spass).putString("key_pass", kpass).apply();

            String content = "=== POCKETIDE PLAY STORE KEYSTORE BACKUP ===\n"
                    + "Application ID: " + appId + "\n"
                    + "Key Alias: " + alias + "\n"
                    + "Store Password: " + spass + "\n"
                    + "Key Password: " + kpass + "\n\n"
                    + "Generate .jks command:\n"
                    + "keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias " + alias + "\n";

            if (saveToDownloads("PlayStore_Keys_" + appId + ".txt", content)) {
                KeystoreGuard.markKeystoreDownloaded(this, true);
                updateStatusUi();
                Toast.makeText(this, "Keystore Downloaded! App Builds Unlocked.", Toast.LENGTH_LONG).show();
            }
        });

        b.btnInjectShield.setOnClickListener(v -> {
            String target = b.etTargetRepo.getText().toString().trim();
            if (!target.contains("/")) {
                Toast.makeText(this, "Enter repo as owner/repo-name", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] parts = target.split("/");
            injectAntiHackShield(parts[0].trim(), parts[1].trim());
        });

        b.btnExportWorkflow.setOnClickListener(v -> {
            String yml = "name: Play Store Hardened Release (AAB + APK)\n"
                    + "on: [workflow_dispatch]\n"
                    + "jobs:\n"
                    + "  release:\n"
                    + "    runs-on: ubuntu-latest\n"
                    + "    steps:\n"
                    + "      - uses: actions/checkout@v4\n"
                    + "      - uses: actions/setup-java@v4\n"
                    + "        with:\n"
                    + "          java-version: '17'\n"
                    + "          distribution: 'temurin'\n"
                    + "      - run: chmod +x gradlew && ./gradlew bundleRelease assembleRelease\n"
                    + "      - uses: actions/upload-artifact@v4\n"
                    + "        with:\n"
                    + "          name: playstore-shielded-release\n"
                    + "          path: |\n"
                    + "            app/build/outputs/bundle/release/*.aab\n"
                    + "            app/build/outputs/apk/release/*.apk\n";
            saveToDownloads("release-playstore.yml", yml);
        });
    }

    private void updateStatusUi() {
        if (KeystoreGuard.isKeystoreDownloaded(this)) {
            b.tvKsStatus.setText("✓ Keystore Downloaded — App Builds Unlocked");
            b.tvKsStatus.setBackgroundResource(R.drawable.bg_pill_success);
            b.tvKsStatus.setTextColor(getColor(R.color.status_success));
        } else {
            b.tvKsStatus.setText("⚠ Keystore Not Downloaded — Builds are Locked");
            b.tvKsStatus.setBackgroundResource(R.drawable.bg_pill_failed);
            b.tvKsStatus.setTextColor(getColor(R.color.status_error));
        }
    }

    private void injectAntiHackShield(String owner, String repo) {
        Toast.makeText(this, "Injecting R8 ProGuard + Anti-Tamper Shield...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String proguard = "-optimizationpasses 5\n"
                        + "-allowaccessmodification\n"
                        + "-repackageclasses 'x'\n"
                        + "-overloadaggressively\n"
                        + "-useuniqueclassmembernames\n"
                        + "-assumenosideeffects class android.util.Log {\n"
                        + "    public static int v(...);\n"
                        + "    public static int d(...);\n"
                        + "    public static int i(...);\n"
                        + "    public static int w(...);\n"
                        + "    public static int e(...);\n"
                        + "}\n";

                String shieldJava = "package com.security.shield;\n"
                        + "import android.content.Context;\n"
                        + "import android.content.pm.ApplicationInfo;\n"
                        + "import android.os.Debug;\n"
                        + "public class SecurityShield {\n"
                        + "    public static boolean isTampered(Context ctx) {\n"
                        + "        boolean debuggable = (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;\n"
                        + "        return debuggable || Debug.isDebuggerConnected();\n"
                        + "    }\n"
                        + "    public static String decryptSecret(byte[] enc, int key) {\n"
                        + "        byte[] out = new byte[enc.length];\n"
                        + "        for (int i = 0; i < enc.length; i++) out[i] = (byte) (enc[i] ^ key);\n"
                        + "        return new String(out);\n"
                        + "    }\n"
                        + "}\n";

                pushFile(owner, repo, "app/proguard-rules.pro", proguard);
                pushFile(owner, repo, "app/src/main/java/com/security/shield/SecurityShield.java", shieldJava);

                runOnUiThread(() -> Toast.makeText(this, "🛡️ Anti-Hack Shield injected into " + owner + "/" + repo, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Shield inject failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void pushFile(String owner, String repo, String path, String content) throws Exception {
        String sha = null;
        try {
            Response<GitHubModels.RepoContent> r = ApiClient.get(this).getFileContent(owner, repo, path, "main").execute();
            if (r.isSuccessful() && r.body() != null) sha = r.body().sha;
        } catch (Exception ignored) {}
        String b64 = Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        Response<ResponseBody> res = ApiClient.get(this).updateFile(owner, repo, path,
                new GitHubModels.FileUpdateRequest("Inject PocketIDE Anti-Hack Shield", b64, sha, "main")).execute();
        if (!res.isSuccessful()) throw new Exception("HTTP " + res.code());
    }

    private boolean saveToDownloads(String fileName, String text) {
        try {
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "PocketIDE");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(text.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
