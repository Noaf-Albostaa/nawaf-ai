package com.manasadigital.nawafai.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.manasadigital.nawafai.AgentService
import com.manasadigital.nawafai.Assistants
import com.manasadigital.nawafai.CrashReporter
import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.LocalIntentModel
import com.manasadigital.nawafai.LongTermMemory
import com.manasadigital.nawafai.MainActivity
import com.manasadigital.nawafai.NawafOffline
import com.manasadigital.nawafai.NawafProfileStore
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.ScamGuard
import com.manasadigital.nawafai.core.AssistantOrchestrator
import com.manasadigital.nawafai.core.MemoryFact
import com.manasadigital.nawafai.core.MemoryKind
import com.manasadigital.nawafai.core.OpenAiCompatibleChatTransport
import com.manasadigital.nawafai.core.PersistentChatMemoryStore
import com.manasadigital.nawafai.core.SqliteChatMemoryDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CleanScreen { HOME, SETTINGS, PROVIDERS, MEMORY }

/**
 * Ultra-clean, single-focus Manasa Digital UI for noaf.ai v2.5.0:
 * - High-contrast crisp colors (#111111 on #FFFFFF, #FFFFFF on #E31E24 / #111111).
 * - One unmistakable primary action: "ابدأ التحكم بالشاشة".
 * - Zero cluttered tabs, zero "محلي فقط" blocker, zero Agent-to-Agent button exposed in UI
 *   (dialogue code stays 100% intact in the repository).
 * - ALL AI providers & models kept accessible from one clean sheet.
 */
@Composable
fun NawafCleanRoot() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val store = remember { PersistentChatMemoryStore(SqliteChatMemoryDb.defaultStoreFile(ctx.filesDir)) }
    var localModel by remember { mutableStateOf<LocalIntentModel?>(null) }
    var lastCrash by remember { mutableStateOf(CrashReporter.readLastCrash(ctx)) }

    // Heavy JSON parsing & legacy migration run safely off the UI thread!
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { store.migrateLegacyLongTermMemory(LongTermMemory.storeFile(ctx.filesDir)) }
            val loaded = runCatching { LocalIntentModel.loadFromAssets(ctx) }.getOrNull()
            localModel = loaded
        }
    }

    val orchestrator = remember(localModel) {
        AssistantOrchestrator(store, OpenAiCompatibleChatTransport(), localModel)
    }

    if (lastCrash != null) {
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { lastCrash = null },
            title = { Text("سبب التوقف الأخير", fontFamily = CairoFont, color = Color(0xFF111111)) },
            text = {
                Text(
                    lastCrash!!.take(900),
                    fontSize = 11.sp,
                    color = Color(0xFF111111),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(lastCrash.orEmpty()))
                    Toast.makeText(ctx, "تم نسخ التقرير", Toast.LENGTH_SHORT).show()
                }) { Text("نسخ", fontFamily = CairoFont, color = Color(0xFFE31E24)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    CrashReporter.clear(ctx)
                    lastCrash = null
                }) { Text("مسح وإغلاق", fontFamily = CairoFont, color = Color(0xFF111111)) }
            },
        )
    }

    var screen by remember { mutableStateOf(CleanScreen.HOME) }
    var tick by remember { mutableIntStateOf(0) }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            (slideInHorizontally { it / 6 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally { -it / 6 } + fadeOut(tween(180)))
        },
        label = "screenTransition",
    ) { target ->
        when (target) {
            CleanScreen.HOME -> CleanHomeScreen(
                prefs = prefs,
                store = store,
                orchestrator = orchestrator,
                tick = tick,
                onOpenSettings = { screen = CleanScreen.SETTINGS },
                onOpenProviders = { screen = CleanScreen.PROVIDERS },
                onOpenMemory = { screen = CleanScreen.MEMORY },
            )
            CleanScreen.SETTINGS -> CleanSettingsScreen(
                prefs = prefs,
                store = store,
                onBack = { screen = CleanScreen.HOME },
                onOpenProviders = { screen = CleanScreen.PROVIDERS },
                onOpenMemory = { screen = CleanScreen.MEMORY },
                onOpenFullAdvanced = { ctx.startActivity(Intent(ctx, MainActivity::class.java)) },
                onWiped = { tick++ },
            )
            CleanScreen.PROVIDERS -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                ProvidersScreen(onBack = { tick++; screen = CleanScreen.HOME })
            }
            CleanScreen.MEMORY -> CleanMemoryScreen(
                store = store,
                prefs = prefs,
                tick = tick,
                onChanged = { tick++ },
                onBack = { screen = CleanScreen.HOME },
            )
        }
    }
}

