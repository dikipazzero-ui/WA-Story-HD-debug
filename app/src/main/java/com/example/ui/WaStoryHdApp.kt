package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import android.webkit.WebView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.OptimizerScreen
import com.example.ui.screens.TipsScreen
import com.example.ui.screens.WaWebScreen
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaDarkGreen
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel
import com.example.ui.theme.WaRed
import com.example.ui.theme.WaRedContainer
import com.example.ui.theme.WaText
import kotlinx.coroutines.launch

const val ROUTE_OPTIMIZER = "optimizer"
const val ROUTE_WA_WEB = "wa_web"
const val ROUTE_TIPS = "tips"

@Composable
fun WaStoryHdApp(
    viewModel: OptimizerViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OPTIMIZER

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var pendingSafMimeType by remember { mutableStateOf("image/jpeg") }
    var retainedWaWebView by remember { mutableStateOf<WebView?>(null) }
    var hasOpenedWaWeb by remember { mutableStateOf(false) }

    LaunchedEffect(currentRoute) {
        if (currentRoute == ROUTE_WA_WEB) {
            hasOpenedWaWeb = true
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            retainedWaWebView?.destroy()
            retainedWaWebView = null
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(pendingSafMimeType)
    ) { destUri ->
        viewModel.completeSafSave(destUri)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Toast -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = if (event.isError) "ERROR: ${event.message}" else event.message
                    )
                }
                is UiEvent.LaunchSafSave -> {
                    pendingSafMimeType = event.mimeType
                    safLauncher.launch(event.suggestedName)
                }
            }
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(WaBg)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = WaBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                WaTopHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WaCard)
                        .windowInsetsPadding(WindowInsets.statusBars)
                )
            },
            bottomBar = {
                if (!useRail) {
                    WaBottomNavBar(
                        currentRoute = currentRoute,
                        onSelectRoute = navigateTo,
                        modifier = Modifier
                            .background(WaCard)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    val raw = data.visuals.message
                    val isError = raw.startsWith("ERROR: ")
                    val text = raw.removePrefix("ERROR: ")
                    Snackbar(
                        containerColor = if (isError) WaRedContainer else WaPanel,
                        contentColor = if (isError) WaRed else WaGreen,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = text,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    WaSideNavRail(
                        currentRoute = currentRoute,
                        onSelectRoute = navigateTo,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    )
                }

                val isWaWebActive = currentRoute == ROUTE_WA_WEB
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (hasOpenedWaWeb || isWaWebActive) {
                        WaWebScreen(
                            isActive = isWaWebActive,
                            latestReadyMedia = uiState.latestReadyMedia,
                            onShowMessage = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            onRegisterWebView = { retainedWaWebView = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isWaWebActive) 1f else 0f)
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_OPTIMIZER,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isWaWebActive) 0f else 1f)
                    ) {
                        composable(ROUTE_OPTIMIZER) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(WaBg)
                            ) {
                                OptimizerScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    onNavigateToWaWeb = { navigateTo(ROUTE_WA_WEB) }
                                )
                            }
                        }
                        composable(ROUTE_WA_WEB) {
                            // Rendered persistently above via WaWebScreen to preserve WebView GPU surface
                            Box(modifier = Modifier.fillMaxSize())
                        }
                        composable(ROUTE_TIPS) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(WaBg)
                            ) {
                                TipsScreen(
                                    onBackToOptimizer = { navigateTo(ROUTE_OPTIMIZER) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaTopHeader(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(WaGreen, WaDarkGreen)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = WaBg,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = WaGreen.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = stringResource(R.string.app_badge),
                            color = WaGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = WaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HorizontalDivider(color = WaBorder)
    }
}

@Composable
private fun WaBottomNavBar(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        HorizontalDivider(color = WaBorder)
        NavigationBar(
            containerColor = WaCard,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            val optSelected = currentRoute == ROUTE_OPTIMIZER
            NavigationBarItem(
                selected = optSelected,
                onClick = { onSelectRoute(ROUTE_OPTIMIZER) },
                icon = {
                    Icon(
                        imageVector = if (optSelected) Icons.Filled.Tune else Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.nav_optimizer)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_optimizer),
                        fontWeight = if (optSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = WaBg,
                    selectedTextColor = WaGreen,
                    indicatorColor = WaGreen,
                    unselectedIconColor = WaMuted,
                    unselectedTextColor = WaMuted
                ),
                modifier = Modifier.testTag("nav_optimizer_tab")
            )

            val waWebSelected = currentRoute == ROUTE_WA_WEB
            NavigationBarItem(
                selected = waWebSelected,
                onClick = { onSelectRoute(ROUTE_WA_WEB) },
                icon = {
                    Icon(
                        imageVector = if (waWebSelected) Icons.Filled.Language else Icons.Outlined.Language,
                        contentDescription = stringResource(R.string.nav_wa_web)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_wa_web),
                        fontWeight = if (waWebSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = WaBg,
                    selectedTextColor = WaGreen,
                    indicatorColor = WaGreen,
                    unselectedIconColor = WaMuted,
                    unselectedTextColor = WaMuted
                ),
                modifier = Modifier.testTag("nav_wa_web_tab")
            )

            val tipsSelected = currentRoute == ROUTE_TIPS
            NavigationBarItem(
                selected = tipsSelected,
                onClick = { onSelectRoute(ROUTE_TIPS) },
                icon = {
                    Icon(
                        imageVector = if (tipsSelected) Icons.Filled.Lightbulb else Icons.Outlined.Lightbulb,
                        contentDescription = stringResource(R.string.nav_tips)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_tips),
                        fontWeight = if (tipsSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = WaBg,
                    selectedTextColor = WaGreen,
                    indicatorColor = WaGreen,
                    unselectedIconColor = WaMuted,
                    unselectedTextColor = WaMuted
                ),
                modifier = Modifier.testTag("nav_tips_tab")
            )
        }
    }
}

@Composable
private fun WaSideNavRail(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        containerColor = WaCard,
        contentColor = WaText,
        modifier = modifier
    ) {
        val optSelected = currentRoute == ROUTE_OPTIMIZER
        NavigationRailItem(
            selected = optSelected,
            onClick = { onSelectRoute(ROUTE_OPTIMIZER) },
            icon = {
                Icon(
                    imageVector = if (optSelected) Icons.Filled.Tune else Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.nav_optimizer)
                )
            },
            label = { Text(stringResource(R.string.nav_optimizer)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = WaBg,
                selectedTextColor = WaGreen,
                indicatorColor = WaGreen,
                unselectedIconColor = WaMuted,
                unselectedTextColor = WaMuted
            ),
            modifier = Modifier.testTag("rail_optimizer_tab")
        )

        val waWebSelected = currentRoute == ROUTE_WA_WEB
        NavigationRailItem(
            selected = waWebSelected,
            onClick = { onSelectRoute(ROUTE_WA_WEB) },
            icon = {
                Icon(
                    imageVector = if (waWebSelected) Icons.Filled.Language else Icons.Outlined.Language,
                    contentDescription = stringResource(R.string.nav_wa_web)
                )
            },
            label = { Text(stringResource(R.string.nav_wa_web)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = WaBg,
                selectedTextColor = WaGreen,
                indicatorColor = WaGreen,
                unselectedIconColor = WaMuted,
                unselectedTextColor = WaMuted
            ),
            modifier = Modifier.testTag("rail_wa_web_tab")
        )

        val tipsSelected = currentRoute == ROUTE_TIPS
        NavigationRailItem(
            selected = tipsSelected,
            onClick = { onSelectRoute(ROUTE_TIPS) },
            icon = {
                Icon(
                    imageVector = if (tipsSelected) Icons.Filled.Lightbulb else Icons.Outlined.Lightbulb,
                    contentDescription = stringResource(R.string.nav_tips)
                )
            },
            label = { Text(stringResource(R.string.nav_tips)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = WaBg,
                selectedTextColor = WaGreen,
                indicatorColor = WaGreen,
                unselectedIconColor = WaMuted,
                unselectedTextColor = WaMuted
            ),
            modifier = Modifier.testTag("rail_tips_tab")
        )
    }
}
