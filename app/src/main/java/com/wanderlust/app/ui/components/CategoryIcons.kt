package com.wanderlust.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Museum
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanderlust.app.data.ExpenseCategory
import com.wanderlust.app.data.PlaceCategory
import com.wanderlust.app.ui.theme.LocalIsDark
import com.wanderlust.app.ui.theme.darken

/** One icon set for categories (instead of emoji), each with its own colour. */
object CategoryIcons {
    data class Look(val icon: ImageVector, val color: Color)

    private val coral = Color(0xFFFF7A6B); private val amber = Color(0xFFFFB547); private val teal = Color(0xFF2EC4B6)
    private val blue = Color(0xFF5B9BFF); private val violet = Color(0xFF9C7BFF); private val pink = Color(0xFFFF6FB5)
    private val green = Color(0xFF55C47A); private val sand = Color(0xFFD9A066); private val slate = Color(0xFF8C96B0)

    fun expense(c: ExpenseCategory): Look = when (c) {
        ExpenseCategory.FOOD -> Look(Icons.Default.Restaurant, coral)
        ExpenseCategory.TRANSPORT -> Look(Icons.Default.DirectionsCar, blue)
        ExpenseCategory.LODGING -> Look(Icons.Default.Hotel, violet)
        ExpenseCategory.ACTIVITIES -> Look(Icons.Default.ConfirmationNumber, teal)
        ExpenseCategory.SHOPPING -> Look(Icons.Default.ShoppingBag, pink)
        ExpenseCategory.FLIGHTS -> Look(Icons.Default.Flight, Color(0xFF4FC3F7))
        ExpenseCategory.FEES -> Look(Icons.Default.ReceiptLong, amber)
        ExpenseCategory.OTHER -> Look(Icons.Default.Payments, slate)
    }

    fun place(c: PlaceCategory): Look = when (c) {
        PlaceCategory.GENERAL -> Look(Icons.Default.Public, blue)
        PlaceCategory.ATTRACTION -> Look(Icons.Default.Attractions, pink)
        PlaceCategory.DINING -> Look(Icons.Default.Restaurant, coral)
        PlaceCategory.CULTURE -> Look(Icons.Default.TheaterComedy, violet)
        PlaceCategory.HISTORICAL -> Look(Icons.Default.AccountBalance, sand)
        PlaceCategory.MUSEUM -> Look(Icons.Default.Museum, violet)
        PlaceCategory.OUTDOOR -> Look(Icons.Default.Landscape, green)
        PlaceCategory.HIKING -> Look(Icons.Default.Hiking, green)
        PlaceCategory.BEACH -> Look(Icons.Default.BeachAccess, teal)
        PlaceCategory.SHOPPING -> Look(Icons.Default.ShoppingBag, pink)
        PlaceCategory.NIGHTLIFE -> Look(Icons.Default.Nightlife, Color(0xFFB388FF))
        PlaceCategory.EVENT -> Look(Icons.Default.Celebration, amber)
        PlaceCategory.WILDLIFE -> Look(Icons.Default.Pets, sand)
        PlaceCategory.SPIRITUAL -> Look(Icons.Default.SelfImprovement, amber)
        PlaceCategory.OTHER -> Look(Icons.Default.Place, slate)
    }

}

/** A category icon in a soft tinted tile. */
@Composable
fun CategoryBadge(look: CategoryIcons.Look, size: Dp = 44.dp) {
    val tint = if (LocalIsDark.current) look.color else look.color.darken(0.6f)
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(look.color.copy(alpha = if (LocalIsDark.current) 0.16f else 0.18f)),
        contentAlignment = Alignment.Center) {
        Icon(look.icon, null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}
