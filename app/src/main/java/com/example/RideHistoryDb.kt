package com.example

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "ride_history")
data class RideHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,
    val pickupName: String,
    val destinationName: String,
    val vehicleName: String,
    val totalFare: Float,
    val distance: Float,
    val driverName: String?,
    val driverVehicleNo: String?,
    val userRole: String, // "PASSENGER" or "DRIVER"
    val tipAmount: Float = 0f,
    val isScheduled: Boolean = false,
    val rating: Int = 0,
    val reviewText: String? = null
)

@Dao
interface RideHistoryDao {
    @Query("SELECT * FROM ride_history ORDER BY id DESC")
    fun getAllRides(): Flow<List<RideHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRide(ride: RideHistoryEntity): Long

    @Query("DELETE FROM ride_history")
    suspend fun clearHistory()

    @Query("DELETE FROM ride_history WHERE id = :rideId")
    suspend fun deleteRide(rideId: Int)

    @Query("UPDATE ride_history SET rating = :rating, reviewText = :reviewText WHERE id = :rideId")
    suspend fun updateRideRating(rideId: Int, rating: Int, reviewText: String?)
}

@Entity(tableName = "saved_addresses")
data class SavedAddressEntity(
    @PrimaryKey val type: String, // "HOME" or "WORK"
    val landmarkId: String,
    val landmarkName: String
)

@Dao
interface SavedAddressDao {
    @Query("SELECT * FROM saved_addresses")
    fun getAllSavedAddresses(): Flow<List<SavedAddressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAddress(address: SavedAddressEntity)

    @Query("DELETE FROM saved_addresses WHERE type = :type")
    suspend fun deleteAddress(type: String)
}

@Entity(tableName = "payment_methods")
data class PaymentMethodEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String, // "CARD" or "WALLET" or "UPI"
    val providerOrBank: String, // e.g. "HDFC Bank", "Paytm", "Google Pay", "Visa"
    val credentialValue: String, // masked card number or UPI ID
    val cardHolderName: String? = null,
    val expiryDate: String? = null, // e.g. "12/28" (for CARD)
    val isDefault: Boolean = false
)

@Dao
interface PaymentMethodDao {
    @Query("SELECT * FROM payment_methods ORDER BY id DESC")
    fun getAllPaymentMethods(): Flow<List<PaymentMethodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPaymentMethod(paymentMethod: PaymentMethodEntity)

    @Query("DELETE FROM payment_methods WHERE id = :id")
    suspend fun deletePaymentMethod(id: Int)

    @Query("UPDATE payment_methods SET isDefault = (id = :defaultId)")
    suspend fun setDefaultPaymentMethod(defaultId: Int)
}

@Database(entities = [RideHistoryEntity::class, SavedAddressEntity::class, PaymentMethodEntity::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rideHistoryDao(): RideHistoryDao
    abstract fun savedAddressDao(): SavedAddressDao
    abstract fun paymentMethodDao(): PaymentMethodDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "raidas_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class RideHistoryRepository(private val rideHistoryDao: RideHistoryDao) {
    val allRides: Flow<List<RideHistoryEntity>> = rideHistoryDao.getAllRides()

    suspend fun insert(ride: RideHistoryEntity): Long {
        return rideHistoryDao.insertRide(ride)
    }

    suspend fun clearAll() {
        rideHistoryDao.clearHistory()
    }

    suspend fun delete(rideId: Int) {
        rideHistoryDao.deleteRide(rideId)
    }

    suspend fun updateRating(rideId: Int, rating: Int, reviewText: String?) {
        rideHistoryDao.updateRideRating(rideId, rating, reviewText)
    }
}

class SavedAddressRepository(private val savedAddressDao: SavedAddressDao) {
    val allAddresses: Flow<List<SavedAddressEntity>> = savedAddressDao.getAllSavedAddresses()

    suspend fun insert(address: SavedAddressEntity) {
        savedAddressDao.insertAddress(address)
    }

    suspend fun delete(type: String) {
        savedAddressDao.deleteAddress(type)
    }
}

class PaymentMethodRepository(private val paymentMethodDao: PaymentMethodDao) {
    val allPaymentMethods: Flow<List<PaymentMethodEntity>> = paymentMethodDao.getAllPaymentMethods()

    suspend fun insert(paymentMethod: PaymentMethodEntity) {
        paymentMethodDao.insertPaymentMethod(paymentMethod)
    }

    suspend fun delete(id: Int) {
        paymentMethodDao.deletePaymentMethod(id)
    }

    suspend fun setDefault(id: Int) {
        paymentMethodDao.setDefaultPaymentMethod(id)
    }
}
