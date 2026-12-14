package com.landlordspaces.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The one Landlordspaces identity, the same as the website: the name, the tagline and the heading typeface (Plus Jakarta Sans). */
object BrandId {
    const val NAME = "Landlordspaces"
    const val TAGLINE = "Find, list, rent and buy property you can trust"
}

/** Plus Jakarta Sans, the website's heading font (SIL Open Font License), bundled so the name looks the same offline. */
val LsHead = FontFamily(Font(R.font.plus_jakarta_sans_800, FontWeight.ExtraBold), Font(R.font.plus_jakarta_sans_700, FontWeight.Bold))

/** The name set as the website sets it: heading font, extra bold, slightly tight letter spacing. */
@Composable
fun LsWordmark(size: TextUnit = 18.sp, color: Color = Brand.Ink, modifier: Modifier = Modifier) {
    Text(BrandId.NAME, modifier = modifier, fontFamily = LsHead, fontWeight = FontWeight.ExtraBold, fontSize = size, letterSpacing = (-0.03).em, color = color, maxLines = 1, softWrap = false)
}

/** Logo mark + name (+ the tagline when asked). Used by every header so the identity never drifts between screens. */
@Composable
fun LsBrand(logo: Dp = 34.dp, nameSize: TextUnit = 18.sp, color: Color = Brand.Ink, tagline: Boolean = false, taglineColor: Color = Brand.Muted, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LsLogo(logo)
        Column {
            LsWordmark(nameSize, color)
            if (tagline) Text(BrandId.TAGLINE, fontSize = 11.sp, color = taglineColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
