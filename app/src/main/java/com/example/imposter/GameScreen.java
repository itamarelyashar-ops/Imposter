package com.example.imposter;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;

public class GameScreen extends AppCompatActivity implements View.OnClickListener {

    private static final int DEFAULT_MAX_PLAYERS = 4;
    private static final long REVIEW_MS = 8000;

    private static final String[] WORD_BANK = new String[]{
            "sky", "ocean", "music", "pizza", "school", "basketball", "winter", "summer",
            "movie", "football", "banana", "coffee", "mountain", "dog", "cat", "phone"
    };

    TextView chat;
    TextView wordText;
    TextView youTurnText;
    EditText wordInput;
    Button sendButton;

    String roomId;
    int playerNum;

    FirebaseDatabase database;
    DatabaseReference roomRef;

    final Handler handler = new Handler(Looper.getMainLooper());
    boolean reviewTimerStarted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_game_screen);

        sendButton = findViewById(R.id.sendButton);
        youTurnText = findViewById(R.id.youTurnText);
        wordInput = findViewById(R.id.enterWordInput);
        chat = findViewById(R.id.chatAreaContainer);
        wordText = findViewById(R.id.wordText);

        database = FirebaseDatabase.getInstance();
        roomId = getIntent().getStringExtra("roomId");
        if (roomId == null || roomId.trim().isEmpty()) {
            // Can't function without a room id; avoid downstream null issues.
            finish();
            return;
        }
        roomRef = database.getReference("Rooms").child(roomId);

        playerNum = getIntent().getIntExtra("playerNum", 0);
        if (playerNum <= 0) {
            finish();
            return;
        }

        wordText.setText("...");
        chat.setText("Waiting for players...");

        sendButton.setOnClickListener(this);

        // Drive UI from room state.
        roomRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    chat.setText("Room not found.");
                    return;
                }

                String state = snapshot.child("state").getValue(String.class);
                Long maxPlayersLong = snapshot.child("maxPlayers").getValue(Long.class);
                int maxPlayers = maxPlayersLong == null ? DEFAULT_MAX_PLAYERS : maxPlayersLong.intValue();

                int joined = (int) snapshot.child("players").getChildrenCount();

                if (state == null) state = "lobby";

                if (state.equals("lobby")) {
                    chat.setText("Waiting for players... (" + joined + "/" + maxPlayers + ")\nRoom ID: " + roomId);
                    wordText.setText("WAIT");
                    youTurnText.setText("You: " + playerNum);

                    // If room is full, try to start the game (transaction so only one client succeeds).
                    if (joined >= maxPlayers) {
                        tryStartGame(maxPlayers);
                    }
                    return;
                }

                // From here on, state != lobby.
                Integer imposter = snapshot.child("imposter").getValue(Integer.class);
                String word = snapshot.child("word").getValue(String.class);
                Integer turn = snapshot.child("turn").getValue(Integer.class);
                if (turn == null) turn = 1;

                if (imposter != null && imposter == playerNum) {
                    wordText.setText("IMPOSTER");
                } else {
                    wordText.setText(word == null || word.isEmpty() ? "..." : word);
                }

                youTurnText.setText("You: " + playerNum + " | Turn: " + turn);

                if (state.equals("playing")) {
                    showClues(snapshot.child("clues"), maxPlayers, false);
                    boolean isMyTurn = (turn == playerNum);
                    boolean alreadyPlayed = snapshot.child("clues").child(String.valueOf(playerNum)).exists();
                    sendButton.setEnabled(isMyTurn && !alreadyPlayed);
                    wordInput.setEnabled(isMyTurn && !alreadyPlayed);
                    return;
                }

                if (state.equals("review")) {
                    sendButton.setEnabled(false);
                    wordInput.setEnabled(false);
                    showClues(snapshot.child("clues"), maxPlayers, true);

                    if (!reviewTimerStarted) {
                        reviewTimerStarted = true;
                        handler.postDelayed(() -> {
                            tryStartVoting();
                        }, REVIEW_MS);
                    }
                    return;
                }

                if (state.equals("voting")) {
                    // Move to vote screen.
                    Intent intent = new Intent(GameScreen.this, VoteScreen.class);
                    intent.putExtra("roomId", roomId);
                    intent.putExtra("playerNum", playerNum);
                    startActivity(intent);
                    finish();
                    return;
                }

                if (state.equals("finished")) {
                    Intent intent = new Intent(GameScreen.this, GameOver.class);
                    intent.putExtra("roomId", roomId);
                    intent.putExtra("playerNum", playerNum);
                    startActivity(intent);
                    finish();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("GAME", "Firebase error", error.toException());
            }
        });
    }

    @Override
    public void onClick(View view) {
        if (view != sendButton) return;

        final String clue = wordInput.getText().toString().trim();
        if (clue.isEmpty()) return;

        // Transaction: write my clue if it's my turn, advance turn, and if all clues are in -> review.
        roomRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String state = currentData.child("state").getValue(String.class);
                if (state == null) state = "lobby";
                if (!state.equals("playing")) return Transaction.abort();

                Long maxPlayersLong = currentData.child("maxPlayers").getValue(Long.class);
                int maxPlayers = maxPlayersLong == null ? DEFAULT_MAX_PLAYERS : maxPlayersLong.intValue();

                Long turnLong = currentData.child("turn").getValue(Long.class);
                int turn = turnLong == null ? 1 : turnLong.intValue();
                if (turn != playerNum) return Transaction.abort();

                // Prevent double-submit
                if (currentData.child("clues").child(String.valueOf(playerNum)).getValue() != null) {
                    return Transaction.abort();
                }

                currentData.child("clues").child(String.valueOf(playerNum)).setValue(clue);

                // Find next turn (first player without a clue), else move to review.
                int cluesCount = 0;
                for (int i = 1; i <= maxPlayers; i++) {
                    Object v = currentData.child("clues").child(String.valueOf(i)).getValue();
                    if (v != null) cluesCount++;
                }

                if (cluesCount >= maxPlayers) {
                    currentData.child("state").setValue("review");
                } else {
                    int next = turn;
                    for (int i = 0; i < maxPlayers; i++) {
                        next++;
                        if (next > maxPlayers) next = 1;
                        if (currentData.child("clues").child(String.valueOf(next)).getValue() == null) {
                            currentData.child("turn").setValue(next);
                            break;
                        }
                    }
                }

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                if (committed) {
                    wordInput.setText("");
                }
            }
        });
    }

    private void tryStartGame(int maxPlayers) {
        roomRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String state = currentData.child("state").getValue(String.class);
                if (state == null) state = "lobby";
                if (!state.equals("lobby")) return Transaction.abort();

                // Ensure room is full
                int joined = 0;
                for (int i = 1; i <= maxPlayers; i++) {
                    Object v = currentData.child("players").child(String.valueOf(i)).getValue();
                    if (v != null) joined++;
                }
                if (joined < maxPlayers) return Transaction.abort();

                // Pick word + imposter
                Random rnd = new Random();
                String pickedWord = WORD_BANK[rnd.nextInt(WORD_BANK.length)];
                int pickedImposter = rnd.nextInt(maxPlayers) + 1;

                currentData.child("word").setValue(pickedWord);
                currentData.child("imposter").setValue(pickedImposter);
                currentData.child("turn").setValue(1);
                currentData.child("clues").setValue(new HashMap<String, Object>());
                currentData.child("votesByVoter").setValue(new HashMap<String, Object>());
                currentData.child("result").setValue(new HashMap<String, Object>());
                currentData.child("state").setValue("playing");

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                // no-op
            }
        });
    }

    private void tryStartVoting() {
        roomRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String state = currentData.child("state").getValue(String.class);
                if (state == null) state = "lobby";
                if (!state.equals("review")) return Transaction.abort();
                currentData.child("state").setValue("voting");
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                // no-op
            }
        });
    }

    private void showClues(DataSnapshot cluesSnap, int maxPlayers, boolean showAll) {
        StringBuilder sb = new StringBuilder();
        if(showAll)
        {
            Toast.makeText(this, "review clues", Toast.LENGTH_SHORT).show();
        }

        for (int i = 1; i <= maxPlayers; i++) {
            String clue = cluesSnap.child(String.valueOf(i)).getValue(String.class);
            if (clue == null) clue = showAll ? "(no word)" : "...";
            sb.append("Player ").append(i).append(": ").append(clue).append("\n");
        }
        chat.setText(sb.toString().trim());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}
