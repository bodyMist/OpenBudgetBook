package com.bodymist.openbudgetbook.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.ui.graphics.vector.ImageVector
import com.bodymist.openbudgetbook.data.db.AccountGroupType

/** Maps stored `iconKey` strings to Material Rounded icons. Unknown keys fall back to [fallback]. */
object CategoryIconMapper {
    val fallback: ImageVector get() = Icons.Rounded.Category

    private val icons: Map<String, ImageVector> by lazy {
        linkedMapOf(
            // Expense
            "food" to Icons.Rounded.Restaurant,
            "cafe" to Icons.Rounded.LocalCafe,
            "transport" to Icons.Rounded.DirectionsCar,
            "mart" to Icons.Rounded.LocalGroceryStore,
            "culture" to Icons.Rounded.Movie,
            "beauty" to Icons.Rounded.Checkroom,
            "household" to Icons.Rounded.CleaningServices,
            "housing" to Icons.Rounded.Home,
            "health" to Icons.Rounded.LocalHospital,
            "education" to Icons.Rounded.School,
            "event" to Icons.Rounded.Celebration,
            "etc" to Icons.Rounded.MoreHoriz,
            "shopping" to Icons.Rounded.ShoppingBag,
            "travel" to Icons.Rounded.Flight,
            "pet" to Icons.Rounded.Pets,
            "game" to Icons.Rounded.SportsEsports,
            "child" to Icons.Rounded.ChildCare,
            "phone" to Icons.Rounded.Smartphone,
            // Income
            "salary" to Icons.Rounded.Payments,
            "side_income" to Icons.Rounded.Work,
            "allowance" to Icons.Rounded.Redeem,
            "bonus" to Icons.Rounded.EmojiEvents,
            "finance" to Icons.AutoMirrored.Rounded.TrendingUp,
            "etc_income" to Icons.Rounded.MoreHoriz,
            // Misc
            "savings" to Icons.Rounded.Savings,
            "transfer" to Icons.Rounded.SwapHoriz,
        )
    }

    /** Keys offered in category editors, in display order. */
    val availableKeys: List<String> get() = icons.keys.toList()

    fun iconFor(iconKey: String?): ImageVector = iconKey?.let(icons::get) ?: fallback

    fun iconForAccountGroup(type: AccountGroupType): ImageVector = when (type) {
        AccountGroupType.CASH -> Icons.Rounded.Payments
        AccountGroupType.BANK -> Icons.Rounded.AccountBalance
        AccountGroupType.DEBIT_CARD -> Icons.Rounded.CreditCard
        AccountGroupType.CREDIT_CARD -> Icons.Rounded.CreditCard
        AccountGroupType.SAVINGS -> Icons.Rounded.Savings
        AccountGroupType.LOAN -> Icons.Rounded.AccountBalanceWallet
    }

    val transferIcon: ImageVector get() = Icons.Rounded.SwapHoriz
}
