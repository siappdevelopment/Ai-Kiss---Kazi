package com.ai.kiss.videomz.generator.activity

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityMyWorkBinding
import com.ai.kiss.videomz.generator.fragment.MyWorkFragment

/** Hosts the My Works screen (opened from Settings > General and after a generation finishes). */
class MyWorkActivity : AdScreenActivity() {
    override val adKey = "My_Work_Screen"


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(ActivityMyWorkBinding.inflate(layoutInflater).root)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.workContainer, MyWorkFragment())
                .commit()
        }
    }
}
