package com.aniko.database

import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

// name = null — in-memory база на системном SQLite устройства (тот же движок, что у приложения).
actual fun createTestDriver(): SqlDriver =
    AndroidSqliteDriver(
        schema = AnikoDatabase.Schema,
        context = ApplicationProvider.getApplicationContext(),
        name = null,
    )
