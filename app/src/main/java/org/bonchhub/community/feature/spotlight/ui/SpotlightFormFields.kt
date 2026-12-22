package org.bonchhub.community.feature.spotlight.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.spotlight.domain.SpotlightFieldError
import org.bonchhub.community.feature.spotlight.domain.SpotlightFieldKind
import org.bonchhub.community.feature.spotlight.domain.SpotlightFieldProblem
import org.bonchhub.community.feature.spotlight.domain.SpotlightFormDraft
import org.bonchhub.community.feature.spotlight.domain.SpotlightFormField
import org.bonchhub.community.feature.spotlight.domain.SpotlightRefusal
import org.bonchhub.community.feature.spotlight.domain.answerLimit
import kotlinx.coroutines.delay

private object FormPalette {
    val FieldFill = Color.White.copy(alpha = 0.10f)
    val FieldFillFocused = Color.White.copy(alpha = 0.16f)
    val FieldStroke = Color.White.copy(alpha = 0.16f)
    val FieldStrokeFocused = Color.White.copy(alpha = 0.55f)

    val Problem = Color(0xFFFF9994)
    val Label = Color.White.copy(alpha = 0.58f)
    val Placeholder = Color.White.copy(alpha = 0.32f)
}

@Composable
internal fun SpotlightFormFields(
    draft: SpotlightFormDraft,
    focusRequesters: Map<String, FocusRequester>,
    onText: (key: String, value: String) -> Unit,
    onSelect: (key: String, option: String) -> Unit,
    onToggle: (key: String) -> Unit,
    onLeave: (key: String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val typed = remember(draft.form) { draft.form.fields.filter { it.kind.isTyped } }
    val enabled = !draft.isLocked

    val shake = remember { Animatable(0f) }
    LaunchedEffect(draft.rejections) {
        if (draft.rejections == 0) return@LaunchedEffect
        haptics.reject()
        shake.snapTo(0f)
        shake.animateTo(0f, BonchMotion.Shake, initialVelocity = SHAKE_VELOCITY)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (field in draft.form.fields) {
            val error = draft.errors[field.key]?.let { fieldErrorText(it, field.kind) }
            when (field.kind) {
                SpotlightFieldKind.CHOICE -> ChoiceField(
                    field = field,
                    selection = draft.text(field.key),
                    error = error,
                    enabled = enabled,
                    onSelect = { option ->
                        haptics.tick()
                        onSelect(field.key, option)
                    },
                )
                SpotlightFieldKind.CONSENT -> ConsentRow(
                    field = field,
                    checked = draft.flag(field.key),
                    error = error,
                    enabled = enabled,
                    onToggle = {
                        haptics.toggle(!draft.flag(field.key))
                        onToggle(field.key)
                    },
                )
                else -> {
                    val index = typed.indexOf(field)
                    val next = typed.getOrNull(index + 1)
                    FormTextField(
                        field = field,
                        value = draft.text(field.key),
                        error = error,
                        enabled = enabled,
                        focusRequester = focusRequesters.getValue(field.key),
                        imeAction = if (next == null) ImeAction.Send else ImeAction.Next,
                        onValueChange = { onText(field.key, it) },
                        onImeAction = {
                            if (next != null) focusRequesters[next.key]?.requestFocus() else onSubmit()
                        },
                        onLeave = { onLeave(field.key) },
                    )
                }
            }
        }

        val general = rememberLastNonNull(draft.generalError?.takeIf { it != SpotlightRefusal.AlreadyShown })
        AnimatedVisibility(
            visible = draft.generalError != null && draft.generalError != SpotlightRefusal.AlreadyShown,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            general?.let { refusal ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Icon(Icons.Filled.Warning, null, tint = FormPalette.Problem, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = refusalText(refusal),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = FormPalette.Problem,
                    )
                }
            }
        }

        val density = LocalDensity.current
        SpotlightPrimaryButton(
            title = draft.form.submitTitle ?: stringResource(R.string.spotlight_form_submit),
            busy = draft.phase == SpotlightFormDraft.Phase.SENDING,
            onClick = if (enabled) onSubmit else null,
            modifier = Modifier
                .padding(top = 14.dp)
                .offset { IntOffset(with(density) { shake.value.dp.roundToPx() }, 0) },
        )
    }
}

