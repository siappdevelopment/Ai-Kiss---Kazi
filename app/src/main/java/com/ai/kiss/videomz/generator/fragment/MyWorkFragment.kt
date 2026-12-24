package com.ai.kiss.videomz.generator.fragment

import android.content.ActivityNotFoundException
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
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.HomeActivity
import com.ai.kiss.videomz.generator.adapter.WorkAdapter
import com.ai.kiss.videomz.generator.adapter.WorkHeaderAdapter
import com.ai.kiss.videomz.generator.databinding.FragmentMyWorkBinding
import com.ai.kiss.videomz.generator.model.MyWorkUiState
import com.ai.kiss.videomz.generator.model.WorkItem
import com.ai.kiss.videomz.generator.repo.WorkRepo
import com.ai.kiss.videomz.generator.viewmodel.MyWorkViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The My Work tab (design): one scrolling page with title + credits, filter chips, info banner,
 * the empty state, and a 2-column grid of saved creations.
 */
class MyWorkFragment : Fragment() {

    private var _binding: FragmentMyWorkBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MyWorkViewModel

    private var headerAdapter: WorkHeaderAdapter? = null
    private var workAdapter: WorkAdapter? = null
    private var pendingAdapter: com.ai.kiss.videomz.generator.adapter.PendingWorkAdapter? = null
    private var pendingCount = 0
    private var pendingImageCount = 0

    /** Latest full list from disk; the filter chips narrow it down for the grid. */
    private var allWorks: List<WorkItem> = emptyList()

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

        ViewCompat.setOnApplyWindowInsetsListener(binding.workRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, right = bars.right)
            // Design: page padding-bottom 96 (the bottom bar overlaps the end of the list)
            binding.rvWorks.updatePadding(bottom = bars.bottom + (96 * resources.displayMetrics.density).toInt())
            insets
        }

        val header = WorkHeaderAdapter(
            onBack = { requireActivity().onBackPressedDispatcher.onBackPressed() },
            onCredits = { },
            onFilter = { setFilter(it) },
            onCreateNow = { goHome() }
        )
        val works = WorkAdapter(
            onClick = { open(it) },
            onDownload = { viewModel.download(it) },
            onDelete = { confirmDelete(it) }
        )
        // Generations still running (user chose "Continue in background") come first
        val pending = com.ai.kiss.videomz.generator.adapter.PendingWorkAdapter { com.ai.kiss.videomz.generator.repo.PendingJobs.remove(it.id) }
        headerAdapter = header
        workAdapter = works
        pendingAdapter = pending

        // Header row spans both columns; cards take one column each
        val layoutManager = GridLayoutManager(requireContext(), 2)
        layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0) 2 else 1
        }
        binding.rvWorks.layoutManager = layoutManager
        binding.rvWorks.adapter = ConcatAdapter(header, pending, works)
        binding.rvWorks.setHasFixedSize(true)
        // Root cause of the flicker: selecting a chip re-binds the header row, and the default change
        // animation cross-fades the whole row (chips, banner, empty state). Updates must be instant.
        (binding.rvWorks.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false

        binding.btnRetry.setOnClickListener { viewModel.retry() }
        viewModel.state.observe(viewLifecycleOwner) { render(it) }
        com.ai.kiss.videomz.generator.repo.PendingJobs.jobs.observe(viewLifecycleOwner) { jobs ->
            val finished = jobs.size < pendingCount
            pendingCount = jobs.size
            // My Works shows images only: video generations are not listed
            val imageJobs = jobs.filter { !it.isVideo }
            pendingImageCount = imageJobs.size
            pendingAdapter?.submitList(imageJobs)
            // A job that left the list finished: its file is in My Works now, so reload
            if (finished) viewModel.refresh()
            applyFilter()
        }
        viewModel.message.observe(viewLifecycleOwner) { res ->
            if (res != null) {
                Toast.makeText(requireContext(), res, Toast.LENGTH_SHORT).show()
                viewModel.messageShown()
            }
        }
    }

    private fun render(state: MyWorkUiState) {
        binding.progress.visibility = if (state is MyWorkUiState.Loading) View.VISIBLE else View.GONE
        // The header (title, chips, banner, empty state) also shows when there are no works
        val showList = state is MyWorkUiState.Success || state is MyWorkUiState.Empty
        binding.rvWorks.visibility = if (showList) View.VISIBLE else View.INVISIBLE
        binding.groupError.visibility = if (state is MyWorkUiState.Error) View.VISIBLE else View.GONE
        when (state) {
            is MyWorkUiState.Success -> allWorks = state.works
            MyWorkUiState.Empty -> allWorks = emptyList()
            else -> return
        }
        applyFilter()
    }

    private fun setFilter(filter: Int) {
        viewModel.filter = filter
        applyFilter()
    }

    private fun applyFilter() {
        // My Works shows images only: videos are never listed
        val filtered = allWorks.filter { !it.isVideo }
        workAdapter?.submitList(filtered)
        headerAdapter?.update(viewModel.filter, showEmpty = filtered.isEmpty() && pendingImageCount == 0)
    }

    private fun confirmDelete(item: WorkItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.my_works_delete_title)
            .setMessage(R.string.my_works_delete_message)
            .setPositiveButton(R.string.my_works_delete) { _, _ -> viewModel.delete(item) }
            .setNegativeButton(R.string.setting_cancel, null)
            .show()
    }

    /** "Create Now": back to the Home tab (this screen is its own activity, opened from Settings). */
    private fun goHome() {
        startActivity(
            Intent(requireContext(), HomeActivity::class.java)
                .putExtra(HomeActivity.EXTRA_SHOW_HOME, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        activity?.finish()
    }

    /** Opens the creation on the result screen (Download / Share); its play icon opens the player. */
    private fun open(item: WorkItem) {
        startActivity(
            com.ai.kiss.videomz.generator.activity.GenerationActivity.viewIntent(requireContext(), item.path, item.isVideo)
        )
    }

    /** Pick up new creations (or deletions) whenever the screen comes back. */
    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    override fun onDestroyView() {
        binding.rvWorks.adapter = null
        headerAdapter = null
        workAdapter = null
        pendingAdapter = null
        _binding = null
        super.onDestroyView()
    }
}
