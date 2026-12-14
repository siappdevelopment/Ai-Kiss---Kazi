package com.ai.kiss.videomz.generator.adapter

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.recyclerview.widget.PagerSnapHelper
import kotlin.math.abs
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ai.kiss.videomz.generator.databinding.ItemHomeCategoryBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeHeaderBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeHeroBinding
import com.ai.kiss.videomz.generator.databinding.ItemHomeQuickActionsBinding
import com.ai.kiss.videomz.generator.model.HomeItem
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Outer (vertical) Home list, in the order of the design: header, hero banner, the three tool tiles,
 * then one row per category. Each category row owns a horizontal RecyclerView (nested) with its
 * template cards.
 *
 * Nested-list optimisations: one shared RecycledViewPool for all inner lists, one reusable inner
 * adapter per row holder, prefetching, and each row's horizontal scroll position is saved when the
 * row is recycled and restored when it comes back.
 */
class HomeAdapter(
    private val onCredits: () -> Unit,
    private val onEarn: () -> Unit,
    private val onPremium: () -> Unit,
    private val onTryNow: (com.ai.kiss.videomz.generator.model.HeroBanner) -> Unit,
    private val onQuickAction: (QuickAction) -> Unit,
    private val onSeeAll: (TemplateCategory) -> Unit,
    private val onTemplate: (TemplateCategory, Template) -> Unit
) : ListAdapter<HomeItem, RecyclerView.ViewHolder>(Diff) {

    private val templatePool = RecyclerView.RecycledViewPool()
    private val scrollStates = HashMap<String, Parcelable?>()

    /** Which hero slide is showing; kept here so it survives the hero row being recycled. */
    private var heroIndex = 0

    private var autoSlideEnabled = false
    private var headerHolder: HeaderHolder? = null

    /** The first-launch "tap here to earn coins" bubble follows the same visibility as the auto slide (Home on screen). */
    private fun syncGuide() {
        val h = headerHolder ?: return
        h.pulse(autoSlideEnabled) // the Watch & Earn pill keeps pulsing while Home is on screen
        if (autoSlideEnabled) h.itemView.postDelayed({ if (autoSlideEnabled && h.itemView.isAttachedToWindow) h.guide.showIfNeeded() }, 1600)
        else h.guide.dismiss()
    }
    private var heroHolder: HeroHolder? = null

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        HomeItem.Header -> TYPE_HEADER
        is HomeItem.Hero -> TYPE_HERO
        is HomeItem.QuickActions -> TYPE_QUICK
        is HomeItem.Category -> TYPE_CATEGORY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(ItemHomeHeaderBinding.inflate(inflater, parent, false))
            TYPE_HERO -> HeroHolder(ItemHomeHeroBinding.inflate(inflater, parent, false))
            TYPE_QUICK -> QuickHolder(ItemHomeQuickActionsBinding.inflate(inflater, parent, false))
            else -> CategoryHolder(ItemHomeCategoryBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            HomeItem.Header -> Unit
            is HomeItem.Hero -> (holder as HeroHolder).bind(item)
            is HomeItem.QuickActions -> (holder as QuickHolder).bind(item)
            is HomeItem.Category -> (holder as CategoryHolder).bind(item.category)
        }
    }

    /** Turned on by the fragment while Home is visible (resumed and not hidden), off otherwise. */
    fun setAutoSlide(enabled: Boolean) {
        autoSlideEnabled = enabled
        syncGuide()
        if (enabled) heroHolder?.scheduleAutoSlide() else heroHolder?.stopAutoSlide()
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is CategoryHolder) holder.saveScroll()
        if (holder is HeroHolder) {
            holder.stopAutoSlide()
            if (heroHolder === holder) heroHolder = null
        }
        super.onViewRecycled(holder)
    }

    private inner class HeaderHolder(b: ItemHomeHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        lateinit var guide: com.ai.kiss.videomz.generator.view.EarnGuide
        private val pill = b.tvEarn
        private var pulser: android.animation.ObjectAnimator? = null

        /** Endless soft pulse of the pill; the chip and the header do not clip it (clipChildren = false in the layout). */
        fun pulse(on: Boolean) {
            if (on) {
                if (pulser?.isRunning == true) return
                pulser = android.animation.ObjectAnimator.ofPropertyValuesHolder(
                    pill,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f)
                ).apply {
                    duration = 700
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    repeatMode = android.animation.ValueAnimator.REVERSE
                    start()
                }
            } else {
                pulser?.cancel(); pulser = null
                pill.scaleX = 1f; pill.scaleY = 1f
            }
        }

        init {
            com.ai.kiss.videomz.generator.view.CoinBadge.bind(b.tvCredits)
            guide = com.ai.kiss.videomz.generator.view.EarnGuide(b.btnCredits, b.tvEarn)
            b.btnCredits.setOnClickListener { guide.dismiss(); com.ai.kiss.videomz.generator.view.EarnGuide.markUsed(b.root.context); onEarn() }
            b.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { headerHolder = this@HeaderHolder; syncGuide() }
                override fun onViewDetachedFromWindow(v: View) { guide.dismiss(); pulse(false); if (headerHolder === this@HeaderHolder) headerHolder = null }
            })
            b.btnPremium.setOnClickListener { onPremium() }
        }
    }

    /** Hero banner: tap anywhere (or a dot) to change the slide; "Try Now" opens the create flow. */
    private inner class HeroHolder(private val b: ItemHomeHeroBinding) : RecyclerView.ViewHolder(b.root) {
        private var count = 0
        private val dots = listOf(b.dotOne, b.dotTwo, b.dotThree, b.dotFour, b.dotFive, b.dotSix)
        private val slideAdapter = HeroSlideAdapter { onTryNow(it) }
        private val layoutManager = LinearLayoutManager(b.root.context, LinearLayoutManager.HORIZONTAL, false)
        private val snapHelper = PagerSnapHelper()

        init {
            b.rvHero.layoutManager = layoutManager
            b.rvHero.adapter = slideAdapter
            b.rvHero.setHasFixedSize(true)
            b.rvHero.itemAnimator = null
            snapHelper.attachToRecyclerView(b.rvHero)

            // Root cause of the broken swipe: a horizontal list inside the vertical Home list lets the
            // parent steal the gesture on any small vertical drift. Once the finger moves mostly
            // sideways, tell the parents not to intercept for the rest of that gesture.
            b.rvHero.addOnItemTouchListener(HorizontalSwipeGuard())

            // Dots follow the snapped page (only touches the views when the page actually changes)
            b.rvHero.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    // During an auto-slide the dots were already switched to the target page
                    if (autoTargetPage >= 0 || count == 0) return
                    val page = currentPosition()?.rem(count) ?: return
                    if (page != heroIndex) show(page)
                }
            })
            dots.forEachIndexed { i, dot ->
                dot.setOnClickListener {
                    val position = currentPosition() ?: return@setOnClickListener
                    // Nearest virtual position that shows page i
                    b.rvHero.smoothScrollToPosition(position - position % count + i)
                }
            }

            // Auto-slide: pause while the user drags, then count 3s again from wherever they stopped
            b.rvHero.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    when (newState) {
                        RecyclerView.SCROLL_STATE_DRAGGING -> {
                            autoTargetPage = -1
                            stopAutoSlide()
                        }
                        RecyclerView.SCROLL_STATE_IDLE -> {
                            autoTargetPage = -1
                            // Make sure the dots match the card the carousel really stopped on
                            currentPosition()?.rem(count.coerceAtLeast(1))?.let { if (it != heroIndex) show(it) }
                            scheduleAutoSlide()
                        }
                    }
                }
            })
            // Runs only while the row is on screen (no timer for a row that scrolled away or was detached)
            b.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = scheduleAutoSlide()
                override fun onViewDetachedFromWindow(v: View) = stopAutoSlide()
            })
        }

        /** Page the current auto-slide is heading to, or -1 when no auto-slide is in progress. */
        private var autoTargetPage = -1

        /** Position (in the virtual list) of the card the carousel is snapped to / closest to. */
        private fun currentPosition(): Int? =
            snapHelper.findSnapView(layoutManager)?.let(layoutManager::getPosition)

        private val autoSlide = Runnable {
            val position = currentPosition()
            if (count > 1 && position != null) {
                // Always one card FORWARD: after the last card the next virtual page is the first card,
                // so there is no sliding back through the middle cards. Dots switch right away.
                autoTargetPage = (position + 1) % count
                show(autoTargetPage)
                b.rvHero.smoothScrollToPosition(position + 1)
            }
            scheduleAutoSlide()
        }

        /** Always cancels first, so there is never more than one pending callback. */
        fun scheduleAutoSlide() {
            b.rvHero.removeCallbacks(autoSlide)
            if (autoSlideEnabled && count > 1 && b.root.isAttachedToWindow) {
                b.rvHero.postDelayed(autoSlide, AUTO_SLIDE_MS)
            }
        }

        fun stopAutoSlide() {
            b.rvHero.removeCallbacks(autoSlide)
        }

        fun bind(item: HomeItem.Hero) {
            heroHolder = this
            count = item.banners.size
            val page = heroIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
            slideAdapter.setBanners(item.banners)
            // Come back to the page the user was on (the row may have been recycled)
            layoutManager.scrollToPositionWithOffset(slideAdapter.startPositionFor(page), 0)
            show(page)
        }

        private fun show(index: Int) {
            if (count == 0) return
            heroIndex = index
            val density = b.root.resources.displayMetrics.density
            dots.forEachIndexed { i, dot ->
                dot.visibility = if (i < count) View.VISIBLE else View.GONE
                dot.isSelected = i == index
                // Active dot is a 20dp pill, the others 6dp circles
                dot.layoutParams = dot.layoutParams.also { it.width = ((if (i == index) 20 else 6) * density).toInt() }
            }
        }
    }

    private inner class QuickHolder(private val b: ItemHomeQuickActionsBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(item: HomeItem.QuickActions) {
            val tiles = listOf(
                Triple(b.tileOne, b.ivIconOne, b.tvLabelOne),
                Triple(b.tileTwo, b.ivIconTwo, b.tvLabelTwo),
                Triple(b.tileThree, b.ivIconThree, b.tvLabelThree)
            )
            item.actions.zip(tiles).forEach { (action, tile) ->
                tile.second.setImageResource(action.iconRes)
                tile.third.setText(action.labelRes)
                tile.first.setOnClickListener { onQuickAction(action) }
            }
        }
    }

    private inner class CategoryHolder(private val b: ItemHomeCategoryBinding) :
        RecyclerView.ViewHolder(b.root) {

        private var category: TemplateCategory? = null
        private val layoutManager =
            LinearLayoutManager(b.root.context, LinearLayoutManager.HORIZONTAL, false).apply {
                initialPrefetchItemCount = 4
            }
        private val templateAdapter = TemplateAdapter { template ->
            category?.let { onTemplate(it, template) }
        }

        init {
            b.rvTemplates.layoutManager = layoutManager
            b.rvTemplates.adapter = templateAdapter
            b.rvTemplates.setRecycledViewPool(templatePool)
            b.rvTemplates.setHasFixedSize(true)
            b.rvTemplates.itemAnimator = null
            b.btnSeeAll.setOnClickListener { category?.let(onSeeAll) }
        }

        fun bind(data: TemplateCategory) {
            category = data
            b.tvTitle.text = if (data.title.isEmpty() && data.titleRes != 0) b.root.context.getString(data.titleRes) else data.title
            // Restore this row's horizontal position once its list is in place
            templateAdapter.submitList(data.templates) {
                layoutManager.onRestoreInstanceState(scrollStates[data.id])
            }
        }

        fun saveScroll() {
            category?.let { scrollStates[it.id] = layoutManager.onSaveInstanceState() }
        }
    }

    /**
     * Keeps a horizontal swipe on the carousel from being taken over by the vertical parent list:
     * as soon as the gesture is clearly horizontal, parents are told not to intercept it.
     */
    private class HorizontalSwipeGuard : RecyclerView.SimpleOnItemTouchListener() {
        private var startX = 0f
        private var startY = 0f

        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.x
                    startY = e.y
                    // Until the direction is known, do not let the parent grab the gesture
                    rv.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(e.x - startX)
                    val dy = abs(e.y - startY)
                    val slop = ViewConfiguration.get(rv.context).scaledTouchSlop
                    // Clearly vertical: hand the gesture back so the page can scroll
                    if (dy > slop && dy > dx) rv.parent?.requestDisallowInterceptTouchEvent(false)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    rv.parent?.requestDisallowInterceptTouchEvent(false)
            }
            return false
        }
    }

    private object Diff : DiffUtil.ItemCallback<HomeItem>() {
        override fun areItemsTheSame(a: HomeItem, b: HomeItem) = a.key == b.key
        override fun areContentsTheSame(a: HomeItem, b: HomeItem) = a == b
    }

    private companion object {
        const val AUTO_SLIDE_MS = 3000L
        const val TYPE_HEADER = 0
        const val TYPE_HERO = 1
        const val TYPE_QUICK = 2
        const val TYPE_CATEGORY = 3
    }
}
