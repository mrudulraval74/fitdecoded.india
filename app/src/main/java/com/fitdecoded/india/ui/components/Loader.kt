package com.fitdecoded.india.ui.components

import com.fitdecoded.india.ui.i18n.Text
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sin

/**
 * App-wide "something slow is running" counter. [Actions.run] bumps it only when work takes longer than
 * ~0.7 s, so quick actions never flash a loader. MainActivity shows [LoadingOverlay] while it's above zero.
 */
object Busy {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count
    fun start() = _count.update { it + 1 }
    fun stop() = _count.update { (it - 1).coerceAtLeast(0) }
}

/**
 * Original gym-motivation lines. [next] deals them from a shuffled deck saved on the phone, so no quote
 * repeats until every one has been shown; then the deck is reshuffled (never starting with the last one).
 */
object GymQuotes {
    val ALL = listOf(
        "The bar doesn't care about your excuses. Lift it anyway.",
        "Sore today, stronger tomorrow.",
        "One more rep is where the change lives.",
        "Discipline is remembering what you want most.",
        "You don't find time to train. You make it.",
        "Small plates add up to big lifts.",
        "Sweat is just weakness checking out.",
        "Your only competition is yesterday's you.",
        "Show up on the days you don't feel like it. Those count double.",
        "Progress, not perfection.",
        "Strong is built one boring session at a time.",
        "The hardest lift is getting off the couch.",
        "Train like nobody's watching. Eat like everybody is.",
        "Consistency beats intensity when intensity quits.",
        "Muscles are earned, not given.",
        "Every champion was once a beginner who refused to stop.",
        "Rest is part of the program, not a break from it.",
        "Lift heavy, sleep well, repeat.",
        "If it doesn't challenge you, it won't change you.",
        "Doubt kills more dreams than failure ever will.",
        "Your body hears everything your mind says. Speak strong.",
        "A slow rep with good form beats a fast rep with bad form.",
        "The mirror lies on Monday. The logbook never does.",
        "Motivation starts it. Habit finishes it.",
        "Be stronger than your strongest excuse.",
        "You are one workout away from a better mood.",
        "Don't wish for it. Rack it, lift it, log it.",
        "Pain of discipline weighs grams. Regret weighs tonnes.",
        "The weight feels lighter when you stop counting the reasons not to.",
        "Earn the shower.",
        "Today's warm-up is last year's max.",
        "Breathe, brace, believe.",
        "Your future self is watching. Make them proud.",
        "Results come to those who log their sets.",
        "Good things come to those who squat.",
        "Protein in, excuses out.",
        "Sweat now, shine later.",
        "Strength doesn't come from what you can do. It comes from what you once couldn't.",
        "Every rep is a vote for the person you want to become.",
        "Rome wasn't built in a day, but they trained every day.",
        "Hydrate. Lift. Recover. Repeat.",
        "Tired is a feeling. Done is a decision.",
        "Chase strength, not approval.",
        "Your goals don't care how you feel today.",
        "Be the person your dog thinks you are, then add plates.",
        "Champions are made when nobody is clapping.",
        "Form first, ego last.",
        "The gym is the one place where you get back exactly what you put in.",
        "Fall in love with the process and the results will follow.",
        "You won't always be motivated. Be disciplined instead.",
        "Your body can stand almost anything. Train your mind to agree.",
        "Hard work beats talent when talent skips leg day.",
        "Don't stop when it hurts. Stop when it's done, safely.",
        "Small steps every day beat giant leaps once a year.",
        "A one-hour workout is 4% of your day. No excuses.",
        "Fitness is not a destination. It's a direction.",
        "Strong mind, strong body, strong life.",
        "The best project you'll ever work on is you.",
        "Quiet the mind, load the bar.",
        "You get what you work for, not what you wish for.",
        "Grind in silence, let the PRs make the noise.",
        "The comeback is always stronger than the setback.",
        "Be patient. Muscles grow on their own timetable.",
        "Your sweat is your body's applause.",
        "Make your warm-up someone else's workout.",
        "Discipline today, freedom tomorrow.",
        "A goal without a plan is just a wish. Open the plan.",
        "Respect the rest timer. Then respect the next set.",
        "The only bad workout is the one that didn't happen.",
        "Iron sharpens iron. Show up and sharpen.",
        "Track it to change it.",
        "Make yourself proud before you make anyone else proud.",
        "Push yourself, because no one else is going to do it for you.",
        "The pain you feel today is the strength you feel tomorrow.",
        "Strong people aren't born. They're built, set by set.",
        "Excuses don't burn calories.",
        "Don't count the days. Make the days count.",
        "Train insane or remain the same, but do it with good form.",
        "Every journey starts with a single squat.",
        "A healthy body is the best outfit you'll ever wear.",
        "Wake up with determination. Sleep with satisfaction.",
        "You didn't come this far to only come this far.",
        "The difference between try and triumph is a little umph.",
        "Today I will do what others won't, so tomorrow I can do what others can't.",
        "The plate is cold, the chalk is ready, and so are you.",
        "Strength is a skill. Practise it.",
        "Ten minutes of movement beats zero minutes of perfect plans.",
        "Your body is a reflection of your habits.",
        "Fuel the machine. Train the machine. Rest the machine.",
        "Comfort zones don't build muscle.",
        "Don't trade what you want most for what you want now.",
        "It never gets easier. You get stronger.",
        "Lift with your legs, live with your heart.",
        "Sets, reps, sleep, food. Simple, not easy.",
        "The scale measures weight, not worth.",
        "Every drop of sweat is a deposit in your health account.",
        "Your strongest muscle is your will. Use it today.",
        "Light weight, perfect reps, steady gains.",
        "Make the rep count, not just the count.",
        "Stay hungry, stay humble, stay hydrated.",
        "Winners train. Losers complain.",
        "Built different means trained consistently.",
        "Progress loves patience.",
        "The best time to start was yesterday. The next best is this set.",
        "Strength is earned in the last two reps.",
        "Keep showing up. That's the secret.",
        "One bad day doesn't erase a hundred good ones. Get back in.",
        "A strong core supports a strong life.",
        "Chalk up and shut up. Let the bar talk.",
        "Mindset is the first rep.",
        "Do it for the person you were when you started.",
        "Your heart is a muscle too. Train it.",
        "Eat clean, train mean, sleep deep.",
        "Nothing changes if nothing changes.",
        "Growth begins at the end of your comfort zone.",
        "You're not tired, you're uninspired. Here's your inspiration: lift.",
        "Make every session a little better than the last.",
        "Courage is lifting the weight you're unsure about, safely, with a spotter.",
        "Champions keep playing until they get it right.",
        "Legs shake, hearts don't.",
        "The habit is the reward.",
        "Train for the life you want, not the photo you want.",
        "A little progress each day adds up to big results.",
        "Your body achieves what your mind believes.",
        "Strong today, unstoppable tomorrow.",
        "Win the morning, win the day.",
        "Respect the grind and the grind will respect you.",
        "The burn means you're building.",
        "Health is wealth. Invest daily.",
        "Hustle for that muscle.",
        "Make sweat your sanctuary.",
        "The best pre-workout is a reason.",
        "Your goals are waiting on the other side of this set.",
        "Fear the rep you skip, not the rep you're doing.",
        "There's no elevator to strength. Take the stairs.",
        "Be relentless about consistency and relaxed about perfection.",
        "Clock in. Lift. Clock out stronger.",
        "Recovery is where muscles are made.",
        "Plates don't lie and neither do logbooks.",
        "When you feel like quitting, think about why you started.",
        "Today's effort is tomorrow's strength.",
        "Every PR started as a maybe.",
        "Train your body, calm your mind.",
        "One set at a time, one day at a time.",
        "Champions are built from the inside out.",
        "Keep the promise you made to yourself.",
        "Breathe out on the hard part. Life works the same way.",
        "You can't cheat the grind. It knows how much you've invested.",
        "Lift, laugh, log, repeat.",
        "Desire is the plate, discipline is the bar.",
        "Every morning you have two choices: snooze or succeed.",
        "The best rep is the next one.",
        "Turn 'I wish' into 'I will', then into 'I did'.",
    )

