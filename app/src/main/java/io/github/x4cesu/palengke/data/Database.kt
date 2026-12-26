package io.github.x4cesu.palengke.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import io.github.x4cesu.palengke.domain.Aisle
import io.github.x4cesu.palengke.domain.Measure
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

// The rows are also the shape of the data in a backup. Quantities are thousandths, money is centavos, dates are text such as 2026-12-31.

interface Row { val id: Long }

@Serializable
@Entity(tableName = "shopping_list")
data class ListRow(@PrimaryKey(autoGenerate = true) override val id: Long = 0, val name: String, val budget: Long? = null) : Row

@Serializable
@Entity(tableName = "product")
data class ProductRow(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0, val name: String, val aisle: Aisle = Aisle.OTHER, val unit: Measure = Measure.PC,
    /** In [unit]. Null means the user does not want to know when it runs low. */
    val low: Long? = null,
) : Row

/** [price] is for the whole quantity. */
@Serializable
@Entity(tableName = "list_item")
data class ItemRow(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0, val listId: Long, val productId: Long, val quantity: Long, val unit: Measure,
    val price: Long? = null, val ticked: Boolean = false,
) : Row

@Serializable
@Entity(tableName = "pantry_item")
data class StockRow(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0, val productId: Long, val quantity: Long, val unit: Measure, val expires: String? = null,
) : Row {
    val expiresOn: LocalDate? get() = expires?.let(LocalDate::parse)
}

@Serializable
@Entity(tableName = "price")
data class PriceRow(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0, val productId: Long, val store: String, val amount: Long, val quantity: Long,
    val unit: Measure, val day: String,
) : Row

@Dao
interface MarketDao {
    @Query("SELECT * FROM shopping_list ORDER BY id") fun lists(): Flow<List<ListRow>>
    @Query("SELECT * FROM product ORDER BY id") fun products(): Flow<List<ProductRow>>
    @Query("SELECT * FROM list_item ORDER BY id") fun items(): Flow<List<ItemRow>>
    @Query("SELECT * FROM pantry_item ORDER BY id") fun stock(): Flow<List<StockRow>>
    @Query("SELECT * FROM price ORDER BY id") fun prices(): Flow<List<PriceRow>>

    @Query("SELECT * FROM shopping_list ORDER BY id") suspend fun readLists(): List<ListRow>
    @Query("SELECT * FROM product ORDER BY id") suspend fun readProducts(): List<ProductRow>
    @Query("SELECT * FROM list_item ORDER BY id") suspend fun readItems(): List<ItemRow>
    @Query("SELECT * FROM pantry_item ORDER BY id") suspend fun readStock(): List<StockRow>
    @Query("SELECT * FROM price ORDER BY id") suspend fun readPrices(): List<PriceRow>

    @Upsert suspend fun put(row: ListRow): Long
    @Upsert suspend fun put(row: ProductRow): Long
    @Upsert suspend fun put(row: ItemRow): Long
    @Upsert suspend fun put(row: StockRow): Long
    @Upsert suspend fun put(row: PriceRow): Long

    @Query("DELETE FROM shopping_list WHERE id = :id") suspend fun deleteList(id: Long)
    @Query("DELETE FROM product WHERE id = :id") suspend fun deleteProduct(id: Long)
    @Query("DELETE FROM list_item WHERE id = :id") suspend fun deleteItem(id: Long)
    @Query("DELETE FROM pantry_item WHERE id = :id") suspend fun deleteStock(id: Long)
    @Query("DELETE FROM price WHERE id = :id") suspend fun deletePrice(id: Long)
}

@Database([ListRow::class, ProductRow::class, ItemRow::class, StockRow::class, PriceRow::class], version = 1)
abstract class MarketDatabase : RoomDatabase() {
    abstract fun market(): MarketDao

    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, MarketDatabase::class.java, "market.db").build()
    }
}
