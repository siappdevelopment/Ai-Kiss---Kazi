package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.ai.kiss.videomz.generator.R

/** Opens the screen of an AI tool (by its title string); tools without an API yet show "coming soon". */
object ToolLauncher {
    fun open(context: Context, titleRes: Int) {
        val toolId = when (titleRes) {
            R.string.ai_tool_gloss -> "red_lip_gloss"
            R.string.ai_tool_waist -> "waist_slimming"
            R.string.ai_tool_try_on -> "try_on_clothes_pro"
            R.string.ai_tool_butt -> "butt_enhancement"
            R.string.ai_tool_breast -> "breast_expansion"
            else -> null
        }
        when {
            titleRes == R.string.ai_tool_lip -> context.startActivity(Intent(context, LipBiteActivity::class.java))
            toolId != null -> context.startActivity(
                Intent(context, ToolActivity::class.java).putExtra(ToolActivity.EXTRA_TOOL, toolId)
            )
            else -> Toast.makeText(context, R.string.home_coming_soon, Toast.LENGTH_SHORT).show()
        }
    }
}
