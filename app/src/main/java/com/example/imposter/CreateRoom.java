package com.example.imposter;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;

public class CreateRoom extends AppCompatActivity implements View.OnClickListener {

    Button createBtn;
    EditText numImpostersEt, numRoundsEt;
    TextView waitingTv;
    FirebaseDatabase database;
    DatabaseReference RoomsRef;
    DatabaseReference roomRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_create_room);

        database = FirebaseDatabase.getInstance();
        RoomsRef = database.getReference("Rooms");  // parent node

        createBtn = findViewById(R.id.createBtn);
        numImpostersEt = findViewById(R.id.numImpostersEt);
        numRoundsEt = findViewById(R.id.numRoundsEt);
        waitingTv = findViewById(R.id.waitingTv);

        createBtn.setOnClickListener(this);
    }

    @Override
    public void onClick(View view) {

        if (view == createBtn) {

            // Make room creation work even if the user leaves fields empty.
            if (numImpostersEt.getText().toString().trim().isEmpty()) {
                numImpostersEt.setText("1");
            }
            if (numRoundsEt.getText().toString().trim().isEmpty()) {
                numRoundsEt.setText("1");
            }

            if (!validInputs()) return;

            Room crrRoom = new Room(
                    Integer.parseInt(numImpostersEt.getText().toString()),
                    Integer.parseInt(numRoundsEt.getText().toString())
            );

            // This game design is for 1 imposter and 4 players.
            crrRoom.numOfImposters = 1;
            crrRoom.maxPlayers = 4;
            crrRoom.state = "lobby";
            crrRoom.turn = 1;
            crrRoom.word = "";
            crrRoom.imposter = 0;

            // ---- Firebase Counter Transaction ----
            DatabaseReference counterRef = RoomsRef.child("counter");

            createBtn.setEnabled(false);
            waitingTv.setText("Creating room...");

            counterRef.runTransaction(new Transaction.Handler() {
                @Override
                public Transaction.Result doTransaction(MutableData currentData) {

                    Integer value = currentData.getValue(Integer.class);
                    if (value == null) value = 1;

                    crrRoom.roomNum = value;   // assign this room number

                    currentData.setValue(value + 1); // increment counter

                    return Transaction.success(currentData);
                }

                @Override
                public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {

                    if (committed) {
                        roomRef = RoomsRef.child(String.valueOf(crrRoom.roomNum));
                        if(crrRoom!=null)
                        {
                            roomRef.setValue(crrRoom);
                        }

                        // Host joins as player 1.
                        roomRef.child("players").child("1").setValue(1);
                        roomRef.child("createdAt").setValue(ServerValue.TIMESTAMP);

                        Intent intent = new Intent(CreateRoom.this, GameScreen.class);
                        intent.putExtra("roomId", String.valueOf(crrRoom.roomNum));
                        intent.putExtra("playerNum", 1);

                        startActivity(intent);
                        finish();
                    } else {
                        createBtn.setEnabled(true);
                        waitingTv.setText("Failed to create room");
                    }
                }
            });
        }
    }

    public boolean validInputs() {
        String impostersStr = numImpostersEt.getText().toString().trim();
        String roundsStr = numRoundsEt.getText().toString().trim();

        if (impostersStr.isEmpty() || roundsStr.isEmpty()) return false;

        int imposters;
        try {
            imposters = Integer.parseInt(impostersStr);
            // Ensure rounds is numeric too (prevents NumberFormatException crash).
            Integer.parseInt(roundsStr);
        } catch (NumberFormatException e) {
            return false;
        }

        // This game supports 1 imposter.
        return imposters == 1;
    }
}
