package com.example.imposter;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.Map;
import java.util.HashSet;

public class MainActivity extends AppCompatActivity implements View.OnClickListener {

    Button createRoom, joinRoom;
    EditText roomCode;
    TextView joinRoomFeedback;

    FirebaseDatabase database;
    DatabaseReference roomsRef;
    DatabaseReference roomRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        createRoom = findViewById(R.id.createRoomBtn);
        joinRoom = findViewById(R.id.joinRoomBtn);
        roomCode = findViewById(R.id.roomCodeEt);
        joinRoomFeedback = findViewById(R.id.joinRoomFeedbackTv);

        database = FirebaseDatabase.getInstance();
        roomsRef = database.getReference("Rooms");

        createRoom.setOnClickListener(this);
        joinRoom.setOnClickListener(this);
    }

    @Override
    public void onClick(View view) {

        if (view == createRoom) {
            startActivity(new Intent(this, CreateRoom.class));
            return;
        }

        if (view != joinRoom) return;

        String roomId = roomCode.getText().toString().trim();
        if (roomId.isEmpty()) return;

        roomRef = roomsRef.child(roomId);

        // Validate room exists + is still in lobby, then claim the next player slot.
        roomRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    joinRoomFeedback.setText("Room not found");
                    return;
                }

                String state = snapshot.child("state").getValue(String.class);
                Long maxPlayersLong = snapshot.child("maxPlayers").getValue(Long.class);
                int maxPlayers = maxPlayersLong == null ? 4 : maxPlayersLong.intValue();

                if (state != null && !state.equals("lobby")) {
                    joinRoomFeedback.setText("Game already started");
                    return;
                }

                HashSet<Integer> existingPlayers = new HashSet<>();
                for (DataSnapshot child : snapshot.child("players").getChildren()) {
                    Integer playerNum = child.getValue(Integer.class);
                    if (playerNum != null) existingPlayers.add(playerNum);
                }

                if (existingPlayers.size() >= maxPlayers) {
                    joinRoomFeedback.setText("Room is full");
                    return;
                }

                int playerNum = 1;
                while (existingPlayers.contains(playerNum)) {
                    playerNum++;
                }

                roomRef.child("players")
                        .child(String.valueOf(playerNum))
                        .setValue(playerNum);

                Intent intent = new Intent(MainActivity.this, GameScreen.class);
                intent.putExtra("roomId", roomId);
                intent.putExtra("playerNum", playerNum);
                startActivity(intent);

                Log.d("MAIN", "Player " + playerNum + " joined room " + roomId);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("MAIN", "Firebase error", error.toException());
            }
        });
    }
}
