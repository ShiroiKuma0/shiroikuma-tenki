/*
 * This file is part of Breezy Weather.
 *
 * Breezy Weather is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, version 3 of the License.
 *
 * Breezy Weather is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Breezy Weather. If not, see <https://www.gnu.org/licenses/>.
 */

package org.breezyweather.ui.main.fragments

import android.animation.Animator
import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import breezyweather.domain.location.model.Location
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.activities.livedata.EqualtableLiveData
import org.breezyweather.common.extensions.density
import org.breezyweather.common.extensions.doOnApplyWindowInsets
import org.breezyweather.common.extensions.getBlocksPerRow
import org.breezyweather.common.extensions.getThemeColor
import org.breezyweather.common.extensions.isDarkMode
import org.breezyweather.common.extensions.isMotionReduced
import org.breezyweather.common.extensions.isTabletDevice
import org.breezyweather.common.extensions.setSystemBarStyle
import org.breezyweather.common.options.appearance.BackgroundAnimationMode
import org.breezyweather.common.utils.helpers.IntentHelper
import org.breezyweather.databinding.FragmentHomeBinding
import org.breezyweather.domain.location.model.getPlace
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.ui.common.widgets.SwipeSwitchLayout
import org.breezyweather.common.utils.helpers.SnackbarHelper
import org.breezyweather.tenki.TenkiLocationTabBar
import org.breezyweather.tenki.TenkiRefreshDialog
import org.breezyweather.tenki.TenkiRefreshProgress
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.main.MainActivityViewModel
import org.breezyweather.ui.main.adapters.main.MainAdapter
import org.breezyweather.ui.main.adapters.main.ViewType
import org.breezyweather.ui.main.layouts.MainLayoutManager
import org.breezyweather.ui.main.utils.MainModuleUtils
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.resource.ResourcesProviderFactory
import org.breezyweather.ui.theme.resource.providers.ResourceProvider
import org.breezyweather.ui.theme.weatherView.WeatherView
import org.breezyweather.ui.theme.weatherView.WeatherViewController

class HomeFragment : MainModuleFragment() {

    private lateinit var binding: FragmentHomeBinding
    private lateinit var viewModel: MainActivityViewModel
    private lateinit var weatherView: WeatherView

    private var adapter: MainAdapter? = null
    private var scrollListener: OnScrollListener? = null
    private var recyclerViewAnimator: Animator? = null
    private var resourceProvider: ResourceProvider? = null

    private val previewOffset = EqualtableLiveData(0)
    private var callback: Callback? = null
    private var lastCurrentLocation: Location? = null

    interface Callback {
        fun onEditIconClicked()
        fun onManageIconClicked()
        fun onOpenInOtherAppIconClicked()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentHomeBinding.inflate(layoutInflater, container, false)

        initModel()

        // attach weather view.
        weatherView = ThemeManager
            .getInstance(requireContext())
            .weatherThemeDelegate
            .getWeatherView(requireContext())
        (binding.switchLayout.parent.parent.parent as CoordinatorLayout).addView(
            weatherView as View,
            0,
            CoordinatorLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        initView()
        setCallback(requireActivity() as Callback)

        return binding.root
    }

    private fun isBackgroundAnimationEnabled() =
        when (SettingsManager.getInstance(requireContext()).backgroundAnimationMode) {
            BackgroundAnimationMode.SYSTEM -> !requireContext().isMotionReduced
            BackgroundAnimationMode.ENABLED -> true
            BackgroundAnimationMode.DISABLED -> false
        }

    override fun onResume() {
        super.onResume()
        weatherView.setDrawable(!isHidden)
    }

    override fun onPause() {
        super.onPause()
        weatherView.setDrawable(false)
    }

    private var refreshDialog: TenkiRefreshDialog? = null
    private val refreshDialogCloser = Runnable { closeRefreshDialog() }

