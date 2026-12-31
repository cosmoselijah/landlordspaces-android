package com.landlordspaces.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Test builds only. A stand-in property page, the navigation page and the small bar, joined the way the app joins them. */
class NavHost704 : androidx.fragment.app.FragmentActivity() {
    companion object { val stack = mutableStateListOf<Screen>(); var net: Net704? = null; var now: NavHost704? = null; var opened by mutableStateOf("") }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); now = this; enableEdgeToEdge()
        setContent { LsTheme { val hinge = rememberHinge(); Box(Modifier.fillMaxSize().background(Brand.Bg)) {
            Column(Modifier.statusBarsPadding().padding(20.dp)) { Text("SAMPLE PROPERTY PAGE"); Text(opened) }
            stack.lastOrNull()?.let { s -> NavScreen704(net!!, (s as? MapRoute)?.target, hinge, s is MapRoute, false, { opened = "property $it"; stack.remove(s) }, { opened = "inspections"; stack.remove(s) }, { Text("OLD PAGE") }) { stack.remove(s) } }
            if (stack.isEmpty()) NavBar704(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 88.dp)) { t -> stack.add(if (t == null) NavNowRoute else MapRoute(t, true)) }
        } } }
    }
}
