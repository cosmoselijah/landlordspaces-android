package com.landlordspaces.app

// v3.30.11: the Money tab. One Wallet icon opens the full wallet; every other money tool is one icon in a plain grid, grouped by what it is for.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AddHome
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data object WalletRoute : Screen

private class MoneyTool(val label: String, val icon: ImageVector, val go: () -> Unit)

@Composable
fun MoneyHome(push: (Screen) -> Unit, page: (String, String) -> Unit, bonus: Boolean = false) {
    StatusBar(darkBackground = false)
    val pay = listOf(
        MoneyTool("Escrow", Icons.Outlined.Shield) { push(EscrowRoute) },
        MoneyTool("Deals", Icons.Outlined.Handshake) { push(DealsRoute) },
        MoneyTool("Reservations", Icons.Outlined.EventAvailable) { page("Reservations", "/account/reservations") },
    )
    val earn = listOf(
        MoneyTool("Rent Vault", Icons.Outlined.Savings) { push(RentSavingsRoute) },
        MoneyTool("Rent Loan", Icons.Outlined.Payments) { push(RentLoanApplyRoute) },
        MoneyTool("Earnings", Icons.Outlined.Star) { push(EarningsRoute) },
        MoneyTool("Quick Earn", Icons.Outlined.Bolt) { push(QuickEarnRoute) },
        MoneyTool("Referral", Icons.Outlined.CardGiftcard) { push(ReferralRoute) },
        MoneyTool("View bonus", Icons.Outlined.TouchApp) { push(ClickBonusRoute) },
    ) + (if (bonus) listOf(MoneyTool("Property bonus", Icons.Outlined.AddHome) { push(PropertyBonusRoute) }) else emptyList())
    val bank = listOf(
        MoneyTool("Bank accounts", Icons.Outlined.AccountBalance) { push(BanksRoute) },
        MoneyTool("Statements", Icons.AutoMirrored.Outlined.ReceiptLong) { push(StatementsRoute) },
        MoneyTool("Disputes", Icons.Outlined.Gavel) { push(DisputesRoute) },
    )
    Column(Modifier.fillMaxSize().background(Brand.Bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = navSpace()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Money", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0F766E)))).clickable(onClickLabel = "Open wallet") { push(WalletRoute) }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5C74A)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(28.dp), tint = Color(0xFF2B1D00)) }
            Column(Modifier.weight(1f)) {
                Text("Wallet", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("Balance, add money, withdraw", fontSize = 13.sp, color = Color(0xFFBFF0E2))
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Color.White)
        }
        MoneyGroup("Payments", pay); MoneyGroup("Rent and earnings", earn); MoneyGroup("Records", bank)
    }
}

@Composable
private fun MoneyGroup(title: String, tools: List<MoneyTool>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Muted)
        tools.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable { t.go() }.heightIn(min = 104.dp).padding(horizontal = 6.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(t.icon, null, Modifier.size(23.dp), tint = Brand.Primary) }
                        Text(t.label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, textAlign = TextAlign.Center, lineHeight = 15.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
