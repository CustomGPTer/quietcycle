// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.data.Store
import uk.jj.quietcycle.logic.Article
import uk.jj.quietcycle.logic.Library
import uk.jj.quietcycle.logic.Section
import uk.jj.quietcycle.logic.Sources

private fun Section.icon(): ImageVector = when (this) {
    Section.FIRST -> Icons.Outlined.WbSunny
    Section.CYCLE -> Icons.Outlined.DonutLarge
    Section.PERIODS -> Icons.Outlined.WaterDrop
    Section.PMS -> Icons.Outlined.Mood
    Section.CONDITIONS -> Icons.Outlined.MonitorHeart
    Section.PREGNANCY -> Icons.Outlined.ChildCare
    Section.MENOPAUSE -> Icons.Outlined.Thermostat
    Section.HELP -> Icons.Outlined.LocalHospital
}

private fun guides(n: Int) = if (n == 1) "1 guide" else "$n guides"
private fun readTime(a: Article) = "${a.minutes} min read"

/** Cards rise into place one after another the first time the library is opened. Skipped when motion is reduced. */
@Composable
private fun Appear(index: Int, animate: Boolean, content: @Composable () -> Unit) {
    val a = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) { delay(index * 55L); a.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 28.dp.toPx() }) { content() }
}

// ---------------------------------------------------------------- The Learn tab

@Composable
fun LearnScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val s by store.settings.collectAsState()
    val sections = remember(s.firstPeriods) { Library.sections(s) }
    val total = remember(sections) { sections.sumOf { it.second.size } }
    val query = nav.learnQuery
    val results = remember(query, s.firstPeriods) { Library.search(query, s) }
    val animate = remember { !reduce && !nav.learnShown }
    LaunchedEffect(Unit) { nav.learnShown = true }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Gap(18.dp)
        Text("$total SHORT GUIDES", style = Type.label, color = p.inkSoft)
        Gap(4.dp)
        Text("Learn", style = Type.display, color = p.ink, modifier = Modifier.semantics { heading() })
        Gap(6.dp)
        Text("Plain English, a minute or two each. Every guide names the published page it comes from.", style = Type.body, color = p.inkSoft)
        Gap(16.dp)
        OutlinedTextField(
            value = query, onValueChange = { nav.learnQuery = it.take(40) },
            modifier = Modifier.fillMaxWidth().testTag("learnSearch"),
            singleLine = true, shape = RoundedCornerShape(22.dp), textStyle = Type.body,
            placeholder = { Text("Search the guides", style = Type.body, color = p.inkFaint) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = p.inkSoft) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { nav.learnQuery = "" }) { Icon(Icons.Outlined.Close, "Clear search", tint = p.inkSoft) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink,
                focusedContainerColor = p.surface, unfocusedContainerColor = p.surface, focusedTextColor = p.ink, unfocusedTextColor = p.ink,
            ),
        )
        Gap(18.dp)

        if (query.isNotBlank()) {
            if (results.isEmpty()) {
                SoftCard(Modifier.fillMaxWidth().testTag("learnNone")) {
                    Text("Nothing found", style = Type.heading, color = p.ink)
                    Gap(6.dp)
                    Text("Try a single word, such as pain, heavy, late or discharge.", style = Type.small, color = p.inkSoft)
                }
            } else {
                Text(if (results.size == 1) "1 GUIDE FOUND" else "${results.size} GUIDES FOUND", style = Type.label, color = p.inkSoft)
                Gap(12.dp)
                ArticleList(results, nav, showSection = true)
            }
        } else {
            sections.forEachIndexed { i, (section, articles) ->
                Appear(i, animate) {
                    SoftCard(Modifier.fillMaxWidth().testTag("section_${section.name}"), onClick = { nav.go(Route.LearnSection(section)) }, padding = PaddingValues(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(section.icon(), size = 52.dp, tint = if (section == Section.HELP) p.period else p.ink, bg = if (section == Section.HELP) p.periodSoft else null)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(section.title, style = Type.heading.copy(fontSize = Type.heading.fontSize * 0.92f), color = p.ink)
                                Gap(2.dp)
                                Text(section.blurb, style = Type.small, color = p.inkSoft)
                                Text(guides(articles.size), style = Type.small, color = p.inkFaint)
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = p.inkSoft)
                        }
                    }
                }
                Gap(12.dp)
            }
        }

        Gap(10.dp)
        Text("This is general information. It is not personal medical advice and it cannot diagnose anything. Checked against its sources on ${Sources.CHECKED}.",
            style = Type.small, color = p.inkFaint)
        TextAction("See all sources", modifier = Modifier.offset(x = (-16).dp).testTag("learnSources")) { nav.go(Route.SourcesList) }
        Gap(20.dp)
    }
}

@Composable
private fun ArticleList(articles: List<Article>, nav: Nav, showSection: Boolean) {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
        articles.forEachIndexed { i, a ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).background(p.line))
            Row(
                Modifier.fillMaxWidth().clickable { nav.go(Route.Article(a.id)) }.testTag("article_${a.id}").padding(horizontal = 20.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(a.title, style = Type.bodyMedium, color = p.ink)
                    Text(if (showSection) "${a.section.title} · ${readTime(a)}" else readTime(a), style = Type.small, color = p.inkSoft)
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = p.inkSoft)
            }
        }
    }
}

// ---------------------------------------------------------------- One section

