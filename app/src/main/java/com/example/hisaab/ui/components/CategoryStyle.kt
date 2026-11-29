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
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.hisaab.data.model.Categories

/** A category's icon. Categories are told apart by icon and name, not by colour. */
data class CategoryStyle(val icon: ImageVector)

fun categoryStyle(category: String?): CategoryStyle = CategoryStyle(
    when (category) {
        Categories.FOOD -> Icons.Outlined.Restaurant
        Categories.TRANSPORT -> Icons.Outlined.DirectionsCar
        Categories.BILLS -> Icons.Outlined.Receipt
        Categories.SHOPPING -> Icons.Outlined.ShoppingBag
        Categories.HEALTHCARE -> Icons.Outlined.LocalHospital
        Categories.SUBSCRIPTIONS -> Icons.Outlined.Autorenew
        Categories.ENTERTAINMENT -> Icons.Outlined.Movie
        else -> Icons.Outlined.MoreHoriz
    },
)
