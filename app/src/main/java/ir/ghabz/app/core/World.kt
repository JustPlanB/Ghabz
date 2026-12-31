package ir.ghabz.app.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

/** state فقط دادهٔ خود ساختمان است؛ صندوق بررسی، پیامک‌های دیده‌شده و تنظیمات مشترک در World می‌مانند */
@Serializable
data class Building(val id: String, val state: AppState)

/**
 * همهٔ ساختمان‌ها. صفحه‌ها و Engine همیشه با یک AppState کار می‌کنند: view آن را با بخش مشترک می‌سازد و put
 * نتیجه را به جای خودش برمی‌گرداند.
 */
@Serializable
data class World(
    val version: Int = 2,
    val current: String = FIRST,
    val buildings: List<Building> = listOf(Building(FIRST, AppState())),
    val inbox: List<InboxItem> = emptyList(),
    val seen: List<Seen> = emptyList(),
    val lastScan: Long = 0,
) {
    fun view(id: String = current): AppState {
        val b = buildings.first { it.id == id }
        val foreign = HashMap<String, String>()
        for (o in buildings) if (o.id != id) for (u in o.state.allUnits) for ((t, i) in u.ids)
            foreign[SmsParser.cleanId(i).trimStart('0')] = "${t.fa} ${u.name} در ${o.state.settings.buildingName}"
        return b.state.copy(inbox = inbox.filter { it.building == null || it.building == id }, seen = seen, lastScan = lastScan, foreignIds = foreign)
    }

    fun put(id: String, s: AppState): World {
        val own = s.copy(inbox = emptyList(), seen = emptyList(), lastScan = 0, foreignIds = emptyMap())
        fun Settings.shared(o: Settings) = copy(toman = o.toman, reminders = o.reminders, reminderDays = o.reminderDays, payApp = o.payApp, theme = o.theme)
        return copy(
            buildings = buildings.map { b -> if (b.id == id) Building(id, own) else b.copy(state = b.state.copy(settings = b.state.settings.shared(s.settings))) },
            // پیامکی که واحدش معلوم است مال همین ساختمان است؛ ناشناس‌ها در همه دیده می‌شوند
            inbox = inbox.filter { it.building != null && it.building != id } + s.inbox.map { it.copy(building = if (it.unitId != null) id else null) },
            seen = s.seen, lastScan = s.lastScan,
        )
    }

    fun edit(id: String = current, f: (AppState) -> AppState): World { val v = view(id); val n = f(v); return if (n == v) this else put(id, n) }

    /** پیامک به ساختمانی می‌رود که شناسه‌اش آنجاست، هر ساختمانی که باز باشد */
    fun processSms(text: String, sender: String?, at: Long): Triple<World, Event?, String> {
        val t = Fa.normalize(text)
        val id = buildings.firstOrNull { Engine.match(it.state, t).isNotEmpty() }?.id ?: current
        val v = view(id); val (n, e) = Engine.processSms(v, text, sender, at)
        return Triple(if (n === v) this else put(id, n), e, id)
    }

    fun switch(id: String) = if (buildings.any { it.id == id }) copy(current = id) else this
    fun each(f: (AppState) -> AppState): World = buildings.fold(this) { w, b -> w.edit(b.id, f) }

    fun add(name: String, floors: Int, perFloor: Int): World {
        val id = UUID.randomUUID().toString()
        val units = (1..floors).flatMap { f -> (1..perFloor).map { k -> ((f - 1) * perFloor + k).let { n -> AptUnit(UUID.randomUUID().toString(), f, "واحد " + Fa.digits("$n"), no = n) } } }
        val s = AppState(units = units, settings = view().settings.copy(buildingName = name.trim().ifEmpty { "ساختمان " + Fa.digits("${buildings.size + 1}") }, monthlyCharge = 0, split = SplitMode.EQUAL))
        return copy(buildings = buildings + Building(id, s), current = id)
    }

    /** آخرین ساختمان حذف نمی‌شود */
    fun remove(id: String): World {
        val b = buildings.find { it.id == id } ?: return this
        if (buildings.size == 1) return this
        val hashes = b.state.bills.mapNotNull { it.sms?.let(Engine::hash) }.toSet()
        val left = buildings - b
        return copy(
            buildings = left, current = if (current == id) left[0].id else current, seen = seen.filter { it.hash !in hashes },
            inbox = inbox.map { if (it.building == id) it.copy(building = null, unitId = null, reason = InboxItem.Reason.UNKNOWN_ID) else it },
        )
    }

    fun infos(today: LocalDate) = buildings.map { b ->
        BuildingInfo(b.id, b.state.settings.buildingName, b.state.floors.size, b.state.units.size, b.id == current, Engine.unpaidBills(b.state).any { Engine.status(b.state, it, today) == Status.OVERDUE })
    }

    companion object {
        const val FIRST = "first"
        /** دادهٔ نسخه‌های تک‌ساختمانی */
        fun of(s: AppState) = World(buildings = listOf(Building(FIRST, AppState()))).put(FIRST, s)
    }
}

data class BuildingInfo(val id: String, val name: String, val floors: Int, val units: Int, val current: Boolean, val overdue: Boolean)
