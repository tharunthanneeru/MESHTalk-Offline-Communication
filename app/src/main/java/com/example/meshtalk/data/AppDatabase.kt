package com.example.meshtalk.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.meshtalk.data.dao.ConversationDao
import com.example.meshtalk.data.dao.MessageDao
import com.example.meshtalk.data.model.Conversation
import com.example.meshtalk.data.model.Message

// Reverted to version 5, the last stable version with TEXT and AUDIO messages.
@Database(entities = [Message::class, Conversation::class], version = 5)
abstract class AppDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao
    abstract fun conversationDao(): ConversationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "meshtalk_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
