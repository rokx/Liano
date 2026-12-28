package com.rokx.liano.learn

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rokx.liano.R

internal val Navy = Color(0xFF102C47)
internal val Mint = Color(0xFF96EAD1)
internal val Gold = Color(0xFFFFDC86)
internal val Fog = Color(0xFFDAE8F7)
private val panel = Color(0xFF1E4264)

@Composable
internal fun Action(label: String, primary: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
    Button(
        onClick = click, enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) Mint else Color(0xFF31587E),
            contentColor = if (primary) Navy else Color.White
        ),
        modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 6.dp)
    ) { Text(label, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun Actions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically, content = content
    )
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(panel, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

@Composable
internal fun Title(text: String) {
    Text(text, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun Kicker(text: String) {
    Text(text, color = Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
}

@Composable
internal fun LearnScreen(s: LearnSession, exit: () -> Unit, read: (String) -> Unit, playSong: (String) -> Unit) {
    fun back() {
        when {
            s.active -> s.interrupt()
            s.page == Page.HOME || s.page == Page.WELCOME || s.lesson.lab && s.page == Page.LESSON -> exit()
            s.page == Page.RESULT && s.lesson.lab -> s.navigate(Page.LESSON)
            s.page == Page.SETUP -> s.navigate(s.setupReturn)
            s.page == Page.LESSON && s.phase == Phase.PLACEMENT -> {
                s.recommendation = s.lesson
                s.navigate(Page.PLACEMENT)
            }
            else -> s.navigate(Page.HOME)
        }
    }
    BackHandler { back() }
    MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Navy, surface = panel)) {
        Surface(color = Navy, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.safeDrawingPadding()) {
                val compact = maxHeight < 440.dp
                val wide = maxWidth >= 600.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.4f
                val gap = if (compact) 6.dp else 12.dp
                Column(
                    Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 12.dp, vertical = gap),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Actions {
                        Action(when {
                            s.active -> stringResource(R.string.learn_stop)
                            s.page in listOf(Page.WELCOME, Page.HOME) -> stringResource(R.string.song_menu)
                            s.page == Page.LESSON && s.phase == Phase.PLACEMENT -> stringResource(R.string.end_check)
                            else -> stringResource(R.string.learn_back)
                        }) { back() }
                        Text(
                            if (s.page == Page.LESSON) s.lesson.title else stringResource(R.string.liano_learn),
                            fontWeight = FontWeight.Bold, fontSize = 18.sp
                        )
                        Kicker(if (s.page == Page.LESSON) stringResource(s.source.title) else s.nickname)
                        if (s.page == Page.HOME || s.page == Page.LESSON && !s.active) {
                            Action(stringResource(R.string.learn_settings)) { s.navigate(Page.SETUP) }
                        }
                    }
                    key(s.page, s.lesson.id, s.phase) {
                        if (s.page == Page.LESSON) {
                            LessonScreen(s, compact, read)
                        } else {
                            Column(
                                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                    .padding(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when (s.page) {
                                    Page.WELCOME -> Welcome(s, wide)
                                    Page.HOME -> Home(s, wide)
                                    Page.COURSE -> CourseList(s, wide)
                                    Page.PROGRESS -> Progress(s)
                                    Page.SETUP -> Setup(s)
                                    Page.RESULT -> Results(s, playSong)
                                    Page.PLACEMENT -> Placement(s)
                                    Page.LESSON -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Welcome(s: LearnSession, wide: Boolean) {
    Title(stringResource(R.string.how_to_learn))
    Text(stringResource(R.string.same_course), color = Fog)
    val choice: @Composable (Boolean) -> Unit = { kids ->
        Panel {
            Kicker(if (kids) stringResource(R.string.playful_time) else stringResource(R.string.focused_time))
            Text(if (kids) stringResource(R.string.playful_details)
            else stringResource(R.string.focused_details))
            Action(if (kids) stringResource(R.string.choose_playful) else stringResource(R.string.choose_focused), true) {
                s.style(kids)
                s.navigate(Page.HOME)
            }
        }
    }
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { choice(true) }
            Box(Modifier.weight(1f)) { choice(false) }
        }
    } else {
        choice(true)
        choice(false)
    }
    Text(stringResource(R.string.profile_info, s.nickname), color = Fog)
}

@Composable
private fun Home(s: LearnSession, wide: Boolean) {
    val target = s.resume
    val earned = s.records.values.count { it.independent > 0 }
    val due = s.due
    val drill = s.suggestedDrill
    val start = earned == 0 && s.history.resumeId == null
    val hero: @Composable () -> Unit = {
        Panel {
            Kicker(stringResource(R.string.stage_title, target.stage, stringResource(stages[target.stage - 1]).uppercase()))
            Title(target.title)
            Text(if (s.playful) target.playful else target.focused, color = Fog)
            Action(if (start) stringResource(R.string.from_scratch) else stringResource(R.string.continue_time, target.minutes), true) { s.continueCourse() }
        }
    }
    val summary: @Composable () -> Unit = {
        Panel {
            Kicker(if (s.playful) stringResource(R.string.star_count, earned, s.course.size) else stringResource(R.string.independent_count, earned, s.course.size))
            LinearProgressIndicator(progress = { earned.toFloat() / s.course.size }, modifier = Modifier.fillMaxWidth())
            Text(when {
                due != null -> stringResource(R.string.due_title, due.title)
                drill != null -> stringResource(R.string.recommended_drill, drill.title)
                else -> stringResource(R.string.review_invite)
            })
            if (due != null) Action(stringResource(R.string.review_now), true) { s.open(due, Phase.REVIEW) }
            if (drill != null && due == null) Action(stringResource(R.string.practice_problem), true) {
                s.drill(s.records.getValue(drill.id).weakIndex, drill)
            }
            Action(stringResource(R.string.progress)) { s.navigate(Page.PROGRESS) }
        }
    }
    Actions {
        Action(stringResource(R.string.choose_skill)) { s.navigate(Page.COURSE) }
        Action(stringResource(R.string.find_level)) { s.recommendation = null; s.navigate(Page.PLACEMENT) }
        Action(stringResource(s.source.title)) { s.navigate(Page.SETUP) }
    }
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(3f)) { hero() }
            Box(Modifier.weight(2f)) { summary() }
        }
    } else {
        hero()
        summary()
    }
    Text(stringResource(R.string.profile_switch), color = Fog)
}

@Composable
private fun CourseList(s: LearnSession, wide: Boolean) {
    var selected by remember { mutableStateOf<Skill?>(null) }
    Actions {
        Action(stringResource(R.string.all_skills), selected == null) { selected = null }
        Skill.entries.forEach { skill -> Action(stringResource(skill.label), selected == skill) { selected = skill } }
    }
    stages.forEachIndexed { index, stage ->
        val lessons = s.course.filter { it.stage == index + 1 && (selected == null || it.skill == selected) }
        if (lessons.isNotEmpty()) Title("${index + 1}  ·  ${stringResource(stage)}")
        lessons.chunked(if (wide) 2 else 1).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item ->
                    val record = s.records.getValue(item.id)
                    Card(onClick = { s.open(item) }, modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = panel, contentColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Kicker("${stringResource(item.skill.label)}  ·  ${item.minutes} min  ·  ${stringResource(record.status)}")
                            Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Placement(s: LearnSession) {
    val target = s.recommendation
    Panel {
        if (target == null) {
            Title(stringResource(R.string.where_begin))
            Text(stringResource(R.string.placement_intro))
            Action(stringResource(R.string.begin_check), true) { s.open(s.course.first { it.id == s.placement.first() }, Phase.PLACEMENT) }
        } else {
            Kicker(stringResource(R.string.suggest_start))
            Title(target.title)
            Text(stringResource(R.string.placement_result))
            Action(stringResource(R.string.start_here), true) { s.open(target) }
        }
        Action(stringResource(R.string.browse)) { s.navigate(Page.COURSE) }
    }
}

@Composable
private fun Progress(s: LearnSession) {
    Title(stringResource(R.string.journal, s.nickname))
    Text(stringResource(R.string.journal_help), color = Fog)
    Skill.entries.forEach { skill ->
        val items = s.course.filter { it.skill == skill }
        val earned = items.count { s.records.getValue(it.id).independent > 0 }
        Panel {
            Kicker(stringResource(R.string.skill_count, stringResource(skill.label), earned, items.size))
            items.forEach { item ->
                val r = s.records.getValue(item.id)
                val due = r.due in 1..System.currentTimeMillis()
                Text("${item.title}  ·  ${stringResource(r.status)}", fontWeight = FontWeight.Bold)
                if (r.tries > 0) {
                    Text(stringResource(R.string.history_line, r.lastScore, r.best, r.lastHints, r.tries), color = Fog)
                    s.history.reflection(item.id)?.let { Text(stringResource(R.string.next_focus, stringResource(it.label))) }
                }
                Actions {
                    Action(if (due) stringResource(R.string.review_today) else if (r.tries == 0) stringResource(R.string.learn_action) else stringResource(R.string.review), due) {
                        s.open(item, if (r.tries == 0) Phase.GUIDE else Phase.REVIEW)
                    }
                    if (r.tries > 0 && r.lastScore < 100) Action(stringResource(R.string.practice_problem)) {
                        s.drill(r.weakIndex, item)
                    }
                }
            }
        }
    }
}
