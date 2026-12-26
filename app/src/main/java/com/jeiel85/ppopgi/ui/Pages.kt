package com.jeiel85.ppopgi.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.jeiel85.ppopgi.R
import com.jeiel85.ppopgi.core.*
import com.jeiel85.ppopgi.shop.Offer
import com.jeiel85.ppopgi.shop.Shop
import com.jeiel85.ppopgi.shop.Why
import kotlinx.coroutines.launch

private const val POLICY = "https://jeiel85.github.io/ppopgi/privacy.html"
private val FAINT = Color(0xFF7A6B8E)
private val LINE = Color(0xFFEDE2EE)

/** A page over the title: the machine's dark room, with the page's name on a strip of the machine at the top and a row of bulbs under it. What it holds scrolls. */
@Composable
private fun Page(name: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    // (A touch on the page goes no further: the title is under it.)
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DARK, DARK_LOW))).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = name }, horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(
        Modifier.fillMaxWidth().drawBehind {
            drawRect(CAB); drawRect(CAB_LOW, Offset(0f, size.height - 14.dp.toPx()), Size(size.width, 14.dp.toPx()))
            val n = (size.width / 22.dp.toPx()).toInt(); val step = size.width / n
            for (k in 0 until n) { val at = Offset(step * (k + .5f), size.height - 7.dp.toPx()); drawCircle(if (k and 1 == 0) Color(0xFFFFF1C9) else Color(0xFFF6A184), 3.6.dp.toPx(), at) }
        }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(bottom = 14.dp).height(54.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        IconButton(close, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "돌아가기", tint = Color.White) }
        Text(name, Modifier.padding(start = 52.dp).semantics { heading() }, fontSize = 21.sp, fontWeight = FontWeight.Black, color = Color.White)
    }
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 16.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 500.dp).fillMaxWidth(), content = content)
    }
}
@Composable
private fun Plate(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PANEL).padding(horizontal = 16.dp, vertical = 6.dp), content = content)
@Composable
private fun Head(text: String) = Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp).semantics { heading() }, fontSize = 15.sp, fontWeight = FontWeight.Black, color = GOLD)

// ---------------------------------------------------------------- the shelf