@Composable
fun LearnSectionScreen(store: Store, nav: Nav, section: Section) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val articles = remember(s.firstPeriods, section) { Library.visible(s).filter { it.section == section } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Learn", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Gap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(section.icon(), size = 56.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(section.title, style = Type.title, color = p.ink, modifier = Modifier.semantics { heading() })
                    Text(section.blurb, style = Type.small, color = p.inkSoft)
                    Text(guides(articles.size), style = Type.small, color = p.inkFaint)
                }
            }
            Gap(20.dp)
            ArticleList(articles, nav, showSection = false)
            Gap(28.dp)
        }
    }
}

// ---------------------------------------------------------------- One article

@Composable
private fun Bullet(text: String, dot: Color) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Box(Modifier.padding(top = 9.dp).size(6.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Text(text, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
    }
}

/** The article that follows this one in its section, if the person is allowed to see it. */
private fun nextIn(a: Article, s: Settings): Article? {
    val list = Library.visible(s).filter { it.section == a.section }
    return list.getOrNull(list.indexOfFirst { it.id == a.id } + 1)
}

@Composable
fun ArticleScreen(store: Store, nav: Nav, id: String) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val a = Library.get(id)
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Learn", onBack = { nav.back() })
        // A hairline that fills as the page is read.
        Box(Modifier.fillMaxWidth().height(3.dp).drawBehind {
            val max = scroll.maxValue
            if (max > 0) drawRect(p.accent, Offset.Zero, Size(size.width * (scroll.value.toFloat() / max).coerceIn(0f, 1f), size.height))
        })
        if (a == null) {
            Text("This guide is not available.", style = Type.body, color = p.inkSoft, modifier = Modifier.padding(20.dp))
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp).navigationBarsPadding().testTag("articleBody")) {
            Gap(10.dp)
            Text(a.title, style = Type.title, color = p.ink, modifier = Modifier.semantics { heading() })
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill(a.section.title); Pill(readTime(a)) }
            Gap(18.dp)

            val young = s.firstPeriods
            val help = a.help(young)
            val urgent = a.urgent(young)
            var afterBullet = false
            a.body(young).forEach { para ->
                val bullet = para.startsWith("• ")
                if (bullet) Bullet(para.removePrefix("• "), p.inkSoft)
                else { if (afterBullet) Gap(10.dp); Text(para, style = Type.body, color = p.ink); Gap(12.dp) }
                afterBullet = bullet
            }
            if (afterBullet) Gap(10.dp)

            if (help.isNotEmpty()) {
                Gap(8.dp)
                SoftCard(Modifier.fillMaxWidth().testTag("articleHelp"), color = p.inset) {
                    Text("See a GP if", style = Type.heading, color = p.ink)
                    Gap(6.dp)
                    help.forEach { Bullet(it, p.ink) }
                }
                Gap(12.dp)
            }
            if (urgent != null) {
                Gap(if (help.isEmpty()) 8.dp else 0.dp)
                SoftCard(Modifier.fillMaxWidth().testTag("articleUrgent"), border = p.period, color = p.periodSoft) {
                    Text("Get help quickly", style = Type.heading, color = p.ink)
                    Gap(6.dp)
                    Text(urgent, style = Type.body, color = p.ink)
                }
                Gap(12.dp)
            }

            SectionLabel("Where this comes from")
            SoftCard(Modifier.fillMaxWidth().testTag("articleSources")) {
                a.sources.mapNotNull { Sources.get(it) }.forEachIndexed { i, src ->
                    if (i > 0) Gap(14.dp)
                    Text(src.publisher.uppercase(), style = Type.label, color = p.inkSoft)
                    Gap(4.dp)
                    Text(src.title, style = Type.bodyMedium, color = p.ink)
                    Text(src.reviewed, style = Type.small, color = p.inkFaint)
                }
                Gap(12.dp)
                Text("Summarised in this app's own words and checked on ${Sources.CHECKED}. Health information version ${Sources.CONTENT_VERSION}.", style = Type.small, color = p.inkSoft)
            }
            Gap(12.dp)
            Text("This is general information, not personal medical advice. If you are worried about your health, speak to a GP, a pharmacist or NHS 111.", style = Type.small, color = p.inkFaint)

            val next = remember(a, s.firstPeriods) { nextIn(a, s) }
            if (next != null) {
                SectionLabel("Next")
                SoftCard(Modifier.fillMaxWidth().testTag("articleNext"), onClick = { nav.back(); nav.go(Route.Article(next.id)) }, padding = PaddingValues(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.AutoMirrored.Outlined.MenuBook, size = 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(next.title, style = Type.bodyMedium, color = p.ink)
                            Text(readTime(next), style = Type.small, color = p.inkSoft)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = p.inkSoft)
                    }
                }
            }
            Gap(32.dp)
        }
    }
}

// ---------------------------------------------------------------- Today: a way in for someone new to periods

@Composable
fun StartHereCard(nav: Nav, onHide: () -> Unit) {
    val p = LocalPalette.current
    SoftCard(Modifier.fillMaxWidth().testTag("startHere"), onClick = { nav.go(Route.LearnSection(Section.FIRST)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Outlined.WbSunny, size = 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("New to periods?", style = Type.heading, color = p.ink)
                Text("Five short guides on what to expect, being ready and who to talk to.", style = Type.small, color = p.inkSoft)
            }
        }
        Gap(4.dp)
        Row {
            TextAction("Start here", modifier = Modifier.offset(x = (-16).dp), color = p.ink) { nav.go(Route.LearnSection(Section.FIRST)) }
            TextAction("Hide", modifier = Modifier.offset(x = (-16).dp).testTag("startHereHide"), onClick = onHide)
        }
    }
}
