package com.riccardorestagno.lastdone.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.riccardorestagno.lastdone.domain.RepeatUnit
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "items")
data class ItemRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val note: String,
    val repeatCount: Int?,
    val repeatUnit: RepeatUnit?,
    val due: LocalDate?,
    val created: LocalDate,
    val dueBeforeReset: LocalDate?,
    val undone: LocalDate?,
    val putOffFrom: LocalDate?,
    @ColumnInfo(defaultValue = "0") val remindsWhenLong: Boolean,
    /** Where it stands in the order of one's own. Items from before there was one all have 0 and go by their id. */
    @ColumnInfo(defaultValue = "0") val place: Int,
)

/** One day on which an item was done. Together these are its history. */
@Entity(
    tableName = "resets",
    primaryKeys = ["itemId", "day"],
    foreignKeys = [ForeignKey(ItemRow::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)],
)
data class ResetRow(val itemId: Long, val day: LocalDate)

data class ItemWithResets(
    @Embedded val item: ItemRow,
    @Relation(parentColumn = "id", entityColumn = "itemId") val resets: List<ResetRow>,
)

@Dao
interface ItemDao {
    @Transaction
    @Query("SELECT * FROM items ORDER BY place, id")
    fun watch(): Flow<List<ItemWithResets>>

    @Transaction
    @Query("SELECT * FROM items ORDER BY place, id")
    suspend fun all(): List<ItemWithResets>

    @Transaction
    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun byId(id: Long): ItemWithResets?

    @Query("SELECT place FROM items WHERE id = :id")
    suspend fun placeOf(id: Long): Int?

    @Query("SELECT COALESCE(MAX(place), 0) FROM items")
    suspend fun lastPlace(): Int

    @Query("UPDATE items SET place = :place WHERE id = :id")
    suspend fun setPlace(id: Long, place: Int)

    /** The new row's id, or -1 when a row with this id was there and is now changed. */
    @Upsert
    suspend fun put(item: ItemRow): Long

    @Insert
    suspend fun addResets(resets: List<ResetRow>)

    @Query("DELETE FROM resets WHERE itemId = :itemId")
    suspend fun clearResets(itemId: Long)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun delete(id: Long)
}

class Converters {
    @TypeConverter
    fun toDay(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun fromDay(day: LocalDate?): Long? = day?.toEpochDay()
}

@Database(entities = [ItemRow::class, ResetRow::class], version = 3, autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)])
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun items(): ItemDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "last-done.db").build()
    }
}
