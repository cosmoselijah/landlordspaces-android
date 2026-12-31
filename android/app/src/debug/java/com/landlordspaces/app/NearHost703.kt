package com.landlordspaces.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Test builds only. The property section, the big map and a stand-in for the directions page, joined the way the app joins them. It is made again on every turn of the screen, on purpose. */
class NearHost703 : androidx.fragment.app.FragmentActivity() {
    companion object { val stack = mutableStateListOf<Screen>(); var net: Net703? = null; var went by mutableStateOf<MapTarget?>(null); var now: NearHost703? = null }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); now = this; enableEdgeToEdge(); Nav621.push = { stack.add(it) }
        setContent { LsTheme { val hinge = rememberHinge()
            when (val top = stack.lastOrNull()) {
                is NearMapRoute -> NearMapScreen(net, top.key, hinge, { went = it; stack.add(MapRoute(it, true)) }) { stack.removeAt(stack.lastIndex) }
                is MapRoute -> { androidx.activity.compose.BackHandler { stack.removeAt(stack.lastIndex) }; Column(Modifier.fillMaxSize().background(Brand.Bg).padding(60.dp)) { Text("DIRECTIONS TO " + top.target.title) } }
                else -> LazyColumn(Modifier.fillMaxSize().background(Brand.Bg).statusBarsPadding(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("SAMPLE PROPERTY PAGE", color = Brand.Muted) }; item { NearSection703(null, "15", MapTarget("SAMPLE 4 bedroom duplex", "", "Victoria Island, Lagos", "", 6.4248, 3.4121), "\u20a6250,000,000", net) }; item { Text("The rest of the page", color = Brand.Muted); Spacer(Modifier.height(700.dp)) } }
            } } }
    }
}
