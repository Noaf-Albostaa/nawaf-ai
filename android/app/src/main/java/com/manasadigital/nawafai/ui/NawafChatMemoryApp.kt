package com.manasadigital.nawafai.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.manasadigital.nawafai.NawafProfileStore
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.ScamGuard
import com.manasadigital.nawafai.SkillEngine
import com.manasadigital.nawafai.core.AssistantOrchestrator
import com.manasadigital.nawafai.core.ChatMessage
import com.manasadigital.nawafai.core.Conversation
import com.manasadigital.nawafai.core.LiteRtLmExperimentalStub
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

/**
 * Memory-First 4-tab Jetpack Compose root for noaf.ai:
 * المحادثات | المهام | الذاكرة | الإعدادات
 */
@Composable
fun NawafChatMemoryRoot() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val store = remember {
        PersistentChatMemoryStore(SqliteChatMemoryDb.defaultStoreFile(ctx.filesDir)).also {
            // One-time safe idempotent migration from legacy long_term_memory.json
            it.migrateLegacyLongTermMemory(LongTermMemory.storeFile(ctx.filesDir))
        }
    }
    val localModel = remember { LocalIntentModel.loadFromAssets(ctx) }
    val orchestrator = remember {
        AssistantOrchestrator(store, OpenAiCompatibleChatTransport(), localModel)
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var memoryEnabled by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val tabs = listOf("المحادثات", "المهام", "الذاكرة", "الإعدادات")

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
                                text = when (i) { 0 -> "💬"; 1 -> "✦"; 2 -> "🧠"; else -> "⚙" },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ManasaColors.White)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            when (selectedTab) {
                0 -> ChatTab(
                    store = store,
                    orchestrator = orchestrator,
                    prefs = prefs,
                    memoryEnabled = memoryEnabled,
                    refreshTick = refreshTick,
                    onMemoryChanged = { refreshTick++ },
                )
                1 -> TasksTab(store = store)
                2 -> MemoryTab(
                    store = store,
                    memoryEnabled = memoryEnabled,
                    onToggleMemory = { memoryEnabled = it },
                    refreshTick = refreshTick,
                    onMemoryChanged = { refreshTick++ },
                )
                else -> SettingsV2Tab(
                    store = store,
                    prefs = prefs,
                    onWiped = { refreshTick++ },
                )
            }
        }
    }
}

@Composable
private fun ChatTab(
    store: PersistentChatMemoryStore,
    orchestrator: AssistantOrchestrator,
    prefs: Prefs,
    memoryEnabled: Boolean,
    refreshTick: Int,
    onMemoryChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeConv by remember { mutableStateOf<Conversation?>(null) }
    var conversations by remember { mutableStateOf(store.listConversations()) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showThreads by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTick) {
        conversations = store.listConversations()
        val cur = activeConv
        if (cur == null) {
            val first = conversations.firstOrNull() ?: store.createConversation("محادثة جديدة")
            activeConv = first
            conversations = store.listConversations()
            messages = store.listMessages(first.id)
        } else {
            messages = store.listMessages(cur.id)
        }
    }

    val mode = prefs.executionMode
    LocalPolicyGuard.activeMode = mode

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoafBrandMark(size = 38.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("noaf.ai", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (activeConv?.isEphemeral == true) "محادثة مؤقتة · لا تُحفظ" else mode.labelAr,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { showThreads = !showThreads },
                shape = RoundedCornerShape(999.dp),
            ) { Text("المحادثات (${conversations.size})", fontFamily = CairoFont, fontSize = 12.sp, color = ManasaColors.Ink) }
            OutlinedButton(
                onClick = {
                    val c = store.createConversation("محادثة جديدة")
                    activeConv = c
                    messages = emptyList()
                    conversations = store.listConversations()
                },
                shape = RoundedCornerShape(999.dp),
            ) { Text("+ جديدة", fontFamily = CairoFont, fontSize = 12.sp, color = ManasaColors.Ink) }
        }
    }

    if (showThreads) {
        Spacer(Modifier.height(10.dp))
        SoftCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("اختر محادثة", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = {
                        val eph = store.createConversation("محادثة مؤقتة", isEphemeral = true)
                        activeConv = eph
                        messages = emptyList()
                        showThreads = false
                    },
                    shape = RoundedCornerShape(999.dp),
                ) { Text("مؤقتة (بلا حفظ)", fontFamily = CairoFont, fontSize = 12.sp, color = ManasaColors.RedDark) }
            }
            Spacer(Modifier.height(6.dp))
            conversations.take(8).forEach { c ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activeConv = c
                            messages = store.listMessages(c.id)
                            showThreads = false
                        }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (if (c.pinned) "📌 " else "") + c.title,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "حذف",
                        fontFamily = CairoFont,
                        fontSize = 12.sp,
                        color = ManasaColors.RedDark,
                        modifier = Modifier.clickable {
                            store.deleteConversation(c.id, deleteDerivedMemories = false)
                            conversations = store.listConversations()
                            if (activeConv?.id == c.id) {
                                val next = conversations.firstOrNull() ?: store.createConversation("محادثة جديدة")
                                activeConv = next
                                messages = store.listMessages(next.id)
                            }
                            onMemoryChanged()
                        },
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    if (messages.isEmpty()) {
        SoftCard {
            Text("أهلاً بك في noaf.ai", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "اكتب «اسمي أحمد» أو «تذكّر إني بفضّل الرد المختصر» أو «ماذا تتذكر عني؟» أو «صحّح اسمي إلى محمود» — وجرّب إغلاق التطبيق وإعادة فتحه.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        messages.forEach { msg ->
            val isUser = msg.role == MessageRole.USER
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                            "استخدمت ${msg.usedMemoryIds.size} معلومات من ذاكرتك",
                            fontFamily = CairoFont,
                            fontSize = 11.sp,
                            color = ManasaColors.RedDark,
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

    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        placeholder = { Text("اكتب رسالتك أو أمرك…") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        enabled = !busy,
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = {
                val conv = activeConv ?: return@Button
                val text = input.trim()
                if (text.isEmpty() || busy) return@Button
                busy = true
                input = ""
                val providerId = if (mode == ExecutionMode.LOCAL_ONLY) "local_only" else prefs.provider
                val modelId = when (providerId) {
                    "openrouter" -> prefs.openrouterModel
                    "deepseek" -> prefs.deepseekModel
                    else -> ""
                }
                val key = when (providerId) {
                    "openrouter" -> prefs.openrouterKey.orEmpty()
                    "deepseek" -> prefs.deepseekKey.orEmpty()
                    "gemini_flash", "gemini_live" -> prefs.geminiKey.orEmpty()
                    else -> ""
                }
                scope.launch {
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
                    messages = store.listMessages(conv.id)
                    if (result.memoryChanged) onMemoryChanged()
                    busy = false
                }
            },
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
            enabled = !busy,
        ) { Text(if (busy) "جاري الرد…" else "إرسال", fontFamily = CairoFont, color = ManasaColors.White) }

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
        ) { Text("🎙", fontSize = 18.sp) }
    }
}

