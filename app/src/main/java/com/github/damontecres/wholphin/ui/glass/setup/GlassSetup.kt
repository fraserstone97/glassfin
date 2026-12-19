package com.github.damontecres.wholphin.ui.glass.setup

import com.github.damontecres.wholphin.ui.glass.bakedShade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.DialogProperties
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.glassPanel
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.setup.JellyfinUserAndImage
import com.github.damontecres.wholphin.ui.tryRequestFocus
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassSpinner
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.glassBody
import com.github.damontecres.wholphin.ui.glass.glassFocus
import com.github.damontecres.wholphin.ui.glass.glassPress
import com.github.damontecres.wholphin.ui.glass.lerpColor
import java.util.UUID

/**
 * The setup screens' backdrop, as tvOS's profile picker: a soft grey glow from the top fading to
 * near black.
 */
fun Modifier.setupBackdrop(): Modifier =
    bakedShade("setup-backdrop") {
        drawRect(Color(0xFF0B0B0D))
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFF3B3B43), Color(0xFF1A1A1E), Color.Transparent),
                center = Offset(size.width / 2f, -size.height * 0.15f),
                radius = size.width * 0.8f,
            ),
        )
    }

/** A setup screen's centred title (Title 2 bold) and the grey line under it. */
@Composable
fun SetupHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(
            text = title,
            style = GlassType.Title2.bold.copy(textAlign = TextAlign.Center),
            color = { GlassColors.Label },
        )
        if (!subtitle.isNullOrBlank()) {
            BasicText(
                text = subtitle,
                style = GlassType.Callout.copy(textAlign = TextAlign.Center),
                color = { GlassColors.LabelSecondary },
                modifier = Modifier.padding(top = 12.ap),
            )
        }
    }
}

private val MonogramTop = Color(0xFFA7ACB6)
private val MonogramBottom = Color(0xFF868A94)

/**
 * Apple's monogram: a slate-grey gradient circle with the initials in white, under the profile
 * picture when there is one.
 */
@Composable
fun GlassMonogram(
    name: String?,
    imageUrl: String?,
    modifier: Modifier = Modifier,
) {
    val initials =
        remember(name) {
            name
                .orEmpty()
                .split(' ', '.', '_', '-')
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifEmpty { "?" }
        }
    BoxWithConstraints(
        modifier =
            modifier
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(MonogramTop, MonogramBottom))),
        contentAlignment = Alignment.Center,
    ) {
        val size = with(LocalDensity.current) { (maxWidth * (if (initials.length > 1) 0.36f else 0.42f)).toSp() }
        BasicText(
            text = initials,
            style = GlassType.Title1.semibold.copy(fontSize = size, lineHeight = size, textAlign = TextAlign.Center),
            color = { Color.White },
        )
        GlassImage(imageUrl, Modifier.fillMaxSize())
    }
}

/**
 * tvOS's "Who's Watching?": large round profiles in a centred row (250 px, growing 70 when
 * focused), names under them that brighten with focus, a glass "+" for Add User last and a Switch
 * Server button below. Holding Select on a profile offers Switch and Remove.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GlassProfilePicker(
    users: List<JellyfinUserAndImage>,
    currentUserId: UUID?,
    serverName: String,
    onSwitchUser: (JellyfinUser) -> Unit,
    onAddUser: () -> Unit,
    onRemoveUser: (JellyfinUser) -> Unit,
    onSwitchServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuFor by remember { mutableStateOf<JellyfinUserAndImage?>(null) }
    val requesters = remember(users.size) { List(users.size + 1) { FocusRequester() } }
    val start = users.indexOfFirst { it.user.id == currentUserId }.coerceAtLeast(0)
    LaunchedEffect(users.size) { requesters.getOrNull(if (users.isEmpty()) 0 else start)?.tryRequestFocus() }

    Box(modifier = modifier.fillMaxSize().setupBackdrop()) {
        SetupHeader(
            title = "Who's Watching?",
            subtitle = serverName,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 190.ap),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(90.ap),
            contentPadding = PaddingValues(horizontal = 160.ap, vertical = 60.ap),
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .wrapContentWidth()
                    .focusRestorer(requesters.getOrElse(start) { requesters.last() }),
        ) {
            itemsIndexed(users, key = { _, u -> u.user.id }) { index, u ->
                val name = u.user.name ?: ""
                ProfileLockup(
                    name = name,
                    onClick = { onSwitchUser(u.user) },
                    onLongClick = { menuFor = u },
                    focusRequester = requesters[index],
                ) {
                    GlassMonogram(name = name, imageUrl = u.imageUrl, modifier = Modifier.fillMaxSize())
                }
            }
            item(key = "add") {
                ProfileLockup(
                    name = stringResource(R.string.add_user),
                    onClick = onAddUser,
                    onLongClick = null,
                    focusRequester = requesters.last(),
                ) { state -> AddGlyph(state) }
            }
        }
        GlassButton(
            text = "Switch Server",
            onClick = onSwitchServer,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 140.ap),
        )
    }

    menuFor?.let { u ->
        DialogPopup(
            showDialog = true,
            title = u.user.name ?: "",
            dialogItems =
                buildList {
                    add(DialogItem(stringResource(R.string.switch_user), R.string.fa_arrow_left_arrow_right) { onSwitchUser(u.user) })
                    if (u.known) {
                        add(DialogItem("Remove Profile", Icons.Default.Delete, Color(0xFFFF453A)) { onRemoveUser(u.user) })
                    }
                },
            onDismissRequest = { menuFor = null },
            dismissOnClick = true,
            waitToLoad = true,
            properties = DialogProperties(),
        )
    }
}

@Composable
private fun ProfileLockup(
    name: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    focusRequester: FocusRequester,
    content: @Composable BoxScope.(GlassFocusState) -> Unit,
) {
    val state = remember { GlassFocusState() }
    val shape = LockupShape.Avatar
    val px = LocalDensity.current.density / 2f
    Column(modifier = Modifier.width(shape.w.ap), horizontalAlignment = Alignment.CenterHorizontally) {
        Lockup(
            shape = shape,
            onClick = onClick,
            onLongClick = onLongClick,
            reserveCaption = false,
            description = name,
            focusRequester = focusRequester,
            state = state,
            content = content,
        )
        BasicText(
            text = name,
            style = GlassType.Callout.semibold.copy(textAlign = TextAlign.Center),
            color = { Color.White.copy(alpha = 0.55f + 0.45f * state.focus) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 24.ap)
                    .graphicsLayer { translationY = shape.halfHeightGrowth * state.focus * px },
        )
    }
}

/** The glass "+": dark glass at rest, white with a dark plus when focused. */
@Composable
private fun BoxScope.AddGlyph(state: GlassFocusState) {
    Canvas(
        modifier =
            Modifier.fillMaxSize().drawBehind {
                drawRect(lerp(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.9f), state.focus))
            },
    ) {
        val c = lerp(Color.White, Color(0xFF1C1C1E), state.focus)
        val arm = size.minDimension * 0.17f
        val w = size.minDimension * 0.032f
        val mid = center
        drawLine(c, Offset(mid.x - arm, mid.y), Offset(mid.x + arm, mid.y), w, StrokeCap.Round)
        drawLine(c, Offset(mid.x, mid.y - arm), Offset(mid.x, mid.y + arm), w, StrokeCap.Round)
    }
}

