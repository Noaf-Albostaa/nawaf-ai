package com.manasadigital.nawafai.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.AgentDialogueActivity
import com.manasadigital.nawafai.AgentService
import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.LocalDiagnostics
import com.manasadigital.nawafai.LocalIntentModel
import com.manasadigital.nawafai.LocalPolicyGuard
import com.manasadigital.nawafai.LongTermMemory
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.ScamGuard
import com.manasadigital.nawafai.SkillEngine
import com.manasadigital.nawafai.core.AssistantOrchestrator
import com.manasadigital.nawafai.core.ChatMessage
import com.manasadigital.nawafai.core.Conversation
import com.manasadigital.nawafai.core.LocalModelManager
import com.manasadigital.nawafai.core.MemoryFact
import com.manasadigital.nawafai.core.MemoryKind
import com.manasadigital.nawafai.core.MessageRole
import com.manasadigital.nawafai.core.MessageStatus
import com.manasadigital.nawafai.core.OpenAiCompatibleChatTransport
import com.manasadigital.nawafai.core.PersistentChatMemoryStore
import com.manasadigital.nawafai.core.ProviderCapabilitiesCatalog
import com.manasadigital.nawafai.core.SqliteChatMemoryDb
import com.manasadigital.nawafai.core.TaskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUPPORTED_TEXT_CHAT_PROVIDERS = setOf("openrouter", "deepseek", "meta_muse_spark")

/**
 * Memory-First 4-tab Jetpack Compose root for noaf.ai:
 * المحادثات | المهام | الذاكرة | الإعدادات
 *
 * State (activeConv, draft, busy, messages) lives here so switching tabs NEVER drops user work.
 */
