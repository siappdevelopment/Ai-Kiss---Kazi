package com.ai.kiss.videomz.generator.activity

import com.ai.kiss.videomz.generator.R

class IntroThreeActivity : BaseIntroActivity() {
    override val pageIndex = 2
    override val videoRes = R.raw.intro_video_3
    override val titleRes = R.string.intro_three_title
    override val descriptionRes = R.string.intro_three_desc
    override val buttonTextRes = R.string.intro_get_started

    override fun onNextClicked() = finishOnboarding()
}
