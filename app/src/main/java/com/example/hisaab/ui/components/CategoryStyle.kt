package com.example.hisaab.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.theme.Berry
import com.example.hisaab.ui.theme.BerryTint
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/** Icon and colours for a category, as drawn in the Figma. The icon always accompanies the name. */
data class CategoryStyle(val icon: ImageVector, val color: Color, val tint: Color)

fun categoryStyle(category: String?): CategoryStyle = when (category) {
    Categories.FOOD -> CategoryStyle(Icons.Outlined.Restaurant, Teal, TealTint)
    Categories.TRANSPORT -> CategoryStyle(Icons.Outlined.DirectionsCar, Teal, TealTint)
    Categories.BILLS -> CategoryStyle(Icons.Outlined.Receipt, Teal, TealTint)
    Categories.SHOPPING -> CategoryStyle(Icons.Outlined.ShoppingBag, Berry, BerryTint)
    Categories.HEALTHCARE -> CategoryStyle(Icons.Outlined.LocalHospital, Teal, TealTint)
    Categories.SUBSCRIPTIONS -> CategoryStyle(Icons.Outlined.Autorenew, Berry, BerryTint)
    Categories.ENTERTAINMENT -> CategoryStyle(Icons.Outlined.Movie, Berry, BerryTint)
    else -> CategoryStyle(Icons.Outlined.MoreHoriz, Teal, TealTint)
}
