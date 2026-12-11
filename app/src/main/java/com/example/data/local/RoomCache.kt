package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_accounts")
data class CachedAccount(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val type: String,
    val provider: String,
    val currency: String,
    val balance: Double,
    val balanceMinor: Long
)

@Entity(tableName = "cached_transactions")
data class CachedTransaction(
    @PrimaryKey val id: String,
    val userId: String,
    val accountId: String,
    val type: String,
    val amount: Double,
    val currency: String,
    val category: String,
    val merchant: String,
    val note: String,
    val occurredAtMillis: Long
)

@Entity(tableName = "cached_budgets")
data class CachedBudget(
    @PrimaryKey val id: String,
    val userId: String,
    val category: String,
    val limitAmount: Double,
    val currency: String
)

@Dao
interface TawfeerDao {
    @Query("SELECT * FROM cached_accounts WHERE userId = :uid")
    fun observeAccounts(uid: String): Flow<List<CachedAccount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(accounts: List<CachedAccount>)

    @Query("SELECT * FROM cached_transactions WHERE userId = :uid ORDER BY occurredAtMillis DESC")
    fun observeTransactions(uid: String): Flow<List<CachedTransaction>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(txs: List<CachedTransaction>)

    @Query("SELECT * FROM cached_budgets WHERE userId = :uid")
    fun observeBudgets(uid: String): Flow<List<CachedBudget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(budgets: List<CachedBudget>)
}

@Database(entities = [CachedAccount::class, CachedTransaction::class, CachedBudget::class], version = 1, exportSchema = false)
abstract class TawfeerRoomDatabase : RoomDatabase() {
    abstract fun tawfeerDao(): TawfeerDao

    companion object {
        @Volatile
        private var INSTANCE: TawfeerRoomDatabase? = null

        fun getDatabase(context: Context): TawfeerRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TawfeerRoomDatabase::class.java,
                    "tawfeer_local_cache.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