@Composable
private fun TasksTab(store: PersistentChatMemoryStore) {
    val ctx = LocalContext.current
    val skills = remember { SkillEngine.loadPublicLibrary(ctx) }
    var tasks by remember { mutableStateOf(store.listTasks()) }
    var scamInput by remember { mutableStateOf("") }
    var scamOut by remember { mutableStateOf("") }

    Text("المهام والمهارات", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(10.dp))

    SoftCard {
        Text("حامي الاحتيال المحلي", style = MaterialTheme.typography.titleMedium)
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
        Text("مكتبة المهارات العامة (${skills.size})", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        skills.take(8).forEach { s ->
            Text("• ${s.nameAr}" + if (s.requiresInternet) " (إنترنت داخل التطبيق الهدف)" else " (محلي)", style = MaterialTheme.typography.bodyMedium)
        }
    }

    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = { ctx.startActivity(Intent(ctx, AgentDialogueActivity::class.java)) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
    ) { Text("حوار وكيل لوكيل (ntfy.sh)", fontFamily = CairoFont, color = ManasaColors.Ink) }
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

    LaunchedEffect(refreshTick, filterKind, search) {
        facts = store.listFacts(kind = filterKind, query = search)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("مركز الذاكرة", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("تفعيل", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = memoryEnabled,
                onCheckedChange = onToggleMemory,
                colors = SwitchDefaults.colors(checkedThumbColor = ManasaColors.White, checkedTrackColor = ManasaColors.Red),
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        placeholder = { Text("ابحث في ذاكرتك…") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    )

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        FilterPill("الكل", filterKind == null) { filterKind = null }
        FilterPill("عني", filterKind == MemoryKind.PERSONAL) { filterKind = MemoryKind.PERSONAL }
        FilterPill("مشاريعي", filterKind == MemoryKind.PROJECT) { filterKind = MemoryKind.PROJECT }
        FilterPill("تفضيلاتي", filterKind == MemoryKind.PREFERENCE) { filterKind = MemoryKind.PREFERENCE }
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(f.text, style = MaterialTheme.typography.bodyLarge)
                        Text("${f.kind.labelAr} · ${f.source.labelAr}", style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
                    }
                    Text(
                        "نسيت",
                        fontFamily = CairoFont,
                        fontSize = 12.sp,
                        color = ManasaColors.RedDark,
                        modifier = Modifier.clickable {
                            store.deleteFact(f.id)
                            onMemoryChanged()
                            Toast.makeText(ctx, "تم حذف المعلومة نهائياً", Toast.LENGTH_SHORT).show()
                        },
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

    if (showProviders) {
        ProvidersScreen(onBack = { showProviders = false })
        return
    }

    val usage = store.listUsage()
    val totalTokens = usage.mapNotNull { u ->
        if (u.promptTokens != null && u.completionTokens != null) u.promptTokens + u.completionTokens else null
    }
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
        val tokensLabel = if (totalTokens.isEmpty()) "غير متاح" else "${totalTokens.sum()} توكن"
        Text(
            "طلبات API: ${usage.size} · الفاشلة: ${usage.count { it.failed }} · التوكنز: $tokensLabel\n" +
                "نماذج محلية: ${LocalDiagnostics.modelCalls.get()} · صور ملتقطة: ${LocalDiagnostics.screenshotsCaptured.get()}",
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    Spacer(Modifier.height(10.dp))
    SoftCard {
        Text("تكاملات اختيارية", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("${LiteRtLmExperimentalStub.adapterName}: ${LiteRtLmExperimentalStub.statusNoteAr}", style = MaterialTheme.typography.bodyMedium)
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
        onClick = {
            store.wipeAllLocalData()
            LongTermMemory(LongTermMemory.storeFile(ctx.filesDir)).clear()
            onWiped()
            Toast.makeText(ctx, "تم مسح جميع المحادثات والذكريات المحلية", Toast.LENGTH_SHORT).show()
        },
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

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) ManasaColors.Ink else ManasaColors.White,
            contentColor = if (selected) ManasaColors.White else ManasaColors.Ink,
        ),
    ) { Text(label, fontFamily = CairoFont, fontSize = 11.sp) }
}
