package com.example.imposter;
import java.util.*;

public class Room {

    // --- Room / lobby ---
    public int maxPlayers;
    public String state; // lobby | playing | review | voting | finished

    // --- Game setup ---
    public String word;      // the shared word for non-imposters
    public int imposter;     // player number of the imposter
    public int turn;         // whose turn it is (player number)

    // --- Gameplay data ---
    public HashMap<String, String> clues;          // key: playerNum -> clue word
    public HashMap<String, Integer> votesByVoter;  // key: voterPlayerNum -> votedPlayerNum

    // --- Result ---
    public HashMap<String, Object> result; // { "winner": "crew"/"imposter", "votedOut": int }

    public int roomNum;
    public int numOfImposters;
    public int numOfRounds;
    public int crrRound;
    public int starter;
    public boolean gameOver;

    public Room(int numOfImposters, int numOfRounds)//חייב להכניס משהו בשביל הFIREBASE
    {
        this.maxPlayers = 4;
        this.state = "lobby";

        this.word = "";
        this.imposter = 0;
        this.turn = 1;

        this.clues = new HashMap<>();
        this.votesByVoter = new HashMap<>();
        this.result = new HashMap<>();

        // Keep these fields for backward compatibility (not used by the new flow)
        this.starter = 1;
        this.numOfImposters = numOfImposters;
        this.numOfRounds = numOfRounds;
        this.crrRound = 1;
        this.gameOver = false;
    }
    public Room()
    {

    }
}
