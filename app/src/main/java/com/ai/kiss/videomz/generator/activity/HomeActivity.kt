package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.adapter.HomeAdapter
import com.ai.kiss.videomz.generator.databinding.ActivityHomeBinding
import com.ai.kiss.videomz.generator.model.HomeUiState
import com.ai.kiss.videomz.generator.viewmodel.HomeViewModel

class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var adapter: HomeAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navMargin = (12 * resources.displayMetrics.density).toInt()
        val listBottom = (104 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.homeRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.navBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bars.bottom + navMargin
            }
            binding.rvHome.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        adapter = HomeAdapter(
            onQuickAction = { showComingSoon() },
            onSeeAll = { showComingSoon() },
            onTemplate = { _, _ -> showComingSoon() }
        )
        binding.rvHome.layoutManager = LinearLayoutManager(this)
        binding.rvHome.adapter = adapter
        binding.rvHome.setHasFixedSize(true)

        binding.btnRetry.setOnClickListener { viewModel.load() }
        binding.navGallery.setOnClickListener { showComingSoon() }
        binding.navSettings.setOnClickListener { showComingSoon() }
        binding.btnCredits.setOnClickListener {
            startActivity(
                Intent(this, PurchaseActivity::class.java).putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
            )
        }

        viewModel.state.observe(this) { render(it) }
    }

    private fun render(state: HomeUiState) {
        binding.progress.visibility = if (state is HomeUiState.Loading) View.VISIBLE else View.GONE
        binding.rvHome.visibility = if (state is HomeUiState.Success) View.VISIBLE else View.INVISIBLE
        val showMessage = state is HomeUiState.Empty || state is HomeUiState.Error
        binding.messageGroup.visibility = if (showMessage) View.VISIBLE else View.GONE
        binding.btnRetry.visibility = if (state is HomeUiState.Error) View.VISIBLE else View.GONE
        when (state) {
            is HomeUiState.Success -> adapter.submitList(state.items)
            HomeUiState.Empty -> binding.tvMessage.setText(R.string.home_empty)
            HomeUiState.Error -> binding.tvMessage.setText(R.string.home_error)
            HomeUiState.Loading -> Unit
        }
    }

    private fun showComingSoon() {
        Toast.makeText(this, R.string.home_coming_soon, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        // Detach the adapter so the nested lists and their listeners are released with the activity
        binding.rvHome.adapter = null
        super.onDestroy()
    }
}
