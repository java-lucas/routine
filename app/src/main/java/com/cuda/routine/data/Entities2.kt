package com.cuda.routine.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** A real place picked on the map, e.g. the gym. */
@Serializable
@Entity(tableName = "places")
data class Place(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val address: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    /** Metres */
    val radius: Int = 150,
)

/** A routine block ticked off on a day. verified = you were at its place. */
@Serializable
@Entity(tableName = "block_done", primaryKeys = ["blockId", "date"])
data class BlockDone(
    val blockId: Long,
    val date: Long,
    val at: Long = System.currentTimeMillis(),
    val verified: Boolean = false,
)

/** One row per day for the small trackers. */
@Serializable
@Entity(tableName = "day_log")
data class DayLog(
    @PrimaryKey val date: Long,
    val steps: Int = 0,
    val water: Int = 0,
    /** -1 none, 0..4 bad..great */
    val mood: Int = -1,
    val note: String = "",
)

/** Your own daily limit for an app, in minutes. */
@Serializable
@Entity(tableName = "app_limits")
data class AppLimit(
    @PrimaryKey val pkg: String,
    val minutes: Int = 60,
)
