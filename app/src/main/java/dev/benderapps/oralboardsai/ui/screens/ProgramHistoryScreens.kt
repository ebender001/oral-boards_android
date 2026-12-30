package dev.benderapps.oralboardsai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.benderapps.oralboardsai.appContainer
import dev.benderapps.oralboardsai.data.LocalCasePerformance
import dev.benderapps.oralboardsai.data.ProgramCaseSummary
import dev.benderapps.oralboardsai.ui.components.MetricTile
import dev.benderapps.oralboardsai.ui.components.OutlinedOBCard
import dev.benderapps.oralboardsai.ui.components.StatusPill
import dev.benderapps.oralboardsai.ui.components.humanReadable
import dev.benderapps.oralboardsai.ui.theme.BrandBlue
import dev.benderapps.oralboardsai.ui.theme.CriticalRed
import dev.benderapps.oralboardsai.ui.theme.SuccessGreen
import dev.benderapps.oralboardsai.ui.theme.oralBoards
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// A resident's history comes from the server each time and is never stored here.

/** Fetches with [load], showing a spinner or the server's message with a retry. */
@Composable
private fun <T> Loaded(key: Any, modifier: Modifier, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var value by remember(key) { mutableStateOf<T?>(null) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }

    LaunchedEffect(key, attempt) {
        error = null
        try {
            value = load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Couldn't reach the server."
        }
    }

    val loaded = value
    val failure = error
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        when {
            loaded != null -> content(loaded)
            failure != null -> Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(failure, textAlign = TextAlign.Center)
                Button(onClick = { attempt++ }) { Text("Try again") }
            }
            else -> CircularProgressIndicator(modifier = Modifier.padding(48.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramProgressScreen(onBack: () -> Unit, onOpenCase: (String) -> Unit) {
    val service = LocalContext.current.appContainer.programExamService
    Scaffold(
        containerColor = MaterialTheme.oralBoards.grouped,
        topBar = { SimpleTopBar("Your Progress", onBack) },
    ) { innerPadding ->
        Loaded(Unit, Modifier.padding(innerPadding), { service.history() }) { cases ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ProgramOverviewCard(cases)
                if (cases.isNotEmpty()) ProgramCasesCard(cases, onOpenCase)
            }
        }
    }
}

@Composable
private fun ProgramOverviewCard(cases: List<ProgramCaseSummary>) {
    val passRate = if (cases.isEmpty()) "--" else
        "${Math.round(cases.count { it.passed } * 100.0 / cases.size)}%"
    OutlinedOBCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Performance Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("${cases.size}", "Total cases", BrandBlue, Modifier.weight(1f))
                MetricTile(passRate, "Pass rate", SuccessGreen, Modifier.weight(1f))
            }
            if (cases.isEmpty()) Text("Finished cases appear here.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ProgramCasesCard(cases: List<ProgramCaseSummary>, onOpenCase: (String) -> Unit) {
    OutlinedOBCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Recent Cases", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            cases.forEachIndexed { index, case ->
                Column(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenCase(case.sessionId) }.padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(case.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOf(formatDate(case.date), humanReadable(case.domain))
                            .filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(if (case.passed) "Passed" else "Failed", if (case.passed) SuccessGreen else CriticalRed)
                        StatusPill("${case.criticalFailures} critical", CriticalRed)
                    }
                }
                if (index != cases.lastIndex) HorizontalDivider()
            }
        }
    }
}

private fun formatDate(iso: String): String = runCatching {
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(Instant.parse(iso).toEpochMilli()))
}.getOrDefault("")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramCaseReviewScreen(sessionId: String, onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val service = container.programExamService
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.oralBoards.grouped,
        topBar = { SimpleTopBar("Case Review", onBack) },
    ) { innerPadding ->
        Loaded(sessionId, Modifier.padding(innerPadding), { service.debrief(sessionId) }) { debrief ->
            var shared by remember { mutableStateOf(debrief.shared) }
            var shareError by remember { mutableStateOf<String?>(null) }
            CaseReviewContent(remember(debrief) { LocalCasePerformance.from(debrief) }) {
                ShareWithProgramCard(shared, shareError) { wanted ->
                    shared = wanted
                    shareError = null
                    scope.launch {
                        try {
                            service.setShared(sessionId, wanted)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            shared = !wanted
                            shareError = e.message ?: "Sharing couldn't be changed. Try again."
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShareWithProgramCard(shared: Boolean, error: String? = null, onChange: (Boolean) -> Unit) {
    OutlinedOBCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Share with your program",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(checked = shared, onCheckedChange = onChange)
            }
            Text(
                "Your program director and invited faculty can read this debrief, including what you said or typed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
