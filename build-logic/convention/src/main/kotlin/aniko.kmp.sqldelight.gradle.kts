/**
 * SQLDelight (P4.S0) для модулей, генерирующих типобезопасный SQL-доступ из `.sq`-схем.
 *
 * Единственная база на весь проект — `AnikoDatabase` в `:shared:database`, `.sq`-файлы лежат в
 * `src/commonMain/sqldelight` (общая схема для всех таргетов, платформенные драйверы
 * подключаются отдельно через `expect`/`actual` в самом модуле).
 *
 * `verifyMigrations = true` — миграции (`.sqm`) сверяются со схемой на этапе сборки, чтобы
 * несовпадение между `.sq` и накопленными `.sqm` ловилось в CI, а не в рантайме на устройстве.
 * `generateAsync = false` — проект использует блокирующий JDBC/SQLite-драйвер на всех таргетах
 * (Android/iOS/Desktop), suspend-обёртка живёт на уровне сторов в `:shared:database`, а не
 * генерируется самим SQLDelight.
 *
 * Диалект — дефолтный `sqlite:3.18` (явный `dialect(...)` не задаём), и это ограничение намеренное
 * (P18.T1): `AndroidSqliteDriver` работает на СИСТЕМНОМ SQLite устройства, а при `minSdk = 26` это
 * 3.18 (API 26/27), 3.22 (API 28/29), 3.28 (API 30). Upsert `ON CONFLICT … DO UPDATE` появился только
 * в 3.24 — со старым диалектом 3.38 схема на нём собиралась, а на Android 8–10 любая запись в
 * кэш/офлайн-очередь падала с `SQLiteException`. Апсерты поэтому сделаны группой
 * `INSERT OR IGNORE` + `UPDATE` (одна транзакция), а диалект 3.18 ловит на этапе сборки любой
 * синтаксис новее минимальной поддерживаемой версии. JVM-тесты на свежем sqlite-jdbc этот класс
 * багов не видят — поднимать диалект только вместе с `minSdk` (или bundled SQLite на Android).
 */
plugins {
    id("app.cash.sqldelight")
}

sqldelight {
    databases {
        create("AnikoDatabase") {
            packageName.set("com.aniko.database")
            srcDirs.setFrom("src/commonMain/sqldelight")
            verifyMigrations.set(true)
            generateAsync.set(false)
        }
    }
}