/**
 * A full-screen setup step (tvOS's sign-in screens): the setup backdrop, a centred title and
 * grey line, then [content] in a centred column.
 */
@Composable
fun GlassSetupSheet(
    title: String,
    subtitle: String?,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassMenuDialog(
        onDismissRequest = onDismissRequest,
        alignment = Alignment.Center,
        // Its own backdrop covers the page, so its panels sit on that, not the page.
        frost = false,
    ) {
        Box(modifier = Modifier.fillMaxSize().setupBackdrop()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.ap),
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 190.ap)
                        .width(1100.ap)
                        .focusGroup(),
            ) {
                SetupHeader(title, subtitle, Modifier.padding(bottom = 36.ap))
                content()
            }
        }
    }
}

/** Grey explanatory text on a setup step (Body, centred). */
@Composable
fun SetupText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = GlassColors.LabelSecondary,
) {
    BasicText(
        text = text,
        style = GlassType.Body.copy(textAlign = TextAlign.Center),
        color = { color },
        modifier = modifier,
    )
}

/** Quick Connect's code: big spaced digits on a dark glass plate. */
@Composable
fun QuickConnectCode(
    code: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .glassPanel(30)
                .padding(start = 64.ap, end = 45.ap, top = 28.ap, bottom = 28.ap),
    ) {
        BasicText(
            text = code,
            style = GlassType.Title1.bold.copy(letterSpacing = 0.25.em),
            color = { GlassColors.Label },
        )
    }
}

/**
 * A setup list row (tvOS Settings grammar): a wide rounded bar, white 10 % at rest and a white
 * plate with dark text when focused. Two lines when there's a [subtitle]; [trailing] text or a
 * spinner ([busy]) sits at the right.
 */
@Composable
fun SetupRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    trailingColor: Color? = null,
    busy: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onFocus: (() -> Unit)? = null,
) {
    val state = remember { GlassFocusState() }
    val h = if (subtitle != null) 104 else 66
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .width(SETUP_ROW_W.ap)
                .height(h.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = listOfNotNull(title, subtitle, trailing).joinToString(", ")
                    onClick { onClick(); true }
                }.glassPress(state, onClick, onLongClick)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocus = onFocus)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusable()
                .glassBody(state, GlassStyle.Plain, 24f)
                .padding(horizontal = 36.ap),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = GlassType.Callout.semibold,
                color = { state.contentColor() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                BasicText(
                    text = subtitle,
                    style = GlassType.Caption1,
                    color = { state.contentColor().copy(alpha = 0.6f) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.ap),
                )
            }
        }
        if (busy) {
            RowSpinner(state)
        } else if (trailing != null) {
            BasicText(
                text = trailing,
                style = GlassType.Caption1,
                color = {
                    val idle = trailingColor ?: GlassColors.LabelSecondary
                    lerp(idle, Color(0xFF1C1C1E).copy(alpha = 0.6f), state.focus)
                },
                maxLines = 1,
                modifier = Modifier.padding(start = 24.ap),
            )
        }
    }
}

/**
 * A busy row's spinner: white on the resting row, turning dark with the white focused plate (the
 * row is almost always focused while it works), so it can always be seen. Only this recomposes
 * while focus animates.
 */
@Composable
private fun RowSpinner(state: GlassFocusState) {
    GlassSpinner(sizePx = 36, color = lerpColor(Color.White, Color(0xFF1C1C1E), state.focus).copy(alpha = 0.7f))
}

const val SETUP_ROW_W = 900
