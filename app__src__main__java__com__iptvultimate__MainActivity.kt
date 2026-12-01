package com.iptvultimate

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {
    private val defaultUrl = "https://iptv-org.github.io/iptv/languages/fra.m3u"
    private var all: List<Channel> = emptyList()
    private var group = "Tous"
    private var onlyFavs = false
    private val favs = mutableSetOf<String>()
    private val prefs by lazy { getSharedPreferences("iptv", MODE_PRIVATE) }
    private lateinit var adapter: Adapter
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var spinner: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        favs.addAll(prefs.getStringSet("favs", emptySet()) ?: emptySet())
        status = findViewById(R.id.status)
        search = findViewById(R.id.search)
        spinner = findViewById(R.id.groups)
        adapter = Adapter()
        findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = refresh()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                group = p?.getItemAtPosition(pos) as String; refresh()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        findViewById<Button>(R.id.btnFav).setOnClickListener {
            onlyFavs = !onlyFavs
            (it as Button).text = if (onlyFavs) "★ Tous" else "★ Favoris"
            refresh()
        }
        findViewById<Button>(R.id.btnPlaylist).setOnClickListener { askPlaylist() }
        load(prefs.getString("playlist", defaultUrl) ?: defaultUrl)
    }

    private fun askPlaylist() {
        val input = EditText(this).apply {
            hint = "https://.../liste.m3u"
            setText(prefs.getString("playlist", defaultUrl))
        }
        AlertDialog.Builder(this).setTitle("URL de la playlist M3U").setView(input)
            .setPositiveButton("Charger") { _, _ ->
                val u = input.text.toString().trim()
                if (u.isNotEmpty()) { prefs.edit().putString("playlist", u).apply(); load(u) }
            }
            .setNeutralButton("Par défaut") { _, _ ->
                prefs.edit().putString("playlist", defaultUrl).apply(); load(defaultUrl)
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun load(url: String) {
        status.text = "Chargement..."
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    c.instanceFollowRedirects = true
                    M3uParser.parse(c.inputStream.bufferedReader().readText())
                }
            }
            res.onSuccess { list ->
                all = list
                val groups = listOf("Tous") + list.map { it.group }.distinct().sorted()
                spinner.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, groups)
                group = "Tous"
                refresh()
            }.onFailure { status.text = "Erreur : ${it.message}" }
        }
    }

    private fun refresh() {
        val q = search.text.toString().trim().lowercase()
        val list = all.filter {
            (group == "Tous" || it.group == group) &&
            (!onlyFavs || it.url in favs) &&
            (q.isEmpty() || it.name.lowercase().contains(q))
        }
        adapter.items = list
        adapter.notifyDataSetChanged()
        status.text = "${list.size} chaîne(s) — appui long = favori"
    }

    private fun toggleFav(c: Channel) {
        if (!favs.add(c.url)) favs.remove(c.url)
        prefs.edit().putStringSet("favs", favs.toSet()).apply()
        Toast.makeText(this, if (c.url in favs) "Ajouté aux favoris" else "Retiré des favoris", Toast.LENGTH_SHORT).show()
        adapter.notifyDataSetChanged()
    }

    inner class Adapter : RecyclerView.Adapter<Adapter.VH>() {
        var items: List<Channel> = emptyList()
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.name)
            val grp: TextView = v.findViewById(R.id.group)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) =
            VH(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: VH, i: Int) {
            val c = items[i]
            h.name.text = (if (c.url in favs) "★ " else "") + c.name
            h.grp.text = c.group
            h.itemView.setOnClickListener {
                startActivity(Intent(this@MainActivity, PlayerActivity::class.java)
                    .putExtra("url", c.url).putExtra("name", c.name))
            }
            h.itemView.setOnLongClickListener { toggleFav(c); true }
        }
    }
}
