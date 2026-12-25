package digital.tonima.kairos.ui.view

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.tonima.core.ai.model.AiAttachment
import digital.tonima.core.ai.model.ChatMessage
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.R.drawable.ic_mic
import digital.tonima.kairos.core.ui.R.drawable.volume_off
import digital.tonima.kairos.core.ui.components.parseMarkdownToAnnotatedString
import digital.tonima.kairos.core.ui.theme.Dimensions
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    messages: List<ChatMessage>,
    isAsking: Boolean,
    isSpeaking: Boolean,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSpeakToggle: () -> Unit,
    modifier: Modifier = Modifier,
    streamingText: String? = null,
    onStopGeneration: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onSendMessageWithImage: (String, AiAttachment) -> Unit = { _, _ -> },
) {
    var textInput by remember { mutableStateOf("") }
    var attachment by remember { mutableStateOf<AiAttachment?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickImage =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch { attachment = ImageAttachmentLoader.load(context, uri) }
            }
        }

    LaunchedEffect(messages.size, streamingText, isAsking) {
        val lastIndex = messages.size - (if (isAsking) 0 else 1)
        if (lastIndex >= 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.drawer_ai_assistant)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_close),
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
            ) {
                Column(modifier = Modifier.navigationBarsPadding().imePadding()) {
                    attachment?.let { picked ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimensions.SpacingNormal),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.chat_image_attached),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { attachment = null }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_remove_attachment),
                                )
                            }
                        }
                    }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(Dimensions.SpacingNormal),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            enabled = !isAsking,
                            onClick = {
                                pickImage.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        ) {
                            Icon(
                                Icons.Default.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.cd_attach_image),
                            )
                        }
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.chat_input_placeholder)) },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                        )
                        Spacer(modifier = Modifier.width(Dimensions.SpacingSmall))

                        if (isAsking) {
                            IconButton(
                                onClick = onStopGeneration,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                            ) {
                                Icon(
                                    Icons.Default.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_generation),
                                )
                            }
                        } else if (textInput.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val picked = attachment
                                    if (picked != null) {
                                        onSendMessageWithImage(textInput, picked)
                                    } else {
                                        onSendMessage(textInput)
                                    }
                                    textInput = ""
                                    attachment = null
                                },
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                )
                            }
                        } else {
                            if (isSpeaking) {
                                IconButton(
                                    onClick = onStopSpeaking,
                                    colors =
                                        IconButtonDefaults.iconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(volume_off),
                                        contentDescription = stringResource(R.string.cd_stop_speaking),
                                    )
                                }
                                Spacer(modifier = Modifier.width(Dimensions.SpacingSmall))
                            }
                            IconButton(
                                onClick = onSpeakToggle,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(ic_mic),
                                    contentDescription = stringResource(R.string.cd_voice_capture),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            contentPadding = PaddingValues(Dimensions.SpacingNormal),
        ) {
            itemsIndexed(
                items = messages,
                key = { index, msg -> "$index-${msg.role}-${msg::class.simpleName}" },
            ) { _, msg ->
                ChatMessageItem(msg)
                Spacer(modifier = Modifier.height(Dimensions.SpacingSmall))
            }
            if (isAsking) {
                item {
                    if (streamingText != null) {
                        ChatMessageItem(ChatMessage.Text(ChatMessage.Role.ASSISTANT, streamingText))
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Dimensions.SpacingNormal),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(msg: ChatMessage) {
    val isUser = msg.role == ChatMessage.Role.USER

    // We only display Text messages or FunctionResponses visually. We hide FunctionCalls or format them differently.
    val textContent =
        when (msg) {
            is ChatMessage.Text -> msg.content
            is ChatMessage.FunctionCall -> "⏳ ${msg.name}..." // Hide or show small indicator
            is ChatMessage.FunctionResponse -> "✅ ${stringResource(R.string.chat_tool_done)}"
        }

    if (msg is ChatMessage.FunctionCall || msg is ChatMessage.FunctionResponse) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = textContent,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(0.85f)
                    .clip(
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 0.dp,
                            bottomEnd = if (isUser) 0.dp else 16.dp,
                        ),
                    )
                    .background(
                        if (isUser) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .padding(Dimensions.SpacingNormal),
        ) {
            val context = LocalContext.current
            Column {
                SelectionContainer {
                    val parsedText = remember(textContent) { parseMarkdownToAnnotatedString(textContent) }
                    Text(
                        text = parsedText,
                        color =
                            if (isUser) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                IconButton(
                    onClick = { copyToClipboard(context, textContent) },
                    modifier = Modifier.align(Alignment.End).size(32.dp),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_message),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun copyToClipboard(
    context: Context,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("chat", text))
}
