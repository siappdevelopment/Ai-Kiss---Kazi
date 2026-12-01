package com.ai.kiss.videomz.generator.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.ai.kiss.videomz.generator.databinding.FragmentComingSoonBinding

/** Placeholder for tabs whose screens are not built yet (Gallery, Settings). */
class ComingSoonFragment : Fragment() {

    private var _binding: FragmentComingSoonBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentComingSoonBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvTitle.setText(requireArguments().getInt(ARG_TITLE))
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_TITLE = "arg_title"

        fun newInstance(@StringRes title: Int) = ComingSoonFragment().apply {
            arguments = Bundle().apply { putInt(ARG_TITLE, title) }
        }
    }
}
