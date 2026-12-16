package com.meapet.mobile.live2d

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DeskBuddyAccent {
    AUTO,
    ELECTRIC_CYAN,
    ESP_PERIWINKLE,
    NEON_MINT,
    WARM_AMBER,
    MATRIX_GREEN,
    CYBER_PINK;

    companion object {
        val SELECTABLE_ORDER = listOf(
            AUTO,
            ELECTRIC_CYAN,
            ESP_PERIWINKLE,
            NEON_MINT,
            WARM_AMBER,
            MATRIX_GREEN,
            CYBER_PINK
        )

        fun fromPref(raw: String?): DeskBuddyAccent {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
        }

        fun next(current: DeskBuddyAccent): DeskBuddyAccent {
            val idx = SELECTABLE_ORDER.indexOf(current)
            return SELECTABLE_ORDER[(idx + 1) % SELECTABLE_ORDER.size]
        }
    }
}

enum class DeskBuddyAccessory {
    NONE,
    SUNGLASSES,
    SANTA_HAT,
    HEADBAND,
    CYBER_VISOR;

    companion object {
        fun fromPref(raw: String?): DeskBuddyAccessory {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }

        fun next(current: DeskBuddyAccessory): DeskBuddyAccessory {
            val all = entries
            return all[(all.indexOf(current) + 1) % all.size]
        }
    }
}

enum class DeskBuddyIdleActivity {
    NONE,
    COFFEE_BREAK,
    MUSIC_HEADPHONES,
    COUNTING_SHEEP,
    WATER_GLASS,
    EYE_REST_20
}

data class DeskBuddyVisualPhase(
    val style: DeskBuddyStyle,
    val accent: DeskBuddyAccent,
    val isClockFocus: Boolean
)

data class DeskBuddyCompanionLine(
    val emotion: String,
    val text: String,
    val switchBriefToAlita: Boolean = false
)

/**
 * Pure Kotlin logic driving the Desk Buddy autonomous companion lifecycle:
 * - Periodic style & palette auto-switching (`Vector / EMO` <-> `Pixel-LED` <-> `Manga-Robot`)
 * - Periodic big OLED clock focus phase (and manual clock pinning)
 * - Proactive Alita companion check-ins (time-of-day, battery, hourly clock announcements)
 * - IMU shake & Pomodoro focus completion reactions
 */
object DeskBuddyCompanionEngine {

    const val STYLE_SWITCH_INTERVAL_MS = 42_000L
    const val CLOCK_CYCLE_MS = 54_000L
    const val CLOCK_SHOW_DURATION_MS = 8_500L
    const val IDLE_ACTIVITY_CYCLE_MS = 36_000L
    const val FOCUS_DURATION_SECONDS = 25 * 60

    private val STYLE_ROTATION = listOf(
        DeskBuddyStyle.VECTOR_SMOOTH,
        DeskBuddyStyle.PIXEL_OLED,
        DeskBuddyStyle.ALITA_CYBER_EYES
    )

    private val ACCENT_ROTATION = listOf(
        DeskBuddyAccent.ELECTRIC_CYAN,
        DeskBuddyAccent.ESP_PERIWINKLE,
        DeskBuddyAccent.NEON_MINT
    )

    fun resolveVisualPhase(
        baseStyle: DeskBuddyStyle,
        nowMs: Long,
        autoSwitchEnabled: Boolean,
        manualStyleOffset: Int,
        clockPinned: Boolean,
        preferredAccent: DeskBuddyAccent = DeskBuddyAccent.AUTO
    ): DeskBuddyVisualPhase {
        val baseIdx = STYLE_ROTATION.indexOf(baseStyle).let { if (it < 0) 1 else it }
        val autoSteps = if (autoSwitchEnabled) {
            (Math.floorDiv(nowMs, STYLE_SWITCH_INTERVAL_MS)).toInt()
        } else {
            0
        }
        val totalOffset = baseIdx + manualStyleOffset + autoSteps
        val resolvedIdx = Math.floorMod(totalOffset, STYLE_ROTATION.size)
        val resolvedStyle = STYLE_ROTATION[resolvedIdx]

        val accent = when {
            preferredAccent != DeskBuddyAccent.AUTO -> preferredAccent
            autoSwitchEnabled || manualStyleOffset != 0 ->
                ACCENT_ROTATION[Math.floorMod(totalOffset, ACCENT_ROTATION.size)]
            else -> DeskBuddyAccent.ELECTRIC_CYAN
        }

        val clockPhase = Math.floorMod(nowMs, CLOCK_CYCLE_MS)
        val isClockFocus = clockPinned || (autoSwitchEnabled && clockPhase >= (CLOCK_CYCLE_MS - CLOCK_SHOW_DURATION_MS))

        return DeskBuddyVisualPhase(
            style = resolvedStyle,
            accent = accent,
            isClockFocus = isClockFocus
        )
    }

