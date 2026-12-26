package com.example.knowledgeatlas;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Flashcard;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.FlashcardScheduler;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class FlashcardsActivity extends AppCompatActivity {

    public static final String EXTRA_TOPIC_ID = "TOPIC_ID";
    public static final String EXTRA_TOPIC_TITLE = "TOPIC_TITLE";

    private int topicId = -1;
    private String topicTitle = "All Due Flashcards";

    private TextView textStatus;
    private MaterialCardView cardFlashcard;
    private TextView textCardSide;
    private TextView textCardBody;
    private TextView textCardHint;
    private View layoutEmpty;
    private TextView textEmptyTitle;
    private TextView textEmptySubtitle;
    private MaterialButton buttonEmptyPrimary;
    private MaterialButton buttonShowAnswer;
    private View layoutRatings;
    private MaterialButton btnAgain;
    private MaterialButton btnHard;
    private MaterialButton btnGood;
    private MaterialButton btnEasy;

    private final List<Flashcard> dueQueue = new ArrayList<>();
    private final List<Flashcard> allCards = new ArrayList<>();
    private int reviewedInSession = 0;
    private boolean showingBack = false;
    private boolean flipping = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcards);
        ThemeUtils.applySystemBarInsets(this);

        topicId = getIntent().getIntExtra(EXTRA_TOPIC_ID, -1);
        String passedTitle = getIntent().getStringExtra(EXTRA_TOPIC_TITLE);
        if (passedTitle != null && !passedTitle.trim().isEmpty()) {
            topicTitle = passedTitle.trim();
        }

        Toolbar toolbar = findViewById(R.id.toolbar_flashcards);
        toolbar.setTitle(topicId == -1 ? "Due Flashcards" : topicTitle);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        textStatus = findViewById(R.id.text_flashcards_status);
        cardFlashcard = findViewById(R.id.card_flashcard);
        textCardSide = findViewById(R.id.text_card_side);
        textCardBody = findViewById(R.id.text_card_body);
        textCardHint = findViewById(R.id.text_card_hint);
        layoutEmpty = findViewById(R.id.layout_flashcards_empty);
        textEmptyTitle = findViewById(R.id.text_flashcards_empty_title);
        textEmptySubtitle = findViewById(R.id.text_flashcards_empty_subtitle);
        buttonEmptyPrimary = findViewById(R.id.button_empty_primary);
        buttonShowAnswer = findViewById(R.id.button_show_answer);
        layoutRatings = findViewById(R.id.layout_rating_buttons);
        btnAgain = findViewById(R.id.button_rate_again);
        btnHard = findViewById(R.id.button_rate_hard);
        btnGood = findViewById(R.id.button_rate_good);
        btnEasy = findViewById(R.id.button_rate_easy);

        View chipGenerate = findViewById(R.id.chip_generate_cards);
        chipGenerate.setVisibility(topicId == -1 ? View.GONE : View.VISIBLE);
        chipGenerate.setOnClickListener(v -> autoGenerateStarterCards());

        findViewById(R.id.chip_add_card).setOnClickListener(v -> showCardEditorDialog(null));
        findViewById(R.id.chip_manage_cards).setOnClickListener(v -> showManageDeckDialog());

        cardFlashcard.setOnClickListener(v -> flipCard());
        buttonShowAnswer.setOnClickListener(v -> flipCard());
        btnAgain.setOnClickListener(v -> rateCurrentCard(FlashcardScheduler.RATING_AGAIN));
        btnHard.setOnClickListener(v -> rateCurrentCard(FlashcardScheduler.RATING_HARD));
        btnGood.setOnClickListener(v -> rateCurrentCard(FlashcardScheduler.RATING_GOOD));
        btnEasy.setOnClickListener(v -> rateCurrentCard(FlashcardScheduler.RATING_EASY));

        loadCards();
    }

    private void loadCards() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) {
            finish();
            return;
        }
        long now = System.currentTimeMillis();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            List<Flashcard> loadedAll = topicId == -1
                    ? db.flashcardDao().getAllFlashcards(userId)
                    : db.flashcardDao().getFlashcardsForTopic(topicId, userId);
            List<Flashcard> loadedDue = topicId == -1
                    ? db.flashcardDao().getAllDueFlashcards(userId, now)
                    : db.flashcardDao().getDueFlashcardsForTopic(topicId, userId, now);

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                allCards.clear();
                allCards.addAll(loadedAll);
                dueQueue.clear();
                dueQueue.addAll(loadedDue);
                showingBack = false;
                renderCurrentCard();
            });
        });
    }

    private void renderCurrentCard() {
        if (dueQueue.isEmpty()) {
            cardFlashcard.setVisibility(View.GONE);
            buttonShowAnswer.setVisibility(View.GONE);
            layoutRatings.setVisibility(View.GONE);
            layoutEmpty.setVisibility(View.VISIBLE);

            if (allCards.isEmpty()) {
                textStatus.setText("0 cards in deck");
                textEmptyTitle.setText("No flashcards yet");
                textEmptySubtitle.setText(topicId == -1
                        ? "Open any topic to auto-generate flashcards from notes, or tap + Add Card."
                        : "Auto-generate starter cards from this topic's notes & subtopics, or create your own.");
                buttonEmptyPrimary.setText(topicId == -1 ? "Add Card" : "Auto-Generate Cards");
                buttonEmptyPrimary.setOnClickListener(v -> {
                    if (topicId == -1) showCardEditorDialog(null);
                    else autoGenerateStarterCards();
                });
            } else {
                textStatus.setText("Reviewed " + reviewedInSession + " • " + allCards.size() + " total");
                textEmptyTitle.setText("All caught up!");
                textEmptySubtitle.setText("Every card is scheduled for future review. You can practice again now anytime.");
                buttonEmptyPrimary.setText("Practice All Now");
                buttonEmptyPrimary.setOnClickListener(v -> {
                    dueQueue.clear();
                    dueQueue.addAll(allCards);
                    showingBack = false;
                    renderCurrentCard();
                });
            }
            return;
        }

        layoutEmpty.setVisibility(View.GONE);
        cardFlashcard.setVisibility(View.VISIBLE);
        cardFlashcard.setRotationY(0f);
        cardFlashcard.setAlpha(1f);

        Flashcard card = dueQueue.get(0);
        textStatus.setText(dueQueue.size() + " due • " + reviewedInSession + " reviewed");
        textCardSide.setText(showingBack ? "ANSWER" : "QUESTION");
        textCardBody.setText(showingBack ? card.back : card.front);
        textCardHint.setText(showingBack ? "Rate how well you remembered" : "Tap card to reveal answer");

        if (showingBack) {
            buttonShowAnswer.setVisibility(View.GONE);
            layoutRatings.setVisibility(View.VISIBLE);
            long now = System.currentTimeMillis();
            btnAgain.setText("Again\n" + FlashcardScheduler.preview(card, FlashcardScheduler.RATING_AGAIN, now).label);
            btnHard.setText("Hard\n" + FlashcardScheduler.preview(card, FlashcardScheduler.RATING_HARD, now).label);
            btnGood.setText("Good\n" + FlashcardScheduler.preview(card, FlashcardScheduler.RATING_GOOD, now).label);
            btnEasy.setText("Easy\n" + FlashcardScheduler.preview(card, FlashcardScheduler.RATING_EASY, now).label);
        } else {
            buttonShowAnswer.setVisibility(View.VISIBLE);
            layoutRatings.setVisibility(View.GONE);
        }
    }

    private void flipCard() {
        if (dueQueue.isEmpty() || flipping) return;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            showingBack = !showingBack;
            renderCurrentCard();
            return;
        }
        flipping = true;
        float cameraDist = getResources().getDisplayMetrics().density * 8000f;
        cardFlashcard.setCameraDistance(cameraDist);
        cardFlashcard.animate()
                .rotationY(90f)
                .setDuration(120L)
                .withEndAction(() -> {
                    showingBack = !showingBack;
                    renderCurrentCard();
                    cardFlashcard.setRotationY(-90f);
                    cardFlashcard.animate()
                            .rotationY(0f)
                            .setDuration(140L)
                            .withEndAction(() -> flipping = false)
                            .start();
                })
                .start();
    }

    private void rateCurrentCard(int rating) {
        if (dueQueue.isEmpty()) return;
        Flashcard card = dueQueue.remove(0);
        long now = System.currentTimeMillis();
        FlashcardScheduler.applyRating(card, rating, now);
        reviewedInSession++;

        if (rating == FlashcardScheduler.RATING_AGAIN) {
            int insertPos = Math.min(2, dueQueue.size());
            dueQueue.add(insertPos, card);
        }

        String userId = FirebaseAuth.getInstance().getUid();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).flashcardDao().updateFlashcard(card);
            if (userId != null) {
                StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            }
        });

        showingBack = false;
        renderCurrentCard();
    }

    private void autoGenerateStarterCards() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null || topicId == -1) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            Topic topic = db.topicDao().getTopicById(topicId, userId);
            if (topic == null) return;
            List<Topic> allTopics = db.topicDao().getAllTopics(userId);
            List<Topic> children = new ArrayList<>();
            for (Topic t : allTopics) {
                if (t.parentTopicId != null && t.parentTopicId == topicId) {
                    children.add(t);
                }
            }
            List<Flashcard> existing = db.flashcardDao().getFlashcardsForTopic(topicId, userId);
            List<Flashcard> generated = FlashcardScheduler.generateStarterCards(topic, userId, children, existing);
            for (Flashcard card : generated) {
                db.flashcardDao().insertFlashcard(card);
            }
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(
                        this,
                        generated.isEmpty()
                                ? "No new starter cards found from notes or subtopics."
                                : "Created " + generated.size() + " starter flashcards!",
                        Toast.LENGTH_SHORT
                ).show();
                loadCards();
            });
        });
    }

    private void showCardEditorDialog(@Nullable Flashcard existing) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        int pad = getResources().getDimensionPixelSize(R.dimen.space_md);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout frontLayout = new TextInputLayout(this);
        frontLayout.setHint("Question / Front");
        TextInputEditText editFront = new TextInputEditText(this);
        editFront.setText(existing != null ? existing.front : "");
        frontLayout.addView(editFront);
        container.addView(frontLayout);

        TextInputLayout backLayout = new TextInputLayout(this);
        backLayout.setHint("Answer / Back");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = pad / 2;
        backLayout.setLayoutParams(bp);
        TextInputEditText editBack = new TextInputEditText(this);
        editBack.setText(existing != null ? existing.back : "");
        backLayout.addView(editBack);
        container.addView(backLayout);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "New Flashcard" : "Edit Flashcard")
                .setView(container)
                .setPositiveButton("Save", (d, which) -> {
                    String front = editFront.getText() != null ? editFront.getText().toString().trim() : "";
                    String back = editBack.getText() != null ? editBack.getText().toString().trim() : "";
                    if (front.isEmpty() || back.isEmpty()) {
                        Toast.makeText(this, "Enter both question and answer.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    AppExecutors.getInstance().diskIO().execute(() -> {
                        AppDatabase db = AppDatabase.getInstance(getApplicationContext());
                        if (existing == null) {
                            Flashcard created = new Flashcard(topicId, userId, front, back);
                            db.flashcardDao().insertFlashcard(created);
                        } else {
                            existing.front = front;
                            existing.back = back;
                            db.flashcardDao().updateFlashcard(existing);
                        }
                        AppExecutors.getInstance().mainThread().execute(this::loadCards);
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showManageDeckDialog() {
        if (allCards.isEmpty()) {
            Toast.makeText(this, "No flashcards in this deck yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[allCards.size()];
        for (int i = 0; i < allCards.size(); i++) {
            labels[i] = allCards.get(i).front;
        }
        new AlertDialog.Builder(this)
                .setTitle("Manage Flashcards (" + allCards.size() + ")")
                .setItems(labels, (d, which) -> {
                    Flashcard chosen = allCards.get(which);
                    new AlertDialog.Builder(this)
                            .setTitle(chosen.front)
                            .setMessage(chosen.back)
                            .setPositiveButton("Edit", (dd, w) -> showCardEditorDialog(chosen))
                            .setNegativeButton("Delete", (dd, w) -> deleteCard(chosen))
                            .setNeutralButton("Close", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void deleteCard(@NonNull Flashcard card) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).flashcardDao().deleteFlashcard(card);
            AppExecutors.getInstance().mainThread().execute(this::loadCards);
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