@Composable
fun NawafChatMemoryRoot() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val store = remember {
        PersistentChatMemoryStore(SqliteChatMemoryDb.defaultStoreFile(ctx.filesDir)).also {
            it.migrateLegacyLongTermMemory(LongTermMemory.storeFile(ctx.filesDir))
        }
    }
    val localModel = remember { LocalIntentModel.loadFromAssets(ctx) }
    val orchestrator = remember {
        AssistantOrchestrator(store, OpenAiCompatibleChatTransport(), localModel)
    }
    val appScope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var memoryEnabled by remember { mutableStateOf(prefs.memoryEnabled) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Lifted chat state (survives tab switches!)
    var conversations by remember { mutableStateOf(store.listConversations()) }
    var activeConv by remember { mutableStateOf<Conversation?>(conversations.firstOrNull() ?: store.createConversation("محادثة جديدة")) }
    var messages by remember { mutableStateOf(activeConv?.let { store.listMessages(it.id) } ?: emptyList()) }
    var chatDraft by remember { mutableStateOf("") }
    var chatBusy by remember { mutableStateOf(false) }

    val tabs = listOf("المحادثات", "المهام", "الذاكرة", "الإعدادات")

    fun switchConversation(next: Conversation) {
        val prev = activeConv
        if (prev != null && prev.isEphemeral && prev.id != next.id) {
            store.closeEphemeral(prev.id)
        }
        activeConv = next
        messages = store.listMessages(next.id)
    }

    Scaffold(
        containerColor = ManasaColors.White,
        bottomBar = {
            NavigationBar(containerColor = ManasaColors.White, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = selectedTab == i,
                        onClick = { selectedTab = i },
                        icon = {
                            Text(
                                text = when (i) { 0 -> "●"; 1 -> "✦"; 2 -> "◆"; else -> "⚙" },
                                fontFamily = CairoFont,
                                fontSize = 18.sp,
                                color = if (selectedTab == i) ManasaColors.Red else ManasaColors.Muted,
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                fontFamily = CairoFont,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == i) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = ManasaColors.Ink,
                            unselectedTextColor = ManasaColors.Muted,
                            indicatorColor = ManasaColors.SoftPink,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ManasaColors.White)
                .padding(padding),
        ) {
            when (selectedTab) {
                0 -> ChatTab(
                    store = store,
                    prefs = prefs,
                    activeConv = activeConv,
                    conversations = conversations,
                    messages = messages,
                    draft = chatDraft,
                    busy = chatBusy,
                    onDraftChange = { chatDraft = it },
                    onSelectConversation = { switchConversation(it) },
                    onNewConversation = { eph ->
                        val c = store.createConversation(if (eph) "محادثة مؤقتة" else "محادثة جديدة", isEphemeral = eph)
                        switchConversation(c)
                        conversations = store.listConversations()
                    },
                    onDeleteConversation = { c, deleteMemories ->
                        store.deleteConversation(c.id, deleteDerivedMemories = deleteMemories)
                        conversations = store.listConversations()
                        if (activeConv?.id == c.id) {
                            val next = conversations.firstOrNull() ?: store.createConversation("محادثة جديدة")
                            activeConv = next
                            messages = store.listMessages(next.id)
                            conversations = store.listConversations()
                        }
                        refreshTick++
                    },
                    onRenameConversation = { c, title ->
                        store.updateConversation(c.id, title = title)
                        conversations = store.listConversations()
                        if (activeConv?.id == c.id) activeConv = store.getConversation(c.id)
                    },
                    onTogglePin = { c ->
                        store.updateConversation(c.id, pinned = !c.pinned)
                        conversations = store.listConversations()
                    },
                    onMemoryChanged = { refreshTick++ },
                    onSend = { text ->
                        val conv = activeConv ?: return@ChatTab
                        val mode = prefs.executionMode
                        LocalPolicyGuard.activeMode = mode
                        val providerId = if (mode == ExecutionMode.LOCAL_ONLY) "local_only" else prefs.provider
                        if (mode != ExecutionMode.LOCAL_ONLY && providerId !in SUPPORTED_TEXT_CHAT_PROVIDERS) {
                            Toast.makeText(
                                ctx,
                                "المزوّد «$providerId» غير موصول بالشات النصي حالياً. اختر OpenRouter أو DeepSeek أو الوضع المحلي.",
                                Toast.LENGTH_LONG,
                            ).show()
                            return@ChatTab
                        }
                        val modelId = when (providerId) {
                            "openrouter" -> prefs.openrouterModel
                            "deepseek" -> prefs.deepseekModel
                            "meta_muse_spark" -> "muse-spark"
                            else -> ""
                        }
                        val key = when (providerId) {
                            "openrouter" -> prefs.openrouterKey.orEmpty()
                            "deepseek" -> prefs.deepseekKey.orEmpty()
                            else -> ""
                        }
                        chatBusy = true
                        chatDraft = ""
                        appScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                orchestrator.handleUserTurn(
                                    conversation = conv,
                                    rawText = text,
                                    mode = mode,
                                    providerId = providerId,
                                    modelId = modelId,
                                    apiKey = key,
                                    memoryEnabled = memoryEnabled,
                                )
                            }
                            if (activeConv?.id == conv.id) {
                                messages = store.listMessages(conv.id)
                            }
                            conversations = store.listConversations()
                            if (result.memoryChanged) refreshTick++
                            chatBusy = false
                        }
                    },
                )
                1 -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                ) { TasksTab(store = store) }
                2 -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                ) {
                    MemoryTab(
                        store = store,
                        memoryEnabled = memoryEnabled,
                        onToggleMemory = {
                            memoryEnabled = it
                            prefs.memoryEnabled = it
                        },
                        refreshTick = refreshTick,
                        onMemoryChanged = { refreshTick++ },
                    )
                }
                else -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                ) {
                    SettingsV2Tab(
                        store = store,
                        prefs = prefs,
                        onWiped = {
                            val fresh = store.createConversation("محادثة جديدة")
                            activeConv = fresh
                            conversations = store.listConversations()
                            messages = emptyList()
                            chatDraft = ""
                            refreshTick++
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatTab(
    store: PersistentChatMemoryStore,
    prefs: Prefs,
    activeConv: Conversation?,
    conversations: List<Conversation>,
    messages: List<ChatMessage>,
    draft: String,
    busy: Boolean,
    onDraftChange: (String) -> Unit,
    onSelectConversation: (Conversation) -> Unit,
    onNewConversation: (Boolean) -> Unit,
    onDeleteConversation: (Conversation, Boolean) -> Unit,
    onRenameConversation: (Conversation, String) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onMemoryChanged: () -> Unit,
    onSend: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val mode = prefs.executionMode
    var showThreads by remember { mutableStateOf(false) }
    var threadQuery by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }
    var deleteWithMemories by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }
    var inspectFactIds by remember { mutableStateOf<List<String>?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    if (inspectFactIds != null) {
        val ids = inspectFactIds!!.toSet()
        val matched = store.listFacts(includeInactive = true).filter { it.id in ids }
        AlertDialog(
            onDismissRequest = { inspectFactIds = null },
            title = { Text("الذكريات المستخدمة في هذا الرد", fontFamily = CairoFont) },
            text = {
                Column {
                    if (matched.isEmpty()) Text("لا توجد تفاصيل متاحة (ربما حُذفت لاحقاً).")
                    matched.forEach { f -> Text("• ${f.text} (${f.source.labelAr})", modifier = Modifier.padding(vertical = 3.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { inspectFactIds = null }) { Text("إغلاق", fontFamily = CairoFont) } },
        )
    }

    pendingDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف المحادثة؟", fontFamily = CairoFont) },
            text = {
                Column {
                    Text("هل تريد حذف «${conv.title}»؟")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteWithMemories, onCheckedChange = { deleteWithMemories = it })
                        Text("احذف أيضاً الذكريات المستخرجة من هذه المحادثة")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteConversation(conv, deleteWithMemories)
                    pendingDelete = null
                    deleteWithMemories = false
                }) { Text("حذف", color = ManasaColors.RedDark, fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("إلغاء", fontFamily = CairoFont) } },
        )
    }

    pendingRename?.let { conv ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text("إعادة تسمية المحادثة", fontFamily = CairoFont) },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    onRenameConversation(conv, renameText)
                    pendingRename = null
                }) { Text("حفظ", fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { pendingRename = null }) { Text("إلغاء", fontFamily = CairoFont) } },
        )
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        // Fixed Top Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                NoafBrandMark(size = 34.dp)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("noaf.ai", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        if (activeConv?.isEphemeral == true) "مؤقتة (بلا تخزين دائم)" else mode.labelAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { showThreads = !showThreads }, shape = RoundedCornerShape(999.dp)) {
                    Text("القائمة (${conversations.size})", fontFamily = CairoFont, fontSize = 11.sp, color = ManasaColors.Ink)
                }
                OutlinedButton(onClick = { onNewConversation(false) }, shape = RoundedCornerShape(999.dp)) {
                    Text("جديدة", fontFamily = CairoFont, fontSize = 11.sp, color = ManasaColors.Ink)
                }
            }
        }

        if (showThreads) {
            val filtered = store.listConversations(includeArchived = true, query = threadQuery)
            SoftCard(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("المحادثات المحفوظة", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onNewConversation(true); showThreads = false }) {
                        Text("+ مؤقتة", color = ManasaColors.RedDark, fontFamily = CairoFont, fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = threadQuery,
                    onValueChange = { threadQuery = it },
                    placeholder = { Text("بحث في العناوين…") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                filtered.forEach { c ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            (if (c.pinned) "مثبتة · " else "") + c.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f).clickable { onSelectConversation(c); showThreads = false },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تثبيت", fontSize = 11.sp, color = ManasaColors.Muted, modifier = Modifier.clickable { onTogglePin(c) })
                            Text("تسمية", fontSize = 11.sp, color = ManasaColors.Muted, modifier = Modifier.clickable { renameText = c.title; pendingRename = c })
                            Text("حذف", fontSize = 11.sp, color = ManasaColors.RedDark, modifier = Modifier.clickable { pendingDelete = c })
                        }
                    }
                }
            }
        }

        // Scrollable Messages Area
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    SoftCard {
                        Text("أهلاً بك في noaf.ai", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "جرّب: «اسمي أحمد» أو «تذكّر إني بفضّل الرد المختصر» أو «صحّح اسمي إلى محمود» أو «ماذا تتذكر عني؟».",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == MessageRole.USER
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End,
                ) {
                    Card(
                        modifier = Modifier.widthIn(max = 300.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) ManasaColors.Ink else ManasaColors.SoftPink,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                msg.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isUser) ManasaColors.White else ManasaColors.Ink,
                            )
                            if (!isUser && msg.usedMemoryIds.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "استخدمت ${msg.usedMemoryIds.size} معلومات من ذاكرتك (عرض)",
                                    fontFamily = CairoFont,
                                    fontSize = 11.sp,
                                    color = ManasaColors.RedDark,
                                    modifier = Modifier.clickable { inspectFactIds = msg.usedMemoryIds },
                                )
                            }
                            if (!isUser && msg.status == MessageStatus.FAILED) {
                                Spacer(Modifier.height(4.dp))
                                Text("تعذّر الإرسال", fontFamily = CairoFont, fontSize = 11.sp, color = ManasaColors.RedDark)
                            }
                            if (isUser && activeConv?.isEphemeral != true) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "تذكّر هذا",
                                    fontFamily = CairoFont,
                                    fontSize = 11.sp,
                                    color = ManasaColors.SoftPink,
                                    modifier = Modifier.clickable {
                                        val saved = store.saveFact(
                                            MemoryFact(
                                                kind = MemoryKind.PERSONAL,
                                                text = msg.content,
                                                sourceMessageId = msg.id,
                                                sourceConversationId = msg.conversationId,
                                            )
                                        )
                                        Toast.makeText(
                                            ctx,
                                            if (saved != null) "حُفظت في ذاكرتك" else "رفضت الحفظ لوجود بيانات حساسة",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onMemoryChanged()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        // Fixed Bottom Composer
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = { Text("اكتب رسالتك…") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                maxLines = 4,
            )
            Button(
                onClick = { if (draft.isNotBlank() && !busy) onSend(draft.trim()) },
                modifier = Modifier.height(50.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
                enabled = !busy && draft.isNotBlank(),
            ) { Text(if (busy) "..." else "إرسال", fontFamily = CairoFont, color = ManasaColors.White) }
            OutlinedButton(
                onClick = {
                    if (mode == ExecutionMode.LOCAL_ONLY) {
                        Toast.makeText(ctx, "المكالمة الصوتية تتطلب تفعيل مزوّد API من الإعدادات", Toast.LENGTH_SHORT).show()
                    } else {
                        ctx.startActivity(Intent(ctx, CallComposeActivity::class.java))
                    }
                },
                modifier = Modifier.height(50.dp),
                shape = RoundedCornerShape(999.dp),
            ) { Text("صوت", fontFamily = CairoFont, fontSize = 12.sp, color = ManasaColors.Ink) }
        }
    }
}

