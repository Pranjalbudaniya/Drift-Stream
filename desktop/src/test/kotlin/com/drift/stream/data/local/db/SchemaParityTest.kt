package com.drift.stream.data.local.db

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaParityTest {
    @Test
    fun SP1_sharedTables_matchAndroidColumnsKeysAndIndexes() {
        val androidSchema = loadAndroidSchema()
        val desktopSchema = loadDesktopSchema()

        val sharedTables = androidSchema.tables.keys.intersect(desktopSchema.tables.keys)
        assertEquals(
            setOf(
                "addons",
                "watch_progress",
                "library_items",
                "search_history",
                "downloads",
                "meta_cache",
                "profiles",
                "profile_addon_prefs",
            ),
            sharedTables,
        )

        for (tableName in sharedTables) {
            val androidTable = androidSchema.tables.getValue(tableName)
            val desktopTable = desktopSchema.tables.getValue(tableName)

            assertEquals(androidTable.columns.keys, desktopTable.columns.keys, "Column set mismatch on $tableName")
            for ((colName, androidCol) in androidTable.columns) {
                assertEquals(
                    androidCol,
                    desktopTable.columns.getValue(colName),
                    "Column spec mismatch on $tableName.$colName",
                )
            }
            assertEquals(androidTable.primaryKey, desktopTable.primaryKey, "Primary key mismatch on $tableName")
            assertEquals(androidTable.indices, desktopTable.indices, "Indices mismatch on $tableName")
        }
    }

    @Test
    fun SP2_onlyExpectedDifferencesExist() {
        val androidSchema = loadAndroidSchema()
        val desktopSchema = loadDesktopSchema()

        val androidOnly = androidSchema.tables.keys - desktopSchema.tables.keys
        val desktopOnly = desktopSchema.tables.keys - androidSchema.tables.keys

        assertEquals(setOf("skip_segment_cache"), androidOnly)
        assertTrue(desktopOnly.isEmpty(), "Unexpected desktop-only tables: $desktopOnly")

        assertEquals(8, androidSchema.version)
        assertEquals(1, desktopSchema.version)
    }

    private fun loadAndroidSchema(): ParsedSchema {
        val stream =
            requireNotNull(SchemaParityTest::class.java.getResourceAsStream("/parity/android-schema-8.json")) {
                "Missing test resource /parity/android-schema-8.json"
            }
        return parseRoomSchema(stream.bufferedReader().readText())
    }

    private fun loadDesktopSchema(): ParsedSchema {
        val rel = "schemas/com.drift.stream.data.local.db.DriftDatabase/1.json"
        val file = File(rel).takeIf { it.exists() } ?: File("desktop/$rel")
        assertTrue(file.exists(), "Missing exported desktop schema at ${file.absolutePath}")
        return parseRoomSchema(file.readText())
    }

    private fun parseRoomSchema(jsonText: String): ParsedSchema {
        val root = parseJson(jsonText).asObj()
        val db = root.entries.getValue("database").asObj()
        val version = db.entries.getValue("version").asInt()
        val tables =
            db.entries
                .getValue("entities")
                .asArr()
                .items
                .associate { parseTable(it.asObj()) }
        return ParsedSchema(version = version, tables = tables)
    }

    private fun parseTable(entityObj: JsonVal.Obj): Pair<String, TableSpec> {
        val tableName = entityObj.entries.getValue("tableName").asStr()
        val columns =
            entityObj.entries
                .getValue("fields")
                .asArr()
                .items
                .associate { fieldVal ->
                    val field = fieldVal.asObj().entries
                    val colName = field.getValue("columnName").asStr()
                    val affinity = field.getValue("affinity").asStr()
                    val notNull = (field["notNull"] as? JsonVal.Prim)?.let { it.raw.toBooleanStrict() } ?: false
                    val defaultVal = (field["defaultValue"] as? JsonVal.Str)?.value
                    colName to ColumnSpec(affinity = affinity, notNull = notNull, defaultValue = defaultVal)
                }
        val pkObj =
            entityObj.entries
                .getValue("primaryKey")
                .asObj()
                .entries
        val pk =
            PrimaryKeySpec(
                autoGenerate = pkObj.getValue("autoGenerate").asBool(),
                columnNames =
                    pkObj
                        .getValue("columnNames")
                        .asArr()
                        .items
                        .map { it.asStr() },
            )
        val indices =
            (entityObj.entries["indices"] as? JsonVal.Arr)
                ?.items
                ?.map { idxVal ->
                    val idxObj = idxVal.asObj().entries
                    IndexSpec(
                        columnNames =
                            idxObj
                                .getValue("columnNames")
                                .asArr()
                                .items
                                .map { it.asStr() },
                        unique = idxObj.getValue("unique").asBool(),
                    )
                }?.toSet()
                .orEmpty()
        return tableName to TableSpec(columns = columns, primaryKey = pk, indices = indices)
    }

    private data class ParsedSchema(
        val version: Int,
        val tables: Map<String, TableSpec>,
    )

    private data class TableSpec(
        val columns: Map<String, ColumnSpec>,
        val primaryKey: PrimaryKeySpec,
        val indices: Set<IndexSpec>,
    )

    private data class ColumnSpec(
        val affinity: String,
        val notNull: Boolean,
        val defaultValue: String?,
    )

    private data class PrimaryKeySpec(
        val autoGenerate: Boolean,
        val columnNames: List<String>,
    )

    private data class IndexSpec(
        val columnNames: List<String>,
        val unique: Boolean,
    )
}
