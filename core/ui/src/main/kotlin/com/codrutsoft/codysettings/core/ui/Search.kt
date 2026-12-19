package com.codrutsoft.codysettings.core.ui

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SPACES = Regex("\\s+")

/** Whether [query] is in this text, ignoring letter case and spaces ("wi fi" finds "WiFi", "wifi" finds "Wi Fi"). */
fun String.searchHas(query: String): Boolean {
    val q = query.replace(SPACES, "")
    return q.isEmpty() || replace(SPACES, "").contains(q, ignoreCase = true)
}

/** Like [searchHas], for the start of the text. */
fun String.searchStarts(query: String): Boolean = replace(SPACES, "").startsWith(query.replace(SPACES, ""), ignoreCase = true)

/** The app's search box: rounded, filled, with a clear button. */
@Composable
fun SearchField(query: String, onChange: (String) -> Unit, placeholder: String = tr("Search"), modifier: Modifier = Modifier) {
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Clear, contentDescription = tr("Clear")) }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
