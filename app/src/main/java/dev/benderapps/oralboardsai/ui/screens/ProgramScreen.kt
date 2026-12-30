package dev.benderapps.oralboardsai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.benderapps.oralboardsai.appContainer
import dev.benderapps.oralboardsai.data.ProgramProfile
import dev.benderapps.oralboardsai.data.ProgramSession
import dev.benderapps.oralboardsai.data.ProgramState
import dev.benderapps.oralboardsai.ui.components.OBCard
import dev.benderapps.oralboardsai.ui.theme.BrandBlue
import kotlinx.coroutines.launch

// Nothing on these screens may show a price, a website link or "buy on the web" wording.

/** The home screen's way into program mode. */
@Composable
fun ProgramEntry(state: ProgramState, onClick: () -> Unit, fontFamily: FontFamily? = FontFamily.Serif) {
    val signedIn = state !is ProgramState.SignedOut
    HomeCard(
        icon = Icons.Rounded.School,
        title = if (signedIn) "Your Program" else "Program Sign-In",
        subtitle = if (signedIn) {
            (state as? ProgramState.SignedIn)?.profile?.let { it.displayName ?: it.email } ?: "Signed in"
        } else {
            "For residents whose program has enrolled them."
        },
        onClick = onClick,
        fontFamily = fontFamily,
    )
}

@Composable
fun ProgramScreen(onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val session = container.programSession
    val state by session.state.collectAsState()
    val subscription by container.subscriptionManager.state.collectAsState()

    // Picks up a director's changes each time the screen is opened.
    LaunchedEffect(Unit) { session.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }

        when (val current = state) {
            is ProgramState.SignedOut -> SignInForm(session, current.message)
            ProgramState.Loading -> CircularProgressIndicator()
            is ProgramState.Unavailable -> Unavailable(session, current.message)
            is ProgramState.SignedIn -> Account(session, current.profile, subscription.isPro)
        }
    }
}

/** The icon and heading above a screen's cards. */
@Composable
private fun Header(title: String, subtitle: String? = null, icon: ImageVector = Icons.Rounded.School) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconCircle(icon, size = 50)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IconCircle(icon: ImageVector, size: Int) {
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(BrandBlue.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size((size / 2).dp))
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    OBCard(cornerRadius = 20.dp, padding = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

/** A card holding a short explanation beside an icon. */
@Composable
private fun NoteCard(icon: ImageVector, text: String) {
    OBCard(cornerRadius = 20.dp, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCircle(icon, size = 38)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

// Requests below run in the app's scope: signing in or out replaces the form or
// button that started them, which would cancel a scope it owned.
@Composable
private fun SignInForm(session: ProgramSession, notice: String?) {
    val scope = LocalContext.current.appContainer.scope
    var email by rememberSaveable { mutableStateOf("") }
    // Deliberately not saveable: the password is never written to disk.
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        info = null
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                error = e.message ?: "Something went wrong. Try again."
            } finally {
                busy = false
            }
        }
    }

    fun signIn() {
        if (email.isBlank() || password.isEmpty()) {
            error = "Enter your email and password."
        } else {
            run { session.signIn(email, password) }
        }
    }

    Header("Program Sign-In", "For residents whose program has enrolled them.")
    notice?.let { ErrorText(it) }

    Card {
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.EmailAddress },
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { signIn() }),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
        )

        error?.let { ErrorText(it) }
        info?.let { Body(it) }

        Button(onClick = ::signIn, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (busy) "Please wait…" else "Sign in")
        }
        TextButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            enabled = !busy,
            onClick = {
                if (email.isBlank()) {
                    error = "Enter your email, then tap Forgot password."
                } else {
                    run {
                        session.requestPasswordReset(email)
                        info = "If that email has a program account, we've sent it a message " +
                            "for setting a new password."
                    }
                }
            },
        ) { Text("Forgot password?") }
    }
}

@Composable
private fun Unavailable(session: ProgramSession, message: String) {
    val scope = LocalContext.current.appContainer.scope
    Header("Your Program")
    Card {
        Body("Couldn't load your account.")
        ErrorText(message)
        Button(
            onClick = { scope.launch { session.refresh() } },
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text("Try again") }
    }
    SignOutButton(session)
}

@Composable
private fun Account(session: ProgramSession, profile: ProgramProfile, isPro: Boolean) {
    when {
        profile.isDirector -> {
            Header("Program Account", profile.email)
            NoteCard(Icons.Rounded.Info, "Program directors and faculty use the website.")
        }
        profile.isRemoved -> {
            Header("Program Account", profile.email)
            NoteCard(Icons.Rounded.Info, "This account has been removed from its program.")
        }
        profile.needsDirectorNotice -> DirectorNotice(session)
        else -> {
            Header("Your Program", "Access provided by your institution")
            Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconCircle(Icons.Rounded.Person, size = 38)
                    Column {
                        Text(
                            profile.displayName ?: "Signed in",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            profile.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider()
                ProgramDetail("Institution", profile.institutionName?.takeIf { it.isNotEmpty() } ?: "Not set")
                ProgramDetail("Specialty", profile.specialtyName ?: "Not set")
                if (profile.specialtyName == null) {
                    ErrorText("Your account has no specialty yet. Contact your program.")
                }
            }
            NoteCard(Icons.Rounded.Visibility, "Your program director and invited faculty can see your results.")
        }
    }
    if (isPro) {
        NoteCard(
            Icons.Rounded.Info,
            "You also have a personal subscription. To manage or cancel it, open " +
                "Google Play, then Payments & subscriptions.",
        )
    }
    SignOutButton(session)
}

// The wording matches the website (web/index.html, noticeView).
@Composable
private fun DirectorNotice(session: ProgramSession) {
    val scope = LocalContext.current.appContainer.scope
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Header("Before your first case", icon = Icons.Rounded.Visibility)
    Card {
        Text(
            "What your program director can see",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Body("Faculty your director invites to review the program see the same things.")
        Body(
            "For each case you complete: your name, the case, the date, whether you passed, " +
                "how many key points you covered, and any major errors."
        )
        Body(
            "The dashboard does not show what you said or typed, unless you choose to share " +
                "a case's debrief."
        )
        Body("Cases you leave unfinished are not shown.")
        error?.let { ErrorText(it) }
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        session.acceptDirectorNotice()
                    } catch (e: Exception) {
                        error = e.message
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text("I understand") }
    }
}

@Composable
private fun SignOutButton(session: ProgramSession) {
    val scope = LocalContext.current.appContainer.scope
    OutlinedButton(
        onClick = { scope.launch { session.signOut() } },
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) { Text("Sign out") }
}
