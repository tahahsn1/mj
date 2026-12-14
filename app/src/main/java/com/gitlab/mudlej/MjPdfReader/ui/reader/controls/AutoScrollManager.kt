// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.data.resolveReadingLayout
import com.gitlab.mudlej.MjPdfReader.data.turnsPagesInAutoScroll
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding
import com.gitlab.mudlej.MjPdfReader.ui.reader.ReaderViewModel
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sign

class AutoScrollManager(
    private val binding: ActivityMainBinding,
    private val vm: ReaderViewModel,
    private val preferences: Preferences,
    private val onSpeedChanged: (Int) -> Unit,
) {

    private companion object {
        const val SPEED_UPDATE_DELAY = 100L
        const val PAGES_LOAD_INTERVAL_MS = 300L
    }

    private val speedUpdateHandler = Handler(Looper.getMainLooper())
    private var speedUpdateRunnable: Runnable? = null
    private val state = AutoScrollState(System::nanoTime)
    private var lastPagesLoadMs = 0L
    private var frameScheduled = false
    private val pagedScroll = PagedAutoScroll()

    private val frameRunnable = object : Runnable {
        override fun run() {
            frameScheduled = false
            onFrame()
        }
    }

    fun setup() {
        syncDirectionIcons()
        setSpeed(vm.doc.autoScrollSpeed ?: preferences.getScrollSpeed())

        binding.autoScrollButton.setOnClickListener { toggleControls() }
        binding.incScrollSpeedButton.setOnClickListener { increaseSpeed() }
        binding.decScrollSpeedButton.setOnClickListener { decreaseSpeed() }
        binding.incScrollSpeedButton.setOnLongClickListener { startRepeatingSpeedChange(isIncreasing = true) }
        binding.decScrollSpeedButton.setOnLongClickListener { startRepeatingSpeedChange(isIncreasing = false) }
        binding.reverseScrollDirectionButton.setOnClickListener { state.reverse() }
        binding.toggleAutoScrollButton.setOnClickListener { toggleAutoScroll() }
    }

    fun setSpeed(speed: Int) {
        setScrollBy(-Preferences.AUTO_SCROLL_UNIT * speed.coerceAtLeast(1), notify = false)
    }

    fun stop() {
        showPlayButton(playing = false)
        cancelFrame()
        state.stop()
        val wasScrolling = vm.isAutoScrolling
        vm.isAutoScrolling = false
        if (wasScrolling) {
            binding.pdfView.loadPages()
        }
    }

    fun hideControls() {
        binding.autoScrollLayout.visibility = View.GONE
        binding.autoScrollSpeedText.visibility = View.GONE
        binding.autoScrollButton.isChecked = false
        vm.isAutoScrollClicked = false
    }

    fun resume() {
        showControls()
        if (!vm.isAutoScrolling) {
            toggleAutoScroll()
        }
    }

    fun handleUserInteraction(motionEvent: MotionEvent) {
        when (motionEvent.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> pauseForInteraction(motionEvent)

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_CANCEL -> resumeAfterInteraction(motionEvent)
        }
    }

    private fun toggleControls() {
        binding.autoScrollButton.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (binding.autoScrollLayout.visibility == View.VISIBLE) {
            hideControls()
        }
        else {
            showControls()
        }
    }

    private fun showControls() {
        syncDirectionIcons()
        binding.autoScrollLayout.visibility = View.VISIBLE
        binding.autoScrollSpeedText.visibility = View.VISIBLE
        binding.autoScrollButton.isChecked = true
        vm.isAutoScrollClicked = true
    }

    private fun increaseSpeed() {
        setScrollBy(state.changedSpeed(isIncreasing = true))
    }

    private fun decreaseSpeed() {
        if (state.scrollBy.absoluteValue > Preferences.AUTO_SCROLL_UNIT) {
            setScrollBy(state.changedSpeed(isIncreasing = false))
        }
    }

    private fun startRepeatingSpeedChange(isIncreasing: Boolean): Boolean {
        speedUpdateRunnable = Runnable {
            if (!binding.incScrollSpeedButton.isPressed && !binding.decScrollSpeedButton.isPressed) {
                return@Runnable
            }

            setScrollBy(state.changedSpeed(isIncreasing))
            speedUpdateRunnable?.let { speedUpdateHandler.postDelayed(it, SPEED_UPDATE_DELAY) }
        }
        speedUpdateRunnable?.let { speedUpdateHandler.postDelayed(it, SPEED_UPDATE_DELAY) }
        return true
    }

    private fun toggleAutoScroll() {
        vm.isAutoScrolling = !vm.isAutoScrolling

        if (!vm.isAutoScrolling) {
            stop()
            return
        }

        showPlayButton(playing = true)
        start()
    }

    private fun showPlayButton(playing: Boolean) {
        val button = binding.toggleAutoScrollButton
        button.setIconResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        button.contentDescription = button.context.getString(
            if (playing) R.string.auto_scroll_pause else R.string.auto_scroll_play
        )
    }

    private fun start() {
        pagedScroll.reset()
        cancelFrame()
        state.resetFrame()
        lastPagesLoadMs = 0L
        scheduleFrame()
    }

    private fun scheduleFrame() {
        if (frameScheduled) {
            return
        }
        frameScheduled = true
        binding.pdfView.postOnAnimation(frameRunnable)
    }

    private fun cancelFrame() {
        binding.pdfView.removeCallbacks(frameRunnable)
        frameScheduled = false
        state.resetFrame()
    }

    private fun onFrame() {
        if (!vm.isAutoScrolling || state.pausedByInteraction) {
            return
        }
        val layout = resolveReadingLayout(preferences)
        if (layout.turnsPagesInAutoScroll()) {
            onPagedFrame()
            return
        }
        if (!state.shouldContinue(binding.pdfView.positionOffset)) {
            stop()
            return
        }

        state.frameDistance { distance ->
            if (layout.swipeHorizontal) {
                binding.pdfView.moveSteadilyRelativeTo(distance, 0F)
            }
            else {
                binding.pdfView.moveSteadilyRelativeTo(0F, distance)
            }
            loadPagesThrottled()
        }

        if (vm.isAutoScrolling && state.shouldContinue(binding.pdfView.positionOffset)) {
            scheduleFrame()
        }
        else if (vm.isAutoScrolling) {
            stop()
        }
    }

    private fun onPagedFrame() {
        val pdfView = binding.pdfView
        var reachedEnd = false
        val shortestRest = pdfView.resources.getDimensionPixelSize(R.dimen.reader_auto_scroll_shortest_rest)
        state.frameDistance { distance ->
            val forward = distance < 0
            val range = pageScrollRange(pdfView.currentPage)
            val position = -pdfView.currentYOffset
            val restLength = minOf(pdfView.height.toFloat(), range.pageLength).roundToInt()
            when (pagedScroll.advance(distance, range.canScroll(position, forward), restLength, shortestRest)) {
                PagedAutoScroll.Step.SCROLL -> {
                    pdfView.moveSteadilyRelativeTo(0F, position - range.advance(position, distance))
                    loadPagesThrottled()
                }
                PagedAutoScroll.Step.WAIT -> Unit
                PagedAutoScroll.Step.TURN -> reachedEnd = !turnPage(forward)
            }
        }
        if (reachedEnd) {
            stop()
        }
        else if (vm.isAutoScrolling) {
            scheduleFrame()
        }
    }

    private fun turnPage(forward: Boolean): Boolean {
        val pdfView = binding.pdfView
        val target = pdfView.currentPage + if (forward) 1 else -1
        if (target < 0 || target >= pdfView.pageCount) {
            return false
        }
        pdfView.jumpTo(target, false)
        val range = pageScrollRange(target)
        pdfView.moveTo(pdfView.currentXOffset, -(if (forward) range.start else range.end))
        pdfView.loadPages()
        return true
    }

    private fun pageScrollRange(page: Int): PageScrollRange {
        val pdfView = binding.pdfView
        return PageScrollRange.of(
            pageStart = pdfView.getPageCrossOffset(page),
            pageLength = pdfView.toCurrentScale(pdfView.getPageSize(page).height),
            viewLength = pdfView.height.toFloat(),
            contentLength = pdfView.crossContentLength,
        )
    }

    private fun syncDirectionIcons() {
        val layout = resolveReadingLayout(preferences)
        val sideways = layout.swipeHorizontal && !layout.turnsPagesInAutoScroll()
        binding.autoScrollButton.setIconResource(
            if (sideways) R.drawable.ic_auto_scroll_horizontal else R.drawable.ic_auto_scroll
        )
        binding.reverseScrollDirectionButton.setIconResource(
            if (sideways) R.drawable.ic_reverse_direction_horizontal else R.drawable.ic_reverse_direction
        )
    }

    private fun loadPagesThrottled() {
        val now = System.currentTimeMillis()
        if (now - lastPagesLoadMs < PAGES_LOAD_INTERVAL_MS) {
            return
        }
        lastPagesLoadMs = now
        binding.pdfView.loadPages()
    }

    private fun pauseForInteraction(motionEvent: MotionEvent) {
        if (state.pointerDown(motionEvent.pointerCount, vm.isAutoScrolling)) {
            cancelFrame()
        }
    }

    private fun resumeAfterInteraction(motionEvent: MotionEvent) {
        val remaining = when (motionEvent.actionMasked) {
            MotionEvent.ACTION_POINTER_UP -> (motionEvent.pointerCount - 1).coerceAtLeast(0)
            else -> 0
        }
        if (state.pointerUp(remaining, vm.isAutoScrolling)) {
            start()
        }
    }

    private fun setScrollBy(newScrollBy: Double, notify: Boolean = true) {
        state.setScrollBy(newScrollBy)
        val speed = state.speed
        binding.autoScrollSpeedText.text = speed.toString()
        if (notify) {
            vm.doc.autoScrollSpeed = speed
            onSpeedChanged(speed)
        }
    }
}

