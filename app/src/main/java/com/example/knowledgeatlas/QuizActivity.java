package com.example.knowledgeatlas;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.QuizQuestion;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.QuizScoringUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class QuizActivity extends AppCompatActivity {

    public static final String EXTRA_TOPIC_ID = "TOPIC_ID";
    public static final String EXTRA_TOPIC_TITLE = "TOPIC_TITLE";

    private int topicId = -1;
    private String topicTitle = "Self-Check Quiz";

    private View layoutEmpty;
    private View scrollPlay;
    private View layoutSummary;
    private TextView textProgressLabel;
    private ProgressBar progressQuiz;
    private TextView textQuestion;
    private LinearLayout containerOptions;
    private View cardFeedback;
    private TextView textFeedbackTitle;
    private TextView textExplanation;
    private MaterialButton buttonNext;
    private TextView textScorePercent;
    private TextView textScoreDetail;
    private TextView textSummaryHint;
    private MaterialButton buttonMarkLearned;

    private final List<QuizQuestion> questions = new ArrayList<>();
    private int currentIndex = 0;
    private int correctCount = 0;
    private boolean answeredCurrent = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);
        ThemeUtils.applySystemBarInsets(this);

        topicId = getIntent().getIntExtra(EXTRA_TOPIC_ID, -1);
        String passedTitle = getIntent().getStringExtra(EXTRA_TOPIC_TITLE);
        if (passedTitle != null && !passedTitle.trim().isEmpty()) {
            topicTitle = passedTitle.trim();
        }
        if (topicId == -1) {
            Toast.makeText(this, "Topic not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Toolbar toolbar = findViewById(R.id.toolbar_quiz);
        toolbar.setTitle("Quiz: " + topicTitle);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        layoutEmpty = findViewById(R.id.layout_quiz_empty);
        scrollPlay = findViewById(R.id.scroll_quiz_play);
        layoutSummary = findViewById(R.id.layout_quiz_summary);
        textProgressLabel = findViewById(R.id.text_quiz_progress_label);
        progressQuiz = findViewById(R.id.progress_quiz);
        textQuestion = findViewById(R.id.text_quiz_question);
        containerOptions = findViewById(R.id.container_quiz_options);
        cardFeedback = findViewById(R.id.card_quiz_feedback);
        textFeedbackTitle = findViewById(R.id.text_quiz_feedback_title);
        textExplanation = findViewById(R.id.text_quiz_explanation);
        buttonNext = findViewById(R.id.button_quiz_next);
        textScorePercent = findViewById(R.id.text_quiz_score_percent);
        textScoreDetail = findViewById(R.id.text_quiz_score_detail);
        textSummaryHint = findViewById(R.id.text_quiz_summary_hint);
        buttonMarkLearned = findViewById(R.id.button_quiz_mark_learned);

        findViewById(R.id.chip_add_question).setOnClickListener(v -> showQuestionEditorDialog(null));
        findViewById(R.id.button_quiz_empty_add).setOnClickListener(v -> showQuestionEditorDialog(null));
        findViewById(R.id.chip_manage_questions).setOnClickListener(v -> showManageDialog());
        buttonNext.setOnClickListener(v -> advanceQuiz());
        findViewById(R.id.button_quiz_retake).setOnClickListener(v -> restartQuiz());
        buttonMarkLearned.setOnClickListener(v -> markTopicLearned());

        loadQuestions();
    }

    private void loadQuestions() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) {
            finish();
            return;
        }
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<QuizQuestion> loaded = AppDatabase.getInstance(getApplicationContext())
                    .quizDao().getQuestionsForTopic(topicId, userId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                questions.clear();
                questions.addAll(loaded);
                restartQuiz();
            });
        });
    }

    private void restartQuiz() {
        currentIndex = 0;
        correctCount = 0;
        answeredCurrent = false;
        if (questions.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            scrollPlay.setVisibility(View.GONE);
            layoutSummary.setVisibility(View.GONE);
            return;
        }
        layoutEmpty.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.GONE);
        scrollPlay.setVisibility(View.VISIBLE);
        renderCurrentQuestion();
    }

    private void renderCurrentQuestion() {
        QuizQuestion q = questions.get(currentIndex);
        answeredCurrent = false;
        int total = questions.size();
        textProgressLabel.setText("QUESTION " + (currentIndex + 1) + " OF " + total);
        progressQuiz.setProgress(Math.round(((currentIndex) * 100f) / Math.max(1, total)));
        textQuestion.setText(q.question);
        cardFeedback.setVisibility(View.GONE);
        buttonNext.setVisibility(View.GONE);

        containerOptions.removeAllViews();
        List<String> options = QuizScoringUtils.decodeOptions(q.optionsEncoded);
        int spaceSm = getResources().getDimensionPixelSize(R.dimen.space_sm);
        int minHeight = getResources().getDimensionPixelSize(R.dimen.min_touch_target);
        int radius = getResources().getDimensionPixelSize(R.dimen.radius_md);
        int surfaceColor = MaterialColors.getColor(containerOptions, com.google.android.material.R.attr.colorSurface);
        int outlineColor = MaterialColors.getColor(containerOptions, com.google.android.material.R.attr.colorOutline);
        int primaryText = MaterialColors.getColor(containerOptions, android.R.attr.textColorPrimary);

        for (int i = 0; i < options.size(); i++) {
            final int optionIdx = i;
            MaterialButton btn = new MaterialButton(
                    this,
                    null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle
            );
            btn.setText(options.get(i));
            btn.setAllCaps(false);
            btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btn.setMinHeight(minHeight);
            btn.setCornerRadius(radius);
            btn.setTextColor(primaryText);
            btn.setBackgroundTintList(ColorStateList.valueOf(surfaceColor));
            btn.setStrokeColor(ColorStateList.valueOf(outlineColor));
            btn.setStrokeWidth(getResources().getDimensionPixelSize(R.dimen.stroke_subtle));
            btn.setOnClickListener(v -> selectAnswer(optionIdx, q));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = spaceSm;
            containerOptions.addView(btn, lp);
        }
    }

    private void selectAnswer(int selectedIndex, @NonNull QuizQuestion q) {
        if (answeredCurrent) return;
        answeredCurrent = true;
        boolean correct = (selectedIndex == q.correctIndex);
        if (correct) correctCount++;

        int secondaryColor = MaterialColors.getColor(containerOptions, com.google.android.material.R.attr.colorSecondary);
        int tertiaryColor = MaterialColors.getColor(containerOptions, com.google.android.material.R.attr.colorTertiary);
        int strokeAccent = getResources().getDimensionPixelSize(R.dimen.stroke_accent);

        for (int i = 0; i < containerOptions.getChildCount(); i++) {
            MaterialButton btn = (MaterialButton) containerOptions.getChildAt(i);
            btn.setEnabled(false);
            if (i == q.correctIndex) {
                btn.setStrokeColor(ColorStateList.valueOf(secondaryColor));
                btn.setStrokeWidth(strokeAccent);
            } else if (i == selectedIndex) {
                btn.setStrokeColor(ColorStateList.valueOf(tertiaryColor));
                btn.setStrokeWidth(strokeAccent);
            }
        }

        textFeedbackTitle.setText(correct ? "✓ Correct!" : "✗ Not quite");
        textFeedbackTitle.setTextColor(correct ? secondaryColor : tertiaryColor);
        if (q.explanation != null && !q.explanation.trim().isEmpty()) {
            textExplanation.setText(q.explanation.trim());
            textExplanation.setVisibility(View.VISIBLE);
        } else {
            textExplanation.setVisibility(View.GONE);
        }
        cardFeedback.setVisibility(View.VISIBLE);
        buttonNext.setText(currentIndex + 1 < questions.size() ? "Next Question" : "See Score");
        buttonNext.setVisibility(View.VISIBLE);
    }

    private void advanceQuiz() {
        currentIndex++;
        if (currentIndex >= questions.size()) {
            showSummary();
        } else {
            renderCurrentQuestion();
        }
    }

    private void showSummary() {
        scrollPlay.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.VISIBLE);
        int total = questions.size();
        int pct = QuizScoringUtils.scorePercent(correctCount, total);
        boolean mastery = QuizScoringUtils.shouldOfferMastery(correctCount, total);

        textScorePercent.setText(pct + "%");
        textScoreDetail.setText(correctCount + " / " + total + " correct");
        textSummaryHint.setText(mastery
                ? "Great mastery! You scored 80% or higher — mark this topic 100% learned?"
                : "Review your notes and flashcards, then retake to hit 80%+.");
        buttonMarkLearned.setVisibility(mastery ? View.VISIBLE : View.GONE);

        String userId = FirebaseAuth.getInstance().getUid();
        if (userId != null) {
            AppExecutors.getInstance().diskIO().execute(() ->
                    StudyTracker.recordStudyActivity(getApplicationContext(), userId));
        }
    }

    private void markTopicLearned() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;
        buttonMarkLearned.setEnabled(false);
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            Topic topic = db.topicDao().getTopicById(topicId, userId);
            if (topic != null) {
                topic.isCompleted = true;
                topic.progress = 100;
                db.topicDao().updateTopic(topic);
                StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            }
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                buttonMarkLearned.setText("Marked 100% Learned");
                Toast.makeText(this, "Topic marked 100% learned!", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void showQuestionEditorDialog(@Nullable QuizQuestion existing) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        int pad = getResources().getDimensionPixelSize(R.dimen.space_md);
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        scroll.addView(container);

        TextInputEditText editQuestion = addInput(container, "Question", existing != null ? existing.question : "");
        List<String> existingOpts = existing != null ? QuizScoringUtils.decodeOptions(existing.optionsEncoded) : new ArrayList<>();
        TextInputEditText[] optEdits = new TextInputEditText[4];
        for (int i = 0; i < 4; i++) {
            String val = i < existingOpts.size() ? existingOpts.get(i) : "";
            optEdits[i] = addInput(container, "Option " + (char) ('A' + i) + (i < 2 ? " *" : " (optional)"), val);
        }

        TextView correctLabel = new TextView(this);
        correctLabel.setText("Correct answer");
        correctLabel.setPadding(0, pad / 2, 0, pad / 4);
        container.addView(correctLabel);

        RadioGroup radioGroup = new RadioGroup(this);
        radioGroup.setOrientation(LinearLayout.HORIZONTAL);
        int[] radioIds = new int[4];
        for (int i = 0; i < 4; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            radioIds[i] = rb.getId();
            rb.setText(String.valueOf((char) ('A' + i)));
            radioGroup.addView(rb);
        }
        int initCorrect = existing != null ? Math.max(0, Math.min(3, existing.correctIndex)) : 0;
        radioGroup.check(radioIds[initCorrect]);
        container.addView(radioGroup);

        TextInputEditText editExplanation = addInput(container, "Explanation (optional)", existing != null ? existing.explanation : "");

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "New Quiz Question" : "Edit Quiz Question")
                .setView(scroll)
                .setPositiveButton("Save", (d, which) -> {
                    String qText = editQuestion.getText() != null ? editQuestion.getText().toString().trim() : "";
                    List<String> cleanOptions = new ArrayList<>();
                    int selectedCorrectRaw = 0;
                    int checkedId = radioGroup.getCheckedRadioButtonId();
                    for (int i = 0; i < 4; i++) {
                        if (radioIds[i] == checkedId) selectedCorrectRaw = i;
                    }
                    int mappedCorrect = 0;
                    for (int i = 0; i < 4; i++) {
                        String opt = optEdits[i].getText() != null ? optEdits[i].getText().toString().trim() : "";
                        if (!opt.isEmpty()) {
                            if (i == selectedCorrectRaw) mappedCorrect = cleanOptions.size();
                            cleanOptions.add(opt);
                        }
                    }
                    if (qText.isEmpty() || cleanOptions.size() < 2) {
                        Toast.makeText(this, "Enter a question and at least 2 options.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String expl = editExplanation.getText() != null ? editExplanation.getText().toString().trim() : "";
                    String encoded = QuizScoringUtils.encodeOptions(cleanOptions);
                    int finalCorrect = Math.min(mappedCorrect, cleanOptions.size() - 1);

                    AppExecutors.getInstance().diskIO().execute(() -> {
                        AppDatabase db = AppDatabase.getInstance(getApplicationContext());
                        if (existing == null) {
                            db.quizDao().insertQuestion(new QuizQuestion(topicId, userId, qText, encoded, finalCorrect, expl));
                        } else {
                            existing.question = qText;
                            existing.optionsEncoded = encoded;
                            existing.correctIndex = finalCorrect;
                            existing.explanation = expl;
                            db.quizDao().updateQuestion(existing);
                        }
                        AppExecutors.getInstance().mainThread().execute(this::loadQuestions);
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private TextInputEditText addInput(@NonNull LinearLayout container, @NonNull String hint, @NonNull String value) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(hint);
        TextInputEditText edit = new TextInputEditText(this);
        edit.setText(value);
        layout.addView(edit);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = getResources().getDimensionPixelSize(R.dimen.space_xs);
        container.addView(layout, lp);
        return edit;
    }

    private void showManageDialog() {
        if (questions.isEmpty()) {
            Toast.makeText(this, "No questions yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[questions.size()];
        for (int i = 0; i < questions.size(); i++) {
            labels[i] = questions.get(i).question;
        }
        new AlertDialog.Builder(this)
                .setTitle("Manage Quiz (" + questions.size() + ")")
                .setItems(labels, (d, which) -> {
                    QuizQuestion chosen = questions.get(which);
                    new AlertDialog.Builder(this)
                            .setTitle(chosen.question)
                            .setPositiveButton("Edit", (dd, w) -> showQuestionEditorDialog(chosen))
                            .setNegativeButton("Delete", (dd, w) -> AppExecutors.getInstance().diskIO().execute(() -> {
                                AppDatabase.getInstance(getApplicationContext()).quizDao().deleteQuestion(chosen);
                                AppExecutors.getInstance().mainThread().execute(this::loadQuestions);
                            }))
                            .setNeutralButton("Close", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
