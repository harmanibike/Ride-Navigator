package com.harmanibike.ridenavigator

import android.app.Application
import androidx.room.Room
import com.harmanibike.ridenavigator.data.RideDatabase

class RideNavigatorApp : Application() {
    lateinit var database: RideDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        database = Room.databaseBuilder(
            applicationContext,
            RideDatabase::class.java,
            "ride_navigator.db"
        )
            .addMigrations(RideDatabase.MIGRATION_1_2, RideDatabase.MIGRATION_2_3, RideDatabase.MIGRATION_3_4)
            .build()
    }
}