    private const val PREFS = "fd_quotes"

    /** A shuffled order of all [size] quotes that doesn't start with [last] (the previous deck's final quote). */
    fun newDeck(size: Int, last: Int?, random: kotlin.random.Random = kotlin.random.Random): List<Int> {
        val order = (0 until size).shuffled(random)
        return if (order.size > 1 && order.first() == last) order.drop(1) + order.first() else order
    }

    @Synchronized
    fun next(context: Context): String {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var order = p.getString("order", null)?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
        var pos = p.getInt("pos", 0)
        if (order.size != ALL.size || pos >= order.size) { order = newDeck(ALL.size, order.getOrNull(pos - 1)); pos = 0 }
        val q = ALL[order[pos]]
        p.edit().putString("order", order.joinToString(",")).putInt("pos", pos + 1).apply()
        return q
    }
}

/**
 * Signature loader: a barbell that lifts while plates load onto it, inside a spinning accent ring.
 */
@Composable
fun BarbellLoader(modifier: Modifier = Modifier, size: Dp = 112.dp) {
    val t = rememberInfiniteTransition(label = "loader")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    val lift by t.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 1600
        0f at 0 using FastOutSlowInEasing
        1f at 550 using LinearEasing
        1f at 800 using FastOutSlowInEasing
        0f at 1400
    }), label = "lift")
    val load by t.animateFloat(0f, 4f, infiniteRepeatable(tween(6400, easing = LinearEasing)), label = "plates")
    val accent = FD.Accent; val ink = FD.Text; val track = FD.Border
    Canvas(modifier.size(size).semantics { contentDescription = "Loading" }) {
        val w = this.size.width; val c = center
        val ring = w * 0.46f; val stroke = w * 0.035f
        drawCircle(track, ring, c, style = Stroke(stroke))
        val sweep = 110f + 70f * sin(Math.toRadians(spin.toDouble() * 2)).toFloat()
        drawArc(accent, spin, sweep, false, Offset(c.x - ring, c.y - ring), Size(ring * 2, ring * 2), style = Stroke(stroke, cap = StrokeCap.Round))
        // Floor shadow shrinks as the bar rises.
        val floorY = c.y + w * 0.24f
        val shadowW = w * (0.42f - 0.12f * lift)
        drawOval(ink.copy(alpha = 0.10f + 0.08f * (1 - lift)), Offset(c.x - shadowW / 2, floorY - w * 0.015f), Size(shadowW, w * 0.03f))
        // Bar.
        val barY = c.y + w * 0.10f - lift * w * 0.22f
        val half = w * 0.31f
        drawLine(ink, Offset(c.x - half, barY), Offset(c.x + half, barY), strokeWidth = w * 0.028f, cap = StrokeCap.Round)
        // Plates: 1–4, biggest nearest the middle.
        val n = load.toInt().coerceIn(0, 3) + 1
        val heights = floatArrayOf(0.30f, 0.24f, 0.18f, 0.13f)
        val pw = w * 0.045f; val gap = w * 0.012f
        for (side in listOf(-1f, 1f)) {
            var x = c.x + side * w * 0.15f
            for (i in 0 until n) {
                val h = w * heights[i]
                val left = if (side < 0) x - pw else x
                drawRoundRect(accent.copy(alpha = 1f - i * 0.16f), Offset(left, barY - h / 2), Size(pw, h), CornerRadius(pw / 3))
                x += side * (pw + gap)
            }
        }
    }
}