    private fun closeRefreshDialog() {
        refreshDialog?.dismiss()
        refreshDialog = null
        TenkiRefreshProgress.clear()
    }

    /**
     * shiroikuma fork: open, update or close the refresh progress dialog. Hidden, it stays away
     * until the next refresh; a refresh that ended cleanly closes it on its own after a moment,
     * one with a failure waits for Close, so that the reader sees which source failed.
     */
    private fun showRefreshProgress(state: TenkiRefreshProgress.State?) {
        binding.root.removeCallbacks(refreshDialogCloser)
        if (state == null || state.hidden) {
            refreshDialog?.dismiss()
            refreshDialog = null
            return
        }
        val dialog = refreshDialog ?: TenkiRefreshDialog(
            requireContext(),
            onHide = { TenkiRefreshProgress.hide() },
            onCancel = { viewModel.cancelRefresh() },
            onClose = { closeRefreshDialog() },
            onAction = { key ->
                if (key == TenkiRefreshProgress.KEY_KACHELMANN) {
                    viewModel.currentLocation.value?.location?.let { location ->
                        org.breezyweather.tenki.kachelmann.TenkiKachelmannActivity.start(
                            requireContext(),
                            location.formattedId,
                            location.city,
                            org.breezyweather.tenki.kachelmann.TenkiKachelmann.knownUrl(requireContext(), location)
                        )
                    }
                }
            }
        ).also {
            refreshDialog = it
            it.show()
        }
        dialog.render(state)
        if (state.finished && state.failed == 0 && !state.cancelled) {
            binding.root.postDelayed(refreshDialogCloser, 1200)
        }
    }

    override fun onDestroyView() {
        binding.root.removeCallbacks(refreshDialogCloser)
        refreshDialog?.dismiss()
        refreshDialog = null
        super.onDestroyView()
        adapter = null
        binding.recyclerView.clearOnScrollListeners()
        scrollListener = null
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        weatherView.setDrawable(!hidden)
    }

    override fun setSystemBarStyle() {
        val delegate = ThemeManager
            .getInstance(requireContext())
            .weatherThemeDelegate
        val location = if (::viewModel.isInitialized) viewModel.currentLocation.value?.location else null
        val isLightBackground = location?.let {
            delegate.isLightBackground(
                requireContext(),
                WeatherViewController.getWeatherKind(it),
                WeatherViewController.isDaylight(it)
            )
        } ?: false

        requireActivity().window.setSystemBarStyle(isLightBackground)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateDayNightColors()
        updateViews()
    }

    // init.

    private fun initModel() {
        viewModel = ViewModelProvider(requireActivity())[MainActivityViewModel::class.java]
    }