@Composable
private fun FormTextField(
    field: SpotlightFormField,
    value: String,
    error: String?,
    enabled: Boolean,
    focusRequester: FocusRequester,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    onImeAction: () -> Unit,
    onLeave: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val raised by animateFloatAsState(if (focused || value.isNotEmpty()) 1f else 0f, BonchMotion.Effects)
    val fill by animateColorAsState(
        if (focused) FormPalette.FieldFillFocused else FormPalette.FieldFill,
        BonchMotion.EffectsColor,
    )
    val stroke by animateColorAsState(
        when {
            error != null -> FormPalette.Problem.copy(alpha = 0.9f)
            focused -> FormPalette.FieldStrokeFocused
            else -> FormPalette.FieldStroke
        },
        BonchMotion.EffectsColor,
    )
    val shape = RoundedCornerShape(18.dp)
    val multiline = field.kind == SpotlightFieldKind.LONG_TEXT

    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(shape)
                .background(fill)
                .border(1.dp, stroke, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                ) { focusRequester.requestFocus() }
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(
                text = field.label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (error != null && !focused) FormPalette.Problem else FormPalette.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clearAndSetSemantics { }
                    .graphicsLayer {
                        val scale = 1f - (1f - LABEL_RAISED_SCALE) * raised
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationY = (1f - raised) * LABEL_REST_DROP.toPx()
                    },
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = !multiline,
                minLines = 1,
                maxLines = if (multiline) 5 else 1,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = keyboardOptionsFor(field.kind, imeAction),
                keyboardActions = KeyboardActions(onNext = { onImeAction() }, onSend = { onImeAction() }),
                modifier = Modifier
                    .padding(top = 19.dp)
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        focused = state.isFocused
                        if (state.isFocused) {
                            wasFocused = true
                        } else if (wasFocused) {
                            wasFocused = false
                            onLeave()
                        }
                    }
                    .semantics {
                        contentDescription = field.label
                        autofillContentType(field.kind)?.let { contentType = it }
                    },
                decorationBox = { inner ->
                    Box {
                        val placeholder = field.placeholder
                        if (focused && value.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = FormPalette.Placeholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        ErrorLine(error, Modifier.padding(horizontal = 4.dp, vertical = 0.dp))
    }
}

private fun keyboardOptionsFor(kind: SpotlightFieldKind, imeAction: ImeAction): KeyboardOptions = when (kind) {
    SpotlightFieldKind.EMAIL -> KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Email,
        imeAction = imeAction,
    )
    SpotlightFieldKind.PHONE -> KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Phone,
        imeAction = imeAction,
    )
    SpotlightFieldKind.LONG_TEXT -> KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Default,
    )
    else -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction)
}

private fun autofillContentType(kind: SpotlightFieldKind): ContentType? = when (kind) {
    SpotlightFieldKind.EMAIL -> ContentType.EmailAddress
    SpotlightFieldKind.PHONE -> ContentType.PhoneNumber
    else -> null
}

@Composable
private fun ChoiceField(
    field: SpotlightFormField,
    selection: String,
    error: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(
            text = field.label,
            style = MaterialTheme.typography.titleSmall,
            color = if (error != null) FormPalette.Problem else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            for (option in field.options) {
                ChoiceChip(
                    option = option,
                    selected = option == selection,
                    problem = error != null,
                    enabled = enabled,
                    onClick = { onSelect(option) },
                )
            }
        }
        ErrorLine(error, Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun ChoiceChip(option: String, selected: Boolean, problem: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, BonchMotion.Effects)
    val fill by animateColorAsState(if (selected) Color.White else FormPalette.FieldFill, BonchMotion.EffectsColor)
    val content by animateColorAsState(if (selected) Color.Black else Color.White, BonchMotion.EffectsColor)
    val stroke = when {
        selected -> Color.Transparent
        problem -> FormPalette.Problem.copy(alpha = 0.7f)
        else -> FormPalette.FieldStroke
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer {
                val scale = 1f - PRESS_SHRINK * press
                scaleX = scale
                scaleY = scale
                alpha = 1f - 0.15f * press
            }
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, stroke, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 15.dp),
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkHorizontally(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = content,
                modifier = Modifier.padding(end = 6.dp).size(16.dp),
            )
        }
        Text(
            text = option,
            style = MaterialTheme.typography.titleSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ConsentRow(field: SpotlightFormField, checked: Boolean, error: String?, enabled: Boolean, onToggle: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, BonchMotion.Effects)
    val fill by animateFloatAsState(if (checked) 1f else 0f, BonchMotion.Progress)
    val ring by animateColorAsState(
        when {
            checked -> Color.White
            error != null -> FormPalette.Problem
            else -> Color.White.copy(alpha = 0.5f)
        },
        BonchMotion.EffectsColor,
    )
    val stateText = stringResource(if (checked) R.string.spotlight_form_checked else R.string.spotlight_form_unchecked)
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onClick = onToggle,
                )
                .semantics(mergeDescendants = true) {
                    stateDescription = stateText
                    selected = checked
                }
                .graphicsLayer { alpha = 1f - 0.15f * press }
                .padding(vertical = 6.dp),
        ) {
            Canvas(Modifier.size(24.dp)) {
                val radius = size.minDimension / 2
                drawCircle(ring, radius = radius - 1.dp.toPx(), style = Stroke(1.6.dp.toPx()))
                if (fill > 0f) {
                    drawCircle(Color.White, radius = radius * fill)
                    drawCheck(progress = fill, color = Color.Black, stroke = 2.2.dp.toPx())
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = field.label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.86f),
            )
        }
        ErrorLine(error, Modifier.padding(start = 36.dp))
    }
}

