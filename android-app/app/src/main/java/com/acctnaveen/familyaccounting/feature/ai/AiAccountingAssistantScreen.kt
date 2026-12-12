package com.acctnaveen.familyaccounting.feature.ai

import android.content.pm.PackageInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.launch

@Composable
fun AiAccountingAssistantScreen() {
    val context = LocalContext.current
    val secureStore = remember(context) { AiAgentSecureStore(context.applicationContext) }
    val client = remember(secureStore) { AiAgentClient(secureStore) }
    val scope = rememberCoroutineScope()
    val restoredState = remember(secureStore) {
        runCatching { JSONObject(secureStore.loadConversationState()) }.getOrNull()
    }
    val messages = remember {
        mutableStateListOf<AiAgentMessage>().apply {
            val saved = restoredState?.optJSONArray("messages") ?: JSONArray()
            for (index in 0 until minOf(saved.length(), 24)) {
                val item = saved.optJSONObject(index) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(AiAgentMessage(role, content))
                }
            }
        }
    }
    var endpoint by remember { mutableStateOf(secureStore.endpoint().orEmpty()) }
    var token by remember { mutableStateOf(secureStore.token().orEmpty()) }
    var input by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(secureStore.isConfigured()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf(restoredState?.optString("summary").orEmpty()) }
    val auditPackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                @Suppress("DEPRECATION")
                val version = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toString() else info.versionCode.toString()
                val archive = AiAuditPackExporter.create(
                    appVersion = version,
                    databaseVersion = 30,
                    summary = summary,
                    messages = messages.toList()
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(archive) }
                    ?: error("Unable to create the audit archive.")
            }.onFailure { error = it.message ?: "Audit pack export failed." }
        }
    }

    androidx.compose.runtime.LaunchedEffect(messages.size, summary) {
        val state = JSONObject().apply {
            put("summary", summary.take(8_000))
            put("messages", JSONArray().apply {
                messages.takeLast(24).forEach { item ->
                    put(JSONObject().put("role", item.role).put("content", item.content))
                }
            })
        }
        runCatching { secureStore.saveConversationState(state.toString()) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI Accounting Assistant", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Ask about SMS drafts, vouchers, ledgers, reconciliation and reports. AI suggestions never post or change accounting entries.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    if (configured) "Gateway configured on this device" else "Gateway setup required",
                    color = if (configured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        }

        if (!configured) {
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Secure AI gateway URL (HTTPS)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("One-time owner enrollment secret") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Button(
                onClick = {
                    error = ""
                    busy = true
                    scope.launch {
                        try {
                            client.enroll(endpoint, token)
                            configured = true
                            token = ""
                        } catch (failure: Exception) {
                            error = failure.message ?: "Device enrollment failed."
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = endpoint.isNotBlank() && token.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) CircularProgressIndicator() else Text("Securely enroll this device")
            }
            Text(
                "Use the owner-controlled one-time enrollment secret only during setup. The app stores the returned unique device credential encrypted; the enrollment secret is not saved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            OutlinedButton(onClick = {
                secureStore.clear()
                configured = false
                endpoint = ""
                token = ""
                messages.clear()
                summary = ""
            }) { Text("Disconnect and clear device credential") }
        }

        if (messages.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(if (item.role == "user") "You" else "AI Assistant", style = MaterialTheme.typography.labelMedium)
                            Text(item.content, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else {
            Text(
                "Examples: Why is this bank balance different from books? Explain this SMS. How should I classify an EMI?",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }
        OutlinedButton(
            onClick = { auditPackLauncher.launch("Family-Accounting-AI-Audit-Pack.zip") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Export redacted AI Audit Pack (ZIP)") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                label = { Text("Ask your accounting question") },
                enabled = configured && !busy,
                maxLines = 4
            )
            Button(
                onClick = {
                    val question = input.trim()
                    if (question.isNotEmpty() && !busy) {
                        input = ""
                        messages.add(AiAgentMessage("user", question))
                        busy = true
                        error = ""
                        scope.launch {
                            try {
                                val packageInfo: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                                @Suppress("DEPRECATION")
                                val version = if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode.toString() else packageInfo.versionCode.toString()
                                val answer = client.ask(
                                    message = question,
                                    recentMessages = messages.dropLast(1).takeLast(12),
                                    conversationSummary = summary,
                                    appVersion = version,
                                    databaseVersion = 30
                                )
                                messages.add(AiAgentMessage("assistant", answer))
                                // Keep the on-device request window bounded. A proper model-generated
                                // durable summary/rollover is added by the server/client follow-up.
                                val compacted = AiConversationCompactor.compact(summary, messages.toList())
                                if (compacted.recentMessages.size != messages.size) {
                                    summary = compacted.summary
                                    messages.clear()
                                    messages.addAll(compacted.recentMessages)
                                }
                            } catch (failure: Exception) {
                                error = failure.message ?: "AI service is unavailable. Your accounting data remains available offline."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = configured && input.isNotBlank() && !busy
            ) {
                if (busy) CircularProgressIndicator() else Text("Send")
            }
        }
    }
}
