package ru.potolki.draw.document.db

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import ru.potolki.draw.photo.OrderPhoto
import ru.potolki.draw.photo.PhotoLinks

@Entity(tableName = "order_photos")
internal data class PhotoEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val links: String,
    val jpeg: ByteArray,
    @ColumnInfo(defaultValue = "''") val comment: String = "",
)

internal data class PhotoHeader(val id: String, val createdAt: Long, val links: String, val comment: String) {
    fun toPhoto() = OrderPhoto(id, createdAt, PhotoLinks.decode(links), comment)
}

@Dao
internal interface PhotoDao {
    @Query("SELECT id, createdAt, links, comment FROM order_photos ORDER BY createdAt DESC, id")
    fun headers(): List<PhotoHeader>

    @Query("SELECT id, createdAt, links, comment FROM order_photos WHERE id = :id")
    fun header(id: String): PhotoHeader?

    @Query("SELECT jpeg FROM order_photos WHERE id = :id")
    fun jpeg(id: String): ByteArray?

    @Insert
    fun insert(photo: PhotoEntity)

    @Query("UPDATE order_photos SET links = :links WHERE id = :id")
    fun updateLinks(id: String, links: String)

    @Query("UPDATE order_photos SET comment = :comment WHERE id = :id")
    fun updateComment(id: String, comment: String): Int

    @Query("DELETE FROM order_photos WHERE id = :id")
    fun delete(id: String): Int

    @Query("DELETE FROM order_photos")
    fun deleteAll()
}
