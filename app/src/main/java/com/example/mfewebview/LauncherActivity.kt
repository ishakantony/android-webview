package com.example.mfewebview

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import com.example.mfewebview.databinding.ActivityLauncherBinding

/**
 * Entry screen: pick an environment preset, tweak the base URL / path+query, see a live
 * preview of the final URL, then launch the immersive WebView.
 */
class LauncherActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLauncherBinding

    private val prefs by lazy { getSharedPreferences("launcher", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLauncherBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupSpinner()
        restoreLastInputs()

        val livePreview = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updatePreview()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        }
        binding.baseUrl.addTextChangedListener(livePreview)
        binding.pathQuery.addTextChangedListener(livePreview)

        binding.loadButton.setOnClickListener { load() }
        updatePreview()
    }

    private fun setupSpinner() {
        val names = Presets.ALL.map { it.name }
        binding.envSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, names
        )
        binding.envSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                // Selecting a preset overwrites the base URL with that preset's value.
                binding.baseUrl.setText(Presets.ALL[pos].baseUrl)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun restoreLastInputs() {
        prefs.getString(KEY_BASE, null)?.let { binding.baseUrl.setText(it) }
        prefs.getString(KEY_PATH, null)?.let { binding.pathQuery.setText(it) }
    }

    private fun updatePreview() {
        binding.finalUrl.text = composeUrl(
            binding.baseUrl.text.toString(),
            binding.pathQuery.text.toString()
        )
    }

    private fun load() {
        val url = composeUrl(
            binding.baseUrl.text.toString(),
            binding.pathQuery.text.toString()
        )
        prefs.edit()
            .putString(KEY_BASE, binding.baseUrl.text.toString().trim())
            .putString(KEY_PATH, binding.pathQuery.text.toString().trim())
            .apply()
        startActivity(WebViewActivity.intent(this, url))
    }

    companion object {
        private const val KEY_BASE = "base_url"
        private const val KEY_PATH = "path_query"

        /** Joins a base URL with a path/query fragment, normalizing the slash between them. */
        fun composeUrl(base: String, pathQuery: String): String {
            val b = base.trim().trimEnd('/')
            val p = pathQuery.trim()
            return when {
                p.isEmpty() -> b
                p.startsWith("?") || p.startsWith("#") -> b + p
                p.startsWith("/") -> b + p
                else -> "$b/$p"
            }
        }
    }
}
