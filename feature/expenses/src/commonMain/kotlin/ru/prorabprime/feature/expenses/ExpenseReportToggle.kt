package ru.prorabprime.feature.expenses

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.components.TonalButton
import ru.prorabprime.feature.expenses.resources.Res
import ru.prorabprime.feature.expenses.resources.expenses_collapsed
import ru.prorabprime.feature.expenses.resources.expenses_expanded

@Composable
internal fun ReportToggle(
    label: StringResource,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val state = stringResource(if (expanded) Res.string.expenses_expanded else Res.string.expenses_collapsed)
    TonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
        )
    }
}
