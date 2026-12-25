package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.rememberHazeState

enum class TelegramTab(val label: String, val icon: ImageVector) {
    Contacts("جهات الاتصال", Icons.Rounded.Contacts),
    Calls("المكالمات", Icons.Rounded.Call),
    Publish("النشر", Icons.Rounded.AddCircle),
    Chats("المحادثات", Icons.Rounded.ChatBubble),
    Settings("الإعدادات", Icons.Rounded.Settings),
}

data class ChatPreview(
    val id: String,
    val name: String,
    val lastMessage: String,
    val time: String,
    val unreadCount: Int = 0,
    val online: Boolean = false,
)

data class ChatMessage(
    val id: String,
    val text: String,
    val time: String,
    val isMine: Boolean,
)

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.sumerGlassSurface(
    hazeState: HazeState,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White.copy(alpha = 0.14f),
): Modifier {
    val borderBrush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f))
    )
    return this
        .clip(shape)
        .hazeGlass(
            state = hazeState,
            style = GlassStyle.regular.then {
                tint(tint)
                shape(shape)
            }
        )
        .background(Color.Black.copy(alpha = 0.18f))
        .border(1.dp, borderBrush, shape)
}

@Composable
fun SumerTelegramShell(
    initialChats: List<ChatPreview> = remember {
        listOf(
            ChatPreview("1", "ديوان الأدب", "وين وصلت بقصيدة المتقارب؟", "5:12 م", 3, true),
            ChatPreview("2", "أرشيف ديالى", "رفعت صور الجلسة القديمة", "4:40 م", 0, false),
            ChatPreview("3", "حيدر الكاظمي", "تمام، نلتقي بالليل", "2:15 م", 1, true),
        )
    },
    onPublishPost: (caption: String) -> Unit = {},
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val hazeState = rememberHazeState()
        var currentTab by remember { mutableStateOf(TelegramTab.Chats) }
        var activeChat by remember { mutableStateOf<ChatPreview?>(null) }

        val bgBrush = Brush.verticalGradient(
            listOf(Color(0xFF0B1220), Color(0xFF132238), Color(0xFF090D16))
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
            ) {
                when {
                    activeChat != null -> TelegramChatScreen(
                        chat = activeChat!!,
                        hazeState = hazeState,
                        onBack = { activeChat = null },
                    )
                    currentTab == TelegramTab.Chats -> TelegramChatsListScreen(
                        chats = initialChats,
                        hazeState = hazeState,
                        onOpenChat = { activeChat = it },
                    )
                    currentTab == TelegramTab.Publish -> TelegramPublishScreen(
                        hazeState = hazeState,
                        onPublish = { text ->
                            onPublishPost(text)
                            currentTab = TelegramTab.Chats
                        },
                    )
                    currentTab == TelegramTab.Contacts -> TelegramPlaceholderTab(
                        title = "جهات الاتصال",
                        subtitle = "قائمة الأسماء والحالات بنمط تليجرام",
                        hazeState = hazeState,
                    )
                    currentTab == TelegramTab.Calls -> TelegramPlaceholderTab(
                        title = "المكالمات",
                        subtitle = "سجل المكالمات الصوتية والمرئية (LiveKit)",
                        hazeState = hazeState,
                    )
                    currentTab == TelegramTab.Settings -> TelegramPlaceholderTab(
                        title = "الإعدادات",
                        subtitle = "المظهر الزجاجي، الخصوصية، والحساب",
                        hazeState = hazeState,
                    )
                }
            }

            if (activeChat == null) {
                TelegramBottomBar(
                    currentTab = currentTab,
                    hazeState = hazeState,
                    onSelect = { currentTab = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun TelegramChatsListScreen(
    chats: List<ChatPreview>,
    hazeState: HazeState,
    onOpenChat: (ChatPreview) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(chats, query) {
        if (query.isBlank()) chats
        else chats.filter { it.name.contains(query, true) || it.lastMessage.contains(query, true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .sumerGlassSurface(hazeState, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SumerGram",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(0.8f))
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("بحث في المحادثات والسوالف...", color = Color.White.copy(0.6f)) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            items(filtered, key = { it.id }) { chat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChat(chat) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2AABEE).copy(alpha = 0.28f))
                            .border(1.dp, Color.White.copy(0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chat.name.take(1),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = chat.name,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = chat.time,
                                color = Color.White.copy(0.6f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = chat.lastMessage,
                                color = Color.White.copy(0.75f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (chat.unreadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF2AABEE))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = chat.unreadCount.toString(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 82.dp, end = 16.dp),
                    color = Color.White.copy(0.08f),
                )
            }
        }
    }
}

@Composable
private fun TelegramChatScreen(
    chat: ChatPreview,
    hazeState: HazeState,
    onBack: () -> Unit,
) {
    val messages = remember(chat.id) {
        mutableStateListOf(
            ChatMessage("m1", "هلا بالغالي، شلونك؟", "5:05 م", false),
            ChatMessage("m2", "الحمد لله، دا أرتب واجهة SumerGram", "5:08 م", true),
            ChatMessage("m3", chat.lastMessage, chat.time, false),
        )
    }
    var draft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .sumerGlassSurface(hazeState, RoundedCornerShape(22.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(chat.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    text = if (chat.online) "متصل الآن" else "آخر ظهور مؤخراً",
                    color = if (chat.online) Color(0xFF4FD1FF) else Color.White.copy(0.6f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (msg.isMine) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    val bubbleColor = if (msg.isMine) Color(0xFF2B5278).copy(0.88f) else Color(0xFF182533).copy(0.88f)
                    Column(
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(bubbleColor)
                            .border(1.dp, Color.White.copy(0.14f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(msg.text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(2.dp))
                        Row(
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(msg.time, color = Color.White.copy(0.65f), style = MaterialTheme.typography.labelSmall)
                            if (msg.isMine) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = Color(0xFF64D2FF),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .sumerGlassSurface(hazeState, RoundedCornerShape(26.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { /* إرفاق وسائط */ }) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = Color.White.copy(0.8f))
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("رسالة...", color = Color.White.copy(0.55f)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            IconButton(
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty()) {
                        messages.add(ChatMessage("m${messages.size + 1}", trimmed, "الآن", true))
                        draft = ""
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = Color(0xFF2AABEE))
            }
        }
    }
}

@Composable
private fun TelegramPublishScreen(
    hazeState: HazeState,
    onPublish: (String) -> Unit,
) {
    var caption by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("منشور جديد", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sumerGlassSurface(hazeState, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("اكتب نص المنشور أو قصيدتك...", color = Color.White.copy(0.6f)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(0.12f),
                    modifier = Modifier.clickable { /* اختيار صورة/فيديو */ },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة وسائط", color = Color.White)
                    }
                }
            }
            Button(
                onClick = { if (caption.isNotBlank()) onPublish(caption.trim()) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("نشر الآن")
            }
        }
    }
}

@Composable
private fun TelegramPlaceholderTab(
    title: String,
    subtitle: String,
    hazeState: HazeState,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sumerGlassSurface(hazeState, RoundedCornerShape(26.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, color = Color.White.copy(0.75f))
        }
    }
}

@Composable
private fun TelegramBottomBar(
    currentTab: TelegramTab,
    hazeState: HazeState,
    onSelect: (TelegramTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sumerGlassSurface(hazeState, RoundedCornerShape(28.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TelegramTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val isPublish = tab == TelegramTab.Publish
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        when {
                            isPublish -> Color(0xFF2AABEE).copy(alpha = if (selected) 0.42f else 0.24f)
                            selected -> Color.White.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        }
                    )
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (isPublish || selected) Color(0xFF64D2FF) else Color.White.copy(0.75f),
                    modifier = Modifier.size(if (isPublish) 26.dp else 22.dp),
                )
                Text(
                    text = tab.label,
                    color = if (selected) Color.White else Color.White.copy(0.75f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
