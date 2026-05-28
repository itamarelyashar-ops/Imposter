package com.example.imposter;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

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

import java.util.HashMap;

public class VoteScreen extends AppCompatActivity implements View.OnClickListener {

    Button p1Btn, p2Btn, p3Btn, p4Btn;
    TextView titleTv;

    FirebaseDatabase database;
    DatabaseReference roomsRef;
    DatabaseReference roomRef;

    String roomId;
    int playerNum;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_vote_screen);

        roomId = getIntent().getStringExtra("roomId");
        if (roomId == null || roomId.trim().isEmpty()) {
            // Can't function without a room id; avoid a null-path crash.
            finish();
            return;
        }
        playerNum = getIntent().getIntExtra("playerNum", 0);
        if (playerNum <= 0) {
            finish();
            return;
        }

        database = FirebaseDatabase.getInstance();
        roomsRef = database.getReference("Rooms");
        roomRef = roomsRef.child(roomId);

        titleTv = findViewById(R.id.titleTv);
        p1Btn = findViewById(R.id.p1Btn);
        p2Btn = findViewById(R.id.p2Btn);
        p3Btn = findViewById(R.id.p3Btn);
        p4Btn = findViewById(R.id.p4Btn);

        p1Btn.setOnClickListener(this);
        p2Btn.setOnClickListener(this);
        p3Btn.setOnClickListener(this);
        p4Btn.setOnClickListener(this);

        titleTv.setText("Vote for the imposter");

        // If game already finished, skip to GameOver.
        roomRef.child("state").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String state = snapshot.getValue(String.class);
                if ("finished".equals(state)) {
                    Intent intent = new Intent(VoteScreen.this, GameOver.class);
                    intent.putExtra("roomId", roomId);
                    intent.putExtra("playerNum", playerNum);
                    startActivity(intent);
                    finish();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    @Override
    public void onClick(View view) {
        if (view == p1Btn) vote(1);
        else if (view == p2Btn) vote(2);
        else if (view == p3Btn) vote(3);
        else if (view == p4Btn) vote(4);
    }

    private void vote(int playerNum) {
        // Transaction: store vote once per voter; when all votes are in, compute result once.
        setButtonsEnabled(false);
        titleTv.setText("Vote submitted. Waiting...");

        roomRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String state = currentData.child("state").getValue(String.class);
                if (state == null || !state.equals("voting")) return Transaction.abort();

                Long maxPlayersLong = currentData.child("maxPlayers").getValue(Long.class);
                int maxPlayers = maxPlayersLong == null ? 4 : maxPlayersLong.intValue();

                // Prevent double vote
                if (currentData.child("votesByVoter").child(String.valueOf(VoteScreen.this.playerNum)).getValue() != null) {
                    return Transaction.abort();
                }

                currentData.child("votesByVoter")
                        .child(String.valueOf(VoteScreen.this.playerNum))
                        .setValue(playerNum);

                // Count votes
                int votesCount = 0;
                for (int i = 1; i <= maxPlayers; i++) {
                    Object v = currentData.child("votesByVoter").child(String.valueOf(i)).getValue();
                    if (v != null) votesCount++;
                }

                // If all votes are in, compute result once.
                if (votesCount >= maxPlayers && currentData.child("result").child("winner").getValue() == null) {
                    Long imposterLong = currentData.child("imposter").getValue(Long.class);
                    int imposter = imposterLong == null ? 0 : imposterLong.intValue();

                    int[] tally = new int[maxPlayers + 1];
                    for (int voter = 1; voter <= maxPlayers; voter++) {
                        Object votedObj = currentData.child("votesByVoter").child(String.valueOf(voter)).getValue();
                        if (votedObj instanceof Long) {
                            int voted = ((Long) votedObj).intValue();
                            if (voted >= 1 && voted <= maxPlayers) tally[voted]++;
                        }
                    }

                    int max = 0;
                    int votedOut = 0;
                    boolean tie = false;
                    for (int p = 1; p <= maxPlayers; p++) {
                        if (tally[p] > max) {
                            max = tally[p];
                            votedOut = p;
                            tie = false;
                        } else if (tally[p] == max && max != 0) {
                            tie = true;
                        }
                    }
                    if (tie) votedOut = 0;

                    String winner = (votedOut != 0 && votedOut == imposter) ? "crew" : "imposter";

                    currentData.child("result").child("winner").setValue(winner);
                    currentData.child("result").child("votedOut").setValue(votedOut);
                    currentData.child("state").setValue("finished");
                }

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                // If transaction aborted because user already voted, keep UI disabled anyway.
                if (!committed) {
                    titleTv.setText("Vote already submitted. Waiting...");
                }
            }
        });
    }

    private void setButtonsEnabled(boolean enabled) {
        p1Btn.setEnabled(enabled);
        p2Btn.setEnabled(enabled);
        p3Btn.setEnabled(enabled);
        p4Btn.setEnabled(enabled);
    }
}
