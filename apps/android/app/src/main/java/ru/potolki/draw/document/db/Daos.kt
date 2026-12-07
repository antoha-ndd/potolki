package ru.potolki.draw.document.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert

/**
 * Data-access objects. Everything runs synchronously and is wrapped in a single transaction by
 * the store, because the screen layer works with one immutable project snapshot at a time.
 */

@Dao
internal interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY rowid")
    fun all(): List<ClientEntity>

    @Upsert
    fun upsert(entity: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :id")
    fun delete(id: String)

    @Query("DELETE FROM clients")
    fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(entities: List<ClientEntity>)
}

@Dao
internal interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY rowid")
    fun all(): List<OrderEntity>

    @Upsert
    fun upsert(entity: OrderEntity)

    @Query("DELETE FROM orders WHERE id = :id")
    fun delete(id: String)

    @Query("UPDATE orders SET comment = :comment WHERE id = :id")
    fun updateComment(id: String, comment: String): Int

    @Query("SELECT * FROM orders WHERE id = :id")
    fun byId(id: String): OrderEntity?

    @Query("DELETE FROM orders")
    fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(entities: List<OrderEntity>)
}

@Dao
internal interface CeilingDao {
    @Query("SELECT * FROM ceilings ORDER BY orderId, position")
    fun all(): List<CeilingEntity>

    @Query("SELECT * FROM ceilings WHERE orderId = :orderId ORDER BY position")
    fun forOrder(orderId: String): List<CeilingEntity>

    @Query("SELECT * FROM ceilings WHERE id = :id")
    fun byId(id: String): CeilingEntity?

    @Upsert
    fun upsert(entity: CeilingEntity)

    @Query("DELETE FROM ceilings WHERE id = :id AND orderId = :orderId")
    fun delete(id: String, orderId: String)

    @Query("SELECT id FROM ceilings WHERE orderId = :orderId")
    fun idsForOrder(orderId: String): List<String>

    @Query("DELETE FROM ceilings WHERE orderId = :orderId")
    fun deleteForOrder(orderId: String)

    @Query("DELETE FROM ceilings")
    fun clear()
}

@Dao
internal interface MetaDao {
    @Query("SELECT value FROM meta WHERE `key` = :key")
    fun get(key: String): String?

    @Upsert
    fun put(entity: MetaEntity)
}
