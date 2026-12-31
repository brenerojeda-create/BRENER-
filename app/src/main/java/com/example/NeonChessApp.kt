package com.example

import android.app.Application
import com.example.audio.ChessSoundManager
import com.example.audio.PieceVoiceEngine
import com.example.audio.SoundPoolPieceVoiceEngine
import com.example.audio.TtsPieceVoiceEngine
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.ChessRepository

class NeonChessApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: ChessRepository
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var soundManager: ChessSoundManager
        private set
    lateinit var pieceVoiceEngine: PieceVoiceEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = ChessRepository(database)
        preferences = AppPreferences(this)
        soundManager = ChessSoundManager(this)
        pieceVoiceEngine = SoundPoolPieceVoiceEngine(this, TtsPieceVoiceEngine(this))
    }
}
