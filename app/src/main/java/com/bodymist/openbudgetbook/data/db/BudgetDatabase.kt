package com.bodymist.openbudgetbook.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountGroupEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        PendingNotificationEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class BudgetDatabase : RoomDatabase() {
    abstract fun accountGroupDao(): AccountGroupDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingNotificationDao(): PendingNotificationDao

    companion object {
        const val DATABASE_NAME = "openbudgetbook.db"

        fun build(context: Context): BudgetDatabase =
            Room.databaseBuilder(context.applicationContext, BudgetDatabase::class.java, DATABASE_NAME)
                .build()
    }
}