internal class PageScrollRange private constructor(
    val start: Float,
    val end: Float,
    val pageLength: Float,
    private val contentFitsView: Boolean,
) {

    fun canScroll(position: Float, forward: Boolean): Boolean {
        if (contentFitsView) {
            return false
        }
        return if (forward) position < end - REACHED_TOLERANCE else position > start + REACHED_TOLERANCE
    }

    fun advance(position: Float, distance: Float): Float {
        return if (distance < 0) minOf(position - distance, end) else maxOf(position - distance, start)
    }

    companion object {
        private const val REACHED_TOLERANCE = 0.5F

        fun of(pageStart: Float, pageLength: Float, viewLength: Float, contentLength: Float): PageScrollRange {
            val limit = (contentLength - viewLength).coerceAtLeast(0F)
            if (pageLength <= viewLength) {
                val centered = (pageStart - (viewLength - pageLength) / 2).coerceIn(0F, limit)
                return PageScrollRange(centered, centered, pageLength, contentLength <= viewLength)
            }
            return PageScrollRange(
                pageStart.coerceIn(0F, limit),
                (pageStart + pageLength - viewLength).coerceIn(0F, limit),
                pageLength,
                false,
            )
        }
    }
}

internal class PagedAutoScroll {
    enum class Step { SCROLL, WAIT, TURN }

