package com.agorevski.haymaker.data

import com.agorevski.haymaker.motion.CalibrationProfile
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProfileRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun repo(dir: File = tmp.root) = ProfileRepository(dir, autosaveDelayMs = 10_000)

    @Test fun createdProfilesAndActiveIdSurviveReload() {
        val r = repo()
        val a = r.create("alice")
        val b = r.create("bob", archetypeId = "brawler", makeActive = false)
        assertEquals(a.id, r.activeProfile()?.id)
        r.setActive(b.id)

        val reloaded = repo()
        assertEquals(listOf("alice", "bob"), reloaded.profiles().map { it.name })
        assertEquals(b.id, reloaded.activeProfile()?.id)
        assertEquals("brawler", reloaded.activeProfile()?.archetypeId)
    }

    @Test fun oldSettingsGetRaisedDetectionThresholdsOnce() {
        val r = repo()
        val p = r.create("p")
        // Version-1 save: no settingsVersion field, MediaPipe default thresholds.
        r.writeSection(p.id, ProfileRepository.SECTION_SETTINGS, buildJsonObject {
            put("minDetectionConfidence", 0.5f); put("minPresenceConfidence", 0.5f); put("minTrackingConfidence", 0.5f); put("haptics", false)
        })
        val s = SettingsStore(r).settings.value
        assertEquals(0.6f, s.minDetectionConfidence, 0f)
        assertEquals(0.6f, s.minPresenceConfidence, 0f)
        assertEquals(0.5f, s.minTrackingConfidence, 0f)
        assertFalse(s.haptics)
        // Current-version saves are taken as-is (a deliberate lower value is kept).
        val store = SettingsStore(r)
        store.update { it.copy(minDetectionConfidence = 0.4f) }
        r.flush()
        assertEquals(0.4f, SettingsStore(repo()).settings.value.minDetectionConfidence, 0f)
    }

    @Test fun namesAreSanitized() {
        val r = repo()
        assertEquals("PLAYER", r.create("   ").name)
        assertEquals(ProfileRepository.MAX_NAME_LENGTH, r.create("x".repeat(40)).name.length)
    }

    @Test fun sectionsAreIndependentAndPersist() {
        val r = repo()
        val p = r.create("p")
        r.writeSection(p.id, "a", JsonPrimitive(1))
        r.writeSection(p.id, "b", buildJsonObject { put("k", "v") })
        r.writeSection(p.id, "a", JsonPrimitive(2))
        val re = repo()
        assertEquals(JsonPrimitive(2), re.readSection(p.id, "a"))
        assertEquals("""{"k":"v"}""", re.readSection(p.id, "b").toString())
    }

    @Test fun rawSectionsRoundTripJsonAndNonJson() {
        val r = repo()
        val p = r.create("p")
        r.writeSectionRaw(p.id, ProfileRepository.SECTION_GAME, """{"career":{"wins":3}}""")
        r.writeSectionRaw(p.id, "blob", "not json {")
        assertEquals("""{"career":{"wins":3}}""", repo().readSectionRaw(p.id, ProfileRepository.SECTION_GAME))
        assertEquals("not json {", repo().readSectionRaw(p.id, "blob"))
    }

    @Test fun autosaveIsVisibleImmediatelyAndPersistedOnFlush() {
        val r = repo()
        val p = r.create("p")
        r.autosave(p.id, "s", JsonPrimitive("one"))
        r.autosave(p.id, "s", JsonPrimitive("two"))
        assertEquals(JsonPrimitive("two"), r.readSection(p.id, "s"))
        assertNull(repo().readSection(p.id, "s"))
        r.flush()
        assertEquals(JsonPrimitive("two"), repo().readSection(p.id, "s"))
    }

    @Test fun deleteRemovesFilesAndReassignsActive() {
        val r = repo()
        val a = r.create("a")
        val b = r.create("b", makeActive = false)
        r.writeSection(a.id, "x", JsonPrimitive(1))
        r.delete(a.id)
        assertEquals(b.id, r.activeProfile()?.id)
        assertFalse(tmp.root.listFiles()!!.any { it.name.contains(a.id) })
        r.delete(b.id)
        assertNull(r.activeProfile())
    }

    @Test fun corruptPrimaryFallsBackToBackup() {
        val r = repo()
        val p = r.create("p")
        r.writeSection(p.id, "v", JsonPrimitive(1))
        r.writeSection(p.id, "v", JsonPrimitive(2)) // previous version now in .bak
        File(tmp.root, "profile_${p.id}.json").writeText("{\"trunc")
        File(tmp.root, "index.json").writeText("garbage")
        val re = repo()
        assertEquals(p.id, re.activeProfile()?.id) // index restored from .bak
        assertEquals(JsonPrimitive(1), re.readSection(p.id, "v"))
    }

    @Test fun indexAndBackupBothCorruptRebuildsFromProfileFiles() {
        val r = repo()
        val p = r.create("alice")
        r.writeSection(p.id, ProfileRepository.SECTION_GAME, buildJsonObject { put("name", "ALICE"); put("archetypeId", "veteran") })
        r.writeSection(p.id, "v", JsonPrimitive(7))
        File(tmp.root, "index.json").writeText("garbage")
        File(tmp.root, "index.json.bak").writeText("{\"profiles\":[")
        val re = repo()
        assertEquals(p.id, re.activeProfile()?.id)
        assertEquals("ALICE", re.activeProfile()?.name)
        assertEquals("veteran", re.activeProfile()?.archetypeId)
        assertEquals(JsonPrimitive(7), re.readSection(p.id, "v"))
        assertEquals(p.id, repo().activeProfile()?.id) // rebuilt index was persisted
    }

    @Test fun leftoverTempFileFromCrashIsIgnored() {
        val r = repo()
        val p = r.create("p")
        r.writeSection(p.id, "v", JsonPrimitive(1))
        File(tmp.root, "profile_${p.id}.json.tmp").writeText("{\"v\":99") // crash mid-write
        assertEquals(JsonPrimitive(1), repo().readSection(p.id, "v"))
        r.writeSection(p.id, "v", JsonPrimitive(3))
        assertEquals(JsonPrimitive(3), repo().readSection(p.id, "v"))
    }

    @Test fun calibrationRoundTrip() {
        val r = repo()
        val p = r.create("p")
        val cal = CalibrationProfile(shoulderWidth = 0.21f, leftArmLength = 0.33f, calibrated = true)
        CalibrationCodec.save(r, p.id, cal)
        assertEquals(cal, CalibrationCodec.load(repo(), p.id))
    }

    @Test fun settingsStoreFollowsActiveProfile() {
        val r = repo()
        val a = r.create("a")
        val store = SettingsStore(r)
        store.update { it.copy(haptics = false, modelQuality = ModelQuality.LITE) }
        r.flush()
        r.create("b") // becomes active, default settings
        store.reload()
        assertTrue(store.settings.value.haptics)
        r.setActive(a.id)
        store.reload()
        assertEquals(ModelQuality.LITE, store.settings.value.modelQuality)
        assertFalse(store.settings.value.haptics)
    }
}
