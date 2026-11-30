package com.ai.kiss.videomz.generator.activity

import com.ai.kiss.videomz.generator.R

class IntroTwoActivity : BaseIntroActivity() {
    override val pageIndex = 1
    override val imageRes = R.drawable.intro_ai_photos
    override val titleRes = R.string.intro_two_title
    override val descriptionRes = R.string.intro_two_desc
    override val buttonTextRes = R.string.intro_next

    override fun onNextClicked() = openNext(IntroThreeActivity::class.java)
}