    @SuppressLint("ClickableViewAccessibility", "NonConstantResourceId", "NotifyDataSetChanged")
    private fun initView() {
        ensureResourceProvider()

        weatherView.setGravitySensorEnabled(
            SettingsManager.getInstance(requireContext()).isGravitySensorEnabled
        )

        weatherView.setDoAnimate(
            isBackgroundAnimationEnabled()
        )

        binding.appBar.doOnApplyWindowInsets { view, insets ->
            view.updatePadding(
                top = insets.top
            )
        }

        binding.toolbar.setNavigationOnClickListener {
            callback?.onManageIconClicked()
        }
        binding.toolbar.inflateMenu(R.menu.activity_main)
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_edit -> callback?.onEditIconClicked()
                R.id.action_open_in_other_app -> callback?.onOpenInOtherAppIconClicked()
                R.id.action_tenki_more -> showMoreMenu()
            }
            true
        }
        binding.toolbar.menu.findItem(R.id.action_edit).isVisible = false
        binding.toolbar.menu.findItem(R.id.action_open_in_other_app).isVisible = false
        binding.toolbar.menu.findItem(R.id.action_tenki_more)?.isVisible = false
        // shiroikuma fork: the pencil and the ⋮ in the accent, like the ≡ and the title
        org.breezyweather.tenki.TenkiUiState.getInstance(requireContext()).takeIf { it.enabled }?.let { ui ->
            listOf(R.id.action_edit, R.id.action_tenki_more).forEach { id ->
                binding.toolbar.menu.findItem(id)?.let {
                    androidx.core.view.MenuItemCompat.setIconTintList(
                        it,
                        android.content.res.ColorStateList.valueOf(ui.accentColor)
                    )
                }
            }
        }
        // Needed to get the icon to show the correct color depending on dark mode
        binding.toolbar.overflowIcon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_more_vert)
        bindTenkiUiLongPress()

        binding.switchLayout.setOnSwitchListener(switchListener)
        binding.switchLayout.reset()
        binding.indicator.setSwitchView(binding.switchLayout)
        binding.indicator.setCurrentIndicatorColor(Color.WHITE)
        binding.indicator.setIndicatorColor(
            ColorUtils.setAlphaComponent(Color.WHITE, (0.5 * 255).toInt())
        )
        binding.indicator.doOnApplyWindowInsets { view, insets ->
            view.updatePadding(
                bottom = insets.bottom
            )
        }

        binding.refreshLayout.setOnRefreshListener {
            viewModel.updateWithUpdatingChecking(
                triggeredByUser = true,
                checkPermissions = true
            )
        }

        val listAnimationEnabled = SettingsManager
            .getInstance(requireContext())
            .isCardsFadeInEnabled
        val itemAnimationEnabled = SettingsManager
            .getInstance(requireContext())
            .isElementsAnimationEnabled
        adapter = MainAdapter(
            (requireActivity() as MainActivity),
            binding.recyclerView,
            weatherView,
            null,
            resourceProvider!!,
            listAnimationEnabled,
            itemAnimationEnabled
        ).apply {
            itemTouchHelper.attachToRecyclerView(binding.recyclerView)
        }

        binding.recyclerView.adapter = adapter
        binding.recyclerView.layoutManager = MainLayoutManager(requireContext(), GRID_SPAN_COUNT).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return if (
                        ViewType.isHalfSizeableBlock(binding.recyclerView.adapter!!.getItemViewType(position)) != true
                    ) {
                        // Spreads on the full width
                        GRID_SPAN_COUNT
                    } else {
                        // This takes into account the actual available width (if drawer is open or not)
                        GRID_SPAN_COUNT.div(
                            requireContext().getBlocksPerRow(width.toFloat().div(requireContext().density))
                        )
                    }
                }
            }
        }
        binding.recyclerView.doOnApplyWindowInsets { view, insets ->
            view.updatePadding(bottom = insets.bottom)
        }
        binding.recyclerView.addOnScrollListener(OnScrollListener().also { scrollListener = it })
        binding.recyclerView.setOnTouchListener(indicatorStateListener)

        if (isAdded && context != null) {
            updatePreviewSubviews()
        }

        // shiroikuma fork: the location tabs follow the list and the selected location.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.validLocationList, viewModel.currentLocation) { list, current ->
                    list to current?.location?.formattedId
                }.collect { (list, currentId) ->
                    binding.locationTabs.setTabs(
                        tabs = list.map { location ->
                            TenkiLocationTabBar.Tab(
                                title = (if (location.isCurrentPosition) "⊙ " else "") +
                                    location.getPlace(requireContext()),
                                isSelected = location.formattedId == currentId
                            )
                        },
                        onSelect = { index ->
                            viewModel.validLocationList.value.getOrNull(index)?.let {
                                viewModel.setLocation(it.formattedId)
                            }
                        },
                        onReorder = { from, to -> viewModel.swapLocations(from, to) },
                        onMenu = { index, anchor -> showLocationTabMenu(index, anchor) },
                        onNew = { (requireActivity() as MainActivity).onSearchBarClicked() }
                    )
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.currentLocation.collect {
                    if (it?.location != null) {
                        binding.toolbar.menu.findItem(R.id.action_edit).isVisible = true
                        binding.toolbar.menu.findItem(R.id.action_tenki_more)?.isVisible = true
                        // The overflow button does not exist until something is in it
                        bindTenkiUiLongPress()
                        binding.emptyText.visibility = if (it.location.weather != null) View.GONE else View.VISIBLE
                    } else {
                        binding.toolbar.menu.findItem(R.id.action_edit).isVisible = false
                        binding.toolbar.menu.findItem(R.id.action_open_in_other_app).isVisible = false
                        binding.toolbar.menu.findItem(R.id.action_tenki_more)?.isVisible = false
                        binding.emptyText.visibility = View.GONE
                    }
                    if (it?.location != lastCurrentLocation) {
                        updateViews(it?.location)
                        lastCurrentLocation = it?.location
                    }
                }
            }
        }

        // shiroikuma fork: the progress dialog of a refresh started by hand
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                TenkiRefreshProgress.state.collect { state -> showRefreshProgress(state) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.loading.collect {
                    setRefreshing(it)
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.indicator.collect {
                    binding.switchLayout.isEnabled = it.total > 1

                    if (binding.switchLayout.totalCount != it.total ||
                        binding.switchLayout.position != it.index
                    ) {
                        binding.switchLayout.setData(it.index, it.total)
                        binding.indicator.setSwitchView(binding.switchLayout)
                    }

                    binding.indicator.visibility = if (it.total > 1) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun updateDayNightColors() {
        binding.refreshLayout.setProgressBackgroundColorSchemeColor(
            requireContext().getThemeColor(com.google.android.material.R.attr.colorSurface)
        )
    }

    // control.
    /**
     * shiroikuma fork: the menu of a location tab — its weather sources, and delete (with the same
     * guards and the same Undo as a swipe in the location list).
     */
    private fun showMoreMenu() {
        val anchor = binding.toolbar.findViewById<View>(R.id.action_tenki_more) ?: binding.toolbar
        org.breezyweather.tenki.TenkiPillMenu.show(
            anchor,
            listOf(
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = getString(R.string.action_open_in_other_app),
                    icon = R.drawable.ic_open_in_new,
                    opensSomething = true
                ) { callback?.onOpenInOtherAppIconClicked() }
            )
        )
    }

    private fun showLocationTabMenu(index: Int, anchor: View) {
        val location = viewModel.validLocationList.value.getOrNull(index) ?: return
        val ui = org.breezyweather.tenki.TenkiUiState.getInstance(requireContext())
        org.breezyweather.tenki.TenkiPillMenu.show(
            anchor,
            listOf(
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = getString(R.string.settings_weather_sources),
                    icon = R.drawable.tenki_ic_tune,
                    iconColor = ui.accentColor,
                    opensSomething = true
                ) {
                    if (viewModel.loading.value) {
                        SnackbarHelper.showSnackbar(getString(R.string.message_please_wait_refresh))
                    } else {
                        viewModel.openChooseWeatherSourcesDialog(location)
                    }
                },
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = getString(R.string.action_delete),
                    icon = R.drawable.tenki_ic_delete,
                    destructive = true
                ) {
                    when {
                        viewModel.validLocationList.value.size <= 1 -> SnackbarHelper.showSnackbar(
                            getString(R.string.location_message_list_cannot_be_empty)
                        )
                        viewModel.loading.value -> SnackbarHelper.showSnackbar(
                            getString(R.string.message_please_wait_refresh)
                        )
                        else -> {
                            val position = viewModel.validLocationList.value.indexOfFirst {
                                it.formattedId == location.formattedId
                            }
                            if (position >= 0) {
                                val deleted = viewModel.deleteLocation(position)
                                SnackbarHelper.showSnackbar(
                                    content = getString(R.string.location_message_deleted),
                                    action = getString(R.string.action_undo),
                                    listener = { viewModel.addLocation(deleted, position) }
                                )
                            }
                        }
                    }
                }
            )
        )
    }

    fun updateViews(location: Location? = viewModel.currentLocation.value?.location) {
        ensureResourceProvider()
        updateDarkMode(location)
        updateContentViews(location = location)
        if (isAdded && context != null) {
            updatePreviewSubviews()
        }
    }

    private fun updateDarkMode(location: Location?) {
        val expectedLightTheme = ThemeManager.isLightTheme(requireContext(), location)

        (activity as BreezyActivity).updateLocalNightMode(expectedLightTheme)
    }

    @SuppressLint("ClickableViewAccessibility", "NotifyDataSetChanged")
    private fun updateContentViews(location: Location?) {
        recyclerViewAnimator?.let {
            it.cancel()
            recyclerViewAnimator = null
        }

        updateDayNightColors()

        binding.switchLayout.reset()

        if (location?.weather == null) {
            adapter!!.setNullWeather()
            adapter!!.notifyDataSetChanged()
            return
        }

        binding.recyclerView.setOnTouchListener(null)

        // shiroikuma fork: the same place again (its sources reordered, added or removed, or its
        // weather refreshed) keeps the page where it was; only another place starts at the top
        val samePlace = location.formattedId == lastCurrentLocation?.formattedId
        if (samePlace) (binding.recyclerView.layoutManager as? org.breezyweather.ui.main.layouts.MainLayoutManager)?.keepPlaceOnce()

        val listAnimationEnabled = SettingsManager
            .getInstance(requireContext())
            .isCardsFadeInEnabled
        val itemAnimationEnabled = SettingsManager
            .getInstance(requireContext())
            .isElementsAnimationEnabled
        adapter!!.update(
            (requireActivity() as MainActivity),
            binding.recyclerView,
            weatherView,
            location,
            resourceProvider!!,
            listAnimationEnabled,
            itemAnimationEnabled
        )
        adapter!!.notifyDataSetChanged()

        scrollListener!!.postReset(binding.recyclerView)

        // TODO: What's the purpose of this?
        if (!listAnimationEnabled && !samePlace) {
            binding.recyclerView.alpha = 0f
            recyclerViewAnimator = MainModuleUtils.getEnterAnimator(
                binding.recyclerView,
                0
            ).apply {
                startDelay = 150
            }.also { it.start() }
        }
    }

    private fun ensureResourceProvider() {
        val iconProvider = SettingsManager
            .getInstance(requireContext())
            .iconProvider
        if (resourceProvider == null || resourceProvider!!.packageName != iconProvider) {
            resourceProvider = ResourcesProviderFactory.newInstance
        }
    }

    private fun updatePreviewSubviews() {
        val location = viewModel.getValidLocation(previewOffset.value)
        val daylight = WeatherViewController.isDaylight(location)
        val backgroundWeatherKind = if (SettingsManager.getInstance(requireContext()).mainScreenBackgroundEnabled) {
            WeatherViewController.getWeatherKind(location)
        } else {
            WeatherView.WEATHER_KIND_NULL
        }

        // Show "current position" icon:
        // - On the left on mobile because it might not be visible on small displays otherwise
        // - On the right on tablet because on the left it would be confused with the action icon
        binding.toolbar.title =
            (if (location?.isCurrentPosition == true && !requireContext().isTabletDevice) "⊙ " else "") +
            (location?.getPlace(requireContext()) ?: "") +
            (if (location?.isCurrentPosition == true && requireContext().isTabletDevice) " ⊙" else "")

        weatherView.setWeather(backgroundWeatherKind, daylight, requireContext().isDarkMode)
        binding.refreshLayout.setColorSchemeColors(
            ThemeManager
                .getInstance(requireContext())
                .weatherThemeDelegate
                .getThemeColors(
                    requireContext(),
                    WeatherViewController.getWeatherKind(location),
                    daylight
                )[0]
        )
    }

    private fun setRefreshing(isRefreshing: Boolean) {
        binding.refreshLayout.post {
            if (isFragmentViewCreated) {
                binding.refreshLayout.isRefreshing = isRefreshing
                binding.emptyText.visibility = if (isRefreshing) {
                    View.GONE
                } else {
                    viewModel.currentLocation.value?.location.let { loc ->
                        if (loc == null) {
                            View.GONE
                        } else if (loc.weather == null) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }
                    }
                }
            }
        }
    }

    // interface.

    private fun setCallback(callback: Callback?) {
        this.callback = callback
    }

    // on touch listener.

    @SuppressLint("ClickableViewAccessibility")
    private val indicatorStateListener = View.OnTouchListener { _, event ->
        when (event.action) {
            MotionEvent.ACTION_MOVE ->
                binding.indicator.setDisplayState(true)

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                binding.indicator.setDisplayState(false)
        }
        false
    }

    // on swipe listener (swipe switch layout).

    private val switchListener = object : SwipeSwitchLayout.OnSwitchListener {

        override fun onSwiped(swipeDirection: Int, progress: Float) {
            binding.indicator.setDisplayState(progress != 0f)

            if (progress >= 1) {
                previewOffset.setValue(
                    if (swipeDirection == SwipeSwitchLayout.SWIPE_DIRECTION_LEFT) 1 else -1
                )
            } else {
                previewOffset.setValue(0)
            }
        }

        override fun onSwitched(swipeDirection: Int) {
            binding.indicator.setDisplayState(false)

            viewModel.offsetLocation(
                if (swipeDirection == SwipeSwitchLayout.SWIPE_DIRECTION_LEFT) 1 else -1
            )
            previewOffset.setValue(0)
        }
    }

    // on scroll changed listener.

    private inner class OnScrollListener : RecyclerView.OnScrollListener() {

        private var mScrollY = 0

        fun postReset(recyclerView: RecyclerView) {
            recyclerView.post {
                if (!isFragmentViewCreated) {
                    return@post
                }
                mScrollY = 0
                onScrolled(recyclerView, 0, 0)
            }
        }

        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            mScrollY = recyclerView.computeVerticalScrollOffset()
            weatherView.onScroll(mScrollY)
            adapter?.onScroll()
        }
    }

    /**
     * shiroikuma fork: a long press on either of the toolbar's own buttons opens the 白い熊 天気 UI
     * page — the same gesture the settings cog on the locations screen already answers to.
     *
     * Toolbar builds those two buttons itself and hands out no reference to them, so they are found
     * among its children: the navigation icon is the ImageButton it adds first, and the overflow is
     * the ImageView inside the ActionMenuView. Neither exists before a layout pass, and the overflow
     * not until a menu item is visible, so this is posted and called again whenever that changes.
     */
    private fun bindTenkiUiLongPress() {
        val openTenkiUi = View.OnLongClickListener {
            activity?.let { IntentHelper.startTenkiUiSettingsActivity(it) }
            true
        }
        binding.toolbar.post {
            if (!isAdded) return@post
            // The pencil's and the ≡'s long-press labels in the house look; the ⋮ is ours below
            org.breezyweather.tenki.TenkiViewTheme.houseTooltips(binding.toolbar)
            binding.toolbar.children
                .filterIsInstance<ImageButton>()
                .firstOrNull()
                ?.setOnLongClickListener(openTenkiUi)
            // Our ⋮ is a menu action (a text view, not an image): found by its id
            binding.toolbar.findViewById<View>(R.id.action_tenki_more)?.setOnLongClickListener(openTenkiUi)
        }
    }

    companion object {
        // 60 is 5 * 4 * 3, which allows us to divide from 1, 2, 3, 4 or 5 and have a whole number
        const val GRID_SPAN_COUNT = 60
    }
}
