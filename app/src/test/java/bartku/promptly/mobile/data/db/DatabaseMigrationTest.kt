package bartku.promptly.mobile.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PromptlyDatabase::class.java,
    )

    @Test
    fun migratesVersionTwoToVersionThree() {
        val databaseName = "promptly-migration-2-3.db"
        helper.createDatabase(databaseName, 2).close()

        helper.runMigrationsAndValidate(
            databaseName,
            3,
            true,
            PromptlyDatabase.MIGRATION_2_3,
        ).use { database ->
            database.query("SELECT COUNT(*) FROM conversations").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 0)
            }
            database.query("SELECT COUNT(*) FROM messages").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 0)
            }
            database.query("SELECT COUNT(*) FROM attachments").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 0)
            }
        }
    }

    @Test
    fun migratesVersionFiveToVersionSixAddingImageSettings() {
        val databaseName = "promptly-migration-5-6.db"
        helper.createDatabase(databaseName, 5).apply {
            execSQL(
                """
                INSERT INTO conversations
                (id, title, providerId, accountId, modelId, createdAt, updatedAt,
                 hasChatTurns, hasImageTurns, webSearchEnabled)
                VALUES ('conversation-1', 'Image chat', 'openai', NULL, 'gpt-image-test',
                        1, 1, 0, 1, NULL)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            6,
            true,
            PromptlyDatabase.MIGRATION_5_6,
        ).use { database ->
            database.query(
                "SELECT imageAspect, imageResolution, imageQuality FROM conversations WHERE id = 'conversation-1'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertNull(cursor.getString(0))
                assertNull(cursor.getString(1))
                assertNull(cursor.getString(2))
            }
        }
    }

    @Test
    fun migratesVersionSixToVersionSevenAddingAttachmentSourceLabel() {
        val databaseName = "promptly-migration-6-7.db"
        helper.createDatabase(databaseName, 6).close()

        helper.runMigrationsAndValidate(
            databaseName,
            7,
            true,
            PromptlyDatabase.MIGRATION_6_7,
        ).use { database ->
            database.query("SELECT sourceLabel FROM attachments").use { cursor ->
                assertTrue(!cursor.moveToFirst())
            }
        }
    }

    @Test
    fun migratesVersionTenToVersionElevenAddingUsageAndPricing() {
        val databaseName = "promptly-migration-10-11.db"
        helper.createDatabase(databaseName, 10).close()

        helper.runMigrationsAndValidate(
            databaseName,
            11,
            true,
            PromptlyDatabase.MIGRATION_10_11,
        ).use { database ->
            database.query(
                "SELECT inputTokens, outputTokens, elapsedMs, costUsd FROM messages LIMIT 1",
            ).use { cursor ->
                assertTrue(!cursor.moveToFirst())
            }
            database.query(
                "SELECT inputCostPerMillionUsd, outputCostPerMillionUsd FROM models LIMIT 1",
            ).use { cursor ->
                assertTrue(!cursor.moveToFirst())
            }
        }
    }

    @Test
    fun migratesVersionNineToVersionTenAddingPinnedConversation() {
        val databaseName = "promptly-migration-9-10.db"
        helper.createDatabase(databaseName, 9).apply {
            execSQL(
                """
                INSERT INTO conversations
                (id, title, providerId, accountId, modelId, createdAt, updatedAt,
                 hasChatTurns, hasImageTurns, webSearchEnabled,
                 imageAspect, imageResolution, imageQuality)
                VALUES ('conversation-1', 'Old chat', 'mock', NULL, 'mock-fast',
                        1, 1, 1, 0, NULL, NULL, NULL, NULL)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            10,
            true,
            PromptlyDatabase.MIGRATION_9_10,
        ).use { database ->
            database.query(
                "SELECT pinned FROM conversations WHERE id = 'conversation-1'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 0)
            }
        }
    }

    @Test
    fun migratesVersionEightToVersionNineAddingCostMatrix() {
        val databaseName = "promptly-migration-8-9.db"
        helper.createDatabase(databaseName, 8).close()

        helper.runMigrationsAndValidate(
            databaseName,
            9,
            true,
            PromptlyDatabase.MIGRATION_8_9,
        ).use { database ->
            database.query("SELECT costMatrix FROM image_models").use { cursor ->
                assertTrue(!cursor.moveToFirst())
            }
        }
    }

    @Test
    fun migratesVersionSevenToVersionEightAddingImageModelsTable() {
        val databaseName = "promptly-migration-7-8.db"
        helper.createDatabase(databaseName, 7).close()

        helper.runMigrationsAndValidate(
            databaseName,
            8,
            true,
            PromptlyDatabase.MIGRATION_7_8,
        ).use { database ->
            database.query("SELECT COUNT(*) FROM image_models").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 0)
            }
            database.query("PRAGMA table_info(image_models)").use { cursor ->
                val columns = buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                    }
                }
                assertTrue("providerId" in columns)
                assertTrue("minReferenceImages" in columns)
                assertTrue("costs" in columns)
                assertTrue("sizeMultipliers" in columns)
            }
        }
    }

    @Test
    fun migratesVersionOneToVersionTwo() {        val databaseName = "promptly-migration-test.db"
        helper.createDatabase(databaseName, 1).apply {
            execSQL(
                """
                INSERT INTO accounts
                (id, providerId, label, authMethod, status, createdAt, lastValidatedAt)
                VALUES ('account-1', 'mock', 'Work', 'API_KEY', 'CONNECTED', 1, 1)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO models
                (providerId, modelId, displayName, description, contextWindow,
                 maxOutputTokens, inputModalities, capabilities, fetchedAt)
                VALUES ('mock', 'mock-fast', 'Mock Fast', NULL, 32000, 4000,
                        'TEXT', 'STREAMING=SUPPORTED', 1)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            2,
            true,
            PromptlyDatabase.MIGRATION_1_2,
        ).use { database ->
            database.query("SELECT effortValues, defaultEffort FROM models").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertNull(cursor.getString(0))
                assertNull(cursor.getString(1))
            }
            database.query("SELECT COUNT(*) FROM accounts").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getInt(0) == 1)
            }
        }
    }
}
