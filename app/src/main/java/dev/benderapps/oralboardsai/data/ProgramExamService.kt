package dev.benderapps.oralboardsai.data

import android.util.Base64
import org.json.JSONObject

/** One finished case in a resident's history. */
data class ProgramCaseSummary(
    val sessionId: String,
    val date: String,
    val title: String,
    val domain: String,
    val criticalFailures: Int,
    val passed: Boolean,
)

/**
 * The exam on the program backend. The server sets the specialty and exam
 * settings, decides when a case ends, and keeps the history. Call from the main
 * thread.
 */
class ProgramExamService(
    private val session: ProgramSession,
    private val preferences: AppPreferences,
) {
    /** The topics with cases in the resident's specialty. */
    suspend fun topics(): List<String> = session.callList("listMyDomains").toStringList()

    suspend fun startCase(topic: String?): StartCaseResponse {
        val params = JSONObject().put("clientInstanceId", preferences.programClientInstanceId)
        topic?.let { params.put("caseDomain", it) }
        return StartCaseResponse.from(session.call("startOralCase", params))
    }

    suspend fun submitResponse(sessionId: String, response: String): SubmitResponseResult =
        SubmitResponseResult.from(
            session.call(
                "submitOralResponse",
                JSONObject().put("sessionId", sessionId).put("responseText", response),
            )
        )

    suspend fun abortCase(sessionId: String) {
        session.call("abortOralCase", JSONObject().put("sessionId", sessionId))
    }

    /** MP3 of the session's current question, with the case stem before the first answer. */
    suspend fun speakExaminer(sessionId: String): ByteArray {
        val result = session.call(
            "speakExaminer",
            JSONObject()
                .put("sessionId", sessionId)
                .put("voice", preferences.programExaminerVoice.raw),
        )
        return Base64.decode(result.getString("audioBase64"), Base64.DEFAULT)
    }

    suspend fun debrief(sessionId: String): OralCaseDebriefResponse =
        OralCaseDebriefResponse.from(
            session.call("downloadOralCaseDebrief", JSONObject().put("sessionId", sessionId))
        )

    suspend fun setShared(sessionId: String, shared: Boolean) {
        session.call("setDebriefShare", JSONObject().put("sessionId", sessionId).put("shared", shared))
    }

    /** Finished cases, newest first. */
    suspend fun history(): List<ProgramCaseSummary> =
        session.callList("listMyCases").toObjectList { c ->
            ProgramCaseSummary(
                sessionId = c.getString("sessionId"),
                date = c.optString("date"),
                title = c.optString("title"),
                domain = c.optString("domain"),
                criticalFailures = c.optJSONArray("majorErrors")?.length() ?: 0,
                passed = c.optBoolean("passed"),
            )
        }
}
