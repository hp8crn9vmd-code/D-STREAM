package com.yegorkapomidorka.headswap.link.car

/** Какой вариант раздела «По воздуху» показать. CHOOSE - выбор способа; SETUP - «Настройте один раз»; READY - всё задано, этап OFF; STATE - карточка со ступеньками; BOX_WAIT - компактное «Жду бокс». */
enum class LegacyWlKind { CHOOSE, SETUP, READY, STATE, BOX_WAIT }

enum class LegacyWlTitle { WAITING_CAR, CONNECTED, CONNECTING, HOTSPOT_OFF, NO_BOX_WIFI }

/** Цвет точки у заголовка: pri / ok / warn. */
enum class LegacyWlDot { PRI, OK, WARN }

enum class LegacyWlStep { BT_CAR, WIFI_DIRECT, JOIN_CAR_WIFI, HOTSPOT, CAR_IN_NET, BT_BOX, WIFI_BOX, CAR_LIVE }

enum class LegacyWlStepState { DONE, ACTIVE, WAIT, ERROR }

enum class LegacyWlMain { NONE, PICK_CAR, PICK_BOX, FLASH_BOX, SAVE_NET, WAIT_WIFI, CONNECT_BOX, HOTSPOT_ON, OPEN_WIFI }

/** Обводная кнопка под основной (кроме «Остановить»). */
enum class LegacyWlSecondary { NONE, ALREADY_FLASHED, RESTORE_STOCK }

/** Что рисовать. Рисовалка читает только это (плюс имена и тексты, которых здесь нет: устройство, SSID, CarLifeState.wireless). */
data class LegacyWlScreen(
    val kind: LegacyWlKind,
    val mode: WlMode,
    /** Строка «Машина/Сеть/Бокс запомнены · имя · Забыть». */
    val deviceRow: Boolean = false,
    val title: LegacyWlTitle? = null,
    val dot: LegacyWlDot = LegacyWlDot.PRI,
    val steps: List<Pair<LegacyWlStep, LegacyWlStepState>> = emptyList(),
    val main: LegacyWlMain = LegacyWlMain.NONE,
    val stop: Boolean = false,
    /** Бокс прошит, но не выбран: сверху строка «Бокс прошит · имя», шаги короче. */
    val flashedRow: Boolean = false,
    val secondary: LegacyWlSecondary = LegacyWlSecondary.NONE,
)