/** Loader plus a never-repeating quote that changes every [rotateMs] while visible. */
@Composable
fun LoaderWithQuote(label: String? = null, modifier: Modifier = Modifier, loaderSize: Dp = 112.dp, rotateMs: Long = 6000) {
    val ctx = LocalContext.current
    var quote by remember { mutableStateOf(GymQuotes.next(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(rotateMs); quote = GymQuotes.next(ctx) } }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BarbellLoader(size = loaderSize)
        if (label != null) {
            Spacer(Modifier.height(12.dp))
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = FD.Accent)
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(quote, transitionSpec = {
            (fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 3 }) togetherWith (fadeOut(tween(250)) + slideOutVertically(tween(250)) { -it / 3 })
        }, label = "quote") { q ->
            Text("“$q”", style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = FD.TextMuted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        }
    }
}

/** Compact in-page loader for busy sections (scanning, analysing, loading a report). */
@Composable
fun InlineLoader(label: String? = null, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        LoaderWithQuote(label, loaderSize = 72.dp)
    }
}

/** Full-screen loading card shown over the app while [Busy] is active. Blocks taps so nothing is pressed twice. */
@Composable
fun LoadingOverlay(visible: Boolean) {
    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}, contentAlignment = Alignment.Center) {
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { shown = true }
            AnimatedVisibility(shown, enter = scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.85f) + fadeIn(tween(320)),
                exit = scaleOut(targetScale = 0.9f) + fadeOut()) {
                Box(Modifier.padding(32.dp).widthIn(max = 420.dp).background(FD.Card, RoundedCornerShape(28.dp)).padding(horizontal = 24.dp, vertical = 28.dp)) {
                    LoaderWithQuote("Working on it")
                }
            }
        }
    }
}
