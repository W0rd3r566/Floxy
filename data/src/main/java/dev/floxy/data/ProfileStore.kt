package dev.floxy.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "subscriptions")
data class Subscription(
    @PrimaryKey val id: String,
    val name: String,
    val encryptedUrl: ByteArray,
    val updatedAt: Long,
)

@Entity(
    tableName = "profiles",
    foreignKeys = [ForeignKey(
        entity = Subscription::class,
        parentColumns = ["id"],
        childColumns = ["subscriptionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("subscriptionId")],
)
data class Profile(
    @PrimaryKey val id: String,
    val name: String,
    val protocol: String,
    val encryptedOutbound: ByteArray,
    val subscriptionId: String?,
    val position: Int,
)

@Dao
abstract class ProfileStore {
    @Query("SELECT * FROM profiles ORDER BY subscriptionId IS NOT NULL, subscriptionId, position, name")
    abstract fun observeProfiles(): Flow<List<Profile>>

    @Query("SELECT * FROM subscriptions ORDER BY name")
    abstract fun observeSubscriptions(): Flow<List<Subscription>>

    @Query("SELECT * FROM subscriptions WHERE updatedAt <= :cutoff")
    abstract suspend fun staleSubscriptions(cutoff: Long): List<Subscription>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    abstract suspend fun subscription(id: String): Subscription?

    @Query("SELECT * FROM profiles WHERE id = :id")
    abstract suspend fun profile(id: String): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveProfiles(profiles: List<Profile>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertSubscription(subscription: Subscription)

    @Query("UPDATE subscriptions SET updatedAt = :time WHERE id = :id")
    protected abstract suspend fun markUpdated(id: String, time: Long)

    @Query("DELETE FROM profiles WHERE subscriptionId = :id")
    protected abstract suspend fun removeSubscriptionProfiles(id: String)

    @Query("DELETE FROM profiles WHERE id = :id")
    abstract suspend fun removeProfile(id: String)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    abstract suspend fun removeSubscription(id: String)

    @Transaction
    open suspend fun saveSubscription(subscription: Subscription, profiles: List<Profile>) {
        insertSubscription(subscription)
        replaceSubscriptionProfiles(subscription.id, subscription.updatedAt, profiles)
    }

    @Transaction
    open suspend fun refreshSubscription(id: String, time: Long, profiles: List<Profile>) {
        if (subscription(id) != null) replaceSubscriptionProfiles(id, time, profiles)
    }

    private suspend fun replaceSubscriptionProfiles(id: String, time: Long, profiles: List<Profile>) {
        removeSubscriptionProfiles(id)
        saveProfiles(profiles)
        markUpdated(id, time)
    }
}

@Database(entities = [Profile::class, Subscription::class], version = 1)
internal abstract class FloxyDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileStore
}

fun openProfileStore(context: Context): ProfileStore =
    Room.databaseBuilder(context.applicationContext, FloxyDatabase::class.java, "floxy.db")
        .build()
        .profiles()
