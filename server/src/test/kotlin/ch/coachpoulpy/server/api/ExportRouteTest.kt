package ch.coachpoulpy.server.api

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SessionLogTranslator
import ch.coachpoulpy.core.engine.TimelineCompiler
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SessionChange
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogChange
import ch.coachpoulpy.core.model.SessionLogFormat
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionPlanFormat
import ch.coachpoulpy.core.model.SessionReadingsChange
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.SyncChange
import ch.coachpoulpy.core.model.SyncedLogEvent
import ch.coachpoulpy.core.model.SyncedPlan
import ch.coachpoulpy.core.model.SyncedReading
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.server.TestServer
import ch.coachpoulpy.server.accounts.SignUp
import ch.coachpoulpy.server.auth.SignInResult
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.http4k.core.Method.GET
import org.http4k.core.Method.POST
import org.http4k.core.Request
import org.http4k.core.Response
import org.http4k.core.Status.Companion.OK
import org.http4k.core.Status.Companion.UNAUTHORIZED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Export my data: one .zip with the account as JSON and each finished session as a .FIT file (#553). */
class ExportRouteTest {
    private val test = TestServer()
    private val ana = signedIn("ana@example.com")

    private fun signedIn(email: String): String {
        test.accounts.signUp(SignUp(email, "correct horse", "en", healthDataConsent = true))
        check(test.accounts.confirm(test.mailer.sent.last().text.substringAfter("#").substringBefore("\n")))
        return (test.signIns.signIn(email, "correct horse", "Phone") as SignInResult.Signed).tokens.accessToken
    }

    private fun push(vararg changes: String, token: String = ana) = test.http(
        Request(POST, "/api/v1/sync/push").header("Authorization", "Bearer $token").header("Content-Type", "application/json")
            .body("""{"changes":[${changes.joinToString(",")}]}"""),
    ).also { assertEquals(OK, it.status, it.bodyString()) }

    private fun export(token: String? = ana): Response = test.http(
        Request(GET, "/api/v1/me/export").let { if (token == null) it else it.header("Authorization", "Bearer $token") },
    )

    private val walk = Workout(
        WorkoutId("walk"), 1, "Walk", WorkoutFormat.CIRCUIT,
        listOf(Part(PartId("work"), PartKind.WORK, listOf(Step.ExerciseStep(StepId("walk"), ExerciseSlug("walk"), Prescription(listOf(SetPrescription(Target.Open))))))),
    )

    /** A walk on a treadmill as a phone syncs it (ADR 0035): the header with its plan, the log and two readings. */
    private fun run(id: String, minute: Int): Array<String> {
        val start = Instant.parse("2026-11-07T07:${minute}0:00Z")
        val plan = SessionPlan.of(walk, emptyMap())
        val translator = SessionLogTranslator(TimelineCompiler().compile(walk), plan)
        val log = listOf(
            SessionEvent.Started(start),
            SessionEvent.PhaseCompleted(start + 4.minutes, 0),
            SessionEvent.Finished(start + 4.minutes),
        ).flatMap { translator.translate(it, it.at - start) }
        val readings = listOf(1, 2).map { translator.reading(start + it.minutes, it.minutes, DeviceMetrics(speedKmh = 8.0, distanceMeters = 130.0 * it)).second }
        val (version, content) = SessionPlanFormat.encode(plan)
        val header = SessionChange(
            SessionId(id), SessionSource.DEVICE_ONLY, start, start + 5.minutes,
            plan = SyncedPlan(version, Json.parseToJsonElement(content).jsonObject),
        )
        val synced = log.mapIndexed { i, event ->
            val stored = SessionLogFormat.encode(event)
            SyncedLogEvent(i + 1L, stored.kind, stored.version, event.at, event.elapsed.inWholeMilliseconds, Json.parseToJsonElement(stored.payload).jsonObject)
        }
        val taken = readings.mapIndexed { i, r ->
            SyncedReading(i + 1L, r.at, r.elapsed.inWholeMilliseconds, r.occurrence?.value, r.metrics.speedKmh, distanceMeters = r.metrics.distanceMeters)
        }
        return listOf<SyncChange>(header, SessionLogChange(SessionId(id), synced), SessionReadingsChange(SessionId(id), taken))
            .map { Json.encodeToString(SyncChange.serializer(), it) }.toTypedArray()
    }

    private fun Response.entries(): Map<String, ByteArray> = ZipInputStream(body.stream).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() }
    }

    @Test
    fun theZipHoldsTheAccountAsJsonAndEachFinishedSessionAsAFitFile() {
        push(*run(FIRST, 1), *run(SECOND, 3))
        val response = export()
        assertEquals(OK, response.status)
        assertEquals("application/zip", response.header("Content-Type"))
        assertTrue(response.header("Content-Disposition")!!.contains(".zip"))
        val entries = response.entries()
        val json = Json.parseToJsonElement(entries.getValue("coach-poulpy.json").decodeToString()).jsonObject
        assertEquals("coach-poulpy-export", json.getValue("format").jsonPrimitive.content)
        assertEquals(2, json.getValue("changes").jsonArray.count { it.jsonObject.getValue("type").jsonPrimitive.content == "session" })
        val fits = entries.filterKeys { it.startsWith("sessions/") }
        assertEquals(setOf("sessions/coach-poulpy-2026-11-07-0710.fit", "sessions/coach-poulpy-2026-11-07-0730.fit"), fits.keys)
        fits.values.forEach { assertEquals(".FIT", it.copyOfRange(8, 12).decodeToString()) }
    }

    @Test
    fun aSessionWithOnlyPhaseEventsIsInTheJsonButHasNoFitFile() {
        push(
            """{"type":"session","id":"$FIRST","source":"DEVICE_ONLY","startedAt":"2026-11-07T07:10:00Z","endedAt":"2026-11-07T07:15:00Z"}""",
            """{"type":"session-events","sessionId":"$FIRST","events":[""" +
                """{"seq":1,"at":"2026-11-07T07:10:00Z","payload":{"type":"started","at":"2026-11-07T07:10:00Z"}},""" +
                """{"seq":2,"at":"2026-11-07T07:15:00Z","payload":{"type":"finished","at":"2026-11-07T07:15:00Z"}}]}""",
        )
        val entries = export().entries()
        val json = Json.parseToJsonElement(entries.getValue("coach-poulpy.json").decodeToString()).jsonObject
        assertEquals(1, json.getValue("changes").jsonArray.count { it.jsonObject.getValue("type").jsonPrimitive.content == "session" })
        assertEquals(emptySet(), entries.keys.filter { it.startsWith("sessions/") }.toSet())
    }

    @Test
    fun aDeletedSessionIsNotExported() {
        push(*run(FIRST, 1), """{"type":"session-deleted","sessionId":"$FIRST","deletedAt":"2026-11-07T09:00:00Z"}""")
        assertEquals(emptySet(), export().entries().keys.filter { it.startsWith("sessions/") }.toSet())
    }

    @Test
    fun anotherAccountsSessionsStayOut() {
        push(*run(FIRST, 1))
        val ben = signedIn("ben@example.com")
        assertEquals(emptySet(), export(ben).entries().keys.filter { it.startsWith("sessions/") }.toSet())
    }

    @Test
    fun exportingNeedsASignIn() {
        assertEquals(UNAUTHORIZED, export(token = null).status)
    }

    private companion object {
        const val FIRST = "0190d4d2-0000-7000-8000-0000000000a1"
        const val SECOND = "0190d4d2-0000-7000-8000-0000000000a2"
    }
}
