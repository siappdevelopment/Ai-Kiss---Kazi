package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.adapter.LanguageAdapter
import com.ai.kiss.videomz.generator.databinding.ActivityLanguageBinding
import com.ai.kiss.videomz.generator.repo.LanguageRepo
import com.ai.kiss.videomz.generator.viewmodel.LanguageViewModel

class LanguageActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLanguageBinding
    private val viewModel: LanguageViewModel by viewModels()
    private lateinit var adapter: LanguageAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLanguageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.languageRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        adapter = LanguageAdapter(viewModel.selectedCode, viewModel.suggestedCode) { language ->
            viewModel.selectedCode = language.code
            adapter.setSelected(language.code)
        }
        binding.rvLanguages.layoutManager = LinearLayoutManager(this)
        binding.rvLanguages.adapter = adapter
        refreshList()

        binding.etSearch.setText(viewModel.query)
        binding.etSearch.doAfterTextChanged {
            viewModel.query = it?.toString().orEmpty()
            refreshList()
        }

        binding.btnContinue.setOnClickListener { onContinue() }
        if (fromSettings) {
            // Opened from Settings: "Done" + a Back button. Back (button or system) leaves without
            // applying anything; only Done applies the selected language.
            binding.btnContinue.setText(R.string.language_done)
            binding.btnBack.visibility = View.VISIBLE
            binding.btnBack.setOnClickListener { finish() }
        }
        playEntrance(savedInstanceState == null)
    }

    private val fromSettings: Boolean
        get() = intent.getBooleanExtra(EXTRA_FROM_SETTINGS, false)

    private fun refreshList() {
        val list = viewModel.filtered()
        adapter.submitList(list)
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun onContinue() {
        LanguageRepo.apply(viewModel.selectedCode)
        LanguageRepo.markLanguageChosen(this)
        // Opened from Settings: just go back. First run: continue to the intro screens.
        if (!fromSettings) {
            startActivity(Intent(this, IntroOneActivity::class.java))
        }
        finish()
    }

    companion object {
        const val EXTRA_FROM_SETTINGS = "extra_from_settings"
    }

    private fun playEntrance(firstRun: Boolean) {
        if (!firstRun) return
        listOf(binding.headerRow, binding.searchCard, binding.rvLanguages, binding.btnContinue)
            .forEachIndexed { i, v ->
                v.alpha = 0f
                v.translationY = 24f
                v.animate().alpha(1f).translationY(0f).setStartDelay(i * 70L).setDuration(350).start()
            }
    }
}
