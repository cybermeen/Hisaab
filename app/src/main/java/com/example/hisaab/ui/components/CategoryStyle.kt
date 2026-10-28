package com.example.hisaab.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.hisaab.data.model.Categories

/** Icon and colours for a category. The icon always accompanies the name, so colour is never the only signal. */
data class CategoryStyle(val icon: ImageVector, val color: Color, val tint: Color)

// One clear, slightly muted hue per category so charts and rows stay clean. Red is kept for "over the budget", so no category uses it.
private fun style(icon: ImageVector, color: Color) = CategoryStyle(icon, color, color.copy(alpha = 0.14f).compositeOver(Color.White))

fun categoryStyle(category: String?): CategoryStyle = when (category) {
    Categories.FOOD -> style(Icons.Outlined.Restaurant, Color(0xFFF08A3C))
    Categories.TRANSPORT -> style(Icons.Outlined.DirectionsCar, Color(0xFF3F7FDB))
    Categories.BILLS -> style(Icons.Outlined.Receipt, Color(0xFF8A63D2))
    Categories.SHOPPING -> style(Icons.Outlined.ShoppingBag, Color(0xFFD98BB5))
    Categories.HEALTHCARE -> style(Icons.Outlined.LocalHospital, Color(0xFF6DB33F))
    Categories.SUBSCRIPTIONS -> style(Icons.Outlined.Autorenew, Color(0xFFD9A71F))
    Categories.ENTERTAINMENT -> style(Icons.Outlined.Movie, Color(0xFF1B8794))
    else -> style(Icons.Outlined.MoreHoriz, Color(0xFFA9714F))
}
