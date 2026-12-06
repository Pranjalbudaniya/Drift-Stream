package com.drift.stream.data.local.db

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val db = root.getValue("database").jsonObject
        val version = db.getValue("version").jsonPrimitive.int
        val tables =
            db
                .getValue("entities")
                .jsonArray
                .associate { parseTable(it.jsonObject) }
        return ParsedSchema(version = version, tables = tables)
    }

    private fun parseTable(entityObj: JsonObject): Pair<String, TableSpec> {
        val tableName = entityObj.getValue("tableName").jsonPrimitive.content
        val columns =
            entityObj
                .getValue("fields")
                .jsonArray
                .associate { fieldElem ->
                    val field = fieldElem.jsonObject
                    val colName = field.getValue("columnName").jsonPrimitive.content
                    val affinity = field.getValue("affinity").jsonPrimitive.content
                    val notNull = field["notNull"]?.jsonPrimitive?.booleanOrNull ?: false
                    val defaultVal =
                        (field["defaultValue"] as? JsonPrimitive)
                            ?.takeIf { it !is JsonNull && it.isString }
                            ?.content
                    colName to ColumnSpec(affinity = affinity, notNull = notNull, defaultValue = defaultVal)
                }
        val pkObj = entityObj.getValue("primaryKey").jsonObject
        val pk =
            PrimaryKeySpec(
                autoGenerate = pkObj.getValue("autoGenerate").jsonPrimitive.boolean,
                columnNames =
                    pkObj
                        .getValue("columnNames")
                        .jsonArray
                        .map { it.jsonPrimitive.content },
            )
        val indices =
            entityObj["indices"]
                ?.jsonArray
                ?.map { idxElem ->
                    val idxObj = idxElem.jsonObject
                    IndexSpec(
                        columnNames =
                            idxObj
                                .getValue("columnNames")
                                .jsonArray
                                .map { it.jsonPrimitive.content },
                        unique = idxObj.getValue("unique").jsonPrimitive.boolean,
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
