package com.pocketide.app.ui.actions;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.pocketide.app.data.api.ApiClient;
import com.pocketide.app.data.model.GitHubModels;
import com.pocketide.app.databinding.ActivityActionRunDetailBinding;
import com.pocketide.app.ui.artifacts.ArtifactsActivity;
import com.pocketide.app.util.KeystoreGuard;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ActionRunDetailActivity extends AppCompatActivity {
    private ActivityActionRunDetailBinding b;
    private String owner, repo;
    private long runId;
    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private boolean isPolling = false;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && isPolling) {
                loadJobs();
                pollHandler.postDelayed(this, 4000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityActionRunDetailBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());

        owner = getIntent().getStringExtra("owner");
        repo = getIntent().getStringExtra("repo");
        runId = getIntent().getLongExtra("run_id", 0);
        String name = getIntent().getStringExtra("run_name");
        if (name != null) b.tvRunTitle.setText(name);

        b.btnBack.setOnClickListener(v -> finish());
        b.btnViewLog.setOnClickListener(v -> {
            Intent i = new Intent(this, LogViewerActivity.class);
            i.putExtra("owner", owner); i.putExtra("repo", repo); i.putExtra("run_id", runId);
            startActivity(i);
        });
        b.btnArtifacts.setOnClickListener(v -> {
            Intent i = new Intent(this, ArtifactsActivity.class);
            i.putExtra("owner", owner); i.putExtra("repo", repo); i.putExtra("run_id", runId);
            startActivity(i);
        });

        b.btnRerun.setOnClickListener(v -> {
            if (!KeystoreGuard.checkOrPrompt(this)) return;
            if (runId == 0) return;
            b.tvBuildStatus.setText("Starting build on GitHub Actions...");
            b.pbBuildLive.setIndeterminate(true);
            ApiClient.get(this).rerunAll(owner, repo, runId).enqueue(new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> c, Response<ResponseBody> r) {
                    if (isFinishing()) return;
                    if (r.isSuccessful()) {
                        Toast.makeText(ActionRunDetailActivity.this, "Build started! Tracking live...", Toast.LENGTH_SHORT).show();
                        startLivePolling();
                    } else {
                        b.pbBuildLive.setIndeterminate(false);
                        b.tvBuildStatus.setText("Build trigger failed (HTTP " + r.code() + ")");
                        Toast.makeText(ActionRunDetailActivity.this, "HTTP " + r.code() + " — Try again", Toast.LENGTH_SHORT).show();
                    }
                }
                @Override
                public void onFailure(Call<ResponseBody> c, Throwable t) {
                    if (!isFinishing()) b.pbBuildLive.setIndeterminate(false);
                }
            });
        });

        b.btnCancel.setOnClickListener(v -> {
            if (runId == 0) return;
            ApiClient.get(this).cancelRun(owner, repo, runId).enqueue(new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> c, Response<ResponseBody> r) {
                    if (isFinishing()) return;
                    if (r.isSuccessful()) {
                        Toast.makeText(ActionRunDetailActivity.this, "Build cancelled", Toast.LENGTH_SHORT).show();
                        stopLivePolling();
                        loadJobs();
                    } else {
                        Toast.makeText(ActionRunDetailActivity.this, "Already completed (HTTP " + r.code() + ")", Toast.LENGTH_SHORT).show();
                    }
                }
                @Override public void onFailure(Call<ResponseBody> c, Throwable t) {}
            });
        });

        if (runId > 0) loadJobs();
    }

    private void startLivePolling() {
        isPolling = true;
        pollHandler.removeCallbacks(pollTask);
        pollHandler.postDelayed(pollTask, 2000);
    }

    private void stopLivePolling() {
        isPolling = false;
        pollHandler.removeCallbacks(pollTask);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLivePolling();
    }

    private void loadJobs() {
        ApiClient.get(this).getRunJobs(owner, repo, runId).enqueue(new Callback<GitHubModels.JobsResponse>() {
            @Override
            public void onResponse(Call<GitHubModels.JobsResponse> call, Response<GitHubModels.JobsResponse> res) {
                if (isFinishing() || !res.isSuccessful() || res.body() == null || res.body().jobs == null) return;
                StringBuilder sb = new StringBuilder();
                int totalSteps = 0, doneSteps = 0;
                boolean anyRunning = false;
                String currentStepName = "Building...";

                for (GitHubModels.Job job : res.body().jobs) {
                    if (!"completed".equals(job.status)) anyRunning = true;
                    sb.append("Job: ").append(job.name).append(" (").append(job.status).append(")\n");
                    if (job.steps != null) {
                        for (GitHubModels.JobStep s : job.steps) {
                            totalSteps++;
                            if ("completed".equals(s.status)) {
                                doneSteps++;
                            } else if ("in_progress".equals(s.status)) {
                                currentStepName = s.name;
                            }
                            String icon = "success".equals(s.conclusion) ? "✓ "
                                    : ("failure".equals(s.conclusion) ? "✕ "
                                    : ("in_progress".equals(s.status) ? "⟳ " : "● "));
                            sb.append("  ").append(icon).append(s.name).append("\n");
                        }
                    }
                }

                b.tvSteps.setText(sb.toString());
                int pct = totalSteps > 0 ? (doneSteps * 100 / totalSteps) : 0;
                b.pbBuildLive.setIndeterminate(false);
                b.pbBuildLive.setProgress(pct);
                b.tvBuildPercent.setText(pct + "%");

                if (anyRunning) {
                    b.tvBuildStatus.setText("Building: " + currentStepName);
                    if (!isPolling) startLivePolling();
                } else {
                    b.tvBuildStatus.setText(pct == 100 ? "✓ Build Completed — Tap Build Artifacts" : "Build Finished");
                    stopLivePolling();
                }
            }
            @Override public void onFailure(Call<GitHubModels.JobsResponse> call, Throwable t) {}
        });
    }
}
