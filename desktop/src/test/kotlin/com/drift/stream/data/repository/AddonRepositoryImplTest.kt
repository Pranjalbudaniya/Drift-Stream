package com.drift.stream.data.repository

import com.drift.stream.data.local.db.DB_FILE_NAME
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.RoomTransactionRunner
import com.drift.stream.data.local.db.createDriftDatabase
import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.data.local.db.entity.ProfileEntity
import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.data.profile.ProfileRepositoryImpl
import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.Outcome
import com.drift.stream.testutil.FakeContentPrefsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AddonRepositoryImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun install_newAddonGetsPositionZeroAndClockTimestamp_secondGetsPositionOne() =
        withRepoEnv { env ->
            env.stubManifest("https://first.com/manifest.json", manifestJson("org.first", "First"))
            env.currentTime = 12_345L
            val outcome1 = env.repo.install("https://first.com/manifest.json")
            assertTrue(outcome1 is Outcome.Success)
            val addon1 = outcome1.value
            assertEquals("https://first.com/", addon1.transportUrl)
            assertEquals(0, addon1.position)
            assertTrue(addon1.enabled)
            assertEquals(AddonSource.LOCAL, addon1.source)
            assertEquals(12_345L, addon1.installedAt)

            env.stubManifest("https://second.com/manifest.json", manifestJson("org.second", "Second"))
            env.currentTime = 67_890L
            val outcome2 = env.repo.install("https://second.com")
            assertTrue(outcome2 is Outcome.Success)
            val addon2 = outcome2.value
            assertEquals(1, addon2.position)
            assertEquals(67_890L, addon2.installedAt)
        }

    @Test
    fun install_reinstallSameUrlKeepsEnabledPositionInstalledAtAndUpdatesManifest() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson("org.addon", "Initial Name", "1.0.0"))
            env.currentTime = 1_000L
            env.repo.install("https://addon.com/manifest.json")
            env.repo.setEnabled("https://addon.com/", false)

            env.stubManifest("https://addon.com/manifest.json", manifestJson("org.addon", "Updated Name", "2.0.0"))
            env.currentTime = 9_999L
            val outcome = env.repo.install("stremio://addon.com/")
            assertTrue(outcome is Outcome.Success)
            val addon = outcome.value
            assertEquals("https://addon.com/", addon.transportUrl)
            assertEquals(0, addon.position)
            assertFalse(addon.enabled)
            assertEquals(1_000L, addon.installedAt)
            assertEquals("Updated Name", addon.manifest.name)
            assertEquals("2.0.0", addon.manifest.version)
            assertEquals(
                1,
                env.repo
                    .observeAll()
                    .first()
                    .size,
            )
        }

    @Test
    fun install_invalidUrlReturnsInvalidUrlWithoutRemoteCall() =
        withRepoEnv { env ->
            val outcome = env.repo.install("not a valid url")
            assertEquals(Outcome.Failure(AppError.InvalidUrl), outcome)
            assertTrue(env.api.requestedUrls.isEmpty())
            assertTrue(
                env.repo
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun install_remoteFailurePassesThroughAndStoresNothing() =
        withRepoEnv { env ->
            env.api.nextHandler = { throw IOException("boom") }
            val outcome = env.repo.install("https://addon.com/manifest.json")
            assertEquals(Outcome.Failure(AppError.Network), outcome)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun install_manifestWithNoResourcesGivesParseAndStoresNothing() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson(hasResources = false))
            val outcome = env.repo.install("https://addon.com")
            assertEquals(Outcome.Failure(AppError.Parse), outcome)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun install_twoUrlsWithSameManifestIdAreTwoRows() =
        withRepoEnv { env ->
            val json = manifestJson("org.shared.id")
            env.stubManifest("https://config1.addon.com/manifest.json", json)
            env.stubManifest("https://config2.addon.com/manifest.json", json)

            env.repo.install("https://config1.addon.com")
            env.repo.install("https://config2.addon.com")

            val all = env.repo.observeAll().first()
            assertEquals(2, all.size)
            assertEquals(
                setOf("https://config1.addon.com/", "https://config2.addon.com/"),
                all.map { it.transportUrl }.toSet(),
            )
        }

    @Test
    fun remove_renumbersRemainingRowsDense() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.install("https://addon3.com")
            assertEquals(
                listOf(0, 1, 2),
                env.repo
                    .observeAll()
                    .first()
                    .map { it.position },
            )

            env.repo.remove("https://addon2.com")

            val remaining = env.repo.observeAll().first()
            assertEquals(listOf("https://addon1.com/", "https://addon3.com/"), remaining.map { it.transportUrl })
            assertEquals(listOf(0, 1), remaining.map { it.position })
        }

    @Test
    fun setEnabled_leavesPositionsUntouched() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")

            env.repo.setEnabled("https://addon1.com", false)

            val all = env.repo.observeAll().first()
            assertFalse(all[0].enabled)
            assertEquals(0, all[0].position)
            assertTrue(all[1].enabled)
            assertEquals(1, all[1].position)
        }

    @Test
    fun move_changesOrderAndPositionsRemainDense() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.install("https://addon3.com")

            env.repo.move("https://addon1.com", 2)

            val all = env.repo.observeAll().first()
            assertEquals(
                listOf("https://addon2.com/", "https://addon3.com/", "https://addon1.com/"),
                all.map { it.transportUrl },
            )
            assertEquals(listOf(0, 1, 2), all.map { it.position })
        }

    @Test
    fun observeEnabled_returnsOnlyEnabledAddonsInOrder() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.setEnabled("https://addon1.com", false)

            val list = env.repo.observeEnabled().first()
            assertEquals(1, list.size)
            assertEquals("https://addon2.com/", list.first().transportUrl)
        }

    @Test
    fun observeAll_skipsCorruptRowWithoutThrowing() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson("org.valid", "Valid") }
            env.repo.install("https://valid.com")

            env.db.addonDao().upsert(
                AddonEntity(
                    transportUrl = "https://corrupt.com/",
                    id = "corrupt",
                    name = "Corrupt",
                    version = "1.0",
                    manifestJson = "{ not valid json }}}",
                    enabled = true,
                    position = 1,
                    source = AddonSource.LOCAL,
                    installedAt = 2_000L,
                    profileId = 1L,
                ),
            )

            val list = env.repo.observeAll().first()
            assertEquals(1, list.size)
            assertEquals("https://valid.com/", list.first().transportUrl)
        }

    @Test
    fun refresh_unknownUrlGivesNotFound() =
        withRepoEnv { env ->
            val outcome = env.repo.refresh("https://unknown.com")
            assertEquals(Outcome.Failure(AppError.NotFound), outcome)
        }

    @Test
    fun refresh_existingUrlUpdatesManifest() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson("org.addon", "Initial", "1.0.0"))
            env.repo.install("https://addon.com")

            env.stubManifest("https://addon.com/manifest.json", manifestJson("org.addon", "Refreshed Name", "1.0.1"))
            val refreshOutcome = env.repo.refresh("https://addon.com")
            assertTrue(refreshOutcome is Outcome.Success)
            val refreshed = refreshOutcome.value
            assertEquals("Refreshed Name", refreshed.manifest.name)
            assertEquals("1.0.1", refreshed.manifest.version)
        }

    @Test
    fun AD1_installAndList_areScopedPerProfile() =
        withRepoEnv { env ->
            env.stubManifest("https://addon1.com/manifest.json", manifestJson("org.addon1", "Addon 1"))
            env.stubManifest("https://addon2.com/manifest.json", manifestJson("org.addon2", "Addon 2"))

            env.repo.install("https://addon1.com")
            val profile1Addons = env.repo.observeAll().first()
            assertEquals(1, profile1Addons.size)
            assertEquals("https://addon1.com/", profile1Addons[0].transportUrl)

            env.activeProfile.setActive(env.guestId)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()
                    .isEmpty(),
            )

            env.repo.install("https://addon2.com")
            val profile2Addons = env.repo.observeAll().first()
            assertEquals(1, profile2Addons.size)
            assertEquals("https://addon2.com/", profile2Addons[0].transportUrl)

            env.activeProfile.setActive(1L)
            val profile1Again = env.repo.observeAll().first()
            assertEquals(1, profile1Again.size)
            assertEquals("https://addon1.com/", profile1Again[0].transportUrl)
        }

    @Test
    fun AD2_remove_affectsOnlyTheActiveProfile_andRenumbersItsList() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.install("https://addon3.com")

            env.activeProfile.setActive(env.guestId)
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.remove("https://addon2.com")
            val profile2Remaining = env.repo.observeAll().first()
            assertEquals(1, profile2Remaining.size)
            assertEquals("https://addon1.com/", profile2Remaining[0].transportUrl)
            assertEquals(0, profile2Remaining[0].position)

            env.activeProfile.setActive(1L)
            assertEquals(
                listOf(0, 1, 2),
                env.repo
                    .observeAll()
                    .first()
                    .map { it.position },
            )

            env.repo.remove("https://addon2.com")
            val profile1Remaining = env.repo.observeAll().first()
            assertEquals(
                listOf("https://addon1.com/", "https://addon3.com/"),
                profile1Remaining.map { it.transportUrl },
            )
            assertEquals(listOf(0, 1), profile1Remaining.map { it.position })
        }

    @Test
    fun AD3_move_reordersOnlyOwnAddons() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")
            env.repo.install("https://addon3.com")

            env.activeProfile.setActive(env.guestId)
            env.repo.install("https://addon1.com")
            env.repo.install("https://addon2.com")

            env.activeProfile.setActive(1L)
            env.repo.move("https://addon1.com", 2)
            assertEquals(
                listOf("https://addon2.com/", "https://addon3.com/", "https://addon1.com/"),
                env.repo
                    .observeAll()
                    .first()
                    .map { it.transportUrl },
            )

            env.activeProfile.setActive(env.guestId)
            assertEquals(
                listOf("https://addon1.com/", "https://addon2.com/"),
                env.repo
                    .observeAll()
                    .first()
                    .map { it.transportUrl },
            )
        }

    @Test
    fun AD4_setEnabled_isPerProfile() =
        withRepoEnv { env ->
            env.api.nextHandler = { manifestJson() }
            env.repo.install("https://addon1.com")
            env.activeProfile.setActive(env.guestId)
            env.repo.install("https://addon1.com")

            env.activeProfile.setActive(1L)
            env.repo.setEnabled("https://addon1.com", false)
            assertFalse(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )

            env.activeProfile.setActive(env.guestId)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )
        }

    @Test
    fun SH1_sharedAddon_appearsForAnotherProfile_disabledByDefault() =
        withRepoEnv { env ->
            env.stubManifest("https://shared.com/manifest.json", manifestJson("org.shared", "Shared Addon"))
            env.repo.install("https://shared.com")
            assertEquals(Outcome.Success(Unit), env.repo.setShared("https://shared.com", true))

            env.activeProfile.setActive(env.guestId)
            val list = env.repo.observeAll().first()
            assertEquals(1, list.size)
            val shared = list[0]
            assertEquals("https://shared.com/", shared.transportUrl)
            assertFalse(shared.enabled)
            assertEquals(AddonOwner.Other(1L, "Me"), shared.owner)
        }

    @Test
    fun SH2_unsharedAddon_isNotVisibleToOthers() =
        withRepoEnv { env ->
            env.stubManifest("https://shared.com/manifest.json", manifestJson())
            env.repo.install("https://shared.com")
            env.repo.setShared("https://shared.com", true)

            env.activeProfile.setActive(env.guestId)
            assertEquals(
                1,
                env.repo
                    .observeAll()
                    .first()
                    .size,
            )

            env.activeProfile.setActive(1L)
            assertEquals(Outcome.Success(Unit), env.repo.setShared("https://shared.com", false))

            env.activeProfile.setActive(env.guestId)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun SH3_enabledSharedAddon_joinsEnabledList_afterOwnOnes() =
        withRepoEnv { env ->
            env.stubManifest("https://addon1.com/manifest.json", manifestJson("org.addon1", "Profile 1 Shared"))
            env.stubManifest("https://addon2.com/manifest.json", manifestJson("org.addon2", "Profile 2 Own"))

            env.repo.install("https://addon1.com")
            env.repo.setShared("https://addon1.com", true)

            env.activeProfile.setActive(env.guestId)
            env.repo.install("https://addon2.com")
            env.repo.setSharedEnabled(1L, "https://addon1.com", true)

            val enabledList = env.repo.observeEnabled().first()
            assertEquals(2, enabledList.size)
            assertEquals("https://addon2.com/", enabledList[0].transportUrl)
            assertEquals(AddonOwner.Own, enabledList[0].owner)
            assertEquals("https://addon1.com/", enabledList[1].transportUrl)
            assertEquals(AddonOwner.Other(1L, "Me"), enabledList[1].owner)
        }

    @Test
    fun SH4_ownAddonWithTheSameUrl_hidesTheSharedOne() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson("org.shared", "Addon"))
            env.repo.install("https://addon.com")
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            val beforeOwn = env.repo.observeAll().first()
            assertEquals(1, beforeOwn.size)
            assertEquals(AddonOwner.Other(1L, "Me"), beforeOwn[0].owner)
            assertEquals(0, env.repo.observeHiddenSharedCount().first())

            env.repo.install("https://addon.com")
            val afterOwn = env.repo.observeAll().first()
            assertEquals(1, afterOwn.size)
            assertEquals(AddonOwner.Own, afterOwn[0].owner)
            assertEquals(1, env.repo.observeHiddenSharedCount().first())
        }

    @Test
    fun SH5_unshare_deletesTheOthersPrefs() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson())
            env.repo.install("https://addon.com")
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            env.repo.setSharedEnabled(1L, "https://addon.com", true)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )

            env.activeProfile.setActive(1L)
            env.repo.setShared("https://addon.com", false)
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            assertFalse(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )
        }

    @Test
    fun SH6_ownerRemovesAddon_deletesTheOthersPrefs() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson())
            env.repo.install("https://addon.com")
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            env.repo.setSharedEnabled(1L, "https://addon.com", true)
            assertTrue(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )

            env.activeProfile.setActive(1L)
            env.repo.remove("https://addon.com")
            env.repo.install("https://addon.com")
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            assertFalse(
                env.repo
                    .observeAll()
                    .first()[0]
                    .enabled,
            )
        }

    @Test
    fun SH7_sharedByOthers_cannotBeRemovedOrMoved() =
        withRepoEnv { env ->
            env.stubManifest("https://addon.com/manifest.json", manifestJson())
            env.repo.install("https://addon.com")
            env.repo.setShared("https://addon.com", true)

            env.activeProfile.setActive(env.guestId)
            env.repo.remove("https://addon.com")
            env.repo.move("https://addon.com", 0)

            env.activeProfile.setActive(1L)
            val p1List = env.repo.observeAll().first()
            assertEquals(1, p1List.size)
            assertEquals("https://addon.com/", p1List[0].transportUrl)
        }

    @Test
    fun observeActive_excludesAdultAddonsOnlyWhenFamilyModeIsOn_andReactsLiveToFlag() =
        withRepoEnv { env ->
            env.stubManifest("https://normal.com/manifest.json", manifestJson("normal", "Normal Addon", adult = false))
            env.stubManifest("https://adult.com/manifest.json", manifestJson("adult", "Adult Addon", adult = true))
            env.repo.install("https://normal.com")
            env.repo.install("https://adult.com")

            env.contentPrefs.familyModeFlow.value = true
            val activeWhenOn = env.repo.observeActive().first()
            assertEquals(1, activeWhenOn.size)
            assertEquals("normal", activeWhenOn[0].manifest.id)

            env.contentPrefs.familyModeFlow.value = false
            val activeWhenOff = env.repo.observeActive().first()
            assertEquals(2, activeWhenOff.size)

            env.contentPrefs.familyModeFlow.value = true
            val activeWhenOnAgain = env.repo.observeActive().first()
            assertEquals(1, activeWhenOnAgain.size)
        }

    @Test
    fun AD5_observeActive_appliesFamilyModePerProfile() =
        withRepoEnv { env ->
            env.stubManifest("https://normal.com/manifest.json", manifestJson("org.normal", "Normal"))
            env.stubManifest("https://adult.com/manifest.json", manifestJson("org.adult", "Adult", adult = true))

            env.repo.install("https://normal.com")
            env.repo.install("https://adult.com")

            env.contentPrefs.setFamilyMode(false)
            assertEquals(
                2,
                env.repo
                    .observeActive()
                    .first()
                    .size,
            )

            env.contentPrefs.setFamilyMode(true)
            val filtered = env.repo.observeActive().first()
            assertEquals(1, filtered.size)
            assertEquals("https://normal.com/", filtered[0].transportUrl)
        }

    @Test
    fun setShared_unknownUrlGivesNotFound() =
        withRepoEnv { env ->
            assertEquals(Outcome.Failure(AppError.NotFound), env.repo.setShared("https://missing.com", true))
        }

    @Test
    fun fetchManifest_delegatesToRemoteDataSource() =
        withRepoEnv { env ->
            env.stubManifest("https://preview.com/manifest.json", manifestJson("org.preview", "Preview", "2.1.0"))
            val ok = env.repo.fetchManifest("https://preview.com")
            assertTrue(ok is Outcome.Success)
            assertEquals("Preview", ok.value.name)

            val bad = env.repo.fetchManifest("not a url")
            assertEquals(Outcome.Failure(AppError.InvalidUrl), bad)
        }

    private fun withRepoEnv(block: suspend TestScope.(RepoTestEnv) -> Unit) =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("addons").resolve(DB_FILE_NAME), dispatcher)
            val env = RepoTestEnv(db, dispatcher)
            try {
                env.seedProfiles()
                block(env)
            } finally {
                db.close()
            }
        }
}

