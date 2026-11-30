package com.ai.kiss.videomz.generator.activity

import com.ai.kiss.videomz.generator.R

class IntroOneActivity : BaseIntroActivity() {
    override val pageIndex = 0
    override val imageRes = R.drawable.intro_ai_videos
    override val titleRes = R.string.intro_one_title
    override val descriptionRes = R.string.intro_one_desc
    override val buttonTextRes = R.string.intro_next

    override fun onNextClicked() = openNext(IntroTwoActivity::class.java)
}
