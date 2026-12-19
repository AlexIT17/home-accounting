package ru.nemov.homeaccounting.data


import androidx.room.*

/** Структура записи SQLite по спецификации. */
@Entity
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    @ColumnInfo(name = "opening_kopecks") val openingKopecks: Long
)

/** Структура записи SQLite по спецификации. */
@Entity(indices = [Index(value = ["kind", "name"], name = "ux_category", unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String
)

/** Структура записи SQLite по спецификации. */
@Entity(
    foreignKeys = [
        ForeignKey(entity = Account::class, parentColumns = ["id"],
            childColumns = ["account_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Category::class, parentColumns = ["id"],
            childColumns = ["category_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["booked_on"], name = "ix_entry_date"),
        Index(value = ["account_id"], name = "ix_entry_account"),
        Index(value = ["category_id"], name = "ix_entry_category")
    ]
)
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "booked_on") val bookedOn: String,
    @ColumnInfo(name = "amount_kopecks") val amountKopecks: Long,
    val note: String? = null
)

/** Структура записи SQLite по спецификации. */
@Entity(
    foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"],
        childColumns = ["category_id"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["category_id", "period"], name = "ux_budget", unique = true)]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val period: String,
    @ColumnInfo(name = "limit_kopecks") val limitKopecks: Long
)
