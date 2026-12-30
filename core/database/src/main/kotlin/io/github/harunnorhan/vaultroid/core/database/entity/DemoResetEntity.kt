package io.github.harunnorhan.vaultroid.core.database.entity

import androidx.room.Entity

// Independent of accounts so that a committed reset intent survives until all rows are removed.
@Entity(tableName = "demo_resets", primaryKeys = ["provider", "ownerId"])
internal class DemoResetEntity(val provider: String, val ownerId: String, val ticket: String)