/** Чистая логика экрана «По воздуху», без android.*: проверяется JVM-тестами. */
object LegacyWlScreenLogic {
    /**
     * [choosing] - человек нажал «Сменить». [deviceSet] - машина (P2P) или бокс (BOX) выбраны, [netSet] - сеть машины задана,
     * [btNear] - Bluetooth запомненной машины на связи (бокс не смотрим: звуковых профилей у него нет), [hotspotUp] - точка доступа телефона включена,
     * [flashed] - бокс прошит нашей прошивкой (`WlModePrefs.flashed()`); смотрим только в режиме BOX, пока бокс не выбран.
     */
    fun screen(
        mode: WlMode,
        choosing: Boolean,
        stage: WlStage,
        deviceSet: Boolean,
        netSet: Boolean,
        btNear: Boolean,
        hotspotUp: Boolean,
        flashed: Boolean = false,
    ): LegacyWlScreen {
        if (mode == WlMode.NONE || choosing) return LegacyWlScreen(LegacyWlKind.CHOOSE, mode)
        val off = stage == WlStage.OFF
        val up = stage == WlStage.UP
        // звено между телефоном и машиной: группа Wi-Fi Direct, сеть машины
        val link = when (stage) {
            WlStage.LINK, WlStage.UP -> LegacyWlStepState.DONE
            WlStage.WAIT -> LegacyWlStepState.ACTIVE
            else -> LegacyWlStepState.WAIT
        }
        val live = if (up) LegacyWlStepState.DONE else LegacyWlStepState.WAIT
        val waiting = if (up) LegacyWlTitle.CONNECTED else LegacyWlTitle.WAITING_CAR
        val dot = if (up) LegacyWlDot.OK else LegacyWlDot.PRI
        fun state(title: LegacyWlTitle, steps: List<Pair<LegacyWlStep, LegacyWlStepState>>, d: LegacyWlDot = dot, main: LegacyWlMain = LegacyWlMain.NONE) =
            LegacyWlScreen(LegacyWlKind.STATE, mode, deviceRow = mode != WlMode.HOTSPOT, title = title, dot = d, steps = steps, main = main, stop = true)
        return when (mode) {
            WlMode.P2P -> when {
                !deviceSet -> LegacyWlScreen(LegacyWlKind.SETUP, mode, main = LegacyWlMain.PICK_CAR)
                off -> LegacyWlScreen(LegacyWlKind.READY, mode, deviceRow = true, main = LegacyWlMain.WAIT_WIFI)
                else -> state(waiting, listOf(
                    LegacyWlStep.BT_CAR to if (btNear) LegacyWlStepState.DONE else LegacyWlStepState.WAIT,
                    LegacyWlStep.WIFI_DIRECT to link,
                    LegacyWlStep.CAR_LIVE to live,
                ))
            }
            WlMode.CAR_WIFI -> when {
                !netSet -> LegacyWlScreen(LegacyWlKind.SETUP, mode, main = LegacyWlMain.SAVE_NET)
                off -> LegacyWlScreen(LegacyWlKind.READY, mode, deviceRow = true, main = LegacyWlMain.WAIT_WIFI)
                else -> state(waiting, listOf(LegacyWlStep.JOIN_CAR_WIFI to link, LegacyWlStep.CAR_LIVE to live))
            }
            WlMode.HOTSPOT -> when {
                off -> LegacyWlScreen(LegacyWlKind.SETUP, mode, main = LegacyWlMain.WAIT_WIFI)
                hotspotUp || up -> state(waiting, listOf(
                    LegacyWlStep.HOTSPOT to LegacyWlStepState.DONE,
                    LegacyWlStep.CAR_IN_NET to if (up) LegacyWlStepState.DONE else LegacyWlStepState.ACTIVE,
                    LegacyWlStep.CAR_LIVE to live,
                ))
                else -> state(LegacyWlTitle.HOTSPOT_OFF, listOf(
                    LegacyWlStep.HOTSPOT to LegacyWlStepState.ERROR,
                    LegacyWlStep.CAR_IN_NET to LegacyWlStepState.WAIT,
                    LegacyWlStep.CAR_LIVE to LegacyWlStepState.WAIT,
                ), LegacyWlDot.WARN, LegacyWlMain.HOTSPOT_ON)
            }
            else -> when {      // BOX
                !deviceSet && !flashed -> LegacyWlScreen(LegacyWlKind.SETUP, mode, main = LegacyWlMain.FLASH_BOX, secondary = LegacyWlSecondary.ALREADY_FLASHED)
                !deviceSet -> LegacyWlScreen(LegacyWlKind.SETUP, mode, main = LegacyWlMain.PICK_BOX, flashedRow = true, secondary = LegacyWlSecondary.RESTORE_STOCK)
                stage == WlStage.OFF || stage == WlStage.WAIT -> LegacyWlScreen(
                    LegacyWlKind.BOX_WAIT, mode, deviceRow = true,
                    main = if (off) LegacyWlMain.CONNECT_BOX else LegacyWlMain.NONE, stop = !off,
                )
                stage == WlStage.NO_LINK -> state(LegacyWlTitle.NO_BOX_WIFI, listOf(
                    LegacyWlStep.BT_BOX to LegacyWlStepState.DONE,
                    LegacyWlStep.WIFI_BOX to LegacyWlStepState.ERROR,
                    LegacyWlStep.CAR_LIVE to LegacyWlStepState.WAIT,
                ), LegacyWlDot.WARN, LegacyWlMain.OPEN_WIFI)
                else -> state(if (up) LegacyWlTitle.CONNECTED else LegacyWlTitle.CONNECTING, listOf(
                    LegacyWlStep.BT_BOX to LegacyWlStepState.DONE,
                    LegacyWlStep.WIFI_BOX to LegacyWlStepState.DONE,
                    LegacyWlStep.CAR_LIVE to if (up) LegacyWlStepState.DONE else LegacyWlStepState.ACTIVE,
                ))
            }
        }
    }

    /** Нужен ли ответ [CarBtState.check] для этого экрана: иначе Bluetooth не опрашиваем. */
    fun needsBt(mode: WlMode, deviceSet: Boolean, stage: WlStage): Boolean = deviceSet && when (mode) {
        WlMode.P2P -> stage != WlStage.OFF
        else -> false
    }
}