@Composable
private fun CleanHomeScreen(
    prefs: Prefs,
    store: PersistentChatMemoryStore,
    orchestrator: AssistantOrchestrator,
    tick: Int,
    onOpenSettings: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenMemory: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conv = remember {
        store.listConversations().firstOrNull() ?: store.createConversation("المحادثة الرئيسية")
    }

    var sessionOn by remember { mutableStateOf(AgentService.instance?.sessionOn == true) }
    var serviceReady by remember { mutableStateOf(AgentService.instance != null) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var command by remember { mutableStateOf("") }
    var lastReply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
        if (granted) {
            Toast.makeText(ctx, "تم تفعيل الميكروفون بنجاح!", Toast.LENGTH_SHORT).show()
            val svc = AgentService.instance
            if (svc != null && !svc.sessionOn && prefs.hasActiveCredentials) {
                runCatching {
                    svc.startSession(listenNow = true)
                    sessionOn = svc.sessionOn
                }
            }
        } else {
            Toast.makeText(ctx, "يمكنك استخدام الكتابة أو تفعيل الميكروفون لاحقاً من الإعدادات.", Toast.LENGTH_LONG).show()
        }
    }

    // Poll live Accessibility/session state cleanly every 1000ms while Home is visible
    LaunchedEffect(Unit) {
        while (true) {
            val svc = AgentService.instance
            serviceReady = svc != null
            sessionOn = svc?.sessionOn == true
            micGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            delay(1000L)
        }
    }

    val pulse = rememberInfiniteTransition(label = "orb")
    val orbScale by pulse.animateFloat(
        initialValue = if (sessionOn) 0.94f else 1.0f,
        targetValue = if (sessionOn) 1.08f else 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "orbScale",
    )

    var activeModelName by remember {
        mutableStateOf(runCatching { Assistants.currentName(prefs) }.getOrDefault("Gemini"))
    }
    var hasKey by remember {
        mutableStateOf(runCatching { prefs.hasActiveCredentials }.getOrDefault(false))
    }

    LaunchedEffect(tick) {
        activeModelName = runCatching { Assistants.currentName(prefs) }.getOrDefault(prefs.provider)
        hasKey = runCatching { prefs.hasActiveCredentials }.getOrDefault(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // Minimal Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NoafBrandMark(size = 38.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "noaf.ai",
                    fontFamily = CairoFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111111),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenMemory,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFDECEC),
                        contentColor = Color(0xFF111111),
                    ),
                ) {
                    Text("الذاكرة", fontFamily = CairoFont, fontSize = 13.sp, color = Color(0xFF111111))
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFDECEC),
                        contentColor = Color(0xFF111111),
                    ),
                ) {
                    Text("⚙", fontSize = 16.sp, color = Color(0xFF111111))
                }
            }
        }

        // Center Focus Hero (generous clean whitespace!)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .scale(orbScale)
                    .background(if (sessionOn) Color(0xFFE31E24) else Color(0xFFFDECEC), CircleShape)
                    .border(3.dp, Color(0xFFE31E24), CircleShape)
                    .clickable {
                        val svc = AgentService.instance
                        if (svc == null) {
                            Toast.makeText(ctx, "فعّل إمكانية الوصول أولاً لتشغيل التحكم بالشاشة", Toast.LENGTH_SHORT).show()
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                            return@clickable
                        }
                        if (svc.sessionOn) {
                            svc.endSession("home_orb")
                            sessionOn = false
                        } else {
                            if (!prefs.hasActiveCredentials) {
                                Toast.makeText(ctx, "اختر مزوّداً وأضف مفتاحه أولاً", Toast.LENGTH_SHORT).show()
                                onOpenProviders()
                                return@clickable
                            }
                            runCatching {
                                val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                svc.startSession(listenNow = hasMic)
                                sessionOn = svc.sessionOn
                            }.onFailure { err ->
                                sessionOn = false
                                lastReply = "تعذّر بدء التحكم بالشاشة: ${err.message ?: err.javaClass.simpleName}"
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (sessionOn) {
                    Text("إيقاف", fontFamily = CairoFont, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                } else {
                    NoafBrandMark(size = 66.dp)
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = if (sessionOn) "يتحكم بالشاشة ويسمعك الآن" else "جاهز متى ما أردت",
                fontFamily = CairoFont,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF111111),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenProviders,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFFFDECEC),
                    contentColor = Color(0xFF111111),
                ),
            ) {
                Text(
                    text = "$activeModelName  ▾",
                    fontFamily = CairoFont,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111111),
                )
            }

            Spacer(Modifier.height(22.dp))
            // THE BIG UNMISTAKABLE SCREEN CONTROL BUTTON
            Button(
                onClick = {
                    val svc = AgentService.instance
                    if (svc == null) {
                        Toast.makeText(ctx, "فعّل إمكانية الوصول لتعمل ميزة التحكم بالشاشة", Toast.LENGTH_SHORT).show()
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        return@Button
                    }
                    if (svc.sessionOn) {
                        svc.endSession("home_button")
                        sessionOn = false
                        return@Button
                    }
                    if (!prefs.hasActiveCredentials) {
                        Toast.makeText(ctx, "أضف مفتاح مزوّد الذكاء أولاً", Toast.LENGTH_SHORT).show()
                        onOpenProviders()
                        return@Button
                    }
                    val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (!hasMic) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        return@Button
                    }
                    runCatching {
                        svc.startSession(listenNow = true)
                        sessionOn = svc.sessionOn
                    }.onFailure { err ->
                        sessionOn = false
                        lastReply = "تعذّر بدء التحكم بالشاشة: ${err.message ?: err.javaClass.simpleName}"
                    }
                },
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (sessionOn) Color(0xFF111111) else Color(0xFFE31E24),
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    text = if (sessionOn) "إيقاف التحكم بالشاشة" else "ابدأ التحكم بالشاشة",
                    fontFamily = CairoFont,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            if (!micGranted) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFDECEC),
                        contentColor = Color(0xFF111111),
                    ),
                ) {
                    Text("السماح بالميكروفون", fontFamily = CairoFont, fontWeight = FontWeight.Bold, color = Color(0xFF111111))
                }
            }
            if (!serviceReady) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "إمكانية الوصول غير مفعّلة — اضغط الزر الأحمر لتفعيلها.",
                    fontFamily = AlmaraiFont,
                    fontSize = 13.sp,
                    color = Color(0xFFB9171C),
                    textAlign = TextAlign.Center,
                )
            } else if (!hasKey) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "اضغط اسم النموذج بالأعلى لإضافة مفتاح API.",
                    fontFamily = AlmaraiFont,
                    fontSize = 13.sp,
                    color = Color(0xFF374151),
                    textAlign = TextAlign.Center,
                )
            }

            if (lastReply.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFDECEC)),
                ) {
                    Text(
                        lastReply,
                        fontFamily = AlmaraiFont,
                        fontSize = 15.sp,
                        color = Color(0xFF111111),
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        // Clean Bottom Composer
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = { Text("اكتب أمراً أو اسأل…", color = Color(0xFF4B5563)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color(0xFF111111),
                    unfocusedTextColor = Color(0xFF111111),
                    focusedContainerColor = Color(0xFFFDECEC),
                    unfocusedContainerColor = Color(0xFFFDECEC),
                    focusedBorderColor = Color(0xFFE31E24),
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
            Button(
                onClick = {
                    val cmd = command.trim()
                    if (cmd.isEmpty() || busy) return@Button
                    command = ""
                    // 1. Instant offline device commands (timer, torch, volume, dialer, settings)
                    val instant = NawafOffline.run(ctx, cmd)
                    if (instant != null) {
                        lastReply = instant
                        return@Button
                    }
                    // 2. Scam check
                    if (cmd.contains("http://") || cmd.contains("https://") || cmd.contains("احتيال")) {
                        lastReply = ScamGuard.formatArabicVerdict(ScamGuard.analyze(cmd))
                        return@Button
                    }
                    // 3. Explicit memory commands
                    val norm = LongTermMemory.normalizeArabic(cmd)
                    if (norm.startsWith("اسمي ") || norm.startsWith("صحح اسمي") || norm.startsWith("تذكر ") ||
                        norm.startsWith("انس ") || norm.startsWith("انسي ") || norm.contains("ماذا تتذكر عني")
                    ) {
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                orchestrator.handleUserTurn(conv, cmd, ExecutionMode.LOCAL_ONLY, "local_only", "", "")
                            }
                            lastReply = res.assistantMessage.content
                            busy = false
                        }
                        return@Button
                    }
                    // 4. Send straight to AgentService screen control!
                    val svc = AgentService.instance
                    if (svc != null && prefs.hasActiveCredentials) {
                        if (!svc.sessionOn) svc.startSession(listenNow = false)
                        svc.agent.handle(cmd)
                        lastReply = "جاري تنفيذ: «$cmd»"
                    } else if (svc == null) {
                        lastReply = "فعّل إمكانية الوصول لتنفيذ أوامر الشاشة."
                    } else {
                        lastReply = "اختر نموذجاً وأضف مفتاحه من الأعلى."
                    }
                },
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE31E24), contentColor = Color.White),
                enabled = !busy && command.isNotBlank(),
            ) {
                Text("إرسال", fontFamily = CairoFont, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun CleanSettingsScreen(
    prefs: Prefs,
    store: PersistentChatMemoryStore,
    onBack: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenFullAdvanced: () -> Unit,
    onWiped: () -> Unit,
) {
    val ctx = LocalContext.current
    var teacher by remember { mutableStateOf(NawafProfileStore.teacherMode(ctx)) }
    var shield by remember { mutableStateOf(NawafProfileStore.privacyShield(ctx)) }
    var speakReplies by remember { mutableStateOf(prefs.ttsMode != "off") }
    var heyNawaf by remember { mutableStateOf(prefs.micMode == "wake" && prefs.customWakeWord.contains("نواف")) }
    var confirmWipe by remember { mutableStateOf(false) }

    var testTts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        onDispose { runCatching { testTts?.stop(); testTts?.shutdown() } }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("مسح جميع الذكريات والمحادثات؟", fontFamily = CairoFont, color = Color(0xFF111111)) },
            text = { Text("سيتم حذف كل البيانات المحفوظة محلياً داخل التطبيق.", color = Color(0xFF111111)) },
            confirmButton = {
                TextButton(onClick = {
                    store.wipeAllLocalData()
                    LongTermMemory(LongTermMemory.storeFile(ctx.filesDir)).clear()
                    onWiped()
                    confirmWipe = false
                    Toast.makeText(ctx, "تم المسح", Toast.LENGTH_SHORT).show()
                }) { Text("تأكيد المسح", color = Color(0xFFB9171C), fontFamily = CairoFont) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("إلغاء", color = Color(0xFF111111), fontFamily = CairoFont) } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("الإعدادات", fontFamily = CairoFont, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111111))
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
                Text("رجوع", fontFamily = CairoFont, color = Color(0xFF111111))
            }
        }
        Spacer(Modifier.height(14.dp))

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFDECEC)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Button(
                    onClick = onOpenProviders,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111111), contentColor = Color.White),
                ) { Text("النماذج والمفاتيح (كل المزوّدين)", fontFamily = CairoFont, color = Color.White) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenMemory,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                ) { Text("مركز الذاكرة", fontFamily = CairoFont, color = Color(0xFF111111)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                ) { Text("صلاحية إمكانية الوصول", fontFamily = CairoFont, color = Color(0xFF111111)) }
            }
        }

        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFDECEC)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                CleanToggle("نطق الردود بالصوت (تلقائي)", speakReplies) { enabled ->
                    speakReplies = enabled
                    prefs.ttsMode = if (enabled) "system" else "off"
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            runCatching {
                                testTts?.shutdown()
                                testTts = TextToSpeech(ctx) { status ->
                                    if (status == TextToSpeech.SUCCESS) {
                                        testTts?.language = java.util.Locale("ar")
                                        testTts?.speak(
                                            "أهلاً بك، أنا نواف إي آي وجاهز لمساعدتك",
                                            TextToSpeech.QUEUE_FLUSH,
                                            null,
                                            "nawaf_voice_test",
                                        )
                                    }
                                }
                            }.onFailure {
                                Toast.makeText(ctx, "تعذّر تشغيل الصوت على هذا الجهاز", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE31E24), contentColor = Color.White),
                    ) { Text("جرّب الصوت", fontFamily = CairoFont, color = Color.White) }
                    OutlinedButton(
                        onClick = { runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(999.dp),
                    ) { Text("تغيير الصوت", fontFamily = CairoFont, color = Color(0xFF111111)) }
                }
                Spacer(Modifier.height(8.dp))
                CleanToggle("نداء «هاي نواف» (بالخلفية)", heyNawaf) { enabled ->
                    heyNawaf = enabled
                    if (enabled) {
                        prefs.customWakeWord = "هاي نواف"
                        prefs.micMode = "wake"
                        AgentService.instance?.armWakeIfEnabled()
                        Toast.makeText(ctx, "تم تفعيل نداء «هاي نواف»", Toast.LENGTH_SHORT).show()
                    } else {
                        prefs.micMode = "live"
                    }
                }
                CleanToggle("وضع المعلّم", teacher) { teacher = it; NawafProfileStore.setTeacherMode(ctx, it) }
                CleanToggle("درع الخصوصية", shield) { shield = it; NawafProfileStore.setPrivacyShield(ctx, it) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenFullAdvanced,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                ) { Text("إعدادات متقدمة (الصوت واللغة والمزيد)", fontFamily = CairoFont, color = Color(0xFF111111)) }
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { confirmWipe = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB9171C), contentColor = Color.White),
        ) { Text("مسح البيانات المحلية", fontFamily = CairoFont, color = Color.White) }

        Spacer(Modifier.height(18.dp))
        Text(
            "noaf.ai — تطوير نواف البوسطة · Manasa Digital",
            fontFamily = AlmaraiFont,
            fontSize = 13.sp,
            color = Color(0xFF374151),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CleanMemoryScreen(
    store: PersistentChatMemoryStore,
    prefs: Prefs,
    tick: Int,
    onChanged: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var memEnabled by remember { mutableStateOf(prefs.memoryEnabled) }
    var newText by remember { mutableStateOf("") }
    var facts by remember { mutableStateOf(store.listFacts()) }

    LaunchedEffect(tick) { facts = store.listFacts() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("الذاكرة", fontFamily = CairoFont, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111111))
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
                Text("رجوع", fontFamily = CairoFont, color = Color(0xFF111111))
            }
        }
        Spacer(Modifier.height(10.dp))
        CleanToggle("استرجاع الذكريات أثناء الرد", memEnabled) {
            memEnabled = it
            prefs.memoryEnabled = it
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = newText,
            onValueChange = { newText = it },
            placeholder = { Text("أضف معلومة ليتذكرها نواف…", color = Color(0xFF4B5563)) },
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color(0xFF111111),
                unfocusedTextColor = Color(0xFF111111),
            ),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val t = newText.trim()
                if (t.isEmpty()) return@Button
                if (store.saveFact(MemoryFact(kind = MemoryKind.PERSONAL, text = t)) != null) {
                    newText = ""
                    onChanged()
                    facts = store.listFacts()
                } else {
                    Toast.makeText(ctx, "لا يمكن حفظ كلمات مرور أو رموز تحقق", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111111), contentColor = Color.White),
        ) { Text("حفظ في الذاكرة", fontFamily = CairoFont, color = Color.White) }
        Spacer(Modifier.height(12.dp))
        facts.forEach { f ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFDECEC)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(f.text, color = Color(0xFF111111), modifier = Modifier.weight(1f))
                    Text(
                        "حذف",
                        color = Color(0xFFB9171C),
                        fontFamily = CairoFont,
                        modifier = Modifier.clickable {
                            store.deleteFact(f.id)
                            facts = store.listFacts()
                            onChanged()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontFamily = AlmaraiFont, fontSize = 16.sp, color = Color(0xFF111111))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFE31E24)),
        )
    }
}
