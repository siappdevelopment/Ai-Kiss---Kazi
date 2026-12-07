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
import com.ai.kiss.videomz.generator.activity.PurchaseCreditActivity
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
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            // Design: page padding-bottom 96 (the bottom bar overlaps the end of the list)
            binding.rvWorks.updatePadding(bottom = bars.bottom + (96 * resources.displayMetrics.density).toInt())
            insets
        }

        val header = WorkHeaderAdapter(
            onCredits = { openCredits() },
            onFilter = { setFilter(it) },
            onCreateNow = { (activity as? HomeActivity)?.showHomeTab() }
        )
        val works = WorkAdapter(
            onClick = { open(it) },
            onDownload = { viewModel.download(it) },
            onDelete = { confirmDelete(it) }
        )
        headerAdapter = header
        workAdapter = works

        // Header row spans both columns; cards take one column each
        val layoutManager = GridLayoutManager(requireContext(), 2)
        layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0) 2 else 1
        }
        binding.rvWorks.layoutManager = layoutManager
        binding.rvWorks.adapter = ConcatAdapter(header, works)
        binding.rvWorks.setHasFixedSize(true)
        // Root cause of the flicker: selecting a chip re-binds the header row, and the default change
        // animation cross-fades the whole row (chips, banner, empty state). Updates must be instant.
        (binding.rvWorks.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false

        binding.btnRetry.setOnClickListener { viewModel.retry() }
        viewModel.state.observe(viewLifecycleOwner) { render(it) }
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
        val filtered = when (viewModel.filter) {
            MyWorkViewModel.FILTER_VIDEOS -> allWorks.filter { it.isVideo }
            MyWorkViewModel.FILTER_PHOTOS -> allWorks.filter { !it.isVideo }
            else -> allWorks
        }
        workAdapter?.submitList(filtered)
        headerAdapter?.update(viewModel.filter, showEmpty = allWorks.isEmpty())
    }

    private fun confirmDelete(item: WorkItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.my_works_delete_title)
            .setMessage(R.string.my_works_delete_message)
            .setPositiveButton(R.string.my_works_delete) { _, _ -> viewModel.delete(item) }
            .setNegativeButton(R.string.setting_cancel, null)
            .show()
    }

    /** The credits chip opens the Credits screen. */
    private fun openCredits() {
        startActivity(
            Intent(requireContext(), PurchaseCreditActivity::class.java)
                // A fast double tap must not stack two Credits screens
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    /** Opens the creation in the user's video / photo viewer. */
    private fun open(item: WorkItem) {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(WorkRepo.shareUri(requireContext(), item), WorkRepo.mimeType(item))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.my_works_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** The tab is hidden/shown (not recreated) by HomeActivity: pick up new creations when shown again. */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) viewModel.refresh()
    }

    override fun onDestroyView() {
        binding.rvWorks.adapter = null
        headerAdapter = null
        workAdapter = null
        _binding = null
        super.onDestroyView()
    }
}
