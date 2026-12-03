package ru.potolki.draw.document.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Relational storage for the survey app. The hierarchy order → ceilings → drawing is kept in
 * three tables: clients and orders are small flat rows, while a ceiling keeps its rich drawing
 * (contours, objects, seams, …) as one JSON column. That way listing orders stays cheap and
 * editing one ceiling writes one row instead of re-serialising the whole project.
 */

@Entity(tableName = "clients")
internal data class ClientEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val lastName: String,
    val firstName: String,
    val middleName: String,
    val organizationName: String,
    val inn: String,
    val kpp: String,
    val legalAddress: String,
    val contactPerson: String,
    val phone: String,
    val email: String,
    @androidx.room.ColumnInfo(defaultValue = "'[]'") val addresses: String,
)

@Entity(tableName = "orders", indices = [Index("clientId"), Index("date"), Index("number"), Index("numberDeviceCode", "number")])
internal data class OrderEntity(
    @PrimaryKey val id: String,
    val number: Int,
    val clientId: String?,
    val address: String,
    val comment: String,
    val status: String,
    val date: String,
    val surveyDate: String,
    val installDate: String,
    val activeCeilingId: String,
    val archived: Boolean = false,
    @ColumnInfo(defaultValue = "''") val numberDeviceCode: String = "",
    @ColumnInfo(defaultValue = "''") val numberPrefix: String = "",
    @ColumnInfo(defaultValue = "''") val numberDisplay: String = "",
)

@Entity(tableName = "ceilings", indices = [Index("orderId")])
internal data class CeilingEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val position: Int,
    val title: String,
    /** Denormalised so an order list can sum areas without decoding every drawing. */
    val areaCm2: Double,
    val perimeterCm: Double,
    /** Full DrawingDocument JSON: contours, objects, notes, seams, form history, levels. */
    val data: String,
)

@Entity(tableName = "meta")
internal data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
