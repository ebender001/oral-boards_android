package dev.benderapps.oralboardsai.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ProgramProfile(
    val email: String,
    val displayName: String?,
    val institutionName: String?,
    val specialtyId: String?,
    val specialtyName: String?,
    val isResident: Boolean,
    val isDirector: Boolean,
    val canManageCases: Boolean,
    val needsDirectorNotice: Boolean,
) {
    /** The account belongs to neither a resident, a director nor the administrator. */
    val isRemoved: Boolean
        get() = !isResident && !isDirector && !canManageCases

    companion object {
        fun from(json: JSONObject, displayName: String?) = ProgramProfile(
            email = json.optString("email"),
            displayName = displayName?.trim()?.takeIf { it.isNotEmpty() },
            institutionName = json.optJSONObject("institution")?.stringOrNull("name"),
            specialtyId = json.optJSONObject("specialty")?.stringOrNull("specialtyId"),
            specialtyName = json.optJSONObject("specialty")?.stringOrNull("displayName"),
            isResident = json.getBoolean("isResident"),
            isDirector = json.getBoolean("isDirector"),
            canManageCases = json.optBoolean("canManageCases"),
            needsDirectorNotice = json.optBoolean("needsDirectorNotice"),
        )
    }
}

sealed interface ProgramState {
    /** [message] explains a sign-out the user didn't ask for. */
    data class SignedOut(val message: String? = null) : ProgramState

    /** A token is stored; the profile is being fetched. */
    data object Loading : ProgramState

    /** A token is stored, but the profile couldn't be fetched. */
    data class Unavailable(val message: String) : ProgramState

    data class SignedIn(val profile: ProgramProfile) : ProgramState
}

/**
 * The resident's sign-in on the program backend. It shares nothing with the
 * individual user's data. Call from the main thread.
 */
class ProgramSession(private val tokens: ProgramTokenStore) {
    private var token: String? = tokens.read()

    private val _state = MutableStateFlow(
        when {
            token == null -> ProgramState.SignedOut()
            else -> cachedProfile()?.let { ProgramState.SignedIn(it) } ?: ProgramState.Loading
        }
    )
    val state: StateFlow<ProgramState> = _state.asStateFlow()

    private fun cachedProfile(): ProgramProfile? = tokens.readProfile()?.let {
        runCatching { ProgramProfile.from(JSONObject(it), tokens.readDisplayName()) }.getOrNull()
    }

    suspend fun signIn(email: String, password: String) {
        val response = ParseClient.post(
            path = "login",
            params = JSONObject()
                .put("username", email.trim().lowercase())
                .put("password", password),
            backend = ParseBackend.Program,
            headers = mapOf("X-Parse-Revocable-Session" to "1"),
        )
        val newToken = response.getString("sessionToken")
        tokens.write(newToken, response.stringOrNull("displayName"))
        token = newToken
        _state.value = ProgramState.Loading
        refresh()
    }

    /** Succeeds whether or not the address has an account. */
    suspend fun requestPasswordReset(email: String) {
        try {
            ParseClient.post(
                path = "requestPasswordReset",
                params = JSONObject().put("email", email.trim().lowercase()),
                backend = ParseBackend.Program,
            )
        } catch (e: ParseException) {
            if (e.code != ParseException.EMAIL_NOT_FOUND) throw e
        }
    }

    /** Fetches the profile again. Does nothing when signed out. */
    suspend fun refresh() {
        val current = token ?: return
        if (_state.value !is ProgramState.SignedIn) _state.value = ProgramState.Loading
        try {
            val json = call("getProfile")
            val profile = ProgramProfile.from(json, tokens.readDisplayName())
            // The user may have signed out while the request was in flight.
            if (token == current) {
                tokens.writeProfile(json.toString())
                _state.value = ProgramState.SignedIn(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (token == current && _state.value !is ProgramState.SignedIn) {
                _state.value = ProgramState.Unavailable(e.message ?: "Couldn't reach the server.")
            }
        }
    }

    suspend fun acceptDirectorNotice() {
        call("acceptDirectorNotice")
        refresh()
    }

    suspend fun signOut() {
        val current = token
        clear()
        if (current == null) return
        try {
            ParseClient.post("logout", JSONObject(), ParseBackend.Program, current)
        } catch (_: Exception) {
            // The token is already gone from this device.
        }
    }

    /**
     * Calls a program cloud function as the signed-in resident. An invalid
     * session (a director removed or moved the resident) signs out.
     */
    suspend fun call(name: String, params: JSONObject = JSONObject()): JSONObject =
        callResult(name, params) as? JSONObject ?: JSONObject()

    /** For functions that return a list. */
    suspend fun callList(name: String): JSONArray =
        callResult(name, JSONObject()) as? JSONArray
            ?: throw ParseException(ParseException.CONNECTION_FAILED, "Unexpected server response")

    private suspend fun callResult(name: String, params: JSONObject): Any? {
        val current = token
            ?: throw ParseException(ParseException.INVALID_SESSION_TOKEN, SESSION_ENDED)
        try {
            return ParseClient.callFunctionResult(name, params, ParseBackend.Program, current)
        } catch (e: ParseException) {
            if (e.code == ParseException.INVALID_SESSION_TOKEN && token == current) {
                clear(SESSION_ENDED)
            }
            throw e
        }
    }

    private fun clear(message: String? = null) {
        token = null
        tokens.clear()
        _state.value = ProgramState.SignedOut(message)
    }

    private companion object {
        const val SESSION_ENDED = "Your program session ended. Sign in again."
    }
}
