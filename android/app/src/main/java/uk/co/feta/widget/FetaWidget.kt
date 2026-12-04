package uk.co.feta.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.Executors

internal val executor = Executors.newSingleThreadExecutor()
internal fun prefs(c: Context) = c.getSharedPreferences("feta", Context.MODE_PRIVATE)
internal fun widgetIds(c: Context) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,FetaWidget::class.java))
internal fun refresh(c: Context) {
    val p = prefs(c)
    val person = p.getString("person","").orEmpty()
    if (person.isNotEmpty()) {
        val snapshot = Model.snapshot(Api.state(),person)
        p.edit().putString("snapshot",snapshot.toString()).putString("error","").apply()
    }
}
internal fun renderAll(c: Context) = widgetIds(c).forEach { FetaWidget.render(c,it) }

class FetaWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(c,it) }
        val pending = goAsync()
        executor.execute { try { refresh(c) } catch (_: Exception) { prefs(c).edit().putString("error","Offline · tap to retry").apply() } finally { renderAll(c); pending.finish() } }
    }
    override fun onDeleted(c: Context, ids: IntArray) {
        ids.forEach { prefs(c).edit().remove("mode"+it).apply() }
    }
    override fun onReceive(c: Context, i: Intent) {
        if(i.action != "uk.co.feta.widget.ACTION") { super.onReceive(c,i); return }
        val id = i.getIntExtra("id",-1)
        if(id !in widgetIds(c)) return
        val cmd = i.getStringExtra("cmd").orEmpty()
        val token = i.getStringExtra("token").orEmpty()
        val p = prefs(c)
        val person = p.getString("person","").orEmpty()
        if(cmd in listOf("home","health","energy","quick")) {
            p.edit().putString("mode"+id,cmd).apply(); render(c,id); return
        }
        if(person.isEmpty()) {
            val e = p.edit()
            when {
                cmd == "job" -> e.putString("mode"+id,"job")
                cmd.startsWith("h:") -> e.putString("demoHealth",cmd.substringAfter(":")).putString("mode"+id,"home")
                cmd.startsWith("e:") -> e.putInt("demoEnergy",cmd.substringAfter(":").toInt()).putString("mode"+id,"home")
                cmd == "demoDone" && token == p.getInt("demoJob",0).toString() -> e.putInt("demoJob",(p.getInt("demoJob",0)+1).coerceAtMost(2)).putString("mode"+id,"home")
                cmd.startsWith("start:") -> e.putString("demoStarted",if(cmd.endsWith("wash")) "Wash started" else "Dishes started").putString("mode"+id,"home")
                cmd == "refresh" -> e.putString("mode"+id,"home")
            }
            e.apply(); renderAll(c); return
        }
        p.edit().putString("mode"+id,"busy").apply(); render(c,id)
        val pending = goAsync()
        executor.execute {
            try {
                // Ignore work queued before a profile switch.
                if (prefs(c).getString("person","") != person) return@execute
                var s = Api.state()
                val before = Model.snapshot(s,person)
                when {
                    cmd == "job" -> { }
                    cmd.startsWith("h:") -> {
                        val desired = cmd == "h:Okay"
                        if(before.optBoolean("health") != desired) s = Api.health(person)
                    }
                    cmd.startsWith("e:") -> { val n = cmd.substringAfter(":").toInt(); require(n in 1..5); s = Api.person(person,"capacity",n) }
                    cmd.startsWith("do:") -> {
                        val j = Model.job(s) ?: error("Job already changed")
                        require(j.token == token) { "Job changed; check again" }
                        val action = cmd.substringAfter(":")
                        require(Model.actions(j.state,before.optBoolean("dryerBusy")).any { it.second == action }) { "Action no longer available" }
                        s = if(action=="dishes") Api.dishes(person) else Api.laundry(j.id,person,action)
                    }
                    cmd == "start:wash" -> {
                        require(!before.optBoolean("washerBusy")) { "Washer is occupied" }
                        val existing = Model.loads(s)
                        val waiting = existing.firstOrNull { it.optString("stateId")=="waiting" }
                        val load = waiting ?: run {
                            s = Api.createLaundry(person)
                            val oldIds = existing.map { it.getString("id") }.toSet()
                            Model.loads(s).singleOrNull { it.getString("id") !in oldIds && it.optString("stateId")=="waiting" }
                                ?: error("Load created; open FETA to start it")
                        }
                        s = Api.laundry(load.getString("id"),person,"start-wash")
                    }
                    cmd == "start:dishes" -> {
                        require(before.optString("dishState") == "filling") { "Dishwasher must be filling" }
                        s = Api.dishes(person)
                    }
                    cmd == "refresh" -> {}
                }
                if(p.getString("person","") == person) p.edit().putString("snapshot",Model.snapshot(s,person).toString())
                    .putString("error","").putString("mode"+id,if(cmd=="job") "job" else "home").apply()
            } catch (_: Exception) {
                p.edit().putString("error","Check FETA · tap retry").putString("mode"+id,"home").apply()
            } finally { renderAll(c); pending.finish() }
        }
    }
    companion object {
        private data class Cell(val icon: String,val title: String,val subtitle: String,val cmd: String,val token: String = "")
        private fun action(c: Context,id: Int,cell: Cell): PendingIntent {
            val intent = Intent(c,FetaWidget::class.java).setAction("uk.co.feta.widget.ACTION")
                .setData(Uri.Builder().scheme("feta").authority("widget").appendPath(id.toString()).appendPath(cell.cmd).appendPath(cell.token).build())
                .putExtra("id",id).putExtra("cmd",cell.cmd).putExtra("token",cell.token)
            return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        internal fun render(c: Context,id: Int) {
            val p = prefs(c)
            val live = !p.getString("person","").isNullOrEmpty()
            val snap = runCatching { JSONObject(p.getString("snapshot","{}")!!) }.getOrDefault(JSONObject())
            val mode = p.getString("mode"+id,"home")
            val back = Cell("‹","Back","","home")
            val demoJob = p.getInt("demoJob",0)
            val health = if(live) {
                if(snap.optString("date") != LocalDate.now().toString()) "Check today" else if(snap.optBoolean("health")) "Okay" else "Not checked"
            } else p.getString("demoHealth","Good").orEmpty()
            val energy = if(live) snap.optInt("energy",3) else p.getInt("demoEnergy",3)
            val job = if(live) snap.optString("job","Refresh") else listOf("Wash ready","Dishes ready","All clear")[demoJob]
            val cells = when(mode) {
                "busy" -> listOf(Cell("…","Updating","FETA","noop"))
                "health" -> if(live) listOf(back,Cell("♥","Okay","Feeling okay","h:Okay"),Cell("♡","Not okay","Clear check","h:Not okay")) else
                    listOf("Poor","Okay","Good","Great").mapIndexed { n,v -> Cell(listOf("☹","•","☺","♥")[n],v,"","h:"+v) }
                "energy" -> (1..5).map { Cell(if(it==energy) "●" else "○",it.toString(),if(it==1) "Low" else if(it==5) "High" else "","e:"+it) }
                "quick" -> listOf(back,Cell("🧺","Start wash",if(live&&snap.optBoolean("washerBusy")) "Occupied" else "","start:wash"),Cell("🍽","Run dishes",if(live&&snap.optString("dishState")!="filling") "Check first" else "","start:dishes"),Cell("↻","Refresh","","refresh"))
                "job" -> if(live) listOf(back)+Model.actions(snap.optString("jobState"),snap.optBoolean("dryerBusy")).map { Cell("✓",it.first,"", "do:"+it.second,snap.optString("token")) } else
                    if(demoJob==2) listOf(back,Cell("✓","All clear","","home")) else listOf(back,Cell("✓",if(demoJob==0) "Moved to dryer" else "Unloaded","","demoDone",demoJob.toString()))
                else -> listOf(Cell("♥","Health",health,"health"),Cell("ϟ","Energy",energy.toString()+"/5","energy"),
                    if(p.getString("error","").isNullOrEmpty()) Cell(if(job=="All clear") "✓" else "🧺",job,if(live) snap.optString("subtitle") else "Demo","job") else Cell("↻","Retry","Check FETA","refresh"),
                    Cell("+","Quick action",if(live) "Start" else p.getString("demoStarted","Demo").orEmpty(),"quick"))
            }
            val views = RemoteViews(c.packageName,R.layout.widget)
            views.removeAllViews(R.id.cells)
            cells.forEach { cell ->
                val v = RemoteViews(c.packageName,R.layout.cell)
                v.setTextViewText(R.id.icon,cell.icon); v.setTextViewText(R.id.title,cell.title); v.setTextViewText(R.id.subtitle,cell.subtitle)
                v.setContentDescription(R.id.cell,listOf(cell.title,cell.subtitle).joinToString(" "))
                if(cell.cmd!="noop") v.setOnClickPendingIntent(R.id.cell,action(c,id,cell))
                views.addView(R.id.cells,v)
            }
            AppWidgetManager.getInstance(c).updateAppWidget(id,views)
        }
    }
}
