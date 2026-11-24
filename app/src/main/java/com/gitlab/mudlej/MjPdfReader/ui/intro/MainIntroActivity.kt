// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.intro

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import com.gitlab.mudlej.MjPdfReader.BuildConfig
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.PermissionManager
import com.gitlab.mudlej.MjPdfReader.core.ui.setupScreenChrome
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityIntroBinding
import com.gitlab.mudlej.MjPdfReader.databinding.IntroDotItemBinding

class MainIntroActivity : AppCompatActivity() {

    private val pages = introPages()
    private lateinit var permissionManager: PermissionManager

    private lateinit var binding: ActivityIntroBinding
    private val dots = mutableListOf<ImageView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityIntroBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupScreenChrome()
        supportActionBar?.hide()

        permissionManager = PermissionManager(this) {
            binding.introPager.adapter?.notifyItemChanged(IntroAccessPage.INDEX)
        }
        binding.introPager.adapter = IntroPagerAdapter(
            pages,
            hasAccess = permissionManager::hasFullAccess,
            onAction = permissionManager::requestFullAccess,
        )
        createDots()
        binding.introPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateControls(position)
            }
        })

        binding.skipButton.setOnClickListener { finish() }
        binding.nextButton.setOnClickListener {
            if (binding.introPager.currentItem == pages.lastIndex) finish()
            else binding.introPager.currentItem += 1
        }
    }

    override fun onResume() {
        super.onResume()
        permissionManager.recheck()
    }

    private fun createDots() {
        repeat(pages.size) {
            dots.add(IntroDotItemBinding.inflate(layoutInflater, binding.dotsLayout, true).root)
        }
        updateControls(0)
    }

    private fun updateControls(position: Int) {
        dots.forEachIndexed { index, dot ->
            dot.isSelected = index == position
            dot.requestLayout()
        }
        val isLastPage = position == pages.lastIndex
        binding.skipButton.visibility = if (isLastPage) View.INVISIBLE else View.VISIBLE
        binding.nextButton.setText(if (isLastPage) R.string.intro_get_started else R.string.intro_next)
        updateDebugDescriptions(position)
    }

    private fun updateDebugDescriptions(position: Int) {
        if (!BuildConfig.DEBUG) {
            return
        }
        binding.introPager.contentDescription = "intro-page:$position:${pages.size}"
        dots.forEachIndexed { index, dot ->
            dot.contentDescription = if (index == position) "intro-dot-active" else "intro-dot-inactive"
        }
    }
}
