package uk.co.feta.widget

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.widget.*
import android.view.View
import android.text.InputType
import android.appwidget.AppWidgetManager
import android.content.ComponentName

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = prefs(this)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32,60,32,32) }
        val status = TextView(this).apply { text = if(p.getString("person","").isNullOrEmpty()) "Demo mode — no live changes" else "Connected to FETA" }
        val people = Spinner(this)
        val pin = EditText(this).apply { hint = "Your four-digit FETA PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD; filters = arrayOf(android.text.InputFilter.LengthFilter(4)) }
        var ids = emptyList<String>()
        fun button(label: String, click: (View)->Unit) = Button(this).apply { text=label; setOnClickListener(click) }.also { panel.addView(it) }
        panel.addView(TextView(this).apply { text="FETA home screen"; textSize=25f })
        panel.addView(status)
        button("Add home screen widget") {
            val m = AppWidgetManager.getInstance(this)
            if(m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(this,FetaWidget::class.java),null,null)
            else status.text="Long-press your home screen, select Widgets, then FETA."
        }
        panel.addView(TextView(this).apply { text="Try the demo first, or connect your existing household below." })
        button("Load household profiles") {
            status.text="Loading…"
            executor.execute {
                try {
                    val list=Api.state().items("people")
                    runOnUiThread { ids=list.map { it.getString("id") }; people.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,list.map { it.optString("name") }); status.text="Choose your profile" }
                } catch(_:Exception) { runOnUiThread { status.text="Could not load household" } }
            }
        }
        panel.addView(people); panel.addView(pin)
        button("Connect live FETA") {
            val id=ids.getOrNull(people.selectedItemPosition)
            val code=pin.text.toString()
            if(id==null || !code.matches(Regex("[0-9]{4}"))) { status.text="Choose a profile and enter your PIN"; return@button }
            pin.text.clear(); status.text="Checking PIN…"
            executor.execute {
                try {
                    require(Api.auth(id,code))
                    val snapshot=Model.snapshot(Api.state(),id)
                    p.edit().putString("person",id).putString("snapshot",snapshot.toString()).putString("error","").apply()
                    widgetIds(this).forEach { p.edit().putString("mode"+it,"home").apply() }
                    renderAll(this); runOnUiThread { status.text="Connected. Widget actions now change live FETA." }
                } catch(_:Exception) { runOnUiThread { status.text="PIN or connection failed" } }
            }
        }
        button("Switch to demo / disconnect") {
            executor.execute {
                p.edit().remove("person").remove("snapshot").remove("error").apply()
                widgetIds(this).forEach { p.edit().putString("mode"+it,"home").apply() }
                renderAll(this); runOnUiThread { status.text="Demo mode — no live changes" }
            }
        }
        button("Open FETA web app") { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(Api.BASE))) }
        setContentView(ScrollView(this).apply { addView(panel) })
    }
}
