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
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.LipBiteActivity
import com.ai.kiss.videomz.generator.databinding.FragmentAiToolsBinding
import androidx.recyclerview.widget.LinearLayoutManager
import com.ai.kiss.videomz.generator.adapter.AiTool
import com.ai.kiss.videomz.generator.adapter.AiToolAdapter

/** The AI Tool tab: the AI tools list. */
class AiToolsFragment : Fragment() {

    private var _binding: FragmentAiToolsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAiToolsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val listBottom = (96 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.toolsRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, right = bars.right)
            binding.rvTools.updatePadding(bottom = bars.bottom + listBottom)
            insets
        }

        // Vertical list, one full-width card per tool
        val tools = listOf(
            AiTool(R.string.ai_tool_butt, R.string.ai_tool_butt_sub, R.drawable.ic_d_sparkles, 0xFF9C27B0.toInt(), 0xFF38004D.toInt(), false, R.drawable.buttt, 0.35f),
            AiTool(R.string.ai_tool_breast, R.string.ai_tool_breast_sub, R.drawable.ic_d_expand, 0xFF1B6C8C.toInt(), 0xFF0A2A3A.toInt(), false, R.drawable.breast, 0.4f),

                    AiTool(R.string.ai_tool_try_on, R.string.ai_tool_try_on_sub, R.drawable.ic_d_user, 0xFF1F7A5A.toInt(), 0xFF0B2E25.toInt(), true, R.drawable.clothes, 0.3f),
            AiTool(R.string.ai_tool_lip, R.string.ai_tool_lip_sub, R.drawable.ic_d_camera, 0xFFB5622A.toInt(), 0xFF3F1F0B.toInt(), false, R.drawable.lip, 0.45f),
            AiTool(R.string.ai_tool_gloss, R.string.ai_tool_gloss_sub, R.drawable.ic_d_heart, 0xFF8A3E5E.toInt(), 0xFF3A1626.toInt(), false, R.drawable.redlip, 0.4f),
            AiTool(R.string.ai_tool_waist, R.string.ai_tool_waist_sub, R.drawable.ic_d_zap, 0xFF6B4A3A.toInt(), 0xFF2A1C18.toInt(), true, R.drawable.butt, 0.3f))
        // Remote Config "AI_Tools" (per normal_user / paid_user) switches a tool on / off
        val cfg = runCatching { com.ai.kiss.videomz.generator.ads.AdRemoteConfig.getInstance() }.getOrNull()
        val keys = mapOf(
            R.string.ai_tool_butt to "butt_enhancement",
            R.string.ai_tool_try_on to "try_on_clothes_pro",
            R.string.ai_tool_breast to "breast_expansion",
            R.string.ai_tool_lip to "lip_bite_expressions",
            R.string.ai_tool_gloss to "red_lip_gloss",
            R.string.ai_tool_waist to "waist_slimming"
        )
        val visible = tools.filter { t -> keys[t.titleRes]?.let { cfg?.aiToolVisible(it) ?: true } ?: true }
        val adapter = AiToolAdapter(visible) { tool ->
            com.ai.kiss.videomz.generator.analytics.Track.aiToolOpen(resources.getResourceEntryName(tool.titleRes))
            com.ai.kiss.videomz.generator.activity.ToolLauncher.open(requireContext(), tool.titleRes)
        }
        binding.rvTools.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTools.adapter = adapter
    }

    override fun onDestroyView() {
        binding.rvTools.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
