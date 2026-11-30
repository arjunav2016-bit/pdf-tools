package com.example.pdftools.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pdftools.R
import kotlinx.coroutines.launch

private const val ONBOARDING_PAGE_COUNT = 2

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val firstPage = pagerState.currentPage == 0
    var finishing by remember { mutableStateOf(false) }

    fun finish() {
        if (finishing) return
        finishing = true
        onFinished()
    }

    fun goBack() {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    BackHandler(enabled = !firstPage) { goBack() }

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth().heightIn(min = 48.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (firstPage) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = ::finish, enabled = !finishing) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            } else {
                TextButton(onClick = ::goBack, enabled = !pagerState.isScrollInProgress && !finishing) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.onboarding_back))
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { page ->
            OnboardingPageContent(page, Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val progress = stringResource(
                R.string.onboarding_progress, pagerState.currentPage + 1, ONBOARDING_PAGE_COUNT
            )
            Row(
                modifier = Modifier.semantics { contentDescription = progress },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(ONBOARDING_PAGE_COUNT) { page ->
                    val selected = pagerState.currentPage == page
                    val width by animateDpAsState(if (selected) 20.dp else 8.dp, label = "Onboarding indicator")
                    Box(
                        Modifier.size(width, 8.dp).background(
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        )
                    )
                }
            }
            Button(
                onClick = {
                    if (firstPage) scope.launch { pagerState.animateScrollToPage(1) }
                    else finish()
                },
                enabled = !pagerState.isScrollInProgress && !finishing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    stringResource(if (firstPage) R.string.onboarding_next else R.string.onboarding_get_started),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(page: Int, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val sideBySide = maxWidth >= 600.dp && maxHeight < 420.dp
        val content = Modifier.widthIn(max = if (sideBySide) 800.dp else 480.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = 12.dp)

        if (sideBySide) {
            Row(
                modifier = content,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                OnboardingIllustration(page, 192.dp)
                OnboardingCopy(page, TextAlign.Start, Modifier.weight(1f))
            }
        } else {
            val artSize = if (maxHeight >= 450.dp) 242.dp else 148.dp
            Column(
                modifier = content,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
            ) {
                OnboardingIllustration(page, artSize)
                OnboardingCopy(page, TextAlign.Center)
            }
        }
    }
}

@Composable
private fun OnboardingCopy(page: Int, alignment: TextAlign, modifier: Modifier = Modifier) {
    val intro = page == 0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(if (intro) R.string.onboarding_tools_title else R.string.onboarding_privacy_title),
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = alignment
        )
        Text(
            text = stringResource(if (intro) R.string.onboarding_tools_description else R.string.onboarding_privacy_description),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = alignment
        )
    }
}

@Composable
private fun OnboardingIllustration(page: Int, size: Dp) {
    Box(
        modifier = Modifier.size(size).background(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.shapes.extraLarge
        ),
        contentAlignment = Alignment.Center
    ) {
        val artwork = Modifier.wrapContentSize(unbounded = true).size(216.dp)
            .scale(minOf(1f, size / 242.dp))
        if (page == 0) ToolsFanIllustration(artwork)
        else PrivacyShieldIllustration(artwork)
    }
}

@Composable
private fun ToolsFanIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Central Document Card
        Box(
            modifier = Modifier
                .size(90.dp)
                .clip(CircleShape)
                .background(Color.White)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Article,
                contentDescription = null,
                tint = Color(0xFF2C3E50),
                modifier = Modifier.fillMaxSize()
            )
        }

        // Fanning Category Icons
        val items = listOf(
            Triple(Icons.Filled.CallSplit, Color(0xFFFF6B6B), 0f),      // Right
            Triple(Icons.Filled.Compress, Color(0xFF4CD97B), 72f),     // Bottom Right
            Triple(Icons.Filled.ArrowUpward, Color(0xFFFFBB33), 144f), // Bottom Left
            Triple(Icons.Filled.Edit, Color(0xFFBB6BD9), 216f),        // Top Left
            Triple(Icons.Filled.Lock, Color(0xFF1ABC9C), 288f)         // Top Right
        )

        items.forEach { item ->
            val angleRad = Math.toRadians(item.third.toDouble())
            // Radius of the circle of icons
            val radius = 80.0

            val posX = (radius * Math.cos(angleRad)).dp
            val posY = (radius * Math.sin(angleRad)).dp

            Box(
                modifier = Modifier
                    .offset(x = posX, y = posY)
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(item.second)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.first,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun PrivacyShieldIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Glowing Outer Ring (Static)
        Box(
            modifier = Modifier
                .size(150.dp)
                .clip(CircleShape)
                .background(Color(0xFF1ABC9C).copy(alpha = 0.2f))
        )

        // Mid Ring (Static glow)
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(Color(0xFF1ABC9C).copy(alpha = 0.15f))
        )

        // Central Shield / Lock Card
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF1ABC9C), Color(0xFF16A085))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Verified,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp)
            )
        }

        // Mini Lock overlapping on shield
        Box(
            modifier = Modifier
                .size(30.dp)
                .align(Alignment.Center)
                .offset(x = 22.dp, y = 22.dp)
                .clip(CircleShape)
                .background(Color.White)
                .padding(6.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = Color(0xFF16A085),
                modifier = Modifier.fillMaxSize()
            )
        }

        // Orbiting particles (little locks / keys - static position)
        val orbitRadius = 75.0
        val numParticles = 3
        for (i in 0 until numParticles) {
            val angleRad = Math.toRadians((i * (360 / numParticles)).toDouble())
            val posX = (orbitRadius * Math.cos(angleRad)).dp
            val posY = (orbitRadius * Math.sin(angleRad)).dp
            Box(
                modifier = Modifier
                    .offset(x = posX, y = posY)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.8f))
                    .padding(5.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = Color(0xFF16A085),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
