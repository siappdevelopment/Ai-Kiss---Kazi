package com.ai.kiss.videomz.generator.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.PurchaseActivity
import com.ai.kiss.videomz.generator.adapter.WorkAdapter
import com.ai.kiss.videomz.generator.databinding.FragmentMyWorkBinding
import com.ai.kiss.videomz.generator.model.MyWorkUiState
import com.ai.kiss.videomz.generator.viewmodel.MyWorkViewModel

/** The My Works tab: the user's saved creations in a grid, or an empty-state message. */
class MyWorkFragment : Fragment() {

    private var _binding: FragmentMyWorkBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MyWorkViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[MyWorkViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMyWorkBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val listBottom = (104 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.workRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.rvWorks.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        val adapter = WorkAdapter {
            // Opening / previewing a creation is not built yet
            Toast.makeText(requireContext(), R.string.home_coming_soon, Toast.LENGTH_SHORT).show()
        }
        binding.rvWorks.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.rvWorks.adapter = adapter
        binding.rvWorks.setHasFixedSize(true)

        binding.btnRetry.setOnClickListener { viewModel.retry() }
        binding.btnCredits.setOnClickListener {
            startActivity(
                Intent(requireContext(), PurchaseActivity::class.java)
                    .putExtra(PurchaseActivity.EXTRA_FROM_HOME, true)
            )
        }

        viewModel.state.observe(viewLifecycleOwner) { render(it, adapter) }
    }

    private fun render(state: MyWorkUiState, adapter: WorkAdapter) {
        binding.progress.visibility = if (state is MyWorkUiState.Loading) View.VISIBLE else View.GONE
        binding.rvWorks.visibility = if (state is MyWorkUiState.Success) View.VISIBLE else View.INVISIBLE
        binding.tvEmpty.visibility = if (state is MyWorkUiState.Empty) View.VISIBLE else View.GONE
        binding.groupError.visibility = if (state is MyWorkUiState.Error) View.VISIBLE else View.GONE
        if (state is MyWorkUiState.Success) adapter.submitList(state.works)
    }

    /** The tab is hidden/shown (not recreated) by HomeActivity: pick up new creations when shown again. */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) viewModel.refresh()
    }

    override fun onDestroyView() {
        binding.rvWorks.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