@Composable
private fun ErrorLine(error: String?, modifier: Modifier = Modifier) {
    val held = rememberLastNonNull(error)
    AnimatedVisibility(
        visible = error != null,
        enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
        exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
    ) {
        Text(
            text = held.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = FormPalette.Problem,
            modifier = modifier
                .padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
internal fun SpotlightFormSuccess(title: String, message: String?, onDone: (() -> Unit)?, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val disc = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(SUCCESS_CHECK_DELAY_MILLIS)
        haptics.confirm()
        disc.animateTo(1f, BonchMotion.Burst)
    }
    LaunchedEffect(Unit) {
        delay(SUCCESS_CHECK_DELAY_MILLIS + SUCCESS_STROKE_LAG_MILLIS)
        check.animateTo(1f, BonchMotion.Progress)
    }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.padding(bottom = 18.dp).size(60.dp).clearAndSetSemantics { }) {
            val radius = size.minDimension / 2 * disc.value.coerceAtLeast(0f)
            if (radius > 0f) drawCircle(Color.White, radius = radius)
            if (check.value > 0f) drawCheck(progress = check.value, color = Color.Black, stroke = 5.dp.toPx())
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        if (!message.isNullOrEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        SpotlightPrimaryButton(
            title = stringResource(R.string.spotlight_form_done),
            busy = false,
            onClick = onDone,
            modifier = Modifier.padding(top = 26.dp),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheck(progress: Float, color: Color, stroke: Float) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.28f, h * 0.52f)
        lineTo(w * 0.44f, h * 0.67f)
        lineTo(w * 0.72f, h * 0.36f)
    }
    val measure = PathMeasure().apply { setPath(path, false) }
    val part = Path()
    measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), part, true)
    drawPath(part, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
internal fun SpotlightPrimaryButton(title: String, busy: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val sending = stringResource(R.string.spotlight_form_sending)
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(Color.White)
            .then(
                if (onClick != null && !busy) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
            )
            .semantics { if (busy) contentDescription = sending }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val label by animateFloatAsState(if (busy) 0f else 1f, BonchMotion.Effects)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer { alpha = label },
        )
        if (label < 1f) {
            CircularProgressIndicator(
                color = Color.Black,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - label },
            )
        }
    }
}

@Composable
private fun fieldErrorText(error: SpotlightFieldError, kind: SpotlightFieldKind): String = when (error) {
    is SpotlightFieldError.Server -> error.message
    is SpotlightFieldError.Rule -> when (error.problem) {
        SpotlightFieldProblem.CONSENT_REQUIRED -> stringResource(R.string.spotlight_form_problem_consent)
        SpotlightFieldProblem.CHOICE_REQUIRED -> stringResource(R.string.spotlight_form_problem_choice)
        SpotlightFieldProblem.EMAIL_REQUIRED -> stringResource(R.string.spotlight_form_problem_email_required)
        SpotlightFieldProblem.PHONE_REQUIRED -> stringResource(R.string.spotlight_form_problem_phone_required)
        SpotlightFieldProblem.REQUIRED -> stringResource(R.string.spotlight_form_problem_required)
        SpotlightFieldProblem.TOO_LONG -> {
            val limit = answerLimit(kind) ?: 0
            pluralStringResource(R.plurals.spotlight_form_problem_too_long, limit, limit)
        }
        SpotlightFieldProblem.EMAIL_TYPO -> stringResource(R.string.spotlight_form_problem_email_typo)
        SpotlightFieldProblem.PHONE_TYPO -> stringResource(R.string.spotlight_form_problem_phone_typo)
    }
}

@Composable
private fun refusalText(refusal: SpotlightRefusal): String = when (refusal) {
    is SpotlightRefusal.Server -> refusal.message
    SpotlightRefusal.FormClosed -> stringResource(R.string.spotlight_form_refusal_closed)
    SpotlightRefusal.ServerDown -> stringResource(R.string.spotlight_form_refusal_server)
    SpotlightRefusal.SignedOut -> stringResource(R.string.spotlight_form_refusal_signed_out)
    SpotlightRefusal.Offline -> stringResource(R.string.spotlight_form_refusal_offline)
    SpotlightRefusal.AlreadyShown, SpotlightRefusal.Failed -> stringResource(R.string.spotlight_form_refusal_failed)
}

private const val LABEL_RAISED_SCALE = 0.76f
private val LABEL_REST_DROP = 9.5.dp
private const val PRESS_SHRINK = 0.04f

private const val SHAKE_VELOCITY = -320f
private const val SUCCESS_CHECK_DELAY_MILLIS = 180L
private const val SUCCESS_STROKE_LAG_MILLIS = 90L