    private var scrolledDistance = 0F
    private var restedDistance = 0F

    fun reset() {
        scrolledDistance = 0F
        restedDistance = 0F
    }

    fun advance(distance: Float, canScroll: Boolean, viewLength: Int, shortestRest: Int): Step {
        if (canScroll) {
            scrolledDistance += distance.absoluteValue
            restedDistance = 0F
            return Step.SCROLL
        }
        restedDistance += distance.absoluteValue
        if (restedDistance < maxOf(shortestRest.toFloat(), viewLength - scrolledDistance)) {
            return Step.WAIT
        }
        reset()
        return Step.TURN
    }
}

internal class AutoScrollState(private val clock: () -> Long) {
    var scrollBy = 0.0
        private set
    private var interactionPointerCount = 0
    var pausedByInteraction = false
        private set
    private var lastFrameTimeNanos = 0L

    val speed: Int
        get() = (scrollBy.absoluteValue * (1 / Preferences.AUTO_SCROLL_UNIT)).roundToInt().coerceAtLeast(1)

    fun setScrollBy(newScrollBy: Double) {
        val direction = if (newScrollBy > 0) 1.0 else -1.0
        scrollBy = direction * newScrollBy.absoluteValue.coerceAtLeast(Preferences.AUTO_SCROLL_UNIT)
    }

    fun reverse() {
        scrollBy = -scrollBy
    }

    fun changedSpeed(isIncreasing: Boolean): Double {
        val interval = Preferences.AUTO_SCROLL_UNIT
        return if (isIncreasing) {
            (scrollBy.absoluteValue + interval) * scrollBy.sign
        } else if (scrollBy.absoluteValue > interval) {
            (scrollBy.absoluteValue - interval) * scrollBy.sign
        } else {
            scrollBy
        }
    }

    fun shouldContinue(positionOffset: Float): Boolean =
        if (scrollBy < 0) positionOffset < 1F else positionOffset > 0F

    fun pointerDown(pointerCount: Int, scrolling: Boolean): Boolean {
        interactionPointerCount = pointerCount
        if (!scrolling) return false
        pausedByInteraction = true
        return true
    }

    fun pointerUp(remaining: Int, scrolling: Boolean): Boolean {
        interactionPointerCount = remaining
        if (interactionPointerCount > 0 || !pausedByInteraction || !scrolling) return false
        pausedByInteraction = false
        return true
    }

    fun stop() {
        interactionPointerCount = 0
        pausedByInteraction = false
    }

    fun resetFrame() {
        lastFrameTimeNanos = 0L
    }

    fun frameDistance(onDistance: (Float) -> Unit = {}): Float? {
        val now = clock()
        val distance = if (lastFrameTimeNanos != 0L) {
            val seconds = ((now - lastFrameTimeNanos) / 1_000_000_000.0).coerceAtMost(0.1)
            (scrollBy * 50 * seconds).toFloat()
        } else null
        if (distance != null) onDistance(distance)
        lastFrameTimeNanos = now
        return distance
    }
}