/** The toys won so far, three to a board: one that was never won is only its outline. */
@Composable
fun Shelf(record: Record, close: () -> Unit) = Page("모은 인형", close) {
    val art = art()
    Text("${KINDS}가지 가운데 ${record.kinds}가지", Modifier.fillMaxWidth(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PANEL, textAlign = TextAlign.Center)
    for (line in (0 until KINDS).chunked(3)) {
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(Brush.verticalGradient(listOf(BACK, BACK_LOW))).padding(top = 10.dp)) {
            for (k in line) { val n = record.have[k]; Box(Modifier.weight(1f).height(92.dp).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) { Image(art.toys[k], null, Modifier.size(88.dp), colorFilter = if (n > 0) null else ColorFilter.tint(INK.copy(alpha = .16f))) } }
        }
        // The board they stand on, with a label under each.
        Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CAB_PALE, CAB, CAB_LOW)), RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)).padding(vertical = 7.dp)) {
            for (k in line) {
                val n = record.have[k]
                Box(Modifier.weight(1f).padding(horizontal = 6.dp).clip(RoundedCornerShape(8.dp)).background(if (n > 0) PANEL else PANEL.copy(alpha = .55f)).padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = if (n > 0) "${NAMES[k]} ${n}개" else "아직 못 뽑은 인형" }, contentAlignment = Alignment.Center) {
                    Text(if (n > 0) "${NAMES[k]} $n" else "?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (n > 0) INK else FAINT, maxLines = 1)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

// ---------------------------------------------------------------- how to play

/** How to play: the machine plays by itself, with what it is doing under it; then what a good hold is, and the coins. */
@Composable
fun How(frozen: Boolean = false, close: () -> Unit) = Page("놀이 방법", close) {
    val art = art()
    var game by remember { mutableStateOf(Machine(7)) }; val turns = remember { Turns() }
    var clock by remember { mutableFloatStateOf(10f) }; var held by remember { mutableStateOf(false) }; var phase by remember { mutableIntStateOf(IDLE) }; val won = remember { floatArrayOf(-9f) }
    if (frozen) remember { game.tick(false); repeat(2 * TICKS + 40) { game.tick(true) }; held = true; phase = MOVING; 0 }
    else LaunchedEffect(Unit) {
        var last = withFrameNanos { it }; var owed = 0f; var rest = 0f; var to = 0f
        while (true) {
            val now = withFrameNanos { it }; val passed = ((now - last) / 1e9f).coerceAtMost(.05f); last = now; clock += passed; owed += passed * TICKS
            // (It aims as a careful player does, waits a moment between two tries, and begins anew before its coins run out.)
            if (game.phase == IDLE && !held) { rest += passed; if (rest > 1.2f && game.calm >= TICKS / 2) { rest = 0f; if (game.coins < COINS - 4) { game = Machine(game.toys.size + game.coins * 31 + (clock * 10).toInt()); turns.clear() }; to = game.aim()?.x ?: 60f; held = true } }
            if (held && game.x >= to) held = false
            while (owed >= 1f) { owed -= 1f; if (game.tick(held) and WON != 0) won[0] = clock }
            turns.follow(game.toys); phase = game.phase
        }
    }
    Plate {
        Canvas(Modifier.padding(top = 10.dp).fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = "집게가 인형을 집어 옮기는 모습" }) {
            clipRect { machine(art, game, turns, Look(clock, held, won[0]), 4.dp.toPx(), size.height - 4.dp.toPx()) }
        }
        Text(
            when (phase) { DROPPING, CLOSING -> "손을 떼면 그 자리에서 내려가 집어요"; LIFTING, RETURNING, OPENING -> "집은 인형을 왼쪽 통로로 옮겨요"; else -> "화면을 누르고 있으면 오른쪽으로 가요" },
            Modifier.padding(top = 10.dp, bottom = 10.dp).fillMaxWidth(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center,
        )
    }
    Head("잘 잡으려면")
    Plate {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Hold(art, 0f, "한가운데 위", "단단히 잡혀요", true); Hold(art, .62f, "비낀 자리", "옮기다가 놓쳐요", false) }
        HorizontalDivider(color = LINE)
        Text("큰 인형일수록 놓치기 쉬워요.", Modifier.padding(vertical = 10.dp), fontSize = 15.sp, lineHeight = 22.sp, color = INK)
    }
    Head("동전")
    Plate {
        Coin("${COINS}개", "가지고 시작해요. 다 쓰면 끝나요"); HorizontalDivider(color = LINE); Coin("−1", "집게를 한 번 내릴 때마다 들어요"); HorizontalDivider(color = LINE); Coin("+1", "인형을 뽑으면 돌려받아요"); HorizontalDivider(color = LINE)
        Text("조금만 가다가 손을 떼면 집게가 그냥 돌아오고, 동전은 들지 않아요.", Modifier.padding(vertical = 10.dp), fontSize = 15.sp, lineHeight = 22.sp, color = INK)
    }
    Spacer(Modifier.height(10.dp))
}

/** The claw over a toy, its middle `off` toy's radii beside the toy's: how good a hold that is. */
@Composable
private fun RowScope.Hold(art: Art, off: Float, where: String, then: String, good: Boolean) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    Canvas(Modifier.size(130.dp, 112.dp)) {
        val u = size.width / 40f; val cx = size.width / 2 + off * SIZE[1] * u; val r = SIZE[1] * u; val toyY = size.height - r - u; val tip = toyY + r * .15f
        toy(art, 1, size.width / 2, toyY, r); claw(cx, tip, u)
    }
    Text(where, fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (good) PLUM else RED); Text(then, Modifier.padding(top = 2.dp, bottom = 4.dp), fontSize = 14.sp, color = INK)
}
/** The claw as the machine has it, closed on something: its tips at a height, `u` being one of the machine's hundred parts. */
private fun DrawScope.claw(cx: Float, tip: Float, u: Float) {
    val steel = Color(0xFFC5CCD8); val low = Color(0xFF7E8898); val open = SPREAD * .72f
    drawLine(low, Offset(cx, 0f), Offset(cx, tip - (PALM + 5f) * u), u * .9f)
    for (side in -1..1 step 2) {
        val arm = Path().apply { moveTo(cx + side * 2.2f * u, tip - (PALM + 2.6f) * u); lineTo(cx + side * open * u, tip - PALM * .6f * u); lineTo(cx + side * open * u, tip - .4f * u); lineTo(cx + side * (open - 2.3f) * u, tip + .5f * u) }
        drawPath(arm, low, style = Stroke(u * 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(arm, steel, style = Stroke(u * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawRoundRect(RED, Offset(cx - 3.6f * u, tip - (PALM + 6.2f) * u), Size(7.2f * u, 5.4f * u), CornerRadius(u * 1.6f))
}
@Composable
private fun Coin(count: String, what: String) = Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).drawBehind { drawCircle(GOLD_LOW); drawCircle(GOLD, size.width * .42f) }, contentAlignment = Alignment.Center) { Text(count, fontSize = 14.sp, fontWeight = FontWeight.Black, color = INK, maxLines = 1, softWrap = false) }
    Text(what, Modifier.padding(start = 12.dp), fontSize = 15.sp, lineHeight = 21.sp, color = INK)
}

// ---------------------------------------------------------------- settings

/**
 * The settings: sound and the shakes in the hand, taking the ads away for good (`buy` opens Play's sheet), and what is kept, which can be wiped (`wipe`).
 * What is shown about the ads is what the shop knows: a price to buy at only when Play named one.
 */
@Composable
fun Settings(taste: Taste, shop: Shop, record: Record, going: Boolean, version: String, buy: () -> Unit, wipe: () -> Unit, close: () -> Unit) = Page("설정", close) {
    var asking by remember { mutableStateOf(false) }
    Plate { Toggle("소리", taste.sound) { taste.sound(it) }; HorizontalDivider(color = LINE); Toggle("진동", taste.feel) { taste.feel(it) } }

    Head("기록")
    Plate {
        if (record.any) Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp)) { Count("한 판 최고", "${record.most}개"); Count("모은 인형", "${record.kinds}가지"); Count("끝까지 한 판", "${record.runs}번") }
        else Text("아직 기록이 없어요", Modifier.padding(top = 14.dp), fontSize = 15.sp, color = INK)
        TextButton({ asking = true }, Modifier.heightIn(min = 48.dp), enabled = record.any) { Text("기록 지우기", fontSize = 15.sp, color = if (record.any) RED else FAINT.copy(alpha = .5f)) }
    }

    Head("광고")
    Plate {
        val offer = shop.offer
        Text("광고 영구 제거", Modifier.padding(top = 10.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
        Text("한 번 사면 이 게임의 광고가 모두 사라져요.", Modifier.padding(top = 3.dp), fontSize = 14.sp, lineHeight = 20.sp, color = FAINT)
        when (offer) {
            Offer.Owned -> Row(Modifier.padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = PLUM); Text("광고를 지웠어요", Modifier.padding(start = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK)
            }
            is Offer.Open -> Button(buy, Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) { Text("${offer.price}에 사기", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            else -> Text(
                when (offer) {
                    Offer.Waiting -> "결제가 끝나기를 기다리고 있어요."
                    is Offer.Closed -> when (offer.why) { Why.NoPlay -> "이 기기에서는 Play 결제를 쓸 수 없어요."; Why.NotOnSale -> "아직 판매를 시작하지 않았어요."; Why.NoAnswer -> "Play 스토어에 닿지 못했어요." }
                    else -> "Play 스토어에 물어보는 중이에요."
                },
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(LINE).padding(horizontal = 12.dp, vertical = 10.dp), fontSize = 14.sp, color = INK,
            )
        }
        // (Asked again, Play also finds a purchase that was made on another device.)
        if (offer != Offer.Owned) TextButton({ shop.ask() }, Modifier.heightIn(min = 48.dp)) { Text("구매 복원", fontSize = 15.sp, color = INK) } else Spacer(Modifier.height(2.dp))
    }
    Policy()
    Text("버전 $version", Modifier.fillMaxWidth(), fontSize = 13.sp, color = PANEL.copy(alpha = .75f), textAlign = TextAlign.Center)

    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text("기록을 지울까요?") }, text = { Text(if (going) "모은 인형과 최고 기록이 지워지고, 하던 판도 사라져요." else "모은 인형과 최고 기록이 지워져요.") },
        confirmButton = { TextButton({ asking = false; wipe() }) { Text("지우기", color = RED) } }, dismissButton = { TextButton({ asking = false }) { Text("닫기", color = INK) } }, containerColor = PANEL,
    )
}

/** A number of the record over what it counts. */
@Composable
private fun RowScope.Count(what: String, number: String) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    // (Set by the line the letters stand on: with and without Hangul in it a line is not as high.)
    Text(number, Modifier.paddingFromBaseline(top = 22.sp), fontSize = 19.sp, fontWeight = FontWeight.Black, color = INK, maxLines = 1); Text(what, Modifier.padding(top = 2.dp), fontSize = 12.sp, color = FAINT, textAlign = TextAlign.Center)
}

/** The way to the privacy policy, which is a page on the web. Where nothing can open it, its address is written out to be read. */
@Composable
private fun Policy() {
    val context = LocalContext.current; var bare by remember { mutableStateOf(false) }
    TextButton({ try { context.startActivity(Intent(Intent.ACTION_VIEW, POLICY.toUri())) } catch (_: ActivityNotFoundException) { bare = true } }, Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text("개인정보처리방침", fontSize = 15.sp, color = PANEL) }
    if (bare) Text(POLICY, Modifier.padding(bottom = 10.dp).fillMaxWidth(), fontSize = 14.sp, color = PANEL, textAlign = TextAlign.Center)
}
@Composable
private fun Toggle(name: String, on: Boolean, set: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = set), verticalAlignment = Alignment.CenterVertically,
) { Text(name, Modifier.weight(1f), fontSize = 16.sp, color = INK); Switch(on, null) }

// ---------------------------------------------------------------- credits

/** Who made the game, and what it is made with. */
@Composable
fun Credits(version: String, close: () -> Unit) = Page("만든 이들", close) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Name(260.dp, null, true, sign = true)
        Text("버전 $version", Modifier.padding(top = 12.dp), fontSize = 13.sp, color = PANEL.copy(alpha = .75f))
    }
    Head("만든 곳")
    Plate { Line("기획 · 개발", "EL Studio"); HorizontalDivider(color = LINE); Line("그림", "이미지 생성 AI로 그렸어요"); HorizontalDivider(color = LINE); Line("소리", "게임 안에서 만들어 내는 소리예요") }
    Head("쓰인 것들")
    Plate {
        Line("Jetpack Compose · AndroidX", "Apache License 2.0"); HorizontalDivider(color = LINE); Line("Kotlin · kotlinx.coroutines", "Apache License 2.0"); HorizontalDivider(color = LINE)
        Line("Google Mobile Ads SDK", "Google"); HorizontalDivider(color = LINE); Line("Google Play Billing Library", "Google")
    }
    Text("© 2026 EL Studio", Modifier.padding(top = 20.dp).fillMaxWidth(), fontSize = 13.sp, color = PANEL.copy(alpha = .75f), textAlign = TextAlign.Center)
}

@Composable
private fun Line(what: String, who: String) = Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}) {
    Text(what, fontSize = 13.sp, color = FAINT); Text(who, Modifier.padding(top = 2.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
}