@Composable
private fun TasksTab(store: PersistentChatMemoryStore) {
    val ctx = LocalContext.current
    val skills = remember { SkillEngine.loadPublicLibrary(ctx) }
    var tasks by remember { mutableStateOf(store.listTasks()) }
    var selectedSkill by remember { mutableStateOf<SkillEngine.SkillDefinition?>(null) }
    var scamInput by remember { mutableStateOf("") }
    var scamOut by remember { mutableStateOf("") }

    selectedSkill?.let { s ->
        AlertDialog(
            onDismissRequest = { selectedSkill = null },
            title = { Text(s.nameAr, fontFamily = CairoFont) },
            text = {
                Text(
                    "${s.expectedOutcomeAr}\n\n" +
                        "الحالة: ${if (s.requiresInternet) "يحتاج إنترنت داخل التطبيق الهدف" else "يعمل محلياً بلا إنترنت"}",
                )
            },
            confirmButton = { TextButton(onClick = { selectedSkill = null }) { Text("إغلاق", fontFamily = CairoFont) } },
        )
    }

    Text("المهام والمهارات", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(10.dp))

    SoftCard {
        Text("فحص الرسائل والروابط", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = scamInput,
            onValueChange = { scamInput = it },
            placeholder = { Text("الصق رابطاً أو رسالة…") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = { scamOut = ScamGuard.formatArabicVerdict(ScamGuard.analyze(scamInput)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) { Text("افحص الآن", fontFamily = CairoFont, color = ManasaColors.White) }
        if (scamOut.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(scamOut, style = MaterialTheme.typography.bodyLarge)
        }
    }

    Spacer(Modifier.height(12.dp))
    SoftCard {
        Text("المهام النشطة (${tasks.size})", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (tasks.isEmpty()) {
            Text("لا توجد مهام معلقة حالياً.", style = MaterialTheme.typography.bodyMedium)
        } else {
            tasks.forEach { t ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.bodyLarge)
                        Text(t.status.labelAr, style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
                    }
                    if (t.status == TaskStatus.RUNNING || t.status == TaskStatus.AWAITING_APPROVAL) {
                        Text(
                            "إلغاء",
                            color = ManasaColors.RedDark,
                            fontFamily = CairoFont,
                            modifier = Modifier.clickable {
                                store.updateTaskStatus(t.id, TaskStatus.CANCELLED, "ألغاه المستخدم")
                                tasks = store.listTasks()
                            },
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    SoftCard {
        Text("مكتبة المهارات (${skills.size})", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        skills.forEach { s ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { selectedSkill = s }.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s.nameAr, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("تفاصيل", fontFamily = CairoFont, fontSize = 12.sp, color = ManasaColors.RedDark)
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = { ctx.startActivity(Intent(ctx, AgentDialogueActivity::class.java)) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
    ) { Text("حوار بين المساعدين", fontFamily = CairoFont, color = ManasaColors.Ink) }
}

@Composable
private fun MemoryTab(
    store: PersistentChatMemoryStore,
    memoryEnabled: Boolean,
    onToggleMemory: (Boolean) -> Unit,
    refreshTick: Int,
    onMemoryChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    var filterKind by remember { mutableStateOf<MemoryKind?>(null) }
    var search by remember { mutableStateOf("") }
    var newFactText by remember { mutableStateOf("") }
    var facts by remember { mutableStateOf<List<MemoryFact>>(emptyList()) }
    var editingFact by remember { mutableStateOf<MemoryFact?>(null) }
    var editDraft by remember { mutableStateOf("") }
    var deletingFact by remember { mutableStateOf<MemoryFact?>(null) }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    LaunchedEffect(refreshTick, filterKind, search) {
        facts = store.listFacts(kind = filterKind, query = search)
    }

    editingFact?.let { f ->
        AlertDialog(
            onDismissRequest = { editingFact = null },
            title = { Text("تعديل المعلومة", fontFamily = CairoFont) },
            text = { OutlinedTextField(value = editDraft, onValueChange = { editDraft = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    val saved = store.saveFact(f.copy(text = editDraft.trim()))
                    if (saved != null) onMemoryChanged() else Toast.makeText(ctx, "النص يحتوي بيانات حساسة", Toast.LENGTH_SHORT).show()
                    editingFact = null
                }) { Text("حفظ", fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { editingFact = null }) { Text("إلغاء", fontFamily = CairoFont) } },
        )
    }

    deletingFact?.let { f ->
        AlertDialog(
            onDismissRequest = { deletingFact = null },
            title = { Text("انسَ هذه المعلومة؟", fontFamily = CairoFont) },
            text = { Text("سيتم حذف «${f.text}» من الذاكرة المحلية ولن تُسترجع في الردود القادمة.") },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteFact(f.id)
                    onMemoryChanged()
                    deletingFact = null
                    Toast.makeText(ctx, "تم حذف المعلومة نهائياً", Toast.LENGTH_SHORT).show()
                }) { Text("انسَ هذه المعلومة", color = ManasaColors.RedDark, fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { deletingFact = null }) { Text("إلغاء", fontFamily = CairoFont) } },
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("مركز الذاكرة", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (memoryEnabled) "الاسترجاع مفعّل" else "الاسترجاع متوقف", style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = memoryEnabled,
                onCheckedChange = onToggleMemory,
                colors = SwitchDefaults.colors(checkedThumbColor = ManasaColors.White, checkedTrackColor = ManasaColors.Red),
            )
        }
    }
    Text(
        "إيقاف الاسترجاع يمنع استخدام الذكريات في الردود مؤقتاً ولا يحذفها.",
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 12.sp,
    )

    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        placeholder = { Text("ابحث في ذاكرتك…") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    )

    Spacer(Modifier.height(8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        val opts = listOf(null to "الكل", MemoryKind.PERSONAL to "عني", MemoryKind.PROJECT to "مشاريعي", MemoryKind.TASK to "مهامي", MemoryKind.PREFERENCE to "تفضيلاتي")
        opts.forEach { (kind, label) ->
            FilterChip(
                selected = filterKind == kind,
                onClick = { filterKind = kind },
                label = { Text(label, fontFamily = CairoFont) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ManasaColors.SoftPink),
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    SoftCard {
        Text("إضافة معلومة يدوياً", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = newFactText,
            onValueChange = { newFactText = it },
            placeholder = { Text("مثال: أفضّل الردود المختصرة بالعربية") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = {
                val txt = newFactText.trim()
                if (txt.isEmpty()) return@Button
                val saved = store.saveFact(MemoryFact(kind = filterKind ?: MemoryKind.PERSONAL, text = txt))
                if (saved != null) {
                    newFactText = ""
                    onMemoryChanged()
                    Toast.makeText(ctx, "تم الحفظ في الذاكرة", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "لا يمكن حفظ كلمات مرور أو رموز تحقق في الذاكرة", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Ink),
        ) { Text("حفظ", fontFamily = CairoFont, color = ManasaColors.White) }
    }

    Spacer(Modifier.height(10.dp))
    if (facts.isEmpty()) {
        SoftCard { Text("لا توجد ذكريات محفوظة في هذا القسم بعد.", style = MaterialTheme.typography.bodyMedium) }
    } else {
        facts.forEach { f ->
            SoftCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Text(f.text, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                Text("${f.kind.labelAr} · ${f.source.labelAr} · ${dateFmt.format(Date(f.updatedAtMs))}", style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "تعديل",
                        fontFamily = CairoFont,
                        fontSize = 12.sp,
                        color = ManasaColors.Ink,
                        modifier = Modifier.clickable { editDraft = f.text; editingFact = f },
                    )
                    Text(
                        "انسَ هذه المعلومة",
                        fontFamily = CairoFont,
                        fontSize = 12.sp,
                        color = ManasaColors.RedDark,
                        modifier = Modifier.clickable { deletingFact = f },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsV2Tab(
    store: PersistentChatMemoryStore,
    prefs: Prefs,
    onWiped: () -> Unit,
) {
    val ctx = LocalContext.current
    var execMode by remember { mutableStateOf(prefs.executionMode) }
    var showProviders by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }

    if (showProviders) {
        ProvidersScreen(onBack = { showProviders = false })
        return
    }

    if (confirmWipe) {
        val convCount = store.listConversations(includeArchived = true).size
        val factCount = store.listFacts(includeInactive = true).size
        val taskCount = store.listTasks().size
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("مسح جميع البيانات المحلية؟", fontFamily = CairoFont) },
            text = {
                Text(
                    "سيتم حذف:\n• $convCount محادثة\n• $factCount معلومة من الذاكرة\n• $taskCount مهمة\n\n" +
                        "ملاحظة: هذا لا يحذف سجل مزوّد API الخارجي إن كنت قد استخدمته سابقاً.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.wipeAllLocalData()
                    LongTermMemory(LongTermMemory.storeFile(ctx.filesDir)).clear()
                    onWiped()
                    confirmWipe = false
                    Toast.makeText(ctx, "تم مسح جميع البيانات المحلية", Toast.LENGTH_SHORT).show()
                }) { Text("تأكيد المسح", color = ManasaColors.RedDark, fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("إلغاء", fontFamily = CairoFont) } },
        )
    }

    val usage = store.listUsage()
    val knownTokens = usage.mapNotNull { u ->
        if (u.promptTokens != null && u.completionTokens != null) u.promptTokens + u.completionTokens else null
    }
    val unknownCount = usage.size - knownTokens.size
    val caps = ProviderCapabilitiesCatalog.get(if (execMode == ExecutionMode.LOCAL_ONLY) "local_only" else prefs.provider)

    Text("الإعدادات والخصوصية", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(10.dp))

    SoftCard {
        Text("وضع التشغيل", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        ExecutionMode.entries.forEach { m ->
            OutlinedButton(
                onClick = {
                    execMode = m
                    prefs.executionMode = m
                    if (m == ExecutionMode.LOCAL_ONLY) AgentService.instance?.endSession("local_only")
                    Toast.makeText(ctx, "تم التبديل إلى: ${m.labelAr}", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (execMode == m) ManasaColors.Ink else ManasaColors.White,
                    contentColor = if (execMode == m) ManasaColors.White else ManasaColors.Ink,
                ),
            ) { Text(m.labelAr, fontFamily = CairoFont) }
        }
        Spacer(Modifier.height(6.dp))
        Text("قدرات المزوّد الحالي (${caps.title}): ${caps.noteAr}", style = MaterialTheme.typography.bodyMedium)
    }

    Spacer(Modifier.height(10.dp))
    SoftCard {
        Text("الاستهلاك الفعلي", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        val tokensLabel = if (knownTokens.isEmpty()) "غير متاح" else "المجموع المعروف: ${knownTokens.sum()} توكن"
        Text(
            "طلبات API: ${usage.size} · الفاشلة: ${usage.count { it.failed }} · بدون قياس: $unknownCount\n" +
                "$tokensLabel\n" +
                "نماذج محلية (هذه الجلسة): ${LocalDiagnostics.modelCalls.get()} · صور ملتقطة: ${LocalDiagnostics.screenshotsCaptured.get()}",
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    Spacer(Modifier.height(10.dp))
    SoftCard {
        Text("الإدارة والمزوّدون", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("نماذج محلية اختيارية (Apache-2.0 — عند الطلب فقط):", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        LocalModelManager.catalog.forEach { spec ->
            val st = LocalModelManager.stateOf(spec, ctx.filesDir)
            Text(
                "• ${spec.titleAr} (~${spec.approxSizeMb} MB): ${st.labelAr}",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (execMode != ExecutionMode.LOCAL_ONLY) {
            Button(
                onClick = { showProviders = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Ink),
            ) { Text("مزودو الذكاء والمفاتيح", fontFamily = CairoFont, color = ManasaColors.White) }
            Spacer(Modifier.height(6.dp))
        }
        OutlinedButton(
            onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
        ) { Text("صلاحية إمكانية الوصول", fontFamily = CairoFont, color = ManasaColors.Ink) }
    }

    Spacer(Modifier.height(10.dp))
    Button(
        onClick = { confirmWipe = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.RedDark),
    ) { Text("امسح كل بياناتي المحلية", fontFamily = CairoFont, color = ManasaColors.White) }

    Spacer(Modifier.height(12.dp))
    Text(
        "noaf.ai — تطوير نواف البوسطة · Manasa Digital",
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SoftCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ManasaColors.SoftPink),
    ) {
        Column(modifier = Modifier.padding(14.dp)) { content() }
    }
}