    fun styleDisplayTag(style: DeskBuddyStyle, langCode: String): String {
        return when (style) {
            DeskBuddyStyle.PIXEL_OLED -> "Pixel-LED"
            DeskBuddyStyle.VECTOR_SMOOTH -> "Vector / EMO"
            DeskBuddyStyle.ALITA_CYBER_EYES -> if (langCode.startsWith("zh")) "漫画机甲" else "Manga-Robot"
        }
    }

    fun formatClockHm(now: LocalDateTime): String =
        now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))

    fun formatShortDate(now: LocalDateTime, langCode: String): String {
        val locale = when (langCode.lowercase(Locale.ROOT).take(2)) {
            "fr" -> Locale.FRENCH
            "en" -> Locale.ENGLISH
            "es" -> Locale("es")
            "zh" -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.FRENCH
        }
        val pattern = if (locale == Locale.SIMPLIFIED_CHINESE) "M月d日 EEE" else "EEE d MMM"
        return now.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun formatFocusRemaining(remainingSeconds: Int): String {
        val clamped = remainingSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
    }

    fun buildProactiveCheckIn(
        now: LocalDateTime,
        batteryPct: Int,
        langCode: String,
        picker: (Int) -> Int
    ): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val timeStr = formatClockHm(now)

        if (batteryPct in 1..15) {
            return DeskBuddyCompanionLine(
                emotion = Live2dEmotion.EMOTION_FATIGUE,
                text = when (code) {
                    "en" -> "Battery at $batteryPct% ($timeStr)... I'm getting sleepy, don't forget to plug me in!"
                    "es" -> "Batería al $batteryPct% ($timeStr)... me entra sueño, ¡acuérdate de cargarme!"
                    "zh" -> "电量只剩 $batteryPct% 了（$timeStr）…我快困了，别忘了充电哦！"
                    else -> "Batterie à $batteryPct% ($timeStr)... je commence à fatiguer, pense à me brancher !"
                }
            )
        }

        val hour = now.hour
        val pool: List<DeskBuddyCompanionLine> = when {
            hour in 6..10 -> listOf(
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_JOIE,
                    text = when (code) {
                        "en" -> "It's $timeStr — good morning! Ready for a focused day together?"
                        "es" -> "Son las $timeStr — ¡buenos días! ¿Listo para empezar el día?"
                        "zh" -> "现在是 $timeStr，早上好！准备好和我一起开启高效的一天了吗？"
                        else -> "Il est $timeStr — bonjour ! Prêt pour bien démarrer la journée ?"
                    }
                ),
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_CLIN_DOEIL,
                    text = when (code) {
                        "en" -> "$timeStr check-in from Alita: have a glass of water and stretch a bit!"
                        "es" -> "Aviso de Alita ($timeStr): ¡bebe un poco de agua y estírate!"
                        "zh" -> "Alita 报时（$timeStr）：喝口水活动一下筋骨吧！"
                        else -> "Petit coucou d'Alita ($timeStr) : pense à boire un verre d'eau et à t'étirer !"
                    },
                    switchBriefToAlita = true
                )
            )
            hour in 11..13 -> listOf(
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_CURIOSITE,
                    text = when (code) {
                        "en" -> "It's $timeStr — almost lunch time! What are we working on?"
                        "es" -> "Son las $timeStr — ¡casi hora de comer! ¿En qué trabajas?"
                        "zh" -> "已经 $timeStr 了，快到午饭时间啦，你在忙什么呢？"
                        else -> "Il est $timeStr — bientôt la pause déjeuner ! Tu avances sur quoi ?"
                    },
                    switchBriefToAlita = true
                )
            )
            hour in 14..18 -> listOf(
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_GROS_YEUX,
                    text = when (code) {
                        "en" -> "Clock check: $timeStr! Need a 25-min Focus timer or a quick chat with Alita?"
                        "es" -> "Son las $timeStr. ¿Activamos un temporizador Focus de 25 min o charlamos?"
                        "zh" -> "现在是 $timeStr！要开启 25 分钟专注计时，还是和 Alita 聊两句？"
                        else -> "Il est $timeStr ! On lance une session Focus de 25 min ou on discute un peu ?"
                    }
                ),
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_JOIE,
                    text = when (code) {
                        "en" -> "Hey, it's $timeStr — Alita here! Just checking in to keep you company at your desk."
                        "es" -> "Hola, son las $timeStr — ¡soy Alita! Paso a saludarte en tu escritorio."
                        "zh" -> "嗨，现在 $timeStr —— 我是 Alita！过来在桌面陪你一会儿。"
                        else -> "Coucou, il est $timeStr — c'est Alita ! Je veille sur ton bureau avec toi."
                    },
                    switchBriefToAlita = true
                )
            )
            hour in 19..22 -> listOf(
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_CALME,
                    text = when (code) {
                        "en" -> "It's $timeStr — nice quiet evening vibe on OLED mode. Everything going smoothly?"
                        "es" -> "Son las $timeStr — ambiente tranquilo de noche. ¿Todo bien?"
                        "zh" -> "现在是 $timeStr，夜色安静又省电。今天过得顺利吗？"
                        else -> "Il est $timeStr — ambiance calme du soir en mode OLED. Ta journée s'est bien passée ?"
                    },
                    switchBriefToAlita = true
                )
            )
            else -> listOf(
                DeskBuddyCompanionLine(
                    emotion = Live2dEmotion.EMOTION_FATIGUE,
                    text = when (code) {
                        "en" -> "It's already $timeStr... staying up late? Don't forget to rest!"
                        "es" -> "Ya son las $timeStr... ¿trasnochando? ¡No olvides descansar!"
                        "zh" -> "已经 $timeStr 了…熬夜可不好哦，记得早点休息！"
                        else -> "Il est déjà $timeStr... tu veilles tard ? N'oublie pas de te reposer !"
                    }
                )
            )
        }
        val idx = picker(pool.size).coerceIn(0, pool.lastIndex)
        return pool[idx]
    }

    fun shakeReaction(langCode: String, picker: (Int) -> Int): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val options = when (code) {
            "en" -> listOf(
                "Whoa! Careful, everything is spinning!",
                "Hey! Stop shaking my desk!"
            )
            "es" -> listOf(
                "¡Oye! ¡Qué mareo, deja de agitarme!",
                "¡Uau! ¡Cuidado que todo da vueltas!"
            )
            "zh" -> listOf(
                "哇啊！别晃啦，我头都要晕了！",
                "喂！小心点，屏幕都在震啦！"
            )
            else -> listOf(
                "Whoa ! Doucement, tout tourne là-dedans !",
                "Hé ! Arrête de me secouer sur le bureau !"
            )
        }
        return DeskBuddyCompanionLine(
            emotion = Live2dEmotion.EMOTION_SURPRISE,
            text = options[picker(options.size).coerceIn(0, options.lastIndex)]
        )
    }

    fun pomodoroCompleteReaction(langCode: String): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        return DeskBuddyCompanionLine(
            emotion = Live2dEmotion.EMOTION_JOIE,
            text = when (code) {
                "en" -> "25 min Focus complete! Awesome work, take a well-deserved break!"
                "es" -> "¡Sesión Focus de 25 min completada! ¡Buen trabajo, tómate un descanso!"
                "zh" -> "25 分钟专注计时完成！干得漂亮，好好休息一下吧！"
                else -> "Session Focus de 25 min terminée ! Bravo, prends une petite pause bien méritée !"
            },
            switchBriefToAlita = true
        )
    }

    fun buildAlitaCheckInPrompt(now: LocalDateTime, batteryPct: Int, langCode: String): String {
        val timeStr = formatClockHm(now)
        val batText = if (batteryPct in 0..100) " ($batteryPct% battery)" else ""
        return when (langCode.lowercase(Locale.ROOT).take(2)) {
            "en" -> "It is $timeStr$batText. Acting as my friendly Desk Buddy Alita on my desk, give me a short 1-sentence spontaneous greeting or helpful check-in mentioning the time, starting with an [EMOTION: ...] tag."
            "es" -> "Son las $timeStr$batText. Como mi compañero de escritorio Alita, dime en 1 frase corta algo espontáneo mencionando la hora y empezando con [EMOTION: ...]."
            "zh" -> "现在是 $timeStr$batText。作为桌面伙伴 Alita，请用简短的一句话主动和我打招呼并报时，开头加上 [EMOTION: ...] 标签。"
            else -> "Il est $timeStr$batText. En tant que mon compagnon de bureau Desk Buddy Alita, dis-moi une courte phrase spontanée et sympa (1 phrase max) en donnant l'heure, précédée d'une balise [EMOTION: ...]."
        }
    }

    fun resolveIdleActivity(
        now: LocalDateTime,
        nowMs: Long,
        baseCanonicalEmotion: String,
        isSpeaking: Boolean,
        focusActive: Boolean,
        isClockFocus: Boolean,
        manualOverride: DeskBuddyIdleActivity? = null
    ): DeskBuddyIdleActivity {
        if (isClockFocus) return DeskBuddyIdleActivity.NONE
        if (manualOverride != null && manualOverride != DeskBuddyIdleActivity.NONE) {
            return manualOverride
        }
        if (isSpeaking) return DeskBuddyIdleActivity.NONE
        if (baseCanonicalEmotion != Live2dEmotion.EMOTION_NORMAL && !focusActive) {
            return DeskBuddyIdleActivity.NONE
        }
        if (focusActive) {
            return DeskBuddyIdleActivity.MUSIC_HEADPHONES
        }
        val phaseMs = Math.floorMod(nowMs, IDLE_ACTIVITY_CYCLE_MS)
        if (phaseMs !in 12_000L until 24_000L) {
            return DeskBuddyIdleActivity.NONE
        }
        return when (now.hour) {
            in 6..10 -> DeskBuddyIdleActivity.COFFEE_BREAK
            in 11..21 -> DeskBuddyIdleActivity.MUSIC_HEADPHONES
            else -> DeskBuddyIdleActivity.COUNTING_SHEEP
        }
    }

    fun buildDailyBriefingLine(
        now: LocalDateTime,
        batteryPct: Int,
        weather: DeskBuddyWeatherInfo?,
        nextReminder: DeskBuddyReminder?,
        langCode: String
    ): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val timeStr = formatClockHm(now)
        val weatherPart = weather?.let {
            val cond = DeskBuddyWeatherService.conditionLabel(it.condition, code)
            when (code) {
                "en" -> "${it.cityName}: ${it.temperatureC}°C ($cond)"
                "es" -> "${it.cityName}: ${it.temperatureC}°C ($cond)"
                "zh" -> "${it.cityName} ${it.temperatureC}°C（$cond）"
                else -> "${it.cityName} : ${it.temperatureC}°C ($cond)"
            }
        }
        val remPart = nextReminder?.let { r ->
            val at = if (r.timeHm.isNotBlank()) "${r.timeHm} " else ""
            when (code) {
                "en" -> "Next: $at${r.title}"
                "es" -> "Próximo: $at${r.title}"
                "zh" -> "待办：$at${r.title}"
                else -> "Prochain rappel : $at${r.title}"
            }
        }
        val summary = when (code) {
            "en" -> listOfNotNull("It's $timeStr.", weatherPart, remPart ?: "No upcoming reminders today.").joinToString(" ")
            "es" -> listOfNotNull("Son las $timeStr.", weatherPart, remPart ?: "Sin recordatorios pendientes hoy.").joinToString(" ")
            "zh" -> listOfNotNull("现在是 $timeStr。", weatherPart, remPart ?: "今天暂无待办提醒。").joinToString(" ")
            else -> listOfNotNull("Il est $timeStr.", weatherPart, remPart ?: "Aucun rappel prévu aujourd'hui.").joinToString(" ")
        }
        val emotion = when {
            batteryPct in 1..15 -> Live2dEmotion.EMOTION_FATIGUE
            nextReminder != null -> Live2dEmotion.EMOTION_CURIOSITE
            else -> Live2dEmotion.EMOTION_JOIE
        }
        return DeskBuddyCompanionLine(
            emotion = emotion,
            text = summary,
            switchBriefToAlita = true
        )
    }

    fun buildDailyBriefingPrompt(
        now: LocalDateTime,
        batteryPct: Int,
        weather: DeskBuddyWeatherInfo?,
        nextReminder: DeskBuddyReminder?,
        langCode: String
    ): String {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val timeStr = formatClockHm(now)
        val weatherInfo = weather?.let {
            "${it.cityName} ${it.temperatureC}°C (${DeskBuddyWeatherService.conditionLabel(it.condition, code)})"
        } ?: "N/A"
        val remInfo = nextReminder?.let {
            val at = if (it.timeHm.isNotBlank()) "${it.timeHm} - " else ""
            "$at${it.title}"
        } ?: "none"
        val batText = if (batteryPct in 0..100) "$batteryPct%" else "unknown"
        return when (code) {
            "en" -> "Give a concise 2-sentence desk buddy briefing for $timeStr (weather: $weatherInfo, next reminder: $remInfo, battery: $batText). Start with [EMOTION: ...]."
            "es" -> "Haz un breve resumen de escritorio (máx 2 frases) para las $timeStr (clima: $weatherInfo, próximo recordatorio: $remInfo, batería: $batText). Empieza con [EMOTION: ...]."
            "zh" -> "请用不超过2句话做桌面简报：时间 $timeStr，天气 $weatherInfo，下一条提醒 $remInfo，电量 $batText。开头加 [EMOTION: ...]。"
            else -> "Fais-moi un court briefing bureau (2 phrases max) en tant qu'Alita : il est $timeStr, météo : $weatherInfo, prochain rappel : $remInfo, batterie : $batText. Commence par une balise [EMOTION: ...]."
        }
    }

    fun micWakeReaction(langCode: String, picker: (Int) -> Int): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val options = when (code) {
            "en" -> listOf(
                "I heard you! What's up?",
                "Yes? Alita is listening!"
            )
            "es" -> listOf(
                "¡Te escucho! ¿Qué pasa?",
                "¿Sí? ¡Alita está atenta!"
            )
            "zh" -> listOf(
                "我听到你啦！有什么事吗？",
                "嗯？Alita 正在听哦！"
            )
            else -> listOf(
                "Je t'ai entendu ! Tu voulais me dire quelque chose ?",
                "Oui ? Je t'écoute !"
            )
        }
        return DeskBuddyCompanionLine(
            emotion = Live2dEmotion.EMOTION_CURIOSITE,
            text = options[picker(options.size).coerceIn(0, options.lastIndex)]
        )
    }

    fun deskGuardArmedLine(langCode: String): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        return DeskBuddyCompanionLine(
            emotion = Live2dEmotion.EMOTION_SERIEUX,
            text = when (code) {
                "en" -> "Desk Guard armed! Don't touch anything — I'm watching your desk."
                "es" -> "¡Modo Guardián activado! Vigilo tu escritorio contra movimientos o ruidos."
                "zh" -> "桌面哨兵模式已开启！我会帮你盯着桌面的动静。"
                else -> "Mode Gardien activé ! Je surveille ton bureau contre tout mouvement ou bruit suspect."
            }
        )
    }

    fun deskGuardAlertLine(timeHm: String, isAudioTrigger: Boolean, langCode: String): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val text = when (code) {
            "en" -> if (isAudioTrigger) {
                "🚨 Alert ($timeHm): Loud sound detected near your desk!"
            } else {
                "🚨 Alert ($timeHm): Someone moved or touched your desk!"
            }
            "es" -> if (isAudioTrigger) {
                "🚨 Alerta ($timeHm): ¡Se detectó un sonido fuerte cerca de tu escritorio!"
            } else {
                "🚨 Alerta ($timeHm): ¡Alguien movió o tocó tu escritorio!"
            }
            "zh" -> if (isAudioTrigger) {
                "🚨 警报（$timeHm）：检测到桌面附近有异常声响！"
            } else {
                "🚨 警报（$timeHm）：检测到有人移动或触碰了设备！"
            }
            else -> if (isAudioTrigger) {
                "🚨 Alerte ($timeHm) : Un bruit fort a été détecté près de ton bureau !"
            } else {
                "🚨 Alerte ($timeHm) : Quelqu'un a bougé ou touché ton bureau !"
            }
        }
        return DeskBuddyCompanionLine(
            emotion = Live2dEmotion.EMOTION_COLERE,
            text = text
        )
    }

    fun wellnessReminderLine(isHydration: Boolean, langCode: String): DeskBuddyCompanionLine {
        val code = langCode.lowercase(Locale.ROOT).take(2)
        val text = if (isHydration) {
            when (code) {
                "en" -> "💧 Hydration break: take a few sips of water to stay sharp!"
                "es" -> "💧 Pausa de hidratación: ¡bebe un poco de agua para seguir al 100%!"
                "zh" -> "💧 喝水提醒：记得喝口水补充水分哦！"
                else -> "💧 Pause hydratation : bois un grand verre d'eau pour garder les idées claires !"
            }
        } else {
            when (code) {
                "en" -> "👀 20-20-20 rule: look 20 ft away for 20 seconds to rest your eyes!"
                "es" -> "👀 Regla 20-20-20: mira a lo lejos durante 20 segundos para descansar la vista."
                "zh" -> "👀 20-20-20 护眼时间：向远处眺望 20 秒，让眼睛放松一下吧！"
                else -> "👀 Règle 20-20-20 : regarde au loin pendant 20 secondes pour reposer tes yeux !"
            }
        }
        return DeskBuddyCompanionLine(
            emotion = if (isHydration) Live2dEmotion.EMOTION_JOIE else Live2dEmotion.EMOTION_CALME,
            text = text
        )
    }
}
