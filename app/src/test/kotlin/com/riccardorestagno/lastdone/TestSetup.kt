package com.riccardorestagno.lastdone

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.riccardorestagno.lastdone.data.AppDatabase

val context: Context get() = ApplicationProvider.getApplicationContext()

fun databaseInMemory(): AppDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
