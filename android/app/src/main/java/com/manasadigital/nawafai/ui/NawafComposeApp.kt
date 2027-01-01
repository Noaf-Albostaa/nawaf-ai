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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.manasadigital.nawafai.AutomationRules
import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.LocalDiagnostics
import com.manasadigital.nawafai.LocalIntentModel
import com.manasadigital.nawafai.LocalPolicyGuard
import com.manasadigital.nawafai.LongTermMemory
import com.manasadigital.nawafai.NawafOffline
import com.manasadigital.nawafai.NawafProfile
import com.manasadigital.nawafai.NawafProfileStore
import com.manasadigital.nawafai.PhoneBrain
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.ScamGuard
import com.manasadigital.nawafai.SkillEngine
import java.io.File

/**
 * Brand-new Jetpack Compose + Material 3 root for noaf.ai (v2.1.0).
 * Flow: 3-step Onboarding -> 4-tab Bottom Navigation (Home, Dialogue, Tools, Settings).
 */
@Composable
fun NawafRootApp() {
    val ctx = LocalContext.current
    var profile by remember { mutableStateOf(NawafProfileStore.load(ctx)) }

    if (!profile.done) {
        OnboardingFlow(
            initial = profile,
            onFinish = { saved ->
                NawafProfileStore.save(ctx, saved)
                Prefs(ctx).apply {
                    appLanguage = "ar"
                    languageMode = "ar"
                }
                profile = saved
            },
        )
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("الرئيسية", "حوار وكيل", "الأدوات", "الإعدادات")

    Scaffold(
        containerColor = ManasaColors.White,
        bottomBar = {
            NavigationBar(containerColor = ManasaColors.White, tonalElevation = 0.dp) {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Text(
                                text = when (index) {
                                    0 -> "●"
                                    1 -> "⇄"
                                    2 -> "✦"
                                    else -> "⚙"
                                },
                                fontFamily = CairoFont,
                                fontSize = 18.sp,
                                color = if (selectedTab == index) ManasaColors.Red else ManasaColors.Muted,
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                fontFamily = CairoFont,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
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
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            when (selectedTab) {
                0 -> HomeTab(profile)
                1 -> DialogueTab()
                2 -> ToolsTab()
                else -> SettingsTab(onEditProfile = {
                    profile = profile.copy(done = false)
                })
            }
        }
    }
}

@Composable
private fun OnboardingFlow(initial: NawafProfile, onFinish: (NawafProfile) -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(initial.name) }
    var ageText by remember { mutableStateOf(if (initial.age > 0) initial.age.toString() else "") }
    var tasks by remember { mutableStateOf(initial.dailyTasks) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ManasaColors.White)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NoafBrandMark(size = 76.dp)
        Spacer(Modifier.height(16.dp))
        Text("أهلاً بك في noaf.ai", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Text(
            "الخطوة ${step + 1} من 3",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp, bottom = 24.dp),
        )

        ManasaCard {
            when (step) {
                0 -> {
                    Text("تعرّف سريع", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسمك") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter(Char::isDigit).take(3) },
                        label = { Text("عمرك (اختياري)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                1 -> {
                    Text("شو أكثر استخدامك؟", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    listOf("تجارة وزبائن", "طالب ودراسة", "تقنية ومحتوى", "مكالمات وواتساب").forEach { opt ->
                        OutlinedButton(
                            onClick = { tasks = opt },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (tasks == opt) ManasaColors.Ink else ManasaColors.White,
                                contentColor = if (tasks == opt) ManasaColors.White else ManasaColors.Ink,
                            ),
                        ) { Text(opt, fontFamily = CairoFont) }
                    }
                }
                else -> {
                    Text("صلاحية التحكم بالهاتف", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "فعّل إمكانية الوصول ليتمكن noaf.ai من مساعدتك وتنفيذ أوامرك.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(999.dp),
                    ) { Text("فتح إعدادات الوصول", fontFamily = CairoFont, color = ManasaColors.Ink) }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Button(
            onClick = {
                if (step < 2) {
                    step++
                } else {
                    onFinish(
                        initial.copy(
                            done = true,
                            name = name.trim(),
                            age = ageText.toIntOrNull() ?: 0,
                            dailyTasks = tasks,
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) {
            Text(if (step < 2) "التالي" else "ابدأ الآن", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HomeTab(profile: NawafProfile) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val localModel = remember { LocalIntentModel.loadFromAssets(ctx) }
    val publicSkills = remember { SkillEngine.loadPublicLibrary(ctx) }
    var command by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }
    val mode = prefs.executionMode
    LocalPolicyGuard.activeMode = mode
    val greeting = if (profile.name.isNotBlank()) "أهلاً ${profile.name}" else "أهلاً بك"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoafBrandMark(size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("noaf.ai", style = MaterialTheme.typography.headlineSmall)
                Text(greeting, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            text = if (mode == ExecutionMode.LOCAL_ONLY) {
                if (localModel != null) "● ذكاء محلي جاهز" else "● أوامر أساسية"
            } else {
                "● ${mode.labelAr}"
            },
            fontFamily = CairoFont,
            fontSize = 12.sp,
            color = if (mode == ExecutionMode.LOCAL_ONLY) ManasaColors.Ink else ManasaColors.RedDark,
        )
    }

    Spacer(Modifier.height(18.dp))
    Text("شو بدك أعمل؟", style = MaterialTheme.typography.displaySmall)
    Text(
        if (mode == ExecutionMode.LOCAL_ONLY) {
            "يعمل على جهازك بلا مفتاح وبلا إنترنت وبلا التقاط صور."
        } else {
            "الوضع الحالي: ${mode.labelAr}"
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
    )

    ManasaCard {
        OutlinedTextField(
            value = command,
            onValueChange = { command = it },
            placeholder = { Text("مثال: مؤقت خمس عشرة دقيقة، أو شغل الفلاش…") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val cmd = command.trim()
                if (cmd.isEmpty()) return@Button
                val ltm = LongTermMemory(LongTermMemory.storeFile(ctx.filesDir))
                val norm = LongTermMemory.normalizeArabic(cmd)
                when {
                    norm.startsWith("تذكر ") -> {
                        ltm.save(cmd.substringAfter(' ').trim(), source = "home")
                        statusMsg = "حُفظت كملاحظة محلية على جهازك (بدون ضبط منبّه)."
                    }
                    norm.contains("ملخص الصباح") -> statusMsg = PhoneBrain.morningBriefing()
                    norm.contains("http://") || norm.contains("https://") || norm.contains("احتيال") ->
                        statusMsg = ScamGuard.formatArabicVerdict(ScamGuard.analyze(cmd))
                    else -> {
                        // 1. Run deterministic local handler first (timer, torch, volume, settings, dialer).
                        val offline = NawafOffline.run(ctx, cmd)
                        if (offline != null) {
                            LocalDiagnostics.ruleFallbacks.incrementAndGet()
                            statusMsg = offline
                        } else {
                            // 2. Run real on-device Arabic intent classifier (zero network!).
                            val pred = localModel?.predict(cmd)
                            if (pred != null && pred.accepted) {
                                val skill = publicSkills.firstOrNull { it.id == pred.skillId }
                                statusMsg = "فهمت الطلب محلياً: «${skill?.nameAr ?: pred.skillId}» " +
                                    "(ثقة ${(pred.confidence * 100).toInt()}% · ${pred.inferenceMs}ms)\n" +
                                    (skill?.expectedOutcomeAr ?: "")
                            } else if (mode == ExecutionMode.LOCAL_ONLY) {
                                statusMsg = if (pred != null) {
                                    "لم أفهم الطلب بثقة كافية محلياً (ثقة ${(pred.confidence * 100).toInt()}%). " +
                                        "جرّب: مؤقت، فلاش، صوت، إعدادات الواي فاي، أو اتصل برقم. لم يُرسل شيء لأي خدمة خارجية."
                                } else {
                                    "النموذج المحلي غير محمّل — الأوامر الأساسية فقط متاحة الآن. لم يُرسل شيء لأي خدمة خارجية."
                                }
                            } else {
                                val svc = AgentService.instance
                                if (svc != null) {
                                    if (!svc.sessionOn) svc.startSession(listenNow = false)
                                    svc.agent.handle(cmd)
                                    statusMsg = "أُرسل الطلب إلى الجلسة النشطة (${mode.labelAr})."
                                } else {
                                    statusMsg = "فعّل إمكانية الوصول من تبويب الإعدادات."
                                }
                            }
                        }
                    }
                }
                command = ""
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) { Text("تنفيذ محلي", fontFamily = CairoFont, color = ManasaColors.White, fontWeight = FontWeight.Bold) }
    }

    if (statusMsg.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        ManasaCard { Text(statusMsg, style = MaterialTheme.typography.bodyLarge) }
    }

    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        QuickTile("ملخص الصباح", Modifier.weight(1f)) { statusMsg = PhoneBrain.morningBriefing() }
        QuickTile("ذاكرتي", Modifier.weight(1f)) {
            val hits = LongTermMemory(LongTermMemory.storeFile(ctx.filesDir)).all().take(3)
            statusMsg = if (hits.isEmpty()) "الذاكرة فارغة حالياً." else hits.joinToString("\n• ", prefix = "• ") { it.text }
        }
        QuickTile("مكالمة صوتية", Modifier.weight(1f)) {
            if (mode == ExecutionMode.LOCAL_ONLY) {
                statusMsg = "المكالمة الصوتية المباشرة تتطلب تفعيل مزوّد خارجي اختياري من الإعدادات."
            } else {
                ctx.startActivity(Intent(ctx, CallComposeActivity::class.java))
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    ManasaCard {
        Text("تشخيص محلي مباشر", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "استدعاءات النموذج المحلي: ${LocalDiagnostics.modelCalls.get()} · " +
                "القواعد: ${LocalDiagnostics.ruleFallbacks.get()} · " +
                "الصور الملتقطة: ${LocalDiagnostics.screenshotsCaptured.get()} · " +
                "طلبات خارجية: ${LocalDiagnostics.externalRequests.get()} · " +
                "زمن الاستجابة: ${LocalDiagnostics.lastInferenceMs.get()}ms (P95: ${LocalDiagnostics.p95InferenceMs()}ms)",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun DialogueTab() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    Text("حوار وكيل لوكيل", style = MaterialTheme.typography.headlineSmall)
    Text(
        "يتحاور مساعدك مع مساعد صديقك مباشرة بدون أي قاعدة بيانات أو حسابات (عبر ntfy.sh المجاني).",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
    )
    ManasaCard {
        Text("رمز دعوتك", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            prefs.dialogueInviteCode.ifBlank { "يُنشأ تلقائياً عند الفتح" },
            fontFamily = CairoFont,
            fontSize = 24.sp,
            color = ManasaColors.Red,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { ctx.startActivity(Intent(ctx, AgentDialogueActivity::class.java)) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) { Text("فتح غرفة الحوار والأصدقاء", fontFamily = CairoFont, color = ManasaColors.White) }
    }
}

@Composable
private fun ToolsTab() {
    val ctx = LocalContext.current
    val ltm = remember { LongTermMemory(LongTermMemory.storeFile(ctx.filesDir)) }
    val ruleStore = remember { AutomationRules.RuleStore(File(ctx.filesDir, "rules.json")) }
    var scamInput by remember { mutableStateOf("") }
    var scamOutput by remember { mutableStateOf("") }
    var memCount by remember { mutableIntStateOf(ltm.all().size) }
    var ruleCount by remember { mutableIntStateOf(ruleStore.loadAll().size) }

    Text("الأدوات الذكية", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(12.dp))

    ManasaCard {
        Text("حامي الاحتيال (فحص فوري)", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = scamInput,
            onValueChange = { scamInput = it },
            placeholder = { Text("الصق رابطاً أو رسالة مشبوهة…") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { scamOutput = ScamGuard.formatArabicVerdict(ScamGuard.analyze(scamInput)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) { Text("افحص الآن", fontFamily = CairoFont, color = ManasaColors.White) }
        if (scamOutput.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(scamOutput, style = MaterialTheme.typography.bodyLarge)
        }
    }

    Spacer(Modifier.height(12.dp))
    ManasaCard {
        Text("الذاكرة الطويلة ($memCount ملاحظة)", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("محفوظة محلياً على جهازك لمدة 365 يوماً.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                ltm.clear()
                memCount = 0
                Toast.makeText(ctx, "تم مسح الذاكرة", Toast.LENGTH_SHORT).show()
            },
            shape = RoundedCornerShape(999.dp),
        ) { Text("مسح الذاكرة", fontFamily = CairoFont, color = ManasaColors.Ink) }
    }

    Spacer(Modifier.height(12.dp))
    ManasaCard {
        Text("قواعد الأتمتة ($ruleCount قاعدة)", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("اكتب بالرئيسية: كل يوم 7 الصبح ابعت لأمي صباح الخير", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { ruleCount = ruleStore.loadAll().size },
            shape = RoundedCornerShape(999.dp),
        ) { Text("تحديث العدد", fontFamily = CairoFont, color = ManasaColors.Ink) }
    }
}

@Composable
private fun SettingsTab(onEditProfile: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var teacher by remember { mutableStateOf(NawafProfileStore.teacherMode(ctx)) }
    var shield by remember { mutableStateOf(NawafProfileStore.privacyShield(ctx)) }
    var fast by remember { mutableStateOf(NawafProfileStore.fastMode(ctx)) }
    var execMode by remember { mutableStateOf(prefs.executionMode) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showProviders by remember { mutableStateOf(false) }

    if (showProviders) {
        ProvidersScreen(onBack = { showProviders = false })
        return
    }

    Text("الإعدادات والخصوصية", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(12.dp))

    ManasaCard {
        Text("وضع التشغيل والخصوصية", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "الوضع المحلي يعمل بدون مفتاح أو حساب أو شبكة، ويمنع التقاط الشاشة.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        ExecutionMode.entries.forEach { m ->
            OutlinedButton(
                onClick = {
                    execMode = m
                    prefs.executionMode = m
                    if (m == ExecutionMode.LOCAL_ONLY) {
                        AgentService.instance?.endSession("switched_to_local_only")
                    }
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
    }

    Spacer(Modifier.height(12.dp))

    ManasaCard {
        Text("الأساسيات", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        ToggleLine("وضع المعلّم", teacher) { teacher = it; NawafProfileStore.setTeacherMode(ctx, it) }
        ToggleLine("درع الخصوصية", shield) { shield = it; NawafProfileStore.setPrivacyShield(ctx, it) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
        ) { Text("صلاحية إمكانية الوصول", fontFamily = CairoFont, color = ManasaColors.Ink) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onEditProfile,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(999.dp),
        ) { Text("تعديل ملفي الشخصي", fontFamily = CairoFont, color = ManasaColors.Ink) }
    }

    Spacer(Modifier.height(12.dp))
    ManasaCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { showAdvanced = !showAdvanced },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("خيارات متقدمة", style = MaterialTheme.typography.titleMedium)
            Text(if (showAdvanced) "▲" else "▼", color = ManasaColors.Muted)
        }
        if (showAdvanced) {
            Spacer(Modifier.height(10.dp))
            ToggleLine("وضع السرعة", fast) { fast = it; NawafProfileStore.setFastMode(ctx, it) }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { showProviders = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Ink),
            ) { Text("مزودو الذكاء والمفاتيح", fontFamily = CairoFont, color = ManasaColors.White) }
            Spacer(Modifier.height(6.dp))
            Text("المزوّد الحالي: ${prefs.provider}", style = MaterialTheme.typography.bodyMedium)
        }
    }

    Spacer(Modifier.height(18.dp))
    Text(
        "noaf.ai — تطوير نواف البوسطة · Manasa Digital",
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ManasaCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ManasaColors.SoftPink),
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun QuickTile(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = ManasaColors.White, contentColor = ManasaColors.Ink),
    ) {
        Text(label, fontFamily = CairoFont, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = ManasaColors.White, checkedTrackColor = ManasaColors.Red),
        )
    }
}
