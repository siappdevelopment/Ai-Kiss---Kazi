package com.ai.kiss.videomz.generator.activity

import com.ai.kiss.videomz.generator.R

class IntroThreeActivity : BaseIntroActivity() {
    override val pageIndex = 2
    override val imageRes = R.drawable.intro_ai_share
    override val titleRes = R.string.intro_three_title
    override val descriptionRes = R.string.intro_three_desc
    override val buttonTextRes = R.string.intro_get_started

    override fun onNextClicked() = finishOnboarding()
}
