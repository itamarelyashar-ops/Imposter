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
import com.google.firebase.database.ValueEventListener;

public class GameOver extends AppCompatActivity implements View.OnClickListener {

    TextView resultTv, imposterTv;
    Button exitBtn;

    FirebaseDatabase database;
    DatabaseReference roomRef;

    String roomId;
    int playerNum;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_game_over);

        roomId = getIntent().getStringExtra("roomId");
        playerNum = getIntent().getIntExtra("playerNum", 0);

        resultTv = findViewById(R.id.resultText);
        imposterTv = findViewById(R.id.imposterText);
        exitBtn = findViewById(R.id.playAgainButton);

        database = FirebaseDatabase.getInstance();
        if (roomId == null || roomId.trim().isEmpty()) {
            finish();
            return;
        }
        roomRef = database.getReference("Rooms").child(roomId);

        resultTv.setText("Loading result...");
        imposterTv.setText("");

        roomRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Integer imposter = snapshot.child("imposter").getValue(Integer.class);
                String winner = snapshot.child("result").child("winner").getValue(String.class);
                Integer votedOut = snapshot.child("result").child("votedOut").getValue(Integer.class);

                if (imposter == null) imposter = 0;
                if (winner == null) winner = "";
                if (votedOut == null) votedOut = 0;

                if (votedOut == 0) {
                    resultTv.setText("Vote was a tie, Imposter won!");
                } else if ("crew".equals(winner)) {
                    resultTv.setText("Imposter got caught!");
                } else {
                    resultTv.setText("Imposter won!");
                }

                imposterTv.setText("The Imposter was: " + imposter);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("GAME_OVER", "Firebase error", error.toException());
                resultTv.setText("Failed to load result");
            }
        });

        exitBtn.setOnClickListener(this);

    }

    @Override
    public void onClick(View view) {

        if(view == exitBtn) {
            // Only host deletes the room to avoid races.
            if (playerNum == 1 && roomRef != null) {
                roomRef.removeValue();
            }

            Intent intent = new Intent(GameOver.this, MainActivity.class);
            startActivity(intent);
            finish();
        }
    }
}
