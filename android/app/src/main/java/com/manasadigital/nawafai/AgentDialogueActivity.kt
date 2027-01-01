package com.manasadigital.nawafai

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.CalendarContract
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * noaf.ai — «حوار وكيل لوكيل» (Agent-to-Agent Dialogue).
 * - Identity: Manasa Digital (#FFFFFF, #111111, #E31E24, #FDECEC, #6B7280), Cairo + Almarai, Arabic RTL.
 * - Zero phone calls/SIM, zero paid server (free-tier Supabase REST), local dual-voice TTS.
 * - Explicit consent, AI disclosure on first message, Stop/Intervene/Mute, strict default-OFF privacy policy.
 */
class AgentDialogueActivity : Activity() {
    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private lateinit var prefs: Prefs
    private lateinit var friendStore: AgentDialogueProtocol.FriendStore
    private lateinit var historyStore: AgentDialogueProtocol.DialogueHistoryStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var muted = false
    private var activeSession: AgentDialogueProtocol.DialogueSession? = null
    private var dialogueJob: Job? = null
    private var currentTab = "friends" // "friends" | "live" | "privacy" | "history" | "settings"

    private lateinit var contentContainer: LinearLayout
    private lateinit var tabBar: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLightEdgeToEdge(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        prefs = Prefs(this)
        friendStore = AgentDialogueProtocol.FriendStore(File(filesDir, "dialogue_friends.json"))
        historyStore = AgentDialogueProtocol.DialogueHistoryStore(File(filesDir, "agent_dialogues.json"))
        if (prefs.dialogueInviteCode.isBlank()) {
            prefs.dialogueInviteCode = AgentDialogueProtocol.generateInviteCode()
        }
        initTts()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(18f), dp(36f), dp(18f), dp(24f))
        }

        // Header
        root.addView(heading("حوار وكيل لوكيل", 30f))
        root.addView(body("مساعدك يتحاور مع مساعد صديقك كتابياً، وتسمعان الحوار بصوتين محلياً.", 14f, NawafPalette.MUTED).apply {
            setPadding(0, dp(4f), 0, dp(12f))
        })

        // Tabs
        tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(tabBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14f) })

        contentContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(contentContainer)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("ar")
                }
            }
        }
    }

    /** Two distinct local voices: my agent (lower pitch) vs friend's agent (higher pitch). */
    private fun speakMessage(text: String, isMine: Boolean) {
        if (muted) return
        val engine = tts ?: return
        runCatching {
            engine.setPitch(if (isMine) 0.92f else 1.18f)
            engine.setSpeechRate(if (isMine) 1.02f else 0.98f)
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, "dlg_${System.nanoTime()}")
        }
    }

    private fun render() {
        renderTabs()
        contentContainer.removeAllViews()
        when (currentTab) {
            "friends" -> renderFriendsTab()
            "live" -> renderLiveTab()
            "privacy" -> renderPrivacyTab()
            "history" -> renderHistoryTab()
            "settings" -> renderSettingsTab()
        }
    }

    private fun renderTabs() {
        tabBar.removeAllViews()
        val tabs = listOf(
            "friends" to "الأصدقاء",
            "live" to "الحوار",
            "privacy" to "الخصوصية",
            "history" to "السجل",
            "settings" to "الربط",
        )
        tabs.forEachIndexed { idx, (id, label) ->
            val active = currentTab == id
            tabBar.addView(Button(this).apply {
                text = label
                textSize = 12.5f
                isAllCaps = false
                setTextColor(if (active) Color.WHITE else NawafPalette.INK)
                typeface = NawafType.heading(this@AgentDialogueActivity, extraBold = active)
                background = nawafGradientPill(
                    resources.displayMetrics.density,
                    if (active) NawafPalette.INK else NawafPalette.SOFT_PINK,
                    if (active) NawafPalette.INK else NawafPalette.SOFT_PINK,
                    strokeColor = 0,
                )
                setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
                setOnClickListener { currentTab = id; render() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (idx > 0) marginStart = dp(4f) })
        }
    }

    private fun renderFriendsTab() {
        // My invite code card
        val codeCard = pinkCard()
        codeCard.addView(heading("رمز دعوتك الخاص", 18f))
        codeCard.addView(body("شارك هذا الرمز مع صديقك ليضيفك إلى قائمة أصدقائه.", 13f, NawafPalette.MUTED))
        val codeText = heading(prefs.dialogueInviteCode, 26f, NawafPalette.MANASA_RED).apply {
            setPadding(0, dp(8f), 0, dp(8f))
        }
        codeCard.addView(codeText)
        codeCard.addView(quietBtn("نسخ رمز الدعوة") {
            val cm = getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("noaf.ai invite", prefs.dialogueInviteCode))
            Toast.makeText(this, "تم نسخ الرمز: ${prefs.dialogueInviteCode}", Toast.LENGTH_SHORT).show()
        })
        contentContainer.addView(codeCard, cardLp())

        // Add friend card
        val addCard = pinkCard()
        addCard.addView(heading("إضافة صديق برمز الدعوة", 18f))
        val nameIn = inputField("اسم الصديق (مثال: أحمد)")
        val codeIn = inputField("رمز الدعوة (8 أحرف)")
        addCard.addView(nameIn, fieldLp())
        addCard.addView(codeIn, fieldLp())
        addCard.addView(primaryBtn("إضافة الصديق") {
            val nm = nameIn.text.toString().trim()
            val cd = codeIn.text.toString().trim().uppercase()
            if (nm.isEmpty() || cd.length < 4) {
                Toast.makeText(this, "أدخل اسم الصديق ورمز الدعوة أولاً", Toast.LENGTH_SHORT).show()
                return@primaryBtn
            }
            friendStore.addOrUpdate(AgentDialogueProtocol.Friend(id = cd, displayName = nm, inviteCode = cd))
            nameIn.setText("")
            codeIn.setText("")
            render()
        }, fieldLp())
        contentContainer.addView(addCard, cardLp())

        // Friends list
        contentContainer.addView(heading("قائمة الأصدقاء", 20f).apply { setPadding(0, dp(6f), 0, dp(6f)) })
        val friends = friendStore.loadAll()
        if (friends.isEmpty()) {
            contentContainer.addView(body("لا يوجد أصدقاء بعد — أضف صديقاً برمز دعوته لبدء أول حوار.", 14f, NawafPalette.MUTED))
        } else {
            for (f in friends) {
                val row = pinkCard()
                row.addView(heading(f.displayName, 17f))
                row.addView(body("الرمز: ${f.inviteCode} · اللغة: ${f.language}", 13f, NawafPalette.MUTED))
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actions.addView(primaryBtn("ابدأ حواراً") { promptNewDialogue(f) },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
                actions.addView(quietBtn("حذف") { friendStore.remove(f.id); render() },
                    LinearLayout.LayoutParams(0, -2, 0.5f))
                row.addView(actions, fieldLp())
                contentContainer.addView(row, cardLp())
            }
        }
    }

    private fun promptNewDialogue(friend: AgentDialogueProtocol.Friend) {
        val goalInput = inputField("مثال: اتفق مع ${friend.displayName} على موعد بكرا")
        AlertDialog.Builder(this)
            .setTitle("هدف الحوار مع ${friend.displayName}")
            .setView(goalInput)
            .setPositiveButton("متابعة") { _, _ ->
                val goal = goalInput.text.toString().trim()
                if (goal.isEmpty()) {
                    Toast.makeText(this, "اكتب هدف الحوار أولاً", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                confirmAndStartDialogue(friend, goal)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun confirmAndStartDialogue(friend: AgentDialogueProtocol.Friend, goal: String) {
        val policy = AgentDialogueProtocol.SharingPolicy.fromJson(prefs.dialogueSharingPolicyJson)
        val preview = "الصديق: ${friend.displayName}\nالهدف: $goal\n\nسيُعرّف وكيلك عن نفسه كذكاء اصطناعي.\n" +
            "مشاركة الأوقات الفاضية: ${if (policy.shareFreeTimeSlots) "مسموح" else "ممنوع"}\n" +
            "سبب الانشغال والمعلومات الحساسة: ${if (policy.shareBusyReasons || policy.shareLocation) "راجع إعدادات الخصوصية" else "مخفية بالكامل"}"
        AlertDialog.Builder(this)
            .setTitle("تأكيد بدء الحوار")
            .setMessage(preview)
            .setPositiveButton("تأكيد وبدء") { _, _ -> startDialogue(friend, goal) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun startDialogue(friend: AgentDialogueProtocol.Friend, goal: String) {
        dialogueJob?.cancel()
        val session = AgentDialogueProtocol.DialogueSession(
            friendId = friend.id,
            friendName = friend.displayName,
            goal = goal,
            status = AgentDialogueProtocol.Status.PENDING_APPROVAL,
        )
        activeSession = session
        historyStore.upsert(session)
        currentTab = "live"
        render()

        val transport = AgentDialogueTransport(prefs.supabaseUrl, prefs.supabaseAnonKey)
        val ownerName = NawafProfileStore.load(this).name.ifBlank { "المستخدم" }

        dialogueJob = scope.launch {
            val useNtfy = !transport.isConfigured
            val ntfyTopic = NtfyDialogueTransport.topicForSession(session.id, prefs.dialogueInviteCode, friend.inviteCode)

            if (!useNtfy) {
                when (val created = transport.createRoom(session, prefs.dialogueInviteCode, friend.inviteCode)) {
                    is AgentDialogueTransport.Result.Err -> {
                        val errSession = session.copy(
                            status = AgentDialogueProtocol.Status.UNABLE,
                            openItems = created.message,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                        activeSession = errSession
                        historyStore.upsert(errSession)
                        render()
                        return@launch
                    }
                    is AgentDialogueTransport.Result.Ok -> Unit
                }
            }

            val firstText = AgentDialogueProtocol.ensureAiDisclosure(
                "أود التنسيق بخصوص: $goal. هل وقت صديقك مناسب؟",
                ownerName = ownerName,
                language = "ar",
            )
            val firstMsg = AgentDialogueProtocol.DialogueMessage(
                sessionId = session.id,
                senderId = prefs.dialogueInviteCode,
                senderLabel = "مساعد $ownerName",
                isMine = true,
                goal = goal,
                text = firstText,
                round = 1,
                status = AgentDialogueProtocol.Status.ACTIVE,
            )
            val sendRes = if (useNtfy) {
                NtfyDialogueTransport.sendMessage(ntfyTopic, firstMsg)
            } else {
                transport.sendMessage(firstMsg)
            }
            if (sendRes is AgentDialogueTransport.Result.Err) {
                val errSession = session.copy(
                    status = AgentDialogueProtocol.Status.UNABLE,
                    openItems = sendRes.message,
                    updatedAtMs = System.currentTimeMillis(),
                )
                activeSession = errSession
                historyStore.upsert(errSession)
                render()
                return@launch
            }
            var current = session.copy(
                status = AgentDialogueProtocol.Status.ACTIVE,
                messages = listOf(firstMsg),
                openItems = if (useNtfy) "قناة مجانية جاهزة (ntfy.sh): $ntfyTopic — شارك هذا المعرّف مع صديقك ليرد وكيله." else null,
                updatedAtMs = System.currentTimeMillis(),
            )
            activeSession = current
            historyStore.upsert(current)
            speakMessage(firstText, isMine = true)
            render()

            // Poll for peer agent messages up to maxRounds
            var seenCount = 1
            repeat(20) {
                delay(3000L)
                val s = activeSession ?: return@launch
                if (s.status.isTerminal) return@launch
                val fetched = if (useNtfy) {
                    NtfyDialogueTransport.fetchMessages(ntfyTopic)
                } else {
                    transport.fetchMessages(s.id)
                }
                if (fetched is AgentDialogueTransport.Result.Ok && fetched.value.size > seenCount) {
                    val newMsgs = fetched.value.drop(seenCount).map {
                        it.copy(isMine = it.senderId == prefs.dialogueInviteCode)
                    }
                    seenCount = fetched.value.size
                    newMsgs.forEach { speakMessage(it.displayText("ar"), isMine = it.isMine) }
                    val lastStatus = newMsgs.last().status
                    val nextState = AgentDialogueProtocol.nextStatus(newMsgs.last().round, s.maxRounds, lastStatus)
                    current = s.copy(
                        status = nextState,
                        messages = s.messages + newMsgs,
                        agreedSummary = if (nextState == AgentDialogueProtocol.Status.AGREED) newMsgs.last().text else s.agreedSummary,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    activeSession = current
                    historyStore.upsert(current)
                    render()
                }
            }
        }
    }

    private fun renderLiveTab() {
        val s = activeSession
        if (s == null) {
            contentContainer.addView(body("لا يوجد حوار نشط حالياً. اختر صديقاً من تبويب «الأصدقاء» لبدء حوار.", 15f, NawafPalette.MUTED))
            return
        }

        val statusCard = pinkCard()
        statusCard.addView(heading("الهدف: ${s.goal}", 18f))
        statusCard.addView(body("مع: ${s.friendName} · الحالة: ${statusArabic(s.status)} · الجولة: ${s.messages.size}/${s.maxRounds}", 13f, NawafPalette.MUTED))
        contentContainer.addView(statusCard, cardLp())

        // Live controls: Stop / Mute / Intervene
        val ctrl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ctrl.addView(primaryBtn("إيقاف فوري") {
            dialogueJob?.cancel()
            tts?.stop()
            val stopped = s.copy(status = AgentDialogueProtocol.Status.STOPPED, updatedAtMs = System.currentTimeMillis())
            activeSession = stopped
            historyStore.upsert(stopped)
            render()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4f) })
        ctrl.addView(quietBtn(if (muted) "إلغاء الكتم" else "كتم الصوت") {
            muted = !muted
            if (muted) tts?.stop()
            render()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4f) })
        ctrl.addView(quietBtn("تدخّل") {
            val inp = inputField("اكتب تدخّلك البشري…")
            AlertDialog.Builder(this)
                .setTitle("تدخّل مباشر بالحوار")
                .setView(inp)
                .setPositiveButton("إرسال") { _, _ ->
                    val txt = inp.text.toString().trim()
                    if (txt.isNotEmpty()) {
                        val m = AgentDialogueProtocol.DialogueMessage(
                            sessionId = s.id,
                            senderId = prefs.dialogueInviteCode,
                            senderLabel = "تدخّل بشري",
                            isMine = true,
                            goal = s.goal,
                            text = txt,
                            round = s.messages.size + 1,
                            status = AgentDialogueProtocol.Status.NEEDS_HUMAN,
                        )
                        val updated = s.copy(messages = s.messages + m, updatedAtMs = System.currentTimeMillis())
                        activeSession = updated
                        historyStore.upsert(updated)
                        speakMessage(txt, isMine = true)
                        render()
                        scope.launch {
                            val transport = AgentDialogueTransport(prefs.supabaseUrl, prefs.supabaseAnonKey)
                            if (transport.isConfigured) {
                                transport.sendMessage(m)
                            } else {
                                val topic = NtfyDialogueTransport.topicForSession(s.id, prefs.dialogueInviteCode, s.friendId)
                                NtfyDialogueTransport.sendMessage(topic, m)
                            }
                        }
                    }
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        contentContainer.addView(ctrl, cardLp())

        // Transcript
        for (m in s.messages) {
            val bubble = pinkCard()
            bubble.addView(heading(m.senderLabel, 14f, if (m.isMine) NawafPalette.MANASA_RED else NawafPalette.INK))
            bubble.addView(body(m.displayText("ar"), 15f, NawafPalette.INK))
            contentContainer.addView(bubble, cardLp())
        }

        // Honest summary / error / Calendar button
        if (!s.agreedSummary.isNullOrBlank() || !s.openItems.isNullOrBlank()) {
            val sumCard = pinkCard()
            sumCard.addView(heading("الملخص النهائي", 18f))
            if (!s.agreedSummary.isNullOrBlank()) {
                sumCard.addView(body("الاتفاق: ${s.agreedSummary}", 14f, NawafPalette.INK))
                sumCard.addView(primaryBtn("إضافة الموعد للتقويم") {
                    val calIntent = Intent(Intent.ACTION_INSERT)
                        .setData(CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, s.goal)
                        .putExtra(CalendarContract.Events.DESCRIPTION, s.agreedSummary)
                    runCatching { startActivity(calIntent) }
                }, fieldLp())
            }
            if (!s.openItems.isNullOrBlank()) {
                sumCard.addView(body("ملاحظة / ما بقي مفتوحاً: ${s.openItems}", 14f, NawafPalette.MANASA_RED))
            }
            contentContainer.addView(sumCard, cardLp())
        }
    }

    private fun renderPrivacyTab() {
        var policy = AgentDialogueProtocol.SharingPolicy.fromJson(prefs.dialogueSharingPolicyJson)
        val savePolicy = { next: AgentDialogueProtocol.SharingPolicy ->
            policy = next
            prefs.dialogueSharingPolicyJson = next.toJson().toString()
        }
        val card = pinkCard()
        card.addView(heading("إعدادات المشاركة والخصوصية", 18f))
        card.addView(body("كل المعلومات الحساسة مغلقة افتراضياً لحمايتك.", 13f, NawafPalette.MUTED))
        card.addView(policyToggle("الأوقات الفاضية فقط (بدون سبب)", policy.shareFreeTimeSlots) { savePolicy(policy.copy(shareFreeTimeSlots = it)) })
        card.addView(policyToggle("سبب الانشغال", policy.shareBusyReasons) { savePolicy(policy.copy(shareBusyReasons = it)) })
        card.addView(policyToggle("الموقع الجغرافي", policy.shareLocation) { savePolicy(policy.copy(shareLocation = it)) })
        card.addView(policyToggle("عناوين التقويم", policy.shareCalendarTitles) { savePolicy(policy.copy(shareCalendarTitles = it)) })
        card.addView(policyToggle("جهات الاتصال", policy.shareContacts) { savePolicy(policy.copy(shareContacts = it)) })
        card.addView(policyToggle("المعلومات المالية", policy.shareFinancialInfo) { savePolicy(policy.copy(shareFinancialInfo = it)) })
        card.addView(policyToggle("الملاحظات الشخصية", policy.sharePersonalNotes) { savePolicy(policy.copy(sharePersonalNotes = it)) })
        contentContainer.addView(card, cardLp())
    }

    private fun renderHistoryTab() {
        val list = historyStore.loadAll()
        if (list.isEmpty()) {
            contentContainer.addView(body("سجل الحوارات فارغ حالياً.", 15f, NawafPalette.MUTED))
            return
        }
        for (s in list) {
            val card = pinkCard()
            card.addView(heading("${s.friendName} — ${statusArabic(s.status)}", 16f))
            card.addView(body(s.goal, 14f, NawafPalette.INK))
            if (!s.openItems.isNullOrBlank()) card.addView(body(s.openItems, 12.5f, NawafPalette.MUTED))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(quietBtn("فتح") { activeSession = s; currentTab = "live"; render() },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
            row.addView(quietBtn("حذف") { historyStore.delete(s.id); render() },
                LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(row, fieldLp())
            contentContainer.addView(card, cardLp())
        }
    }

    private fun renderSettingsTab() {
        val card = pinkCard()
        card.addView(heading("ربط Supabase المجاني", 18f))
        card.addView(body("بدون خادم مدفوع: أدخل رابط مشروعك المجاني ومفتاح Anon لتبادل الرسائل بين الأجهزة. راجع README.md لخطوات الإعداد.", 13f, NawafPalette.MUTED))
        val urlIn = inputField("https://xxxx.supabase.co").apply { setText(prefs.supabaseUrl) }
        val keyIn = inputField("Supabase Anon Key").apply { setText(prefs.supabaseAnonKey) }
        card.addView(urlIn, fieldLp())
        card.addView(keyIn, fieldLp())
        card.addView(primaryBtn("حفظ إعدادات الربط") {
            prefs.supabaseUrl = urlIn.text.toString().trim()
            prefs.supabaseAnonKey = keyIn.text.toString().trim()
            Toast.makeText(this, "تم حفظ إعدادات Supabase", Toast.LENGTH_SHORT).show()
        }, fieldLp())
        contentContainer.addView(card, cardLp())
    }

    private fun statusArabic(s: AgentDialogueProtocol.Status) = when (s) {
        AgentDialogueProtocol.Status.PENDING_APPROVAL -> "بانتظار موافقة الصديق"
        AgentDialogueProtocol.Status.ACTIVE -> "حوار جارٍ"
        AgentDialogueProtocol.Status.AGREED -> "تم الاتفاق ✓"
        AgentDialogueProtocol.Status.UNABLE -> "تعذّر التنفيذ"
        AgentDialogueProtocol.Status.NEEDS_HUMAN -> "بانتظار قرار بشري"
        AgentDialogueProtocol.Status.STOPPED -> "توقّف بطلب المستخدم"
        AgentDialogueProtocol.Status.DECLINED -> "مرفوض من الطرف الثاني"
    }

    private fun heading(text: String, sizeSp: Float, color: Int = NawafPalette.INK) = TextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(color)
        typeface = NawafType.heading(this@AgentDialogueActivity, extraBold = true)
    }

    private fun body(text: String, sizeSp: Float, color: Int = NawafPalette.INK) = TextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(color)
        typeface = NawafType.body(this@AgentDialogueActivity, bold = false)
    }

    private fun pinkCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        background = nawafCardDrawable(resources.displayMetrics.density, 16f, 0x1AE31E24, NawafPalette.SOFT_PINK)
    }

    private fun inputField(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setTextColor(NawafPalette.INK)
        setHintTextColor(NawafPalette.MUTED)
        typeface = NawafType.body(this@AgentDialogueActivity, bold = false)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        background = nawafFieldDrawable(resources.displayMetrics.density, 12f)
    }

    private fun primaryBtn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        setTextColor(Color.WHITE)
        typeface = NawafType.heading(this@AgentDialogueActivity, extraBold = true)
        background = nawafGradientPill(resources.displayMetrics.density, NawafPalette.MANASA_RED, NawafPalette.MANASA_RED, strokeColor = 0)
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        setOnClickListener { onClick() }
    }

    private fun quietBtn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        setTextColor(NawafPalette.INK)
        typeface = NawafType.heading(this@AgentDialogueActivity, extraBold = false)
        background = nawafQuietPill(resources.displayMetrics.density)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        setOnClickListener { onClick() }
    }

    private fun policyToggle(label: String, initial: Boolean, onChange: (Boolean) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6f), 0, dp(6f))
        addView(body(label, 14f, NawafPalette.INK), LinearLayout.LayoutParams(0, -2, 1f))
        addView(Switch(this@AgentDialogueActivity).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        })
    }

    private fun cardLp() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10f) }
    private fun fieldLp() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f) }

    override fun onDestroy() {
        dialogueJob?.cancel()
        scope.cancel()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
