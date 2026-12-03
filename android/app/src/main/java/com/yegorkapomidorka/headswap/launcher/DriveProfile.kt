package com.yegorkapomidorka.headswap.launcher

/** Product contract: two fixed roles, three user-selected apps, one voice assistant. */
object DriveProfile {
    const val MAPS_PACKAGE = "com.google.android.apps.maps"
    const val CUSTOM_COUNT = 3
    const val SLOT_COUNT = 6 // five visible apps plus a separate voice role
    const val VISIBLE_APP_COUNT = 5
    val assistantPackages = setOf("com.google.android.apps.bard", "com.google.android.googlequicksearchbox")

    enum class Role { MAPS, PHONE, CUSTOM_1, CUSTOM_2, CUSTOM_3, GEMINI }
    enum class Availability { AVAILABLE, NOT_SELECTED, NOT_INSTALLED, NOT_CONFIGURED }
    data class Slot(val role: Role, val ref: AppRef?, val availability: Availability)
    data class Selection(val custom: List<AppRef?> = List(CUSTOM_COUNT) { null }) {
        init { require(custom.size == CUSTOM_COUNT) }
    }

    /** Do not auto-fill missing apps or substitute a different package. */
    fun normalize(selection: Selection, ownPackage: String, dialerPackage: String?): Selection {
        val used = mutableSetOf(MAPS_PACKAGE, ownPackage)
        used.addAll(assistantPackages)
        dialerPackage?.let { used.add(it) }
        return Selection(selection.custom.map { ref ->
            ref?.takeIf { it.pkg.isNotBlank() && it.cls.isNotBlank() && used.add(it.pkg) }
        })
    }

    fun choose(selection: Selection, index: Int, ref: AppRef?, installed: Set<AppRef>,
               ownPackage: String, dialerPackage: String?): Selection? {
        if (index !in 0 until CUSTOM_COUNT) return null
        if (ref != null && ref !in installed) return null
        val next = selection.custom.toMutableList().apply { this[index] = ref }
        val candidate = Selection(next)
        val normalized = normalize(candidate, ownPackage, dialerPackage)
        return normalized.takeIf { it == candidate }
    }

    /** Gemini availability is provided by the platform adapter, not inferred from installation. */
    fun slots(selection: Selection, catalog: List<AppRef>, ownPackage: String,
              dialerPackage: String?, geminiConfigured: Boolean): List<Slot> {
        val selected = normalize(selection, ownPackage, dialerPackage)
        fun fixed(role: Role, pkg: String?): Slot {
            val ref = catalog.firstOrNull { it.pkg == pkg }
            return Slot(role, ref, when {
                pkg == null -> Availability.NOT_CONFIGURED
                ref == null -> Availability.NOT_INSTALLED
                else -> Availability.AVAILABLE
            })
        }
        return listOf(fixed(Role.MAPS, MAPS_PACKAGE), fixed(Role.PHONE, dialerPackage)) +
            selected.custom.mapIndexed { i, ref ->
                Slot(Role.entries[i + 2], ref, when {
                    ref == null -> Availability.NOT_SELECTED
                    ref !in catalog -> Availability.NOT_INSTALLED
                    else -> Availability.AVAILABLE
                })
            } + Slot(Role.GEMINI, null,
                if (geminiConfigured) Availability.AVAILABLE else Availability.NOT_CONFIGURED)
    }

    /** The assistant is not an app tile. Availability never creates a sixth icon. */
    fun visibleApps(slots: List<Slot>): List<Slot> =
        slots.filter { it.role != Role.GEMINI }.take(VISIBLE_APP_COUNT)

    /** Assistant readiness remains separate from app selection and visual layout. */
    fun voiceSlot(slots: List<Slot>): Slot? = slots.firstOrNull { it.role == Role.GEMINI }

    fun encode(selection: Selection): String = selection.custom.joinToString("\n") { it?.key.orEmpty() }

    fun decode(raw: String?): Selection {
        val lines = raw.orEmpty().split('\n')
        return Selection(List(CUSTOM_COUNT) { i -> lines.getOrNull(i)?.let(AppRef::parse) })
    }
}