private class RepoTestEnv(
    val db: DriftDatabase,
    dispatcher: CoroutineDispatcher,
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
    private val tx = RoomTransactionRunner(db)
    val api = RepoFakeAddonApi()
    val contentPrefs = FakeContentPrefsRepository()
    val activeProfile = ActiveProfileHolder(db.profileDao(), dispatcher)
    private val profiles = ProfileRepositoryImpl(db, tx, dispatcher, activeProfile) { currentTime }
    private val remoteDataSource = AddonRemoteDataSource(api, json, dispatcher)
    var currentTime = 1_000L
    var guestId: Long = 2L
        private set

    val repo =
        AddonRepositoryImpl(
            queryDelegate = AddonQueryDelegate(db, activeProfile, remoteDataSource, json, contentPrefs, dispatcher),
            transactionRunner = tx,
            clock = { currentTime },
        )

    suspend fun seedProfiles() {
        profiles.ensureOwnerProfile()
        guestId =
            db.profileDao().insert(
                ProfileEntity(
                    name = "Guest",
                    avatarColor = 1,
                    avatarEmoji = null,
                    isOwner = false,
                    needsSetup = false,
                    pinHash = null,
                    pinSalt = null,
                    pinIterations = null,
                    createdAt = 100L,
                    lastUsedAt = 100L,
                    sortOrder = 1,
                ),
            )
        activeProfile.setActive(1L)
    }

    fun stubManifest(
        requestUrl: String,
        body: JsonElement,
    ) {
        api.responses[requestUrl] = body
    }
}

private class RepoFakeAddonApi : AddonApi {
    val requestedUrls = mutableListOf<String>()
    val responses = mutableMapOf<String, JsonElement>()
    var nextHandler: ((String) -> JsonElement)? = null

    override suspend fun get(url: String): JsonElement {
        requestedUrls.add(url)
        return responses[url]
            ?: nextHandler?.invoke(url)
            ?: error("No stub response for $url")
    }
}

private fun manifestJson(
    id: String = "org.example.addon",
    name: String = "Example Addon",
    version: String = "1.0.0",
    hasResources: Boolean = true,
    adult: Boolean = false,
): JsonElement =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("version", version)
        putJsonArray("resources") {
            if (hasResources) add(JsonPrimitive("catalog"))
        }
        putJsonArray("types") { add(JsonPrimitive("movie")) }
        putJsonObject("behaviorHints") { put("adult", adult) }
    }
